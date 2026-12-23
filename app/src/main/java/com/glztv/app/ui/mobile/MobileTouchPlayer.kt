package com.glztv.app.ui.mobile

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.ClosedCaptionDisabled
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.Movie
import com.glztv.app.data.SportsGame
import com.glztv.app.player.PlaybackControlState
import com.glztv.app.ui.components.DtvChannelSurfBar
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.theme.DtvOnVideo
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.formatDtvCompactTime
import kotlinx.coroutines.delay

/** Everything under the picture while a live channel plays upright. The picture itself is drawn by GlzMobileRoot. */
@Composable
internal fun MobileLivePage(
    channel: Channel,
    channels: List<Channel>,
    guide: EpgGuide,
    sportsGames: List<SportsGame>,
    favorites: Set<String>,
    control: PlaybackControlState,
    captionsEnabled: Boolean,
    sleepTimerRemainingMinutes: Int?,
    now: Long,
    fullscreen: Boolean,
    onToggleFavorite: (String) -> Unit,
    onToggleCaptions: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onOpenTracks: () -> Unit,
    onTune: (Channel) -> Unit
) {
    if (fullscreen) {
        Box(Modifier.fillMaxSize().background(Color.Black))
        return
    }
    val on = rememberChannelNow(channel, guide, sportsGames, now)
    val filter = remember(channels, guide, sportsGames, now) { ChannelFilter(channels, guide, sportsGames, now) }
    var picked by remember { mutableStateOf(FILTER_ALL) }
    val category = if (picked in filter.categories) picked else FILTER_ALL
    val list = remember(filter, category, favorites, channel) { filter.list(category, favorites, keep = channel) }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Spacer(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black))
            progressOf(on.programme, now)?.let { LookProgress(it, Modifier.fillMaxWidth()) }
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = MobGutter), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item("title") {
                    Row(Modifier.padding(start = MobGutter, end = 6.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(on.title, color = DtvChrome.PrimaryText, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            MobNote(channelLine(channel) + on.programme?.let { ", " + timeRange(it.startMillis, it.endMillis) }.orEmpty())
                        }
                        FavoriteStar(channel.id in favorites) { onToggleFavorite(channel.id) }
                    }
                }
                item("buttons") {
                    LazyRow(contentPadding = PaddingValues(horizontal = MobGutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item { MobChip(if (captionsEnabled) tr("Captions on", "Subtítulos sí") else tr("Captions off", "Subtítulos no"), false, onToggleCaptions) }
                        item { MobChip(sleepLabel(sleepTimerRemainingMinutes), false, onCycleSleepTimer) }
                        if (control.hasTrackChoice) item { MobChip("Audio", false, onOpenTracks) }
                    }
                }
                on.next?.let { next ->
                    item("next") { MobNote("${tr("At", "A las")} ${formatDtvCompactTime(next.startMillis)}: ${next.title}", Modifier.padding(horizontal = MobGutter)) }
                }
                item("channels") { MobSectionTitle(tr("Channels", "Canales"), Modifier.padding(start = MobGutter, top = 8.dp)) }
                item("categories") { MobChipRow(filter.categories, category, { categoryLabel(it) }) { picked = it } }
                itemsIndexed(list, key = { i, ch -> "$i-${ch.id}" }) { _, ch ->
                    Box(Modifier.padding(horizontal = MobGutter)) {
                        ChannelRow(ch, guide, sportsGames, now, channelLine(ch), ch.id in favorites, selected = ch.id == channel.id, onToggleFavorite = { onToggleFavorite(ch.id) }) {
                            if (ch.id != channel.id) onTune(ch)
                        }
                    }
                }
            }
        }
    }
}

private val PlaybackControlState.hasTrackChoice get() = audioTracks.size > 1 || subtitleTracks.isNotEmpty()

@Composable
private fun sleepLabel(minutes: Int?): String =
    if (minutes == null) tr("Sleep timer", "Temporizador") else tr("Sleep in $minutes min", "Se apaga en $minutes min")

/** Turns the phone sideways and hides the system bars while [fullscreen]; puts both back afterwards. */
@Composable
private fun FullscreenEffect(fullscreen: Boolean) {
    val activity = LocalContext.current as? Activity ?: return
    fun apply(on: Boolean) {
        runCatching {
            activity.requestedOrientation =
                if (on) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        runCatching {
            val bars = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
            val darkIcons = GlzLooks.palette.isLight && !on
            bars.isAppearanceLightStatusBars = darkIcons
            bars.isAppearanceLightNavigationBars = darkIcons
            if (on) {
                bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                bars.hide(WindowInsetsCompat.Type.systemBars())
            } else bars.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(activity, fullscreen) {
        apply(fullscreen)
        onDispose { apply(false) }
    }
}

private val VideoScrim
    get() = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.72f), Color.Black.copy(alpha = 0.25f), Color.Black.copy(alpha = 0.78f)))

@Composable
private fun RoundControl(icon: ImageVector, label: String, size: Dp = 46.dp, main: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier.size(size).clip(CircleShape).background(if (main) DtvOnVideo.ElectricBlue else Color.Black.copy(alpha = 0.55f)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, label, tint = if (main) DtvOnVideo.OnAccent else Color.White, modifier = Modifier.size(size * 0.56f)) }
}

@Composable
private fun SmallControl(icon: ImageVector, label: String, active: Boolean = false, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(42.dp)) {
        Icon(icon, label, tint = if (active) DtvOnVideo.ElectricBlueSoft else Color.White, modifier = Modifier.size(23.dp))
    }
}

@Composable
private fun PlayPauseControl(control: PlaybackControlState, size: Dp, onUse: () -> Unit) = RoundControl(
    if (control.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
    if (control.isPlaying) tr("Pause", "Pausar") else tr("Play", "Reproducir"), size, main = true
) { onUse(); control.togglePlayPause() }

@Composable
private fun MuteControl(control: PlaybackControlState, onUse: () -> Unit) = SmallControl(
    if (control.isMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
    if (control.isMuted) tr("Sound on", "Activar sonido") else tr("Mute", "Silenciar"), control.isMuted
) { onUse(); control.toggleMute() }

@Composable
private fun CaptionsControl(on: Boolean, onClick: () -> Unit) = SmallControl(
    if (on) Icons.Default.ClosedCaption else Icons.Default.ClosedCaptionDisabled,
    if (on) tr("Turn captions off", "Quitar subtítulos") else tr("Turn captions on", "Poner subtítulos"), on, onClick
)

@Composable
private fun FullscreenControl(on: Boolean, onClick: () -> Unit) = SmallControl(
    if (on) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
    if (on) tr("Leave full screen", "Salir de pantalla completa") else tr("Full screen", "Pantalla completa"), onClick = onClick
)

/** Touch layer over the live picture: tap for the buttons, swipe up or down to change channels. */
@Composable
internal fun MobileLiveControls(
    channel: Channel,
    channels: List<Channel>,
    guide: EpgGuide,
    sportsGames: List<SportsGame>,
    favorites: Set<String>,
    control: PlaybackControlState,
    captionsEnabled: Boolean,
    sleepTimerRemainingMinutes: Int?,
    now: Long,
    fullscreen: Boolean,
    tracksOpen: Boolean,
    onTracksOpen: (Boolean) -> Unit,
    onFullscreen: (Boolean) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleCaptions: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onPreviousChannel: () -> Unit,
    onTune: (Channel) -> Unit,
    onMinimize: () -> Unit
) {
    var visible by remember { mutableStateOf(true) }
    var revision by remember { mutableStateOf(0) }
    var surfing by remember { mutableStateOf<Channel?>(null) }
    var surfRevision by remember { mutableStateOf(0) }
    val touched = { revision++; Unit }

    FullscreenEffect(fullscreen)
    LaunchedEffect(visible, revision, tracksOpen) {
        if (visible && !tracksOpen) {
            delay(4_000L)
            visible = false
        }
    }
    LaunchedEffect(channel.id, channel.streamUrl) {
        surfing = null
        visible = true
        revision++
    }
    LaunchedEffect(surfing?.id, surfRevision) {
        val target = surfing ?: return@LaunchedEffect
        delay(2_000L)
        surfing = null
        if (target != channel) onTune(target)
    }

    fun neighbor(from: Channel, step: Int): Channel? {
        if (channels.isEmpty()) return null
        return channels[Math.floorMod(channels.indexOfChannel(from).coerceAtLeast(0) + step, channels.size)]
    }
    val surf by rememberUpdatedState { step: Int ->
        visible = false
        surfing = neighbor(surfing ?: channel, step)
        surfRevision++
    }

    BackHandler {
        when {
            tracksOpen -> onTracksOpen(false)
            surfing != null -> surfing = null
            fullscreen -> onFullscreen(false)
            else -> onMinimize()
        }
    }

    Box(
        (if (fullscreen) Modifier.fillMaxSize() else Modifier.statusBarsPadding().fillMaxWidth().aspectRatio(16f / 9f))
            .pointerInput(Unit) {
                detectTapGestures {
                    if (surfing != null) surfing = null
                    else {
                        visible = !visible
                        revision++
                    }
                }
            }
            .pointerInput(Unit) {
                var moved = 0f
                detectVerticalDragGestures(
                    onDragStart = { moved = 0f },
                    onVerticalDrag = { _, y -> moved += y },
                    onDragEnd = { if (moved < -70f) surf(1) else if (moved > 70f) surf(-1) }
                )
            }
    ) {
        AnimatedVisibility(visible && surfing == null, enter = fadeIn(tween(150)), exit = fadeOut(tween(220))) {
            Box(Modifier.fillMaxSize().background(VideoScrim).then(if (fullscreen) Modifier.displayCutoutPadding().padding(8.dp) else Modifier)) {
                Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    SmallControl(
                        if (fullscreen) Icons.AutoMirrored.Filled.ArrowBack else Icons.Default.KeyboardArrowDown,
                        if (fullscreen) tr("Leave full screen", "Salir de pantalla completa") else tr("Shrink", "Minimizar")
                    ) { if (fullscreen) onFullscreen(false) else onMinimize() }
                    if (fullscreen) {
                        val on = rememberChannelNow(channel, guide, sportsGames, now)
                        Column(Modifier.weight(1f).padding(start = 6.dp)) {
                            Text(on.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(channelLine(channel), color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, maxLines = 1)
                        }
                        FavoriteStar(channel.id in favorites, Color.White, DtvOnVideo.Gold) { touched(); onToggleFavorite(channel.id) }
                    }
                }
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                    RoundControl(Icons.Default.SkipPrevious, tr("Previous channel", "Canal anterior")) { touched(); neighbor(channel, -1)?.let(onTune) }
                    PlayPauseControl(control, 58.dp, touched)
                    RoundControl(Icons.Default.SkipNext, tr("Next channel", "Canal siguiente")) { touched(); neighbor(channel, 1)?.let(onTune) }
                }
                Row(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    SmallControl(Icons.Default.History, tr("Last channel watched", "Último canal visto")) { touched(); onPreviousChannel() }
                    MuteControl(control, touched)
                    // Upright, these are labeled buttons under the picture.
                    if (fullscreen) {
                        CaptionsControl(captionsEnabled) { touched(); onToggleCaptions() }
                        SleepControl(sleepTimerRemainingMinutes) { touched(); onCycleSleepTimer() }
                        if (control.hasTrackChoice) SmallControl(Icons.Default.Audiotrack, "Audio") { onTracksOpen(true) }
                    }
                    FullscreenControl(fullscreen) { touched(); onFullscreen(!fullscreen) }
                }
            }
        }
        AnimatedVisibility(
            surfing != null, Modifier.align(Alignment.BottomCenter).padding(12.dp),
            enter = fadeIn(tween(140)) + slideInVertically(tween(140)) { it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 }
        ) {
            surfing?.let { target ->
                Box(Modifier.clickable { surfing = null; if (target != channel) onTune(target) }) {
                    DtvChannelSurfBar(
                        surfChannel = target,
                        currentProgramme = remember(target, guide, now) { guide.nowProgrammeForChannel(target, now) },
                        guide = guide, nowMillis = now, isCurrentChannel = target == channel
                    )
                }
            }
        }
    }
    if (tracksOpen) TrackSheet(control, captionsEnabled, onToggleCaptions) { onTracksOpen(false) }
}

@Composable
private fun SleepControl(minutes: Int?, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SmallControl(Icons.Default.Bedtime, tr("Sleep timer", "Temporizador"), minutes != null, onClick)
        if (minutes != null) Text("$minutes min", color = DtvOnVideo.ElectricBlueSoft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** Movies and episodes. Opens sideways; full screen can be turned off. */
@Composable
internal fun MobileMoviePlayerScreen(
    movie: Movie,
    captionsEnabled: Boolean,
    sleepTimerRemainingMinutes: Int?,
    onToggleCaptions: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onExit: () -> Unit,
    moviePlayerSlot: @Composable (Movie, PlaybackControlState, Modifier) -> Unit
) {
    val control = remember { PlaybackControlState() }
    var fullscreen by remember { mutableStateOf(true) }
    var visible by remember { mutableStateOf(true) }
    var revision by remember { mutableStateOf(0) }
    var tracksOpen by remember { mutableStateOf(false) }
    // While a finger is on the slider it shows the finger's place; the movie jumps once, on release.
    var dragging by remember { mutableStateOf<Float?>(null) }
    val touched = { revision++; Unit }

    FullscreenEffect(fullscreen)
    LaunchedEffect(visible, revision, tracksOpen, dragging == null) {
        if (visible && !tracksOpen && dragging == null) {
            delay(4_000L)
            visible = false
        }
    }
    BackHandler { if (tracksOpen) tracksOpen = false else onExit() }

    Column(
        Modifier.fillMaxSize().background(if (fullscreen) Color.Black else DtvChrome.ScreenBg)
            .then(if (fullscreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
    ) {
        Box((if (fullscreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f)).background(Color.Black)) {
            moviePlayerSlot(movie, control, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { visible = !visible; revision++ } })
            androidx.compose.animation.AnimatedVisibility(visible, enter = fadeIn(tween(150)), exit = fadeOut(tween(220))) {
                Box(Modifier.fillMaxSize().background(VideoScrim).then(if (fullscreen) Modifier.displayCutoutPadding().padding(8.dp) else Modifier)) {
                    Row(Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        SmallControl(Icons.AutoMirrored.Filled.ArrowBack, tr("Back", "Atrás"), onClick = onExit)
                        if (fullscreen) Text(movie.title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 6.dp))
                        else Spacer(Modifier.weight(1f))
                        SleepControl(sleepTimerRemainingMinutes) { touched(); onCycleSleepTimer() }
                    }
                    Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                        RoundControl(Icons.Default.Replay10, tr("Back 10 seconds", "Atrás 10 segundos")) { touched(); control.seekBy(-10_000L) }
                        PlayPauseControl(control, 58.dp, touched)
                        RoundControl(Icons.Default.Forward10, tr("Forward 10 seconds", "Adelante 10 segundos")) { touched(); control.seekBy(10_000L) }
                    }
                    Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(horizontal = 12.dp)) {
                        val duration = control.durationMs.coerceAtLeast(1L)
                        val position = dragging?.toLong() ?: control.currentPositionMs.coerceIn(0L, duration)
                        Slider(
                            value = position.toFloat().coerceIn(0f, duration.toFloat()),
                            onValueChange = { dragging = it },
                            onValueChangeFinished = { dragging?.let { control.seekTo(it.toLong()) }; dragging = null; touched() },
                            valueRange = 0f..duration.toFloat(),
                            modifier = Modifier.fillMaxWidth().heightIn(max = 30.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = DtvOnVideo.ElectricBlue, activeTrackColor = DtvOnVideo.ElectricBlueSoft,
                                inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                            )
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${formatElapsedMs(position)} / ${formatElapsedMs(control.durationMs)}", color = Color.White, fontSize = 14.sp)
                            Spacer(Modifier.weight(1f))
                            MuteControl(control, touched)
                            CaptionsControl(captionsEnabled) { touched(); onToggleCaptions() }
                            if (control.hasTrackChoice) SmallControl(Icons.Default.Audiotrack, "Audio") { tracksOpen = true }
                            FullscreenControl(fullscreen) { touched(); fullscreen = !fullscreen }
                        }
                    }
                }
            }
        }
        if (!fullscreen) Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(MobGutter),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(movie.title, color = DtvChrome.PrimaryText, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            val facts = listOfNotNull(
                movie.releaseYear?.toString(), movie.runtimeMinutes?.takeIf { it > 0 }?.let { "$it min" },
                movie.genres.take(3).joinToString(", ") { it.lowercase() }.takeIf { it.isNotBlank() }
            ).joinToString(", ")
            if (facts.isNotEmpty()) MobNote(facts)
            if (movie.description.isNotBlank()) Text(movie.description, color = DtvChrome.PrimaryText, fontSize = 16.sp, lineHeight = 23.sp)
        }
    }
    if (tracksOpen) TrackSheet(control, captionsEnabled, onToggleCaptions) { tracksOpen = false }
}

/** Audio and caption choices, from the bottom of the screen. */
@Composable
private fun TrackSheet(control: PlaybackControlState, captionsEnabled: Boolean, onToggleCaptions: () -> Unit, onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable(interactionSource = null, indication = null, onClick = onDismiss)) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                .background(GlzLooks.palette.surfaceLater)
                .clickable(interactionSource = null, indication = null) {}
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(MobGutter),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (control.audioTracks.isNotEmpty()) {
                MobSectionTitle("Audio", Modifier.padding(bottom = 4.dp))
                control.audioTracks.forEach { track -> TrackRow(track.label, track.selected) { control.chooseAudio(track.id); onDismiss() } }
            }
            if (control.subtitleTracks.isNotEmpty()) {
                MobSectionTitle(tr("Captions", "Subtítulos"), Modifier.padding(top = 10.dp, bottom = 4.dp))
                TrackRow(tr("Off", "No"), !captionsEnabled) { if (captionsEnabled) onToggleCaptions(); onDismiss() }
                control.subtitleTracks.forEach { track ->
                    TrackRow(track.label, captionsEnabled && track.selected) {
                        control.chooseSubtitle(track.id)
                        if (!captionsEnabled) onToggleCaptions()
                        onDismiss()
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MobControl).background(if (selected) DtvChrome.CellFill else Color.Transparent).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = DtvChrome.PrimaryText, fontSize = 16.sp, modifier = Modifier.weight(1f))
        if (selected) Icon(Icons.Default.Check, null, tint = DtvChrome.ElectricBlueSoft, modifier = Modifier.size(20.dp))
    }
}

private fun formatElapsedMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600
    val m = (totalSec % 3600) / 60
    val s = totalSec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
