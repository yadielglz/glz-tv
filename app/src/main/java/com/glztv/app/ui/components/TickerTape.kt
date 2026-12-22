package com.glztv.app.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The ticker's crawl: items sit end to end on a tape that moves left under a pinned ribbon. Items are
 * added on the right as space opens up and dropped once they have left on the left.
 * All positions are in pixels; [scroll] is how far the first item has moved past the left edge.
 */
internal class TickerTape<T> {
    class Item<T>(val id: Long, val value: T, val previous: T?)

    val items = mutableStateListOf<Item<T>>()
    var scroll by mutableFloatStateOf(0f)
        private set

    /** The item passing under the ribbon. */
    var current by mutableStateOf<Item<T>?>(null)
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

    /** Moves the tape by [distance] and adds at most one item from [next]; its width is needed before the one after it. */
    fun advance(distance: Float, viewport: Int, next: () -> T?) {
        if (viewport <= 0) return
        if (nextId == 0L) scroll = -viewport * START_AT else scroll += distance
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
        if (candidate != null && candidate.id >= (current?.id ?: 0L)) current = candidate
        if (measured && end < viewport * (1f + LOOKAHEAD)) {
            next()?.let { value ->
                items += Item(nextId++, value, lastAdded)
                lastAdded = value
            }
        }
    }

    private companion object {
        /** The first item starts here, as a share of the bar, so it is readable at once. */
        const val START_AT = 0.4f
        /** Items are laid out this far ahead of the right edge, so logos are loaded when they come in. */
        const val LOOKAHEAD = 0.5f
    }
}
