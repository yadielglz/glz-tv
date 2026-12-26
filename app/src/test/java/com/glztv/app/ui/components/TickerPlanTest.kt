package com.glztv.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TickerPlanTest {
    @Test
    fun onlyRealAlertsAreBreaking() {
        listOf(
            "BREAKING: Tornado warning in Tampa",
            "Breaking news: bridge closed",
            "Hurricane warning issued for Miami",
            "Amber Alert issued in Orange County",
            "Governor declares state of emergency"
        ).forEach { assertTrue(it, isBreakingHeadline(it)) }
        listOf(
            "New restaurant alert: 5 spots to try",
            "Warning signs of a slowing economy",
            "Retired hurricane hunter honored",
            "Breaking down the Magic's big win",
            ""
        ).forEach { assertFalse(it, isBreakingHeadline(it)) }
    }

    @Test
    fun everySectionShowsOnceAndWhole() {
        val order = planTickerOrder(
            leagues = listOf(listOf("nba final"), listOf("nfl live", "nfl final")),
            sections = listOf(listOf("news 1", "news 2"), emptyList(), listOf("weather", "weather alert")),
            isUrgent = { "alert" in it },
            isLive = { "live" in it }
        )
        assertEquals(listOf("weather alert", "weather", "nfl live", "nfl final", "news 1", "news 2", "nba final"), order)
    }

    @Test
    fun scoresChangingInTheMiddleNeverSkipOrRepeatASection() {
        val loop = TickerLoop<String> { it.substringBefore(' ') }
        val before = listOf("nfl 1", "nfl 2", "news 1", "news 2", "nba 1")
        val after = listOf("nba 1", "news 1", "news 2", "nfl 1", "nfl 2")
        val shown = List(3) { loop.next(before) } + List(3) { loop.next(after) }
        assertEquals(listOf("nfl 1", "nfl 2", "news 1", "news 2", "nba 1", "nba 1"), shown)
        assertEquals(null, TickerLoop<String> { it }.next(emptyList()))
    }
}
