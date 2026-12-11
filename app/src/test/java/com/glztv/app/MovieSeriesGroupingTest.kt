package com.glztv.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class MovieSeriesGroupingTest {

    @Test
    fun parsesSxExSeriesTitles() {
        val simple = parseSeriesMetadata("Breaking Bad S01E02")
        assertNotNull(simple)
        assertEquals("Breaking Bad", simple!!.seriesTitle)
        assertEquals(1, simple.seasonNumber)
        assertEquals(2, simple.episodeNumber)
        assertNull(simple.episodeTitle)

        val withEpisodeTitle = parseSeriesMetadata("Severance - S01E03 - In Perpetuity")
        assertNotNull(withEpisodeTitle)
        assertEquals("Severance", withEpisodeTitle!!.seriesTitle)
        assertEquals(1, withEpisodeTitle.seasonNumber)
        assertEquals(3, withEpisodeTitle.episodeNumber)
        assertEquals("In Perpetuity", withEpisodeTitle.episodeTitle)

        val dotted = parseSeriesMetadata("The.Bear.S02E06.Fishes")
        assertNotNull(dotted)
        assertEquals("The Bear", dotted!!.seriesTitle)
        assertEquals(2, dotted.seasonNumber)
        assertEquals(6, dotted.episodeNumber)
        assertEquals("Fishes", dotted.episodeTitle)
    }

    @Test
    fun parsesSeasonEpisodeWordTitles() {
        val full = parseSeriesMetadata("The Office - Season 2 Episode 5")
        assertNotNull(full)
        assertEquals("The Office", full!!.seriesTitle)
        assertEquals(2, full.seasonNumber)
        assertEquals(5, full.episodeNumber)
        assertNull(full.episodeTitle)

        val abbreviated = parseSeriesMetadata("Stranger Things Season 4, Ep. 9: The Piggyback")
        assertNotNull(abbreviated)
        assertEquals("Stranger Things", abbreviated!!.seriesTitle)
        assertEquals(4, abbreviated.seasonNumber)
        assertEquals(9, abbreviated.episodeNumber)
        assertEquals("The Piggyback", abbreviated.episodeTitle)

        val xFormat = parseSeriesMetadata("Lost 1x04 - Walkabout")
        assertNotNull(xFormat)
        assertEquals("Lost", xFormat!!.seriesTitle)
        assertEquals(1, xFormat.seasonNumber)
        assertEquals(4, xFormat.episodeNumber)
        assertEquals("Walkabout", xFormat.episodeTitle)
    }

    @Test
    fun returnsNullForStandaloneMovieTitles() {
        assertNull(parseSeriesMetadata("The Dark Knight"))
        assertNull(parseSeriesMetadata("2001: A Space Odyssey"))
        assertNull(parseSeriesMetadata("Blade Runner 2049"))
        assertNull(parseSeriesMetadata(""))
    }

    @Test
    fun groupsStandaloneMoviesAndSortedSeriesSeasonsAndEpisodes() {
        val movie1 = Movie(
            id = "m1",
            title = "Inception",
            streamUrl = "https://example.com/inception.mp4",
            genres = listOf("Sci-Fi", "Action"),
            releaseYear = 2010
        )
        val movie2 = Movie(
            id = "m2",
            title = "Interstellar",
            streamUrl = "https://example.com/interstellar.mp4",
            genres = listOf("Sci-Fi"),
            releaseYear = 2014
        )
        val bbS2E1 = Movie(
            id = "bb-2-1",
            title = "Breaking Bad S02E01 - Seven Thirty-Seven",
            streamUrl = "https://example.com/bb201.mp4",
            genres = listOf("Drama", "Crime"),
            releaseYear = 2009
        )
        val bbS1E2 = Movie(
            id = "bb-1-2",
            title = "breaking bad S01E02",
            streamUrl = "https://example.com/bb102.mp4",
            genres = listOf("Drama"),
            releaseYear = 2008
        )
        val bbS1E1 = Movie(
            id = "bb-1-1",
            title = "Breaking Bad - Season 1 Episode 1 - Pilot",
            streamUrl = "https://example.com/bb101.mp4",
            posterUrl = "https://example.com/bb-poster.jpg",
            backdropUrl = "https://example.com/bb-backdrop.jpg",
            description = "A chemistry teacher turns to cooking meth.",
            genres = listOf("Drama", "Thriller"),
            releaseYear = 2008
        )
        val explicitSeriesEp = Movie(
            id = "andor-1-1",
            title = "Kassa",
            streamUrl = "https://example.com/andor101.mp4",
            seriesTitle = "Andor",
            seasonNumber = 1,
            episodeNumber = 1,
            genres = listOf("Sci-Fi")
        )

        val catalog = groupMoviesAndSeries(
            listOf(movie1, bbS2E1, bbS1E2, movie2, bbS1E1, explicitSeriesEp)
        )

        assertEquals(listOf(movie1, movie2), catalog.standaloneMovies)
        assertEquals(2, catalog.series.size)

        val bb = catalog.series[0]
        assertEquals("Breaking Bad", bb.seriesTitle)
        assertEquals(2, bb.seasonCount)
        assertEquals(3, bb.totalEpisodes)
        assertEquals(2008, bb.releaseYear)
        assertEquals("https://example.com/bb-poster.jpg", bb.posterUrl)
        assertEquals("https://example.com/bb-backdrop.jpg", bb.backdropUrl)
        assertEquals(listOf(1, 2), bb.seasons.map { it.seasonNumber })
        assertEquals(listOf("bb-1-1", "bb-1-2"), bb.seasons[0].episodes.map { it.id })
        assertEquals(listOf("bb-2-1"), bb.seasons[1].episodes.map { it.id })
        assertEquals("Pilot", bb.seasons[0].episodes[0].displayEpisodeTitle())
        assertEquals("Episode 2", bb.seasons[0].episodes[1].displayEpisodeTitle())

        val andor = catalog.series[1]
        assertEquals("Andor", andor.seriesTitle)
        assertEquals(1, andor.seasonCount)
        assertEquals(1, andor.totalEpisodes)
        assertEquals("Kassa", andor.seasons[0].episodes[0].displayEpisodeTitle())
    }
}
