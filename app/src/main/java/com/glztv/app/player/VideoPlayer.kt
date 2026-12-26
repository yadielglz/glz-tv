@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.glztv.app.player

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.view.SurfaceView
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaSession
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.glztv.app.CHANNEL_FALLBACKS
import com.glztv.app.Channel
import com.glztv.app.DeviceFormFactor
import com.glztv.app.GlzHubManager
import com.glztv.app.PREFS
import com.glztv.app.R
import com.glztv.app.SubtitleTrack
import com.glztv.app.data.PreferencesRepository
import com.glztv.app.data.createPermissiveOkHttpClient
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request

/** Min position advance (ms) over a 1 s tick that counts as "still playing". */
private const val PLAYBACK_PROGRESS_EPSILON_MS = 250L

/** Continuous stall (ms) before rolling over to the next source. */
private const val PLAYBACK_STALL_LIMIT_MS = 12_000L

/** Delay (ms) before re-probing when the last source is also dead. */
private const val DEAD_SOURCE_REPROBE_MS = 30_000L

@Composable
internal fun VideoPlayer(
    channel: Channel,
    captionsEnabled: Boolean,
    captionLanguage: String,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
    createMediaSession: Boolean = true,
    keepScreenOn: Boolean = true,
    cropVideo: Boolean = false,
    showControls: Boolean = false,
    useTextureView: Boolean = false,
    /** A plain video surface under the app's window, so menus, the ticker and rounded corners draw over it. */
    behindWindow: Boolean = false,
    loop: Boolean = false,
    controlState: PlaybackControlState? = null,
    preferredAudioLanguage: String? = null,
    extraSubtitles: List<SubtitleTrack> = emptyList(),
    initialResumePositionSec: Int = 0,
    captionBottomPadding: Dp = 0.dp,
    /** "Connecting…" and the like; off where the picture is too small for it. */
    showMessages: Boolean = true,
    onVodProgressUpdate: ((movieId: String, positionSec: Int, durationSec: Int, title: String, posterUrl: String) -> Unit)? = null,
    onAudioLanguageChanged: (String?) -> Unit = {},
    onSubtitleChanged: (Boolean, String?) -> Unit = { _, _ -> },
    onPlaybackError: (PlaybackErrorCategory) -> Unit = {},
    onPlaybackReady: (String) -> Unit = {},
    onStreamUnavailable: (Channel) -> Unit = {}
) {
    val context = LocalContext.current
    val isVodMovie = channel.id.startsWith("movie:")
    val vodMovieId = remember(channel.id) {
        if (isVodMovie) channel.id.removePrefix("movie:") else ""
    }
    val latestVodPosSec = remember(channel.id) { AtomicLong(0L) }
    val latestVodDurSec = remember(channel.id) { AtomicLong(0L) }
    val latestVodCallback by rememberUpdatedState(onVodProgressUpdate)
    var resumeSeekApplied by remember(channel.id) { mutableStateOf(false) }
    val httpFactory = remember(isVodMovie) {
        DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(if (isVodMovie) 15_000 else 10_000)
            .setReadTimeoutMs(if (isVodMovie) 30_000 else 12_000)
    }
    val player = remember(isVodMovie) {
        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                if (isVodMovie) 15_000 else 6_000,
                if (isVodMovie) 50_000 else 20_000,
                if (isVodMovie) 2_500 else 1_200,
                if (isVodMovie) 5_000 else 2_500
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .forceEnableMediaCodecAsynchronousQueueing()
        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
    }
    var activeVideoDecoder by remember(channel.id) { mutableStateOf<String?>(null) }
    DisposableEffect(player, channel.id) {
        val analyticsListener = object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onVideoDecoderInitialized(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                activeVideoDecoder = decoderName
            }
        }
        player.addAnalyticsListener(analyticsListener)
        onDispose { player.removeAnalyticsListener(analyticsListener) }
    }
    LaunchedEffect(player, loop) {
        player.repeatMode = if (loop) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
    }
    val mediaSession = remember(createMediaSession, channel.id, player) {
        if (createMediaSession) {
            runCatching {
                MediaSession.Builder(context, player)
                    .setId("glz_tv_${channel.id}_${System.identityHashCode(player)}")
                    .build()
            }.getOrNull()
        } else null
    }
    var retryAttempt by remember(channel.id) { mutableStateOf(0) }
    var sourceIndex by remember(channel.id) { mutableStateOf(0) }
    var playbackMessage by remember(channel.id) { mutableStateOf<String?>("Connecting…") }
    var lastPlaybackError by remember(channel.id) { mutableStateOf<PlaybackErrorCategory?>(null) }
    // Primary URL plus any GLZ Hub-provisioned fallbacks for this channel, in priority order.
    val streamUrls = remember(channel.id, channel.streamUrl) {
        val overrides = PreferencesRepository.parseChannelFallbacks(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(CHANNEL_FALLBACKS, "").orEmpty()
        )
        val backups = overrides[channel.number.trim()] ?: overrides[channel.id] ?: emptyList()
        (listOf(channel.streamUrl) + backups).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }
    val activeUrl = streamUrls.getOrElse(sourceIndex) { channel.streamUrl }
    // Advance to the next configured fallback URL. Returns false when none is left.
    val switchToNextSource = switch@{
        if (sourceIndex >= streamUrls.lastIndex) return@switch false
        sourceIndex += 1
        retryAttempt = 0
        playbackMessage = "Switching to backup source…"
        true
    }
    DisposableEffect(player, channel.id, streamUrls) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val category = PlaybackErrorCategorizer.categorize(error)
                lastPlaybackError = category
                onPlaybackError(category)
                if (retryAttempt < 3) {
                    retryAttempt += 1
                    playbackMessage = if (retryAttempt >= 2) "Trying compatibility mode…"
                    else "Retrying stream…"
                } else if (!switchToNextSource()) {
                    playbackMessage = "Stream unavailable"
                    onStreamUnavailable(channel)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    playbackMessage = null
                } else if (playbackState == Player.STATE_BUFFERING && retryAttempt == 0) {
                    playbackMessage = "Connecting…"
                } else if (playbackState == Player.STATE_ENDED) {
                    if (isVodMovie && vodMovieId.isNotBlank()) {
                        val durSec = (player.duration.takeIf { it > 0L && it != C.TIME_UNSET }?.div(1000L)
                            ?: latestVodDurSec.get()).toInt()
                        if (durSec >= 60) {
                            latestVodPosSec.set(durSec.toLong())
                            latestVodCallback?.invoke(vodMovieId, durSec, durSec, channel.name, channel.logoUrl)
                        }
                    } else if (!switchToNextSource()) {
                        playbackMessage = "Stream unavailable"
                        onStreamUnavailable(channel)
                    }
                }
            }

            override fun onRenderedFirstFrame() {
                PlaybackPerformance.firstFrameRendered(channel.id)
                onPlaybackReady(channel.id)
            }

            override fun onTracksChanged(tracks: Tracks) {
                val audioSelections = mutableMapOf<String, Pair<Tracks.Group, Int>>()
                val subtitleSelections = mutableMapOf<String, Pair<Tracks.Group, Int>>()
                val audio = mutableListOf<TrackOption>()
                val subtitles = mutableListOf<TrackOption>()
                tracks.groups.forEachIndexed { groupIndex, group ->
                    for (trackIndex in 0 until group.length) {
                        if (!group.isTrackSupported(trackIndex)) continue
                        val format = group.getTrackFormat(trackIndex)
                        val id = "$groupIndex:$trackIndex"
                        val option = TrackOption(
                            id = id,
                            label = trackLabel(format.label, format.language, format.channelCount),
                            language = format.language,
                            selected = group.isTrackSelected(trackIndex)
                        )
                        when (group.type) {
                            C.TRACK_TYPE_AUDIO -> {
                                audio += option
                                audioSelections[id] = group to trackIndex
                            }
                            C.TRACK_TYPE_TEXT -> {
                                subtitles += option
                                subtitleSelections[id] = group to trackIndex
                            }
                        }
                    }
                }
                controlState?.audioTracks = audio
                controlState?.subtitleTracks = subtitles
                controlState?.selectAudio = { id ->
                    audioSelections[id]?.let { (group, index) ->
                        val language = group.getTrackFormat(index).language
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(index)))
                            .build()
                        onAudioLanguageChanged(language)
                    }
                }
                controlState?.selectSubtitle = { id ->
                    if (id == null) {
                        // Keep TRACK_TYPE_TEXT enabled so ExoPlayer never flushes/blanks video on CC toggle;
                        // caption visibility is toggled instantaneously on PlayerView.subtitleView.
                        onSubtitleChanged(false, null)
                    } else subtitleSelections[id]?.let { (group, index) ->
                        val language = group.getTrackFormat(index).language
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(index)))
                            .build()
                        onSubtitleChanged(true, language)
                    }
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    // Keep text renderer always enabled so toggling CC on/off never triggers a Media3 track-selection reset
    // or video blanking on live TS/HLS streams. Only update parameters when language preference changes.
    LaunchedEffect(player, captionLanguage, preferredAudioLanguage) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setPreferredTextLanguage(captionLanguage.ifBlank { null })
            .setPreferredAudioLanguage(preferredAudioLanguage)
            .setSelectUndeterminedTextLanguage(true)
            .build()
    }
    // Load external sidecar subtitles (e.g. OpenSubtitles SRT/VTT) without reloading ExoPlayer MediaItem
    var sidecarCues by remember { mutableStateOf<List<com.glztv.app.player.SubtitleCue>>(emptyList()) }
    var activeSidecarText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(extraSubtitles, captionLanguage) {
        if (extraSubtitles.isEmpty()) {
            sidecarCues = emptyList()
            activeSidecarText = null
            return@LaunchedEffect
        }
        val selectedTrack = extraSubtitles.lastOrNull {
            it.language.equals(captionLanguage, ignoreCase = true)
        } ?: extraSubtitles.last()
        sidecarCues = withContext(Dispatchers.IO) {
            com.glztv.app.player.SidecarSubtitleParser.loadFromUri(context, selectedTrack.uri)
        }
    }
    LaunchedEffect(player, captionsEnabled, sidecarCues) {
        if (!captionsEnabled || sidecarCues.isEmpty()) {
            activeSidecarText = null
            return@LaunchedEffect
        }
        while (true) {
            activeSidecarText = com.glztv.app.player.SidecarSubtitleParser.activeCueText(
                sidecarCues,
                player.currentPosition
            )
            delay(150L)
        }
    }
    LaunchedEffect(activeUrl, retryAttempt) {
        if (retryAttempt > 0) delay((1L shl (retryAttempt - 1)) * 1_000L)
        httpFactory
            .setDefaultRequestProperties(channel.headers)
            .setUserAgent(channel.headers["User-Agent"] ?: "GLZ-TV/2.0")
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setPreferredTextLanguage(captionLanguage.ifBlank { null })
            .setPreferredAudioLanguage(preferredAudioLanguage)
            .setSelectUndeterminedTextLanguage(true)
            .build()

        val resolvedMimeType = if (
            channel.id.startsWith("movie:") &&
            !PlaybackErrorCategorizer.hasExplicitExtension(activeUrl)
        ) {
            val guessed = PlaybackErrorCategorizer.mediaMimeType(activeUrl, forceHls = false)
            guessed ?: withContext(Dispatchers.IO) {
                runCatching {
                    val probeReq = okhttp3.Request.Builder()
                        .url(activeUrl)
                        .head()
                        .apply {
                            channel.headers.forEach { (k, v) -> header(k, v) }
                            if (!channel.headers.keys.any { it.equals("User-Agent", ignoreCase = true) }) {
                                header("User-Agent", "GLZ-TV/2.0")
                            }
                        }
                        .build()
                    createPermissiveOkHttpClient().newCall(probeReq).execute().use { resp ->
                        val ct = resp.header("Content-Type")
                        val cd = resp.header("Content-Disposition")
                        when {
                            !ct.isNullOrBlank() && ct.contains("mpegurl", ignoreCase = true) ->
                                PlaybackErrorCategorizer.mimeTypeFromContentType(ct)
                            !ct.isNullOrBlank() && (
                                ct.startsWith("video/", ignoreCase = true) ||
                                ct.contains("octet-stream", ignoreCase = true)
                            ) -> null
                            !cd.isNullOrBlank() && (
                                cd.contains(".mp4", ignoreCase = true) ||
                                cd.contains(".mkv", ignoreCase = true) ||
                                cd.contains(".webm", ignoreCase = true) ||
                                cd.contains(".m4v", ignoreCase = true)
                            ) -> null
                            else -> PlaybackErrorCategorizer.mediaMimeType(activeUrl, forceHls = true)
                        }
                    }
                }.getOrElse {
                    PlaybackErrorCategorizer.mediaMimeType(activeUrl, forceHls = false)
                }
            }
        } else {
            PlaybackErrorCategorizer.mediaMimeType(
                activeUrl,
                forceHls = channel.id.startsWith("movie:")
            )
        }

        val mediaItem = MediaItem.Builder()
                .setUri(activeUrl)
                .setMediaId(channel.id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(channel.name)
                        .setArtist(channel.group)
                        .setArtworkUri(channel.logoUrl.takeIf { it.isNotBlank() }?.let(Uri::parse))
                        .build()
                )
                .apply {
                    resolvedMimeType?.let(::setMimeType)
                }
                .build()
        val isSameSource = player.currentMediaItem?.mediaId == channel.id
        if (isVodMovie && initialResumePositionSec >= 10 && !resumeSeekApplied && !isSameSource) {
            resumeSeekApplied = true
            val resumeMs = initialResumePositionSec * 1000L
            player.setMediaItem(mediaItem, resumeMs)
            player.prepare()
            player.seekTo(resumeMs)
            val resumeText = "Resuming at ${GlzHubManager.formatResumeTime(initialResumePositionSec)}"
            Toast.makeText(context, resumeText, Toast.LENGTH_SHORT).show()
        } else {
            player.setMediaItem(mediaItem, !isSameSource)
            player.prepare()
        }
        player.playWhenReady = true
    }
    LaunchedEffect(player, channel.id, isVodMovie) {
        if (!isVodMovie || vodMovieId.isBlank()) return@LaunchedEffect
        var ticksSinceSave = 0
        while (true) {
            delay(1_000L)
            val posSec = (player.currentPosition / 1000L).coerceAtLeast(0L)
            val durSec = player.duration.takeIf { it > 0L && it != C.TIME_UNSET }?.div(1000L) ?: 0L
            if (posSec > 0L) latestVodPosSec.set(posSec)
            if (durSec > 0L) latestVodDurSec.set(durSec)
            ticksSinceSave += 1
            if (ticksSinceSave >= 15) {
                ticksSinceSave = 0
                if (posSec >= 10L) {
                    latestVodCallback?.invoke(
                        vodMovieId,
                        posSec.toInt(),
                        durSec.toInt(),
                        channel.name,
                        channel.logoUrl
                    )
                }
            }
        }
    }
    DisposableEffect(player, channel.id, isVodMovie) {
        val flushVodProgress = {
            if (isVodMovie && vodMovieId.isNotBlank()) {
                val posSec = runCatching { player.currentPosition / 1000L }
                    .getOrNull()?.takeIf { it > 0L } ?: latestVodPosSec.get()
                val durSec = runCatching {
                    player.duration.takeIf { it > 0L && it != C.TIME_UNSET }?.div(1000L)
                }.getOrNull() ?: latestVodDurSec.get()
                if (posSec >= 10L) {
                    latestVodCallback?.invoke(
                        vodMovieId,
                        posSec.toInt(),
                        durSec.toInt(),
                        channel.name,
                        channel.logoUrl
                    )
                }
            }
        }
        val owner = context as? LifecycleOwner
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                flushVodProgress()
                runCatching {
                    player.playWhenReady = false
                    player.pause()
                    player.stop()
                }
            }
        }
        owner?.lifecycle?.addObserver(lifecycleObserver)
        onDispose {
            owner?.lifecycle?.removeObserver(lifecycleObserver)
            flushVodProgress()
        }
    }
    LaunchedEffect(player, channel.id, controlState, sourceIndex) {
        if (controlState == null) return@LaunchedEffect
        controlState.togglePlayPauseAction = {
            if (player.isPlaying) {
                player.pause()
                controlState.isPlaying = false
            } else {
                player.play()
                controlState.isPlaying = true
            }
        }
        controlState.toggleMuteAction = {
            val nextMuted = player.volume > 0f
            player.volume = if (nextMuted) 0f else 1f
            controlState.isMuted = nextMuted
        }
        controlState.seekToAction = { posMs ->
            val target = posMs.coerceAtLeast(0L)
            player.seekTo(target)
            controlState.currentPositionMs = target
        }
        controlState.seekByAction = { deltaMs ->
            val dur = player.duration.takeIf { it > 0L }
            val next = (player.currentPosition + deltaMs)
                .coerceAtLeast(0L)
                .let { if (dur != null) it.coerceAtMost(dur) else it }
            player.seekTo(next)
            controlState.currentPositionMs = next
        }
        while (true) {
            controlState.isPlaying = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            controlState.isMuted = player.volume <= 0f
            controlState.currentPositionMs = player.currentPosition.coerceAtLeast(0L)
            controlState.durationMs = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            val video = player.videoFormat
            val audio = player.audioFormat
            controlState.diagnostics = PlaybackDiagnostics(
                channelName = if (sourceIndex > 0) "${channel.name} (backup ${sourceIndex})" else channel.name,
                protocol = PlaybackErrorCategorizer.protocol(activeUrl),
                resolution = if (video != null && video.width > 0 && video.height > 0)
                    "${video.width} × ${video.height}" else null,
                videoCodec = video?.codecs ?: video?.sampleMimeType,
                audioCodec = audio?.codecs ?: audio?.sampleMimeType,
                bitrate = listOfNotNull(video?.bitrate, audio?.bitrate)
                    .filter { it > 0 }.takeIf { it.isNotEmpty() }?.sum(),
                bufferDurationMs = player.totalBufferedDuration.coerceAtLeast(0),
                droppedFrames = player.videoDecoderCounters?.droppedBufferCount?.toLong() ?: 0,
                networkTransport = currentNetworkTransport(context),
                playbackState = playbackStateLabel(player.playbackState),
                lastError = lastPlaybackError,
                frameRate = video?.frameRate?.takeIf { it > 0f },
                audioChannels = audio?.channelCount?.takeIf { it > 0 },
                videoDecoder = activeVideoDecoder
            )
            delay(500)
        }
    }
    // Detects a frozen / endlessly-buffering feed (connection loss with no hard error)
    // and rolls over to the next configured source, or re-probes a dead last source.
    LaunchedEffect(player, channel.id, streamUrls, sourceIndex) {
        var lastPosition = -1L
        var stalledMs = 0L
        var reprobeArmed = false
        while (true) {
            delay(1_000)
            val state = player.playbackState
            val position = player.currentPosition
            val advancing = lastPosition >= 0 && position - lastPosition >= PLAYBACK_PROGRESS_EPSILON_MS
            lastPosition = position
            val watching = player.playWhenReady &&
                (state == Player.STATE_READY || state == Player.STATE_BUFFERING)
            if (watching && !advancing) {
                stalledMs += 1_000
            } else {
                stalledMs = 0
                reprobeArmed = false
            }
            if (stalledMs >= PLAYBACK_STALL_LIMIT_MS) {
                if (switchToNextSource()) {
                    stalledMs = 0
                } else if (!reprobeArmed) {
                    reprobeArmed = true
                    playbackMessage = "Stream unavailable"
                    onStreamUnavailable(channel)
                    launch {
                        delay(DEAD_SOURCE_REPROBE_MS)
                        player.prepare()
                        player.playWhenReady = true
                    }
                }
            }
        }
    }
    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }
    // Register player first so Compose disposes mediaSession before releasing player.
    DisposableEffect(player) { onDispose { player.release() } }
    DisposableEffect(mediaSession) { onDispose { mediaSession?.release() } }
    val isMobilePlayer = remember(context) { DeviceFormFactor.isMobileExperience(context) }
    val showEmbeddedSubtitles = captionsEnabled && sidecarCues.isEmpty()
    val captionBottomPx = with(LocalDensity.current) { captionBottomPadding.roundToPx() }
    Box(modifier.background(Color.Black, if (useTextureView || behindWindow || isMobilePlayer) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(24.dp))) {
        if (useTextureView) {
            AndroidView(
                factory = { ctx ->
                    (android.view.LayoutInflater.from(ctx)
                        .inflate(R.layout.player_view_texture, null, false) as PlayerView).apply {
                        this.player = player
                        this.keepScreenOn = keepScreenOn
                        resizeMode = if (cropVideo) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        else AspectRatioFrameLayout.RESIZE_MODE_FIT
                        useController = false
                        controllerAutoShow = false
                        isFocusable = false
                        isFocusableInTouchMode = false
                        subtitleView?.visibility = if (showEmbeddedSubtitles) android.view.View.VISIBLE else android.view.View.GONE
                        subtitleView?.setPadding(0, 0, 0, captionBottomPx)
                    }
                },
                update = {
                    it.player = player
                    it.keepScreenOn = keepScreenOn
                    it.resizeMode = if (cropVideo) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    else AspectRatioFrameLayout.RESIZE_MODE_FIT
                    it.subtitleView?.visibility = if (showEmbeddedSubtitles) android.view.View.VISIBLE else android.view.View.GONE
                    it.subtitleView?.setPadding(0, 0, 0, captionBottomPx)
                },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AndroidView(
                factory = {
                    PlayerView(it).apply {
                        this.player = player
                        this.keepScreenOn = keepScreenOn
                        resizeMode = if (cropVideo) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        else AspectRatioFrameLayout.RESIZE_MODE_FIT
                        useController = showControls
                        controllerAutoShow = false
                        controllerShowTimeoutMs = 4500
                        controllerHideOnTouch = true
                        isFocusable = showControls
                        isFocusableInTouchMode = showControls
                        subtitleView?.visibility = if (showEmbeddedSubtitles) android.view.View.VISIBLE else android.view.View.GONE
                        subtitleView?.setPadding(0, 0, 0, captionBottomPx)
                        if (behindWindow) {
                            isFocusable = false
                            isFocusableInTouchMode = false
                        } else if (!isMobilePlayer) {
                            (videoSurfaceView as? SurfaceView)?.setZOrderMediaOverlay(true)
                            // Start on the player, so OK pauses without hunting for it first.
                            if (showControls) post { requestFocus() }
                        }
                    }
                },
                update = {
                    it.player = player
                    it.keepScreenOn = keepScreenOn
                    it.resizeMode = if (cropVideo) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    else AspectRatioFrameLayout.RESIZE_MODE_FIT
                    it.useController = showControls
                    it.controllerAutoShow = false
                    it.controllerShowTimeoutMs = 4500
                    it.subtitleView?.visibility = if (showEmbeddedSubtitles) android.view.View.VISIBLE else android.view.View.GONE
                    it.subtitleView?.setPadding(0, 0, 0, captionBottomPx)
                },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize()
            )
        }
        AnimatedVisibility(
            visible = captionsEnabled && !activeSidecarText.isNullOrBlank(),
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 48.dp, end = 48.dp, top = 36.dp, bottom = 36.dp + captionBottomPadding)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = activeSidecarText.orEmpty(),
                    color = Color.White,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
        playbackMessage?.takeIf { showMessages }?.let { english ->
            val message = if (com.glztv.app.ui.i18n.LocalGlzStrings.current.languageCode == "es") playbackMessageEs(english) else english
            Surface(
                color = Color.Black.copy(alpha = .82f),
                shape = RoundedCornerShape(14.dp),
                contentColor = Color.White,
                // Clear of the play button when the movie controls are up.
                modifier = Modifier.align(Alignment.Center).padding(bottom = if (showControls) 170.dp else 0.dp)
            ) {
                Column(
                    Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (retryAttempt in 1..3) LinearProgressIndicator(Modifier.width(180.dp))
                    Text(message, Modifier.padding(top = 10.dp), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun playbackMessageEs(message: String): String = when (message) {
    "Connecting…" -> "Conectando…"
    "Stream unavailable" -> "Canal no disponible"
    "Retrying stream…", "Trying compatibility mode…" -> "Reintentando…"
    "Switching to backup source…" -> "Cambiando a la fuente de respaldo…"
    else -> message
}

private fun trackLabel(label: String?, language: String?, channelCount: Int): String {
    val languageLabel = language?.let { code ->
        runCatching { Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()) }
            .getOrNull()?.takeIf(String::isNotBlank)
    }
    val base = label?.takeIf(String::isNotBlank) ?: languageLabel ?: "Original"
    val layout = when {
        channelCount >= 6 -> "5.1"
        channelCount == 2 -> "Stereo"
        channelCount == 1 -> "Mono"
        else -> null
    }
    return listOfNotNull(base, layout).distinct().joinToString(" · ")
}

private fun playbackStateLabel(state: Int) = when (state) {
    Player.STATE_IDLE -> "Idle"
    Player.STATE_BUFFERING -> "Buffering"
    Player.STATE_READY -> "Playing"
    Player.STATE_ENDED -> "Ended"
    else -> "Unavailable"
}

private fun currentNetworkTransport(context: Context): String? {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return null
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return null
    return when {
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        else -> "Other"
    }
}
