package com.glztv.app.ui.screens

import com.glztv.app.Channel
import com.glztv.app.ui.components.ceibaMenuTabs
import com.glztv.app.ui.theme.DtvNavTab
import org.junit.Assert.assertEquals
import org.junit.Test

class CeibaHomeTest {
    private fun channel(id: String) = Channel(id, id, "", "", "", "https://tv.example/$id", emptyMap())

    @Test
    fun yourChannelsStartWithTheLastOneAndNeverRepeat() {
        val all = listOf("a", "b", "c", "d", "e").map(::channel)
        val list = ceibaChannels(all, resume = all[3], recent = listOf(all[1], all[3]), favorites = setOf("e", "b"))
        assertEquals(listOf("d", "b", "e", "a", "c"), list.map { it.id })
        assertEquals(2, ceibaChannels(all, null, emptyList(), emptySet(), max = 2).size)
    }

    @Test
    fun timeLeftReadsLikeAClock() {
        assertEquals("1h 39m left", timeLeft(99 * 60_000L, 0))
        assertEquals("12m left", timeLeft(12 * 60_000L, 0))
        assertEquals("0m left", timeLeft(0, 60_000L))
    }

    @Test
    fun theMenuLeavesOutWhatThisTvDoesNotUse() {
        assertEquals(listOf(DtvNavTab.Home, DtvNavTab.Guide, DtvNavTab.Sports, DtvNavTab.Apps), ceibaMenuTabs(showMovies = false, sportsBarEnabled = false))
        assertEquals(6, ceibaMenuTabs(showMovies = true, sportsBarEnabled = true).size)
    }
}
