package com.glztv.app.ui.screens

import com.glztv.app.Programme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TvScreensTest {
    private val min = 60_000L
    private fun show(title: String, from: Int, to: Int) = Programme("c", from * min, to * min, title, "")
    private fun cells(vararg shows: Programme) = guideCells(shows.toList(), 0, 120 * min)
        .map { Triple(it.programme?.title, (it.startMillis / min).toInt(), (it.endMillis / min).toInt()) }

    @Test
    fun guideRowIsClippedToTheWindowAndGapsAreShown() {
        assertEquals(
            listOf(Triple("A", 0, 30), Triple(null, 30, 60), Triple("B", 60, 120)),
            cells(show("A", -20, 30), show("B", 60, 150))
        )
    }

    @Test
    fun guideRowSwallowsTinyGapsAndOverlaps() {
        assertEquals(listOf(Triple("A", 0, 30), Triple("B", 30, 120)), cells(show("A", 2, 30), show("B", 32, 118)))
        assertEquals(listOf(Triple("A", 0, 60), Triple("B", 60, 120)), cells(show("A", 0, 60), show("B", 30, 120)))
        assertEquals(listOf(Triple(null, 0, 120)), cells())
    }

    @Test
    fun greetingUsesARealNameOnly() {
        assertEquals("Good morning, Alex", homeGreeting(8, "Alex"))
        assertEquals("Good afternoon", homeGreeting(13, "Guest"))
        assertEquals("Good evening", homeGreeting(2, " "))
    }

    @Test
    fun everyHourAndWeatherHasASky() {
        for (hour in 0..23) {
            assertNotNull(horizonScene(hour, 0).disc)
            assertNotNull(horizonScene(hour, null).disc)
            assertNull("no sun or moon behind rain", horizonScene(hour, 61).disc)
        }
    }
}
