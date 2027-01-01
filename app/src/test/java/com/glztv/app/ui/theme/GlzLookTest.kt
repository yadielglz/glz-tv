package com.glztv.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlzLookTest {
    @Test
    fun everyDeviceStartsInCaribeAndKeepsItsChoice() {
        assertEquals(GlzLook.Caribe, GlzLook.fromId(null))
        assertEquals(GlzLook.Night, GlzLook.fromId(GlzLook.Night.id))
        assertEquals(GlzLook.Caribe, GlzLook.fromId("gone"))
        GlzLook.choices.forEach { assertEquals(it, GlzLook.fromId(it.id)) }
    }

    @Test
    fun everyAccentCanBeChosenAndOnlyOnce() {
        assertEquals(GlzLook.values().toSet(), GlzLook.choices.toSet())
        assertEquals(GlzLook.values().size, GlzLook.choices.size)
    }

    @Test
    fun aTvThatNeverChoseAThemeStaysOnCaribe() {
        assertEquals(GlzLayout.Caribe, GlzLayout.fromId(null))
        assertEquals(GlzLayout.Caribe, GlzLayout.fromId("gone"))
        GlzLayout.values().forEach { assertEquals(if (it.ready) it else GlzLayout.Caribe, GlzLayout.fromId(it.id)) }
    }

    @Test
    fun aThemeBringsItsColorsUnlessTheViewerPickedOthers() {
        assertEquals(GlzLook.Aqua, GlzLayout.accentAfter(GlzLayout.Caribe, GlzLayout.Ceiba, GlzLook.Caribe))
        assertEquals(GlzLook.Caribe, GlzLayout.accentAfter(GlzLayout.Tide, GlzLayout.Caribe, GlzLook.Deep))
        assertEquals(GlzLook.Light, GlzLayout.accentAfter(GlzLayout.Caribe, GlzLayout.Tide, GlzLook.Light))
    }

    @Test
    fun aChoiceFromTheHubFollowsTheSameRuleAndIgnoresWhatItDoesNotKnow() {
        fun after(theme: String?, accent: String?) = GlzLayout.afterHubChoice(theme, accent, GlzLayout.Caribe, GlzLook.Caribe)
        assertEquals(GlzLayout.Tide to GlzLook.Light, after("tide", "light"))
        assertEquals(GlzLayout.Coqui to GlzLook.Aqua, after("coqui", null))
        assertEquals(GlzLayout.Caribe to GlzLook.Oled, after(null, "oled"))
        assertEquals(GlzLayout.Caribe to GlzLook.Caribe, after("yunque", "gold"))
    }

    @Test
    fun textIsReadableInEveryLook() {
        fun contrast(a: Color, b: Color): Float {
            val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
            return (light + 0.05f) / (dark + 0.05f)
        }
        GlzLook.values().forEach { look ->
            val p = look.palette
            val fills = mapOf("ground" to p.ground, "card" to p.surface, "later" to p.surfaceLater, "focus" to p.surfaceFocus, "bar" to p.bar)
            val texts = mapOf("primary" to p.primaryText, "secondary" to p.secondaryText, "accent" to p.accentSoft)
            for ((t, text) in texts) for ((f, fill) in fills) {
                // The focused card of the dark looks is a mid tone; its text is large and has a ring around it.
                val least = if (f == "focus" && !p.isLight) 3.5f else 4.5f
                assertTrue("${look.id}: $t on $f is ${contrast(text, fill)}", contrast(text, fill) >= least)
            }
            assertTrue("${look.id}: focused button", contrast(p.onAccent, p.accent) >= 4.5f)
            assertTrue("${look.id}: New tag ${contrast(p.onGold, p.gold)}", contrast(p.onGold, p.gold) >= 4.5f)
            assertTrue("${look.id}: gold on a card ${contrast(p.gold, p.surface)}", contrast(p.gold, p.surface) >= 4.5f)
            assertTrue("${look.id}: danger on a card ${contrast(p.danger, p.surface)}", contrast(p.danger, p.surface) >= 4.5f)
        }
    }

    @Test
    fun theTickerAndVideoControlsStayDarkInTheLightLook() {
        try {
            GlzLook.values().forEach { look ->
                GlzLooks.use(look)
                assertTrue(look.id, GlzLooks.darkPalette.bar.luminance() < 0.05f)
                assertTrue(look.id, GlzLooks.darkPalette.primaryText.luminance() > 0.7f)
                if (!look.isLight()) assertEquals(look.palette, GlzLooks.darkPalette)
            }
        } finally {
            GlzLooks.use(GlzLook.Caribe)
        }
    }

    private fun GlzLook.isLight() = palette.isLight

    @Test
    fun sentenceCaseKeepsAcronymsAndCapitalizesTheFirstWord() {
        assertEquals("Audio tracks", "AUDIO TRACKS".sentenceCase())
        assertEquals("★ Favorites", "★ FAVORITES".sentenceCase())
        assertEquals("3 titles", "3 TITLES".sentenceCase())
        assertEquals("NFL", "NFL".sentenceCase())
    }
}
