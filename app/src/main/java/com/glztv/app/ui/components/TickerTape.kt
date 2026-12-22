package com.glztv.app.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The ticker's crawl: items sit end to end on a tape that moves left under a pinned ribbon. Items are
 * added on the right as space opens up and dropped once they have left on the left.
 * When the section changes, a bumper covers the bar: the ribbon and the tape are set up for the new item
 * while nothing of them shows, and nothing scrolls by unseen.
 * Items that [holds] picks are shown one at a time: each has the bar to itself and stands still beside the
 * ribbon (a long one crawls to its end), then the next one pushes it out.
 * All positions are in pixels; [scroll] is how far the first item has moved past the left edge.
 */
internal class TickerTape<T>(private val holds: (T) -> Boolean = { false }, private val sectionOf: (T) -> String = { "" }) {
    class Item<T>(val id: Long, val value: T, val previous: T?)

    val items = mutableStateListOf<Item<T>>()
    var scroll by mutableFloatStateOf(0f)
        private set

    /** The item passing under the ribbon. */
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
    private var lastAdded: T? = null

    private val contentWidths = HashMap<Long, Int>()
    private var sectionMs = 0f
    private var startAt = 0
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

    fun isHeld(item: Item<T>) = holds(item.value)

    /** Held items stay hidden until it is their turn: without the ribbon they don't say which road they are about. */
    fun isVisible(item: Item<T>) = !isHeld(item) || item.id <= (current?.id ?: -1L)

    /** Moves the tape by [distance], the crawl of [millis], and adds at most one item from [next]; its width is needed before the one after it. */
    fun advance(distance: Float, viewport: Int, millis: Float = 0f, next: () -> T?) {
        if (viewport <= 0) return
        sectionMs += millis
        val covered = stepBumper(millis, viewport)
        val held = current?.takeIf(::isHeld)
        when {
            nextId == 0L -> scroll = -viewport * START_AT
            covered -> Unit
            held != null -> if (bumper == null || bumper === held) stepHeld(held, distance, millis, viewport)
            else -> scroll += distance
        }
        while (items.size > 1) {
            val width = widths[items[0].id] ?: break
            if (width > scroll) break
            dropFirst(width)
        }
        var end = -scroll
        var measured = true
        var under: Item<T>? = null
        for (item in items) {
            val width = widths[item.id]
            if (width == null) {
                measured = false
                break
            }
            // A held item takes over once the last crawling one has been read, not when it is gone: that would leave the bar empty.
            if (isHeld(item) && end < viewport * HELD_AT && sectionMs >= MIN_SECTION_MS && endsCurrentSection(item)) under = item
            end += width
            if (under == null && end > ribbonWidth) under = item
        }
        // The ribbon only moves forward: a wider name may cover the item it just took its name from.
        val candidate = under ?: items.firstOrNull()
        if (bumper == null && (held == null || current !== held) && candidate != null && candidate.id >= (current?.id ?: 0L)) moveTo(candidate)
        if (measured && end < viewport * (1f + LOOKAHEAD)) {
            next()?.let { value ->
                items += Item(nextId++, value, lastAdded)
                lastAdded = value
            }
        }
    }

    /** The item after the current section's last one. */
    private fun endsCurrentSection(item: Item<T>): Boolean {
        val from = current ?: return false
        return item.id > from.id && item.previous?.let(sectionOf) == sectionOf(from.value) && sectionOf(item.value) != sectionOf(from.value)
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
    private fun stepBumper(millis: Float, viewport: Int): Boolean {
        val item = bumper ?: return false
        val from = current
        bumperMs += millis
        if (bumperMs >= BUMPER_IN_MS && from !== item) {
            current = item
            sectionMs = 0f
            // Text that hasn't been on screen yet starts further in, so it can be read before it reaches the ribbon.
            startAt = if (from != null && isHeld(from) && !isHeld(item)) (viewport * START_AT).toInt() else 0
        }
        if (bumperMs >= BUMPER_TOTAL_MS) bumper = null
        if (bumperMs < BUMPER_IN_MS || bumperMs >= BUMPER_OUT_AT_MS) return false
        // Out of sight, line the item up with the end of its new ribbon, so it is read from its start.
        while (items.isNotEmpty() && items[0].id < item.id) dropFirst(widths[items[0].id] ?: 0)
        scroll = -maxOf(ribbonWidth, startAt).toFloat()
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
        val overflow = (content - (viewport - ribbonWidth)).coerceAtLeast(0).toFloat()
        val readMs = heldMs - PUSH_MS
        val done = if (overflow == 0f) {
            readMs >= HOLD_MS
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

        /** The first item starts here, as a share of the bar, so it is readable at once. */
        private const val START_AT = 0.4f
        /** A held item takes over when the crawl before it has reached this share of the bar, once its section has had its time. */
        private const val HELD_AT = 0.5f
        private const val MIN_SECTION_MS = 4000f
        /** A held item slides in, then stands still; one that doesn't fit waits, crawls to its end and waits again. */
        const val PUSH_MS = 480f
        const val HOLD_MS = 4500f
        const val LONG_LEAD_MS = 2000f
        const val LONG_TAIL_MS = 1500f
        /** Items are laid out this far ahead of the right edge, so logos are loaded when they come in. */
        private const val LOOKAHEAD = 0.5f
    }
}
