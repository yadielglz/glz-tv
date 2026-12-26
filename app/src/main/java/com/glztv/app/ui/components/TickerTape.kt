package com.glztv.app.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The ticker's items, one at a time: each slides in from the right and stands still beside the pinned ribbon
 * (one that doesn't fit crawls to its end), then the next one pushes it out.
 * When the section changes, a bumper covers the bar while the ribbon and the tape are set up for the new item.
 * All positions are in pixels; [scroll] is how far the first item has moved past the left edge.
 */
internal class TickerTape<T>(private val sectionOf: (T) -> String = { "" }) {
    class Item<T>(val id: Long, val value: T)

    val items = mutableStateListOf<Item<T>>()
    var scroll by mutableFloatStateOf(0f)
        private set

    /** The item being shown. */
    var current by mutableStateOf<Item<T>?>(null)
        private set

    /** The item whose section is being announced, or null when no bumper is on screen. */
    var bumper by mutableStateOf<Item<T>?>(null)
        private set

    /** How long the bumper has been on screen. */
    var bumperMs by mutableFloatStateOf(0f)
        private set

    /** Width of the pinned ribbon, set when it's laid out. */
    var ribbonWidth = 0

    private val widths = HashMap<Long, Int>()
    private var nextId = 0L
    private val contentWidths = HashMap<Long, Int>()
    private var heldId = -1L
    private var heldMs = 0f
    private var heldFrom = 0f
    private var heldCrawl = 0f
    private var heldTailMs = 0f

    /** Called when an item is laid out: the room it takes on the tape, and the width of what is in it. */
    fun onMeasured(id: Long, width: Int, content: Int = width) {
        widths[id] = width
        contentWidths[id] = content
    }

    /** The one after stays hidden until it is its turn: without its ribbon it doesn't say what it is about. */
    fun isVisible(item: Item<T>) = item.id <= (current?.id ?: -1L)

    /** Moves everything on by [millis] ([distance] is how far a long item crawls in that time) and keeps one item from [next] ready. */
    fun advance(distance: Float, viewport: Int, millis: Float = 0f, next: () -> T?) {
        if (viewport <= 0) return
        val covered = stepBumper(millis)
        val shown = current
        if (shown == null) {
            scroll = -viewport.toFloat()
            current = items.firstOrNull()
        } else if (!covered && (bumper == null || bumper === shown)) {
            stepHeld(shown, distance, millis, viewport)
        }
        while (items.size > 1) {
            val width = widths[items[0].id] ?: break
            if (width > scroll) break
            dropFirst(width)
        }
        // The next one is laid out early, so its logos are loaded when it comes in.
        if (items.size - items.indexOf(current) < 2) next()?.let { items += Item(nextId++, it) }
    }

    private fun moveTo(item: Item<T>) {
        val from = current?.let { sectionOf(it.value) }.orEmpty()
        val to = sectionOf(item.value)
        if (from.isNotEmpty() && to.isNotEmpty() && from != to) {
            bumperMs = 0f
            bumper = item
        } else {
            current = item
        }
    }

    private fun dropFirst(width: Int) {
        val id = items.removeAt(0).id
        widths.remove(id)
        contentWidths.remove(id)
        scroll -= width
    }

    /** Runs the bumper's clock. True while it covers the whole bar. */
    private fun stepBumper(millis: Float): Boolean {
        val item = bumper ?: return false
        bumperMs += millis
        if (bumperMs >= BUMPER_IN_MS) current = item
        if (bumperMs >= BUMPER_TOTAL_MS) bumper = null
        if (bumperMs < BUMPER_IN_MS || bumperMs >= BUMPER_OUT_AT_MS) return false
        // Out of sight, line the item up with the end of its new ribbon, so it is read from its start.
        while (items.isNotEmpty() && items[0].id < item.id) dropFirst(widths[items[0].id] ?: 0)
        scroll = -ribbonWidth.toFloat()
        return true
    }

    /** Slides [item] up to the ribbon, keeps it there to be read, then calls the next one. */
    private fun stepHeld(item: Item<T>, distance: Float, millis: Float, viewport: Int) {
        val index = items.indexOf(item)
        if (index < 0) return
        var x = 0
        for (i in 0 until index) x += widths[items[i].id] ?: return
        val content = contentWidths[item.id] ?: return
        if (heldId != item.id) {
            heldId = item.id
            heldFrom = x - scroll - ribbonWidth
            heldMs = 0f
            heldCrawl = 0f
            heldTailMs = 0f
        }
        heldMs += millis
        val push = 1f - (1f - (heldMs / PUSH_MS).coerceAtMost(1f)).let { it * it * it }
        val room = (viewport - ribbonWidth).coerceAtLeast(1)
        val overflow = (content - room).coerceAtLeast(0).toFloat()
        val readMs = heldMs - PUSH_MS
        val done = if (overflow == 0f) {
            readMs >= SHORT_HOLD_MS + (HOLD_MS - SHORT_HOLD_MS) * content / room
        } else {
            if (readMs >= LONG_LEAD_MS) {
                if (heldCrawl < overflow) heldCrawl = (heldCrawl + distance).coerceAtMost(overflow) else heldTailMs += millis
            }
            heldTailMs >= LONG_TAIL_MS
        }
        scroll = x - ribbonWidth - heldFrom * (1f - push) + heldCrawl
        val following = items.getOrNull(index + 1)
        if (done && following != null && widths.containsKey(following.id)) moveTo(following)
    }

    companion object {
        /** The bumper wipes in, holds until [BUMPER_OUT_AT_MS], then folds back into the ribbon. */
        const val BUMPER_IN_MS = 380f
        const val BUMPER_OUT_AT_MS = 1050f
        const val BUMPER_TOTAL_MS = 1450f

        /**
         * An item slides in, then stands still: a score for little more than [SHORT_HOLD_MS], one that fills the bar for
         * [HOLD_MS]. One that doesn't fit waits, crawls to its end and waits again.
         */
        const val PUSH_MS = 480f
        const val SHORT_HOLD_MS = 3000f
        const val HOLD_MS = 4500f
        const val LONG_LEAD_MS = 2000f
        const val LONG_TAIL_MS = 1500f
    }
}
