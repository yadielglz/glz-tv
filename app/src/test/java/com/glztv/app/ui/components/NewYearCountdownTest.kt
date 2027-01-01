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
        assertEquals("4:00:00", osd.formattedHms)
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
        assertEquals("0:10", f10.formattedMs)
        assertTrue(f10.isFinalTen)
    }

    @Test
    fun theTagComesOutForTheLastSixHours() {
        fun tag(h: Int, m: Int, s: Int) = (computeNewYearCountdown(localMillis(2026, Calendar.DECEMBER, 31, h, m, s)) as NewYearCountdownState.OsdOnly).showsTag
        assertFalse(tag(17, 59, 59))
        assertTrue(tag(18, 0, 0))
        assertTrue(tag(23, 44, 59))
    }

    @Test
    fun midnightIsTheSitesMidnight() {
        val utc = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { clear(); set(2027, Calendar.JANUARY, 1, 4, 0, 30) }.timeInMillis
        try {
            com.glztv.app.ui.theme.GlzTimeZoneSync.siteTimeZoneId = "America/Puerto_Rico"
            assertEquals(NewYearCountdownState.Celebration(2027), computeNewYearCountdown(utc))
            com.glztv.app.ui.theme.GlzTimeZoneSync.siteTimeZoneId = "America/New_York"
            assertEquals(3570, (computeNewYearCountdown(utc) as NewYearCountdownState.OsdOnly).remainingSec)
        } finally {
            com.glztv.app.ui.theme.GlzTimeZoneSync.siteTimeZoneId = null
        }
    }

    @Test
    fun fireworksStayFewAndEndOnTime() {
        for (tenth in 0..140) {
            val sparks = fireworkSparks(tenth / 10f, 14f)
            assertTrue(sparks.size <= 104 && sparks.all { it.alpha in 0f..1f })
        }
        assertTrue(fireworkSparks(3f, 14f).isNotEmpty())
        assertTrue(fireworkSparks(14f, 14f).none { it.alpha > 0.05f })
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
        assertEquals("0:10", p0.formattedMs)
        assertEquals(2027, p0.targetYear)

        val p9 = computeNewYearCountdown(now, previewElapsedSec = 9) as NewYearCountdownState.Final15Min
        assertEquals("0:01", p9.formattedMs)

        val p10 = computeNewYearCountdown(now, previewElapsedSec = 10)
        assertEquals(NewYearCountdownState.Celebration(2027), p10)
    }

    private fun final(seconds: Int) = NewYearCountdownState.Final15Min(2028, "%d:%02d".format(seconds / 60, seconds % 60), seconds, seconds <= 10)

    @Test
    fun aLampGoesOnEveryMinuteAndAllAreLitForTheLastOne() {
        assertEquals(listOf(0, 1, 11, 14, 15, 15), listOf(900, 899, 252, 60, 59, 1).map { lampsLit(final(it)) })
        assertEquals(15, lampsLit(NewYearCountdownState.Celebration(2028)))
    }

    @Test
    fun theNumbersWalkUpToTheYear() {
        assertEquals(WalkingNumbers(listOf("10", "9", "8", "7", "6"), 2, 10), walkingNumbers(final(8)))
        assertEquals(listOf(null, null, "10", "9", "8"), walkingNumbers(final(10))?.cards)
        assertEquals(listOf("3", "2", "1", "2028", null), walkingNumbers(final(1))?.cards)
        assertEquals(listOf("6", "5", "4:12", "3", "2"), walkingNumbers(final(252))?.cards)
        assertEquals(listOf("2", "1", "0:45", "2028", null), walkingNumbers(final(45))?.cards)
        for (second in 1..900) walkingNumbers(final(second))!!.let { assertTrue(it.cards.size == 5 && it.done in 0 until it.of) }
    }
}
