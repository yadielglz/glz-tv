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
 * All positions are in pixels; [scroll] is how far the first item has moved past the left edge.
 */
internal class TickerTape<T>(private val sectionOf: (T) -> String = { "" }) {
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

    /** Called when an item is laid out. */
    fun onMeasured(id: Long, width: Int) {
        widths[id] = width
    }

    /** Moves the tape by [distance], the crawl of [millis], and adds at most one item from [next]; its width is needed before the one after it. */
    fun advance(distance: Float, viewport: Int, millis: Float = 0f, next: () -> T?) {
        if (viewport <= 0) return
        val covered = stepBumper(millis)
        if (nextId == 0L) scroll = -viewport * START_AT else if (!covered) scroll += distance
        while (items.size > 1) {
            val width = widths[items[0].id] ?: break
            if (width > scroll) break
            widths.remove(items[0].id)
            items.removeAt(0)
            scroll -= width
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
            end += width
            if (under == null && end > ribbonWidth) under = item
        }
        // The ribbon only moves forward: a wider name may cover the item it just took its name from.
        val candidate = under ?: items.firstOrNull()
        if (bumper == null && candidate != null && candidate.id >= (current?.id ?: 0L)) {
            val from = current?.let { sectionOf(it.value) }.orEmpty()
            val to = sectionOf(candidate.value)
            if (from.isNotEmpty() && to.isNotEmpty() && from != to) {
                bumperMs = 0f
                bumper = candidate
            } else {
                current = candidate
            }
        }
        if (measured && end < viewport * (1f + LOOKAHEAD)) {
            next()?.let { value ->
                items += Item(nextId++, value, lastAdded)
                lastAdded = value
            }
        }
    }

    /** Runs the bumper's clock. True while it covers the whole bar. */
    private fun stepBumper(millis: Float): Boolean {
        val item = bumper ?: return false
        bumperMs += millis
        if (bumperMs >= BUMPER_IN_MS) current = item
        if (bumperMs >= BUMPER_TOTAL_MS) bumper = null
        if (bumperMs < BUMPER_IN_MS || bumperMs >= BUMPER_OUT_AT_MS) return false
        // Out of sight, line the item up with the end of its new ribbon, so it is read from its start.
        var x = 0
        for (other in items) {
            if (other.id == item.id) break
            x += widths[other.id] ?: return true
        }
        scroll = (x - ribbonWidth).toFloat()
        return true
    }

    companion object {
        /** The bumper wipes in, holds until [BUMPER_OUT_AT_MS], then folds back into the ribbon. */
        const val BUMPER_IN_MS = 380f
        const val BUMPER_OUT_AT_MS = 1050f
        const val BUMPER_TOTAL_MS = 1450f

        /** The first item starts here, as a share of the bar, so it is readable at once. */
        private const val START_AT = 0.4f
        /** Items are laid out this far ahead of the right edge, so logos are loaded when they come in. */
        private const val LOOKAHEAD = 0.5f
    }
}
