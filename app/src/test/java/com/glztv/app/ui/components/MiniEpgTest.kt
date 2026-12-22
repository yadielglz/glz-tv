package com.glztv.app.ui.components

import com.glztv.app.Programme
import org.junit.Assert.assertEquals
import org.junit.Test

class MiniEpgTest {
    private val min = 60_000L
    private val base = 1_000L * 30 * min // on a half hour; stands for 11:30

    private fun show(title: String, from: Int, to: Int) = Programme("c", base + from * min, base + to * min, title, "")
    private fun cells(now: Int, vararg shows: Programme) =
        miniEpgCells(shows.toList(), base + now * min).map { (it.programme?.title ?: "-") to it.slots }

    @Test
    fun startsOnTheHalfHour() {
        assertEquals(base, miniEpgStart(base + 17 * min))
        assertEquals(base, miniEpgStart(base))
        assertEquals(base + 30 * min, miniEpgStart(base + 30 * min))
    }

    @Test
    fun currentShowKeepsAFullColumnUntilItEnds() {
        val shows = arrayOf(show("Now", 0, 30), show("Next", 30, 90), show("Movie", 90, 240))
        assertEquals(listOf("Now" to 1, "Next" to 2, "Movie" to 1), cells(17, *shows))
        assertEquals(listOf("Now" to 1, "Next" to 2, "Movie" to 1), cells(29, *shows))
    }

    @Test
    fun oddTimesSnapToHalfHours() {
        // 11:15-11:50, 11:50-12:25, 12:25-1:00, 1:00-1:30
        val shows = arrayOf(show("A", -15, 20), show("B", 20, 55), show("C", 55, 90), show("D", 90, 120))
        assertEquals(listOf("A" to 1, "B" to 1, "C" to 1, "D" to 1), cells(17, *shows))
        // Once B has started it is what's on now, though A filled most of the column.
        assertEquals(listOf("B" to 2, "C" to 1, "D" to 1), cells(22, *shows))
    }

    @Test
    fun gapsAndEmptyGuidesStillFillTheRow() {
        assertEquals(listOf("-" to 4), cells(5))
        assertEquals(listOf("A" to 1, "-" to 2, "B" to 1), cells(5, show("A", 0, 30), show("B", 90, 120)))
        // A show that already ended is never shown as current.
        assertEquals(listOf("-" to 4), cells(25, show("Over", 0, 20)))
    }
}
