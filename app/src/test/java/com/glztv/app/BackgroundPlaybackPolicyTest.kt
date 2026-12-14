package com.glztv.app

import com.glztv.app.player.PlaybackLifecyclePolicy
import com.glztv.app.player.RadioPlaybackState
import com.glztv.app.player.RadioPlaybackStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundPlaybackPolicyTest {

    private val sampleStation = RadioStation(
        code = "WKAQ",
        name = "WKAQ 580 AM",
        genre = "News",
        streamUrl = "https://example.com/wkaq.mp3",
        logoUrl = null,
        epgChannelId = null,
        bitrateKbps = 128,
        requestHeaders = emptyMap()
    )

    @Test
    fun `live TV channel stops on background`() {
        assertTrue(
            PlaybackLifecyclePolicy.shouldStopVideoOnBackground(
                hasLiveChannel = true,
                hasMovie = false,
                hasMultiView = false,
                isSportsBarKiosk = false,
                isPlayerActive = true
            )
        )
    }

    @Test
    fun `floating live PiP stops on background even when not fullscreen`() {
        assertTrue(
            PlaybackLifecyclePolicy.shouldStopVideoOnBackground(
                hasLiveChannel = true,
                hasMovie = false,
                hasMultiView = false,
                isSportsBarKiosk = false,
                isPlayerActive = false
            )
        )
    }

    @Test
    fun `VOD movie stops on background`() {
        assertTrue(
            PlaybackLifecyclePolicy.shouldStopVideoOnBackground(
                hasLiveChannel = false,
                hasMovie = true,
                hasMultiView = false,
                isSportsBarKiosk = false,
                isPlayerActive = false
            )
        )
    }

    @Test
    fun `MultiView and SportsBar Kiosk stop on background`() {
        assertTrue(
            PlaybackLifecyclePolicy.shouldStopVideoOnBackground(
                hasLiveChannel = false,
                hasMovie = false,
                hasMultiView = true,
                isSportsBarKiosk = false,
                isPlayerActive = false
            )
        )
        assertTrue(
            PlaybackLifecyclePolicy.shouldStopVideoOnBackground(
                hasLiveChannel = false,
                hasMovie = false,
                hasMultiView = false,
                isSportsBarKiosk = true,
                isPlayerActive = false
            )
        )
    }

    @Test
    fun `idle app with only radio does not trigger video stop`() {
        assertFalse(
            PlaybackLifecyclePolicy.shouldStopVideoOnBackground(
                hasLiveChannel = false,
                hasMovie = false,
                hasMultiView = false,
                isSportsBarKiosk = false,
                isPlayerActive = false
            )
        )
    }

    @Test
    fun `radio stays alive in background when playing, buffering, or reconnecting`() {
        val playing = RadioPlaybackState(station = sampleStation, status = RadioPlaybackStatus.Playing)
        val buffering = RadioPlaybackState(station = sampleStation, status = RadioPlaybackStatus.Buffering)
        val reconnecting = RadioPlaybackState(station = sampleStation, status = RadioPlaybackStatus.Reconnecting)

        assertTrue(PlaybackLifecyclePolicy.isRadioBackgroundEligible(playing))
        assertTrue(PlaybackLifecyclePolicy.isRadioBackgroundEligible(buffering))
        assertTrue(PlaybackLifecyclePolicy.isRadioBackgroundEligible(reconnecting))

        assertTrue(PlaybackLifecyclePolicy.shouldMoveTaskToBackOnExit(true))
        assertFalse(PlaybackLifecyclePolicy.shouldReportIdleOnBackgroundStop(true))
    }

    @Test
    fun `idle, paused, or errored radio does not keep task in background on exit`() {
        val idle = RadioPlaybackState(station = null, status = RadioPlaybackStatus.Idle)
        val paused = RadioPlaybackState(station = sampleStation, status = RadioPlaybackStatus.Paused)
        val error = RadioPlaybackState(station = sampleStation, status = RadioPlaybackStatus.Error)

        assertFalse(PlaybackLifecyclePolicy.isRadioBackgroundEligible(idle))
        assertFalse(PlaybackLifecyclePolicy.isRadioBackgroundEligible(paused))
        assertFalse(PlaybackLifecyclePolicy.isRadioBackgroundEligible(error))

        assertFalse(PlaybackLifecyclePolicy.shouldMoveTaskToBackOnExit(false))
        assertTrue(PlaybackLifecyclePolicy.shouldReportIdleOnBackgroundStop(false))
    }

    @Test
    fun `home back exits immediately when idle, confirms close while video plays, and offers keep radio or close while radio plays`() {
        org.junit.Assert.assertEquals(
            com.glztv.app.player.HomeBackExitAction.ExitImmediately,
            PlaybackLifecyclePolicy.resolveHomeBackExitAction(
                hasActiveVideo = false,
                radioBackgroundEligible = false
            )
        )
        org.junit.Assert.assertEquals(
            com.glztv.app.player.HomeBackExitAction.ConfirmCloseWhileVideoPlaying,
            PlaybackLifecyclePolicy.resolveHomeBackExitAction(
                hasActiveVideo = true,
                radioBackgroundEligible = false
            )
        )
        org.junit.Assert.assertEquals(
            com.glztv.app.player.HomeBackExitAction.ConfirmKeepRadioOrClose,
            PlaybackLifecyclePolicy.resolveHomeBackExitAction(
                hasActiveVideo = false,
                radioBackgroundEligible = true
            )
        )
        org.junit.Assert.assertEquals(
            com.glztv.app.player.HomeBackExitAction.ConfirmKeepRadioOrClose,
            PlaybackLifecyclePolicy.resolveHomeBackExitAction(
                hasActiveVideo = true,
                radioBackgroundEligible = true
            )
        )
    }
}
