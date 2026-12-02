package com.glztv.app.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TvViewportScalingTest {

    @Test
    fun retroidPocket4ProScalesCleanlyTo960x540Canvas() {
        // Retroid Pocket 4 Pro: 1334x750 @ 240dpi (1.5x native density -> 889x500dp)
        val adapted = computeAdaptiveTvDensity(
            widthPx = 1334,
            heightPx = 750,
            nativeDensity = 1.5f,
            isMobilePortrait = false
        )
        assertEquals(750f / 540f, adapted, 0.001f)
        val effectiveW = 1334f / adapted
        val effectiveH = 750f / adapted
        assertTrue(effectiveW >= 960f)
        assertEquals(540f, effectiveH, 0.5f)
    }

    @Test
    fun standard1080pAnd4kAndroidTvUntouched() {
        assertEquals(
            2.0f,
            computeAdaptiveTvDensity(1920, 1080, 2.0f, isMobilePortrait = false),
            0.0001f
        )
        assertEquals(
            4.0f,
            computeAdaptiveTvDensity(3840, 2160, 4.0f, isMobilePortrait = false),
            0.0001f
        )
    }

    @Test
    fun mobilePortraitUntouched() {
        assertEquals(
            2.75f,
            computeAdaptiveTvDensity(1080, 2400, 2.75f, isMobilePortrait = true),
            0.0001f
        )
    }
}
