package com.glztv.app.player

/**
 * Pure lifecycle rules governing background playback and exit behavior on Android TV & Mobile:
 * - Video/TV channels (Live TV, PiP, VOD movies, Multi-View, Sports Bar Kiosk) MUST stop
 *   immediately when the app is backgrounded or exited.
 * - Radio streams MAY keep playing in the background when the user backgrounds or presses Back
 *   to exit the app.
 */
object PlaybackLifecyclePolicy {

    /**
     * Returns true if Radio playback should stay alive when the app moves to the background.
     * Covers active Playing as well as Buffering/Reconnecting so exiting right after starting
     * a station doesn't cancel it mid-connect.
     */
    fun isRadioBackgroundEligible(state: RadioPlaybackState): Boolean =
        state.isPlaying || state.isBuffering

    /**
     * Returns true when any non-radio video session is active and must be torn down on ON_STOP.
     */
    fun shouldStopVideoOnBackground(
        hasLiveChannel: Boolean,
        hasMovie: Boolean,
        hasMultiView: Boolean,
        isSportsBarKiosk: Boolean,
        isPlayerActive: Boolean
    ): Boolean = hasLiveChannel || hasMovie || hasMultiView || isSportsBarKiosk || isPlayerActive

    /**
     * Returns true when pressing Back on Home should move the task to the background (keeping
     * the Radio ExoPlayer alive) instead of finishing & destroying the Activity.
     */
    fun shouldMoveTaskToBackOnExit(radioBackgroundEligible: Boolean): Boolean =
        radioBackgroundEligible

    /**
     * Returns true when stopping video on background should report "idle" to GLZ Hub.
     * If Radio is actively running in the background, preserve its "radio" activity status.
     */
    fun shouldReportIdleOnBackgroundStop(radioBackgroundEligible: Boolean): Boolean =
        !radioBackgroundEligible

    /**
     * Determines what happens when the user presses Back from the Home tab:
     * - Radio active -> prompt to Keep Radio in background or Close App.
     * - Video active -> prompt to confirm closing the app (stopping playback).
     * - Idle -> exit immediately.
     */
    fun resolveHomeBackExitAction(
        hasActiveVideo: Boolean,
        radioBackgroundEligible: Boolean
    ): HomeBackExitAction = when {
        radioBackgroundEligible -> HomeBackExitAction.ConfirmKeepRadioOrClose
        hasActiveVideo -> HomeBackExitAction.ConfirmCloseWhileVideoPlaying
        else -> HomeBackExitAction.ExitImmediately
    }
}

enum class HomeBackExitAction {
    ExitImmediately,
    ConfirmCloseWhileVideoPlaying,
    ConfirmKeepRadioOrClose
}
