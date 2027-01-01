package com.glztv.app

import com.glztv.app.player.RadioPlaybackState
import com.glztv.app.player.RadioPlaybackStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreensaverAwakeTest {
    private fun awake(isTv: Boolean = true, minutes: Int = 5, showing: Boolean = false, canStart: Boolean = true, fellAsleep: Boolean = false) =
        ownScreensaverKeepsAwake(isTv, minutes, showing, canStart, fellAsleep)

    @Test
    fun ourScreensaverComesBeforeAndroids() {
        assertTrue("while it counts down", awake())
        assertTrue("while it is up", awake(showing = true))
        assertTrue("brought up with the automatic one off", awake(minutes = 0, showing = true))
    }

    @Test
    fun radioStaysOnWhileItReconnects() {
        val on = RadioPlaybackStatus.values().filter { RadioPlaybackState(status = it).isOn }.toSet()
        assertEquals(setOf(RadioPlaybackStatus.Playing, RadioPlaybackStatus.Buffering, RadioPlaybackStatus.Reconnecting), on)
    }

    @Test
    fun androidMayTakeOverOtherwise() {
        assertFalse("turned off", awake(minutes = 0))
        assertFalse("Settings left open", awake(canStart = false))
        assertFalse("after the sleep timer", awake(showing = true, fellAsleep = true))
        assertFalse("phones", awake(isTv = false, showing = true))
    }
}
