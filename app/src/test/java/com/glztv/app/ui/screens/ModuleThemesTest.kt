package com.glztv.app.ui.screens

import androidx.compose.ui.graphics.Color
import com.glztv.app.GlzHubManager.VodProgressEntry
import com.glztv.app.Movie
import com.glztv.app.RadioStation
import com.glztv.app.groupMoviesAndSeries
import com.glztv.app.launcher.LauncherAppItem
import com.glztv.app.model.EntertainmentApp
import com.glztv.app.ui.components.numberKey
import com.glztv.app.ui.components.reelOffset
import com.glztv.app.ui.theme.GlzModule
import com.glztv.app.ui.theme.GlzModuleTheme
import com.glztv.app.ui.theme.GlzModuleThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleThemesTest {
    private fun station(name: String, genre: String = "FM Radio") = RadioStation(name, name, genre, "https://radio.example/$name", null, null, 0, emptyMap())
    private val stations = listOf(station("LATINO 99", "Radio"), station("AM 1120 |  RADIO ONCE", "AM Radio"), station("FM 95.7 | FIDELITY"), station("FM 92.5 | RADIO ORO"))

    @Test
    fun eachModuleKeepsItsOwnThemeAndStartsWithItsDefault() {
        assertEquals(listOf(GlzModuleTheme.Stage, GlzModuleTheme.Dial, GlzModuleTheme.Index), listOf(GlzModule.Apps, GlzModule.Radio, GlzModule.Movies).map { GlzModuleTheme.fromId(null, it) })
        assertEquals(GlzModuleTheme.Standard, GlzModuleTheme.fromId("standard", GlzModule.Apps))
        GlzModuleThemes.use(GlzModule.Radio, GlzModuleTheme.Stage)
        assertEquals(GlzModuleTheme.Stage, GlzModuleThemes[GlzModule.Radio])
        assertEquals(GlzModuleTheme.Index, GlzModuleThemes[GlzModule.Movies])
        GlzModuleThemes.use(GlzModule.Radio, GlzModule.Radio.default)
        assertEquals(GlzModuleTheme.Dial, GlzModuleTheme.fromId("from-the-future", GlzModule.Radio))
        assertEquals(GlzModuleTheme.Dial, GlzModuleTheme.Standard.step(-1))
    }

    @Test
    fun frequencyIsReadFromTheStationName() {
        assertEquals(StationDial("FM", 95.7f, "FIDELITY"), stationDial("FM 95.7 | FIDELITY"))
        assertEquals("95.7", stationDial("FM 95.7 | FIDELITY").number)
        assertEquals("1120", stationDial("AM 1120 |  RADIO ONCE").number)
        assertEquals("RADIO ONCE", stationDial("AM 1120 |  RADIO ONCE").name)
        assertEquals(StationDial(null, null, "LATINO 99"), stationDial("LATINO 99"))
        assertNull(stationDial("FM 300 | NOT A FREQUENCY").frequency)
        assertEquals("FM 101", stationDial("FM 101").name)
    }

    @Test
    fun bandsAreInDialOrderWithoutEmptyOnesOrPlainGenres() {
        val bands = radioBands(stations, favorites = setOf("LATINO 99"))
        assertEquals(listOf("all", "favorites", "FM", "AM", "online"), bands.map { it.id })
        assertEquals(listOf("92.5", "95.7", "1120", null), bands.first().stations.map { it.dial.number })
        assertTrue(radioBands(emptyList(), emptySet()).isEmpty())
        assertEquals(listOf(462.5f, 478.5f), tapeTicks(bands[2]).map { Math.round(it * 10) / 10f })
    }

    @Test
    fun presetsAreTheFavoritesOrTheFirstStations() {
        assertEquals(listOf("LATINO 99"), radioPresets(radioBands(stations, setOf("LATINO 99")).first().stations).map { it.key })
        assertEquals(2, radioPresets(radioBands(stations, emptySet()).first().stations, max = 2).size)
    }

    @Test
    fun focusGoesToTheNeighborOfARemovedFavorite() {
        val (all, favorites) = radioBands(stations, setOf("LATINO 99", "FM 92.5 | RADIO ORO"))
        assertEquals("LATINO 99", focusAfterRemoval(favorites, "FM 92.5 | RADIO ORO"))
        assertEquals("FM 92.5 | RADIO ORO", focusAfterRemoval(favorites, "LATINO 99"))
        assertNull(focusAfterRemoval(all, "LATINO 99"))
    }

    @Test
    fun movieShelvesResumeWhatWasStarted() {
        val movies = listOf(
            Movie("a", "A", "https://v.example/a", genres = listOf("Drama")), Movie("b", "B", "https://v.example/b", genres = listOf("drama", "Comedy")),
            Movie("e1", "Show S01E01", "https://v.example/e1", seriesTitle = "Show", seasonNumber = 1, episodeNumber = 1),
            Movie("e2", "Show S01E02", "https://v.example/e2", seriesTitle = "Show", seasonNumber = 1, episodeNumber = 2)
        )
        val progress = mapOf(
            "a" to VodProgressEntry(600, 6000, updatedAt = 1), "e2" to VodProgressEntry(60, 1200, updatedAt = 2),
            "b" to VodProgressEntry(5990, 6000, updatedAt = 3, completed = true)
        )
        val shelves = movieShelves(movies, groupMoviesAndSeries(movies), progress).associateBy { it.id }
        assertEquals(listOf("all", "continue", "recent", "series", "g:drama", "g:comedy"), shelves.keys.toList())
        assertEquals(listOf("m:e2", "m:a"), shelves.getValue("continue").items.map { it.key })
        assertEquals(listOf("m:b", "m:a"), shelves.getValue("recent").items.map { it.key })
        assertEquals("e2", shelves.getValue("series").items.single().resumeEpisode?.id)
        assertEquals("Hold OK to start over", shelves.getValue("all").items.first().holdHint)
        assertNull(shelves.getValue("recent").items.first().holdHint)
    }

    @Test
    fun favoriteAppsGetTheFirstNumbers() {
        fun app(id: String, favorite: Boolean) = LauncherAppItem(id, "", id, null, null, Color.Red, favorite, false, false)
        val managed = listOf(EntertainmentApp("Netflix", "netflix", Color.Red))
        assertEquals(listOf("b", "glz-radio", "a"), appTiles(listOf(app("a", false), app("b", true)), managed, showInstalled = true).map { it.key })
        assertEquals(listOf("glz-radio", "netflix"), appTiles(emptyList(), managed, showInstalled = false).map { it.key })
    }

    @Test
    fun numberKeysAndReelPlaces() {
        assertEquals(3, numberKey(android.view.KeyEvent.KEYCODE_3))
        assertEquals(9, numberKey(android.view.KeyEvent.KEYCODE_NUMPAD_9))
        assertNull(numberKey(android.view.KeyEvent.KEYCODE_0))
        assertEquals(0f, reelOffset(0f), 0f)
        assertEquals(-reelOffset(2f), reelOffset(-2f), 0f)
        assertEquals(reelOffset(4f), reelOffset(9f), 0f)
    }
}
