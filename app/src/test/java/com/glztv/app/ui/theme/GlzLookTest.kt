package com.glztv.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test

class GlzLookTest {
    @Test
    fun everyDeviceStartsInCaribeAndKeepsItsChoice() {
        assertEquals(GlzLook.Caribe, GlzLook.fromId(null))
        assertEquals(GlzLook.Night, GlzLook.fromId(GlzLook.Night.id))
        assertEquals(GlzLook.Caribe, GlzLook.fromId("gone"))
    }

    @Test
    fun sentenceCaseKeepsAcronymsAndCapitalizesTheFirstWord() {
        assertEquals("Audio tracks", "AUDIO TRACKS".sentenceCase())
        assertEquals("★ Favorites", "★ FAVORITES".sentenceCase())
        assertEquals("3 titles", "3 TITLES".sentenceCase())
        assertEquals("NFL", "NFL".sentenceCase())
    }
}
