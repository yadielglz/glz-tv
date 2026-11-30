package com.glztv.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class NewYearCountdownTest {

    private fun localMillis(year: Int, month: Int, day: Int, hour: Int, min: Int, sec: Int): Long =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, month)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, min)
            set(Calendar.SECOND, sec)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun normalDayReturnsNone() {
        val state = computeNewYearCountdown(localMillis(2026, Calendar.NOVEMBER, 29, 20, 0, 0))
        assertEquals(NewYearCountdownState.None, state)
    }

    @Test
    fun dec31Before1145ReturnsOsdOnly() {
        val state = computeNewYearCountdown(localMillis(2026, Calendar.DECEMBER, 31, 20, 0, 0))
        assertTrue(state is NewYearCountdownState.OsdOnly)
        val osd = state as NewYearCountdownState.OsdOnly
        assertEquals(2027, osd.targetYear)
        assertEquals("04:00:00", osd.formattedHms)
    }

    @Test
    fun dec31Final15MinutesReturnsCornerBugState() {
        val state15 = computeNewYearCountdown(localMillis(2026, Calendar.DECEMBER, 31, 23, 45, 0))
        assertTrue(state15 is NewYearCountdownState.Final15Min)
        val f15 = state15 as NewYearCountdownState.Final15Min
        assertEquals(2027, f15.targetYear)
        assertEquals("15:00", f15.formattedMs)
        assertFalse(f15.isFinalTen)

        val state10 = computeNewYearCountdown(localMillis(2026, Calendar.DECEMBER, 31, 23, 59, 50))
        assertTrue(state10 is NewYearCountdownState.Final15Min)
        val f10 = state10 as NewYearCountdownState.Final15Min
        assertEquals("00:10", f10.formattedMs)
        assertTrue(f10.isFinalTen)
    }

    @Test
    fun jan1MidnightCelebrationAndExpiry() {
        val celeb = computeNewYearCountdown(localMillis(2027, Calendar.JANUARY, 1, 0, 1, 30))
        assertEquals(NewYearCountdownState.Celebration(2027), celeb)

        val expired = computeNewYearCountdown(localMillis(2027, Calendar.JANUARY, 1, 0, 2, 1))
        assertEquals(NewYearCountdownState.None, expired)
    }

    @Test
    fun previewModeTicksTenDownThenCelebrates() {
        val now = localMillis(2026, Calendar.NOVEMBER, 29, 20, 0, 0)
        val p0 = computeNewYearCountdown(now, previewElapsedSec = 0) as NewYearCountdownState.Final15Min
        assertEquals("00:10", p0.formattedMs)
        assertEquals(2027, p0.targetYear)

        val p9 = computeNewYearCountdown(now, previewElapsedSec = 9) as NewYearCountdownState.Final15Min
        assertEquals("00:01", p9.formattedMs)

        val p10 = computeNewYearCountdown(now, previewElapsedSec = 10)
        assertEquals(NewYearCountdownState.Celebration(2027), p10)
    }
}
