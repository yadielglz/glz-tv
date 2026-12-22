package com.glztv.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class GlzLookTest {
    @Test
    fun tvsStartInCaribeAndKeepTheirChoice() {
        assertEquals(GlzLook.Caribe, GlzLook.forDevice(null, isPhone = false))
        assertEquals(GlzLook.Night, GlzLook.forDevice(GlzLook.Night.id, isPhone = false))
        assertEquals(GlzLook.Caribe, GlzLook.forDevice("gone", isPhone = false))
    }

    @Test
    fun phonesKeepTheClassicColors() {
        assertEquals(GlzLook.Classic, GlzLook.forDevice(GlzLook.Night.id, isPhone = true))
    }

    @Test
    fun sentenceCaseKeepsAcronymsAndCapitalizesTheFirstWord() {
        assertEquals("Audio tracks", "AUDIO TRACKS".sentenceCase())
        assertEquals("★ Favorites", "★ FAVORITES".sentenceCase())
        assertEquals("3 titles", "3 TITLES".sentenceCase())
        assertEquals("NFL", "NFL".sentenceCase())
    }
}
