package com.glztv.app.ui.mobile

import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.GlzHubManager.VodProgressEntry
import com.glztv.app.Movie
import com.glztv.app.groupMoviesAndSeries
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MobileDataTest {
    private fun channel(id: String, group: String = "TV") = Channel(id, id, group, "", "", "http://$id", emptyMap())
    private fun episode(id: String, number: Int) =
        Movie(id, "Harbor", "http://$id", genres = listOf("Drama"), seriesTitle = "Harbor", seasonNumber = 1, episodeNumber = number)

    private val library = listOf(
        Movie("f1", "First film", "http://f1", genres = listOf("Comedy")),
        episode("e1", 1), episode("e2", 2),
        Movie("f2", "Second film", "http://f2", genres = listOf("drama", "Action"))
    )

    @Test
    fun guideButtonsAreTheNextHalfHours() {
        val hour = 3_600_000L
        assertEquals(listOf(hour / 2, hour), guideSlots(10 * 60_000L, 2))
        assertEquals(listOf(hour + hour / 2), guideSlots(hour, 1))
    }

    @Test
    fun yourChannelsMixesRecentsAndFavoritesOnce() {
        val all = ('a'..'g').map { channel("$it") }
        val picked = yourChannels(all, favorites = setOf("b", "f"), recent = listOf(all[0], all[1], all[2], all[3]), exceptId = "a")
        assertEquals(listOf("b", "c", "f", "d"), picked.map { it.id })
    }

    @Test
    fun aSeriesIsOnePosterWhereItsFirstEpisodeWas() {
        val items = mobileCatalog(library)
        assertEquals(listOf("film:f1", "series:harbor", "film:f2"), items.map { it.key })
        assertEquals("drama", catalogGenres(items).first().lowercase())
    }

    @Test
    fun keepWatchingLeavesOutFinishedAndPutsNewestFirst() {
        val progress = mapOf(
            "f1" to VodProgressEntry(100, 1000, updatedAt = 1), "e1" to VodProgressEntry(990, 1000, completed = true, updatedAt = 9),
            "f2" to VodProgressEntry(200, 1000, updatedAt = 5), "e2" to VodProgressEntry(3, 1000, updatedAt = 7)
        )
        assertEquals(listOf("f2", "f1"), keepWatching(library, progress).map { it.first.id })
    }

    @Test
    fun nextEpisodeFollowsTheLastFinishedOne() {
        val show = groupMoviesAndSeries(library).series.single()
        assertEquals("e1", nextEpisode(show, emptyMap())?.id)
        assertEquals("e1", nextEpisode(show, mapOf("e1" to VodProgressEntry(50, 1000)))?.id)
        assertEquals("e2", nextEpisode(show, mapOf("e1" to VodProgressEntry(1000, 1000, completed = true)))?.id)
    }

    @Test
    fun channelListFollowsTheCategoryAndHidesEmptyEventFeeds() {
        val all = listOf(channel("news", "News"), channel("PPV 01", "PPV"))
        val filter = ChannelFilter(all, EpgGuide(emptyMap(), emptyMap()), emptyList(), 0L)
        assertEquals(listOf(FILTER_ALL, FILTER_FAVORITES, "News"), filter.categories)
        assertEquals(listOf("news"), filter.list("News", emptySet()).map { it.id })
        assertEquals(listOf("news"), filter.list(FILTER_FAVORITES, setOf("news")).map { it.id })
    }

    @Test
    fun searchNeedsEveryWord() {
        assertTrue(matchesSearch("cold tnt", "Cold Case", "TNT", null))
        assertFalse(matchesSearch("cold tbs", "Cold Case", "TNT"))
        assertFalse(matchesSearch("  ", "Cold Case"))
    }
}
