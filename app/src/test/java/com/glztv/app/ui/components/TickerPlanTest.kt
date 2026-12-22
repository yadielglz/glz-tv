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
    fun liveGamesOpenTheLoopAndReturnBetweenSections() {
        val order = planTickerOrder(
            urgent = listOf("alert"),
            live = listOf("g1", "g2"),
            sections = listOf(listOf("news"), emptyList(), listOf("weather")),
            closing = listOf("g1", "g2", "final"),
            cycle = 0,
            markRepeat = { "$it again" }
        )
        assertEquals(listOf("alert", "g1", "g2", "news", "g1 again", "g2 again", "weather", "final"), order)
    }

    @Test
    fun liveGamesBeyondTheLeadStillShow() {
        val live = (1..8).map { "g$it" }
        val order = planTickerOrder(emptyList(), live, listOf(listOf("news")), live, cycle = 0)
        assertEquals(live.take(6), order.take(6))
        assertTrue(order.containsAll(live))
    }

    @Test
    fun noLiveGamesLeavesSectionsInOrder() {
        assertEquals(
            listOf("news", "weather", "final"),
            planTickerOrder(emptyList(), emptyList(), listOf(listOf("news"), listOf("weather")), listOf("final"), cycle = 3)
        )
    }
}
