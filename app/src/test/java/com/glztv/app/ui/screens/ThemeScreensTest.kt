package com.glztv.app.ui.screens

import androidx.compose.ui.unit.dp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.Programme
import com.glztv.app.ui.components.ShowKind
import com.glztv.app.ui.components.showKind
import com.glztv.app.ui.components.ceibaMenuTabs
import com.glztv.app.ui.theme.DtvNavTab
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeScreensTest {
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

    private val zone = java.util.TimeZone.getTimeZone("America/New_York")
    private fun at(hour: Int, minute: Int = 0) = java.util.Calendar.getInstance(zone).apply { clear(); set(2027, 0, 3, hour, minute) }.timeInMillis
    private fun show(id: String, hour: Int, title: String, category: String = "") = Programme(id, at(hour), at(hour + 1), title, "", category)

    @Test
    fun tonightStartsAtSixOrTwoHoursFromNow() {
        assertEquals(at(18), tonightStart(at(15, 51), zone))
        assertEquals(at(21), tonightStart(at(19, 10), zone))
        assertEquals(at(25, 30), tonightStart(at(23, 45), zone))
    }

    @Test
    fun comingUpKeepsTheOrderOfTheDayAndMakesRoomForGames() {
        val chans = listOf("a", "b", "c").map(::channel)
        val guide = EpgGuide(
            mapOf(
                "a" to listOf(show("a", 18, "Friends"), show("a", 19, "Friends"), show("a", 20, "Seinfeld")),
                "b" to listOf(show("b", 19, "House Hunters")),
                "c" to listOf(show("c", 20, "Sunday Night Football", "Sports"))
            ), emptyMap()
        )
        assertEquals(listOf("Friends", "Sunday Night Football"), comingUp(chans, guide, at(18), at(23), 2).map { it.programme.title })
        assertEquals(4, comingUp(chans, guide, at(18), at(23), 9).size)
        assertEquals(listOf("House Hunters"), comingUp(chans, guide, at(18), at(20), 9, skip = setOf("friends")).map { it.programme.title })
    }

    @Test
    fun theColorFollowsTheListingBeforeTheChannel() {
        val food = channel("Food Network")
        assertEquals(ShowKind.Home, showKind(show("x", 18, "Chopped"), food))
        assertEquals(ShowKind.Movies, showKind(show("x", 18, "Ratatouille", "Movie"), food))
        assertEquals(ShowKind.News, showKind(show("x", 18, "FOX 35 News at 6"), channel("FOX 35")))
        assertEquals(ShowKind.Shows, showKind(show("x", 18, "Friends"), channel("TBS")))
        assertEquals(ShowKind.Sports, showKind(show("x", 18, "Bills at Dolphins"), channel("ESPN")))
    }

    @Test
    fun theGuideOffersOnlyDaysItHasListingsFor() {
        assertEquals(listOf("Today"), guideDays(at(15), at(20), zone))
        assertEquals(listOf("Today", "Mon 4", "Tue 5"), guideDays(at(15), at(15 + 49), zone))
    }

    @Test
    fun theFocusedCardOfPaseoStandsInTheMiddle() {
        val widths = listOf(150.dp, 150.dp, 430.dp, 150.dp)
        assertEquals((480 - 215 - 2 * 166).dp, paseoOffset(widths, 2, 960.dp, 16.dp))
        assertEquals((480 - 75).dp, paseoOffset(widths, 0, 960.dp, 16.dp))
    }

    @Test
    fun paseoLeavesOutWhatThisTvDoesNotUse() {
        assertEquals(listOf("Guide"), paseoBefore(0, 12) {}.map { it.label })
        assertEquals(listOf("Sports", "Apps", "Radio", "Settings"), paseoAfter(0, false, "", null, {}, {}, {}, {}).map { it.label })
        assertEquals("Update", paseoAfter(1, true, "Casa", "Update", {}, {}, {}, {}).last().label)
    }

    @Test
    fun aTypedNumberFindsItsChannelOrTheNearestStart() {
        val numbers = listOf("7", "1204", "120", "1310")
        assertEquals(2, paseoJump(numbers, "120"))
        assertEquals(1, paseoJump(numbers, "12"))
        assertEquals(-1, paseoJump(numbers, "99"))
    }

    @Test
    fun paseosCardsKeepTheirGapOnBothSides() {
        assertEquals(0.dp, paseoCardCenter(0f))
        assertEquals(326.dp, paseoCardCenter(1f))
        assertEquals((-532).dp, paseoCardCenter(-2f))
        assertEquals(listOf(1, 3, 8), listOf(0, 13, 31).map(::paseoStep))
    }

    @Test
    fun theDayIsNamedOnceItIsAnother() {
        assertEquals("Today", maleconDay(at(23), at(18), zone))
        assertEquals("Mon 4", maleconDay(at(25), at(18), zone))
    }
}
