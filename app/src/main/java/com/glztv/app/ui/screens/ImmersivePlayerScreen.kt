@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.glztv.app.ui.screens

import com.glztv.app.ui.components.keepDpadInside
import com.glztv.app.ui.components.tvPressable
import android.content.Context
import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.GlzHubManager
import com.glztv.app.PREFS
import com.glztv.app.R
import com.glztv.app.data.SportsGame
import com.glztv.app.data.createPermissiveOkHttpClient
import com.glztv.app.findAppLaunchIntent
import com.glztv.app.launchEntertainmentApp
import com.glztv.app.model.EntertainmentApp
import com.glztv.app.model.TrafficIncident
import com.glztv.app.model.WeatherInfo
import com.glztv.app.player.PlaybackControlState
import com.glztv.app.player.PlaybackDiagnosticsPanel
import com.glztv.app.player.SpeedTestResult
import com.glztv.app.player.TrackPreferenceManager
import com.glztv.app.ui.components.DtvChannelNumberHud
import com.glztv.app.ui.components.DtvSportsTickerBar
import com.glztv.app.ui.components.GoogleTvChannelLogo
import com.glztv.app.ui.components.TickerDisplayOptions
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvOnVideo
import com.glztv.app.ui.theme.GoogleTvTokens
import com.glztv.app.ui.theme.googleTvFocusable
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Shared slide+fade motion for Home section switches and every edge panel.
private const val PANEL_ANIM_IN = 240

private const val PANEL_ANIM_OUT = 170
/** Enter transition for an edge panel: slide in from its own screen edge + fade. */
private fun panelEnter(fromLeft: Boolean) =
    fadeIn(tween(PANEL_ANIM_IN)) +
        slideInHorizontally(tween(PANEL_ANIM_IN)) { width -> if (fromLeft) -width else width }

/** Exit transition mirroring [panelEnter]. */
private fun panelExit(fromLeft: Boolean) =
    fadeOut(tween(PANEL_ANIM_OUT)) +
        slideOutHorizontally(tween(PANEL_ANIM_OUT)) { width -> if (fromLeft) -width else width }

/**
 * Modal flyout focus behavior: D-pad focus is contained inside the drawer so
 * it can never escape geometrically into the UI behind it, any focus entry
 * lands on [enterTarget], and [closeKeyCode] (the direction back toward the
 * screen edge the flyout came from) closes it, mirroring Back.
 */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.drawerFocusContainment(
    enterTarget: FocusRequester?,
    closeKeyCode: Int,
    onClose: () -> Unit
): Modifier = this
    .onPreviewKeyEvent { event ->
        if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
            event.nativeKeyEvent.keyCode == closeKeyCode &&
            event.nativeKeyEvent.repeatCount == 0
        ) {
            onClose()
            true
        } else {
            false
        }
    }
    .focusProperties {
        if (enterTarget != null) {
            enter = { enterTarget }
        }
    }
    // Only the D-pad is held in. A closing drawer must still hand focus to the panel it opened.
    .keepDpadInside()

private enum class PlayerDrawer { None, Channels, Services, Apps, Recent }

private fun ppvChannelPrefix(channel: Channel): String? {
    // Only collapse true Live Event / PPV channels — never regular linear networks (e.g., NBATV, NFL Network)
    if (!channel.isLiveEvent()) return null
    val group = channel.group.trim()
    val groupUpper = group.uppercase(Locale.ROOT)
    val leagueUpper = channel.eventLeague.trim().uppercase(Locale.ROOT)
    val nameUpper = channel.name.uppercase(Locale.ROOT)
    return when {
        groupUpper.contains("PPV") || groupUpper.contains("COMBAT") ||
            leagueUpper in setOf("UFC", "BOXING", "MMA", "WWE") ||
            nameUpper.contains("PPV") || nameUpper.contains("UFC") -> "PPV & COMBAT EVENTS"
        groupUpper.contains("MLB") || leagueUpper == "MLB" || nameUpper.contains("MLB") -> "MLB EVENTS"
        group.isNotBlank() && (groupUpper.contains("EVENT") || groupUpper.contains("LIVE")) -> groupUpper
        else -> "MAJOR SPORTS EVENTS"
    }
}

private fun ppvDrawerRows(
    channels: List<Channel>,
    collapsedPrefixes: Set<String>
): List<Pair<String?, Channel?>> = buildList {
    val emittedPrefixes = mutableSetOf<String>()
    channels.forEach { item ->
        val prefix = ppvChannelPrefix(item)
        if (prefix == null) {
            add(null to item)
        } else if (emittedPrefixes.add(prefix)) {
            add(prefix to null)
            if (prefix !in collapsedPrefixes) {
                channels.filter { ppvChannelPrefix(it) == prefix }.forEach { grouped ->
                    add(null to grouped)
                }
            }
        }
    }
}

private val DtvPanelBgGradient: Brush get() = Brush.verticalGradient(
    colorStops = arrayOf(
        0f to DtvChrome.ScreenBg.copy(alpha = 0.97f),
        1f to DtvChrome.ScreenBg.copy(alpha = 0.97f)
    )
)

private val DtvPanelHeaderGradient: Brush get() = Brush.verticalGradient(
    colorStops = arrayOf(
        0f to DtvChrome.CardFill,
        1f to DtvChrome.CardFill
    )
)

private val DtvPanelBlue: Color get() = DtvChrome.ElectricBlueSoft

private val DtvPanelPrimaryText: Color get() = DtvChrome.PrimaryText

private val DtvPanelSecondaryText: Color get() = DtvChrome.SecondaryText

@Composable
private fun GoogleTvDrawerActionRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .focusRing(isFocused, 10.dp, 2.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    when {
                        isFocused -> DtvChrome.FocusFill
                        active -> DtvPanelBlue.copy(alpha = 0.14f)
                        else -> Color.Transparent
                    }
                )
                .onFocusChanged { isFocused = it.isFocused }
                .onKeyEvent { keyEvent ->
                    if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                        when (keyEvent.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                onClick()
                                return@onKeyEvent true
                            }
                        }
                    }
                    false
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon,
                    contentDescription = title,
                    modifier = Modifier.size(20.dp),
                    tint = when {
                        isFocused -> DtvPanelBlue
                        active -> DtvPanelBlue
                        else -> DtvPanelSecondaryText
                    }
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        color = if (isFocused) DtvChrome.PrimaryText else DtvPanelPrimaryText,
                        fontSize = 16.sp,
                        fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            fontSize = 14.sp,
                            color = if (isFocused) DtvPanelPrimaryText.copy(alpha = 0.72f) else DtvPanelSecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (active) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = DtvPanelBlue
                    )
                }
            }
        }
    }
}

@Composable
internal fun ImmersivePlayerScreen(
    channel: Channel,
    channels: List<Channel>,
    guide: EpgGuide,
    captionsEnabled: Boolean,
    captionLanguage: String,
    playbackControls: PlaybackControlState,
    trackPreferences: TrackPreferenceManager,
    liveReadyEvent: Pair<String, Long>? = null,
    isStreamUnavailable: Boolean = false,
    onClearStreamUnavailable: () -> Unit = {},
    onCaptionsChanged: (Boolean, String) -> Unit,
    osdTimeoutSeconds: Int = 8,
    entertainmentApps: List<EntertainmentApp>,
    recentChannels: List<Channel>,
    favorites: Set<String> = emptySet(),
    onToggleFavorite: ((String) -> Unit)? = null,
    speedTestResult: SpeedTestResult? = null,
    onRunSpeedTest: ((String) -> Unit)? = null,
    onPreviousChannel: () -> Unit,
    onAddToMultiView: (Channel) -> Unit,
    sleepTimerRemainingMinutes: Int? = null,
    onCycleSleepTimer: () -> Unit = {},
    sportsGames: List<SportsGame> = emptyList(),
    weather: WeatherInfo? = null,
    trafficIncidents: List<TrafficIncident> = emptyList(),
    headlines: List<com.glztv.app.model.NewsHeadline> = emptyList(),
    sportsTickerEnabled: Boolean = false,
    tickerOptions: TickerDisplayOptions = TickerDisplayOptions(),
    onToggleSportsTicker: () -> Unit = {},
    onStreamUnavailable: ((Channel) -> Unit)? = null,
    onStreamHealthy: ((Channel) -> Unit)? = null,
    openMultiViewTrigger: Int = 0,
    onCaptionBottomPaddingChanged: (Dp) -> Unit = {},
    reminders: List<com.glztv.app.GlzHubManager.ProgramReminder> = emptyList(),
    onToggleReminder: ((Channel, com.glztv.app.Programme) -> Unit)? = null,
    onTune: (Channel) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }
    val client = remember { createPermissiveOkHttpClient() }
    val scope = rememberCoroutineScope()
    var drawer by remember { mutableStateOf(PlayerDrawer.None) }
    var showOsd by remember { mutableStateOf(false) }
    var selectingMultiViewChannel by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var collapsedPpvPrefixes by remember(channels.size) {
        mutableStateOf(
            channels.mapNotNull { ppvChannelPrefix(it) }.toSet() - setOfNotNull(ppvChannelPrefix(channel))
        )
    }
    val playerFocus = remember { FocusRequester() }
    val selectedChannelFocus = remember { FocusRequester() }
    val firstServiceFocus = remember { FocusRequester() }
    val firstAppDrawerFocus = remember { FocusRequester() }
    val firstRecentFocus = remember { FocusRequester() }
    val osdActionFocus = remember { FocusRequester() }
    val drawerRows = remember(channels, collapsedPpvPrefixes) {
        ppvDrawerRows(channels, collapsedPpvPrefixes)
    }
    val selectedDrawerIndex = drawerRows.indexOfFirst { it.second?.id == channel.id }.coerceAtLeast(0)
    val channelListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (selectedDrawerIndex - 2).coerceAtLeast(0)
    )
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val currentProgramme = remember(channel.id, guide, now) {
        guide.nowProgrammeForChannel(channel, now)
    }
    val nextProgramme = remember(channel.id, guide, currentProgramme, now) {
        guide.nextProgrammeForChannel(channel, currentProgramme?.endMillis ?: now)
    }

    LaunchedEffect(showOsd, drawer) {
        if (showOsd || drawer != PlayerDrawer.None) {
            now = System.currentTimeMillis()
            while (true) {
                delay(1_000L)
                now = System.currentTimeMillis()
            }
        } else {
            while (true) {
                delay(10_000L)
                now = System.currentTimeMillis()
            }
        }
    }
    var osdRevision by remember { mutableStateOf(0) }
    // 1.52.1.60: the OSD opens as the banner only; OK reveals the option cells.
    var osdOptionsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(showOsd, osdRevision, channel.id, osdTimeoutSeconds) {
        if (showOsd) {
            delay(osdTimeoutSeconds * 1_000L)
            showOsd = false
        }
    }
    LaunchedEffect(showOsd) {
        if (!showOsd) {
            osdOptionsVisible = false
            runCatching { playerFocus.requestFocus() }
        }
    }
    LaunchedEffect(osdOptionsVisible) {
        if (osdOptionsVisible) {
            delay(80)
            runCatching { osdActionFocus.requestFocus() }
        }
    }
    // Mini EPG (UP/DOWN or CH+/CH-): a channel surfer showing previous / selected / next with the next 2 hours.
    var miniEpgIndex by remember { mutableStateOf<Int?>(null) }
    var miniEpgRevision by remember { mutableStateOf(0) }
    val surfCountdown = remember { androidx.compose.animation.core.Animatable(1f) }
    // Tide's words on the picture stand taller than the flat panel of the other themes.
    val osdExtra = if (com.glztv.app.ui.theme.GlzLayouts.current == com.glztv.app.ui.theme.GlzLayout.Tide) 40.dp else 0.dp
    // Coqui's panel stands at the side: captions stay where they are.
    val sidePanel = com.glztv.app.ui.theme.GlzLayouts.current == com.glztv.app.ui.theme.GlzLayout.Coqui
    // Malecon and Paseo: as tall as the panel turns out to be, with or without its buttons.
    val theme = com.glztv.app.ui.theme.GlzLayouts.current
    val measuredPanel = theme == com.glztv.app.ui.theme.GlzLayout.Malecon || theme == com.glztv.app.ui.theme.GlzLayout.Paseo
    // Paseo's clock stands at the top, so its panel gets the whole height too.
    val fullHeight = sidePanel || theme == com.glztv.app.ui.theme.GlzLayout.Paseo
    val density = androidx.compose.ui.platform.LocalDensity.current
    var panelHeight by remember { mutableStateOf(0.dp) }
    val reminderIds = remember(reminders) { reminders.map { it.id }.toSet() }
    val yourChannels = remember(channel.id, channels, recentChannels, favorites) { ceibaChannels(channels, channel, recentChannels, favorites, max = 3) }
    val computedCaptionBottomPadding = when {
        drawer != PlayerDrawer.None -> 0.dp
        showOsd && measuredPanel -> panelHeight + if (sportsTickerEnabled) 52.dp else 0.dp
        showOsd && sidePanel -> if (sportsTickerEnabled) 52.dp else 0.dp
        showOsd && sportsTickerEnabled -> 212.dp + osdExtra
        showOsd -> 164.dp + osdExtra
        miniEpgIndex != null -> 210.dp
        sportsTickerEnabled -> 52.dp
        else -> 0.dp
    }
    LaunchedEffect(computedCaptionBottomPadding) {
        onCaptionBottomPaddingChanged(computedCaptionBottomPadding)
    }
    DisposableEffect(Unit) {
        onDispose { onCaptionBottomPaddingChanged(0.dp) }
    }
    LaunchedEffect(openMultiViewTrigger) {
        if (openMultiViewTrigger > 0) {
            showOsd = false
            now = System.currentTimeMillis()
            selectingMultiViewChannel = true
            drawer = PlayerDrawer.Channels
        }
    }
    var streamUnavailableBanner by remember(channel.id, isStreamUnavailable) {
        mutableStateOf(isStreamUnavailable)
    }
    LaunchedEffect(liveReadyEvent) {
        val ready = liveReadyEvent ?: return@LaunchedEffect
        if (ready.first == channel.id) {
            now = System.currentTimeMillis()
            streamUnavailableBanner = false
            showOsd = true
        }
    }
    var nyePreviewSec by remember { mutableStateOf<Int?>(null) }
    var nyeNowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nyeNowMillis = System.currentTimeMillis()
        }
    }
    LaunchedEffect(nyePreviewSec) {
        val current = nyePreviewSec ?: return@LaunchedEffect
        delay(1_000L)
        nyePreviewSec = if (current >= com.glztv.app.ui.components.NEW_YEAR_PREVIEW_SEC) null else current + 1
    }
    val nyeCountdown = remember(nyeNowMillis, nyePreviewSec) {
        com.glztv.app.ui.components.computeNewYearCountdown(
            nowMillis = nyeNowMillis,
            previewElapsedSec = nyePreviewSec
        )
    }
    var digitBuffer by remember { mutableStateOf("") }
    var digitRevision by remember { mutableStateOf(0) }
    val matchedDigitChannel = remember(digitBuffer, channels) {
        if (digitBuffer.isEmpty()) null
        else {
            val targetNum = digitBuffer.toIntOrNull()
            channels.firstOrNull { ch ->
                val raw = ch.number.trim()
                raw == digitBuffer || (targetNum != null && raw.toIntOrNull() == targetNum)
            }
        }
    }

    fun isSameChannel(a: Channel, b: Channel): Boolean =
        a === b || (a.id == b.id && a.number == b.number && a.streamUrl == b.streamUrl)

    fun currentChannelIndex(): Int {
        if (channels.isEmpty()) return 0
        val exactRef = channels.indexOfFirst { it === channel }
        if (exactRef >= 0) return exactRef
        val exactMatch = channels.indexOfFirst {
            it.id == channel.id && it.number == channel.number && it.streamUrl == channel.streamUrl
        }
        if (exactMatch >= 0) return exactMatch
        return channels.indexOfFirst { it.id == channel.id }.coerceAtLeast(0)
    }

    LaunchedEffect(channel.id, channel.number, channel.streamUrl) {
        // The ready callback below turns this on at the exact point playback starts.
        showOsd = false
        miniEpgIndex = null
        digitBuffer = ""
        streamUnavailableBanner = false
    }
    LaunchedEffect(showOsd, drawer) {
        if (showOsd || drawer != PlayerDrawer.None) {
            miniEpgIndex = null
            digitBuffer = ""
        }
    }
    // Mini EPG surfs like the Channel Surfer: dwelling 9.0s on a channel tunes to it automatically.
    LaunchedEffect(miniEpgIndex, miniEpgRevision) {
        val idx = miniEpgIndex ?: return@LaunchedEffect
        val target = channels.getOrNull(idx) ?: return@LaunchedEffect
        surfCountdown.snapTo(1f)
        surfCountdown.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 9_000, easing = androidx.compose.animation.core.LinearEasing)
        )
        miniEpgIndex = null
        if (!isSameChannel(target, channel)) {
            onTune(target)
        }
    }
    // Direct 0-9 channel number entry auto-tune after 1.6s
    LaunchedEffect(digitBuffer, digitRevision) {
        if (digitBuffer.isEmpty()) return@LaunchedEffect
        delay(1_600L)
        val target = matchedDigitChannel
        digitBuffer = ""
        if (target != null && !isSameChannel(target, channel)) {
            onTune(target)
        }
    }

    fun openMiniEpg() {
        if (channels.isEmpty()) return
        digitBuffer = ""
        now = System.currentTimeMillis()
        miniEpgIndex = currentChannelIndex()
        miniEpgRevision++
    }

    fun stepMiniEpg(direction: Int) {
        val current = miniEpgIndex ?: return
        if (channels.isEmpty()) return
        miniEpgIndex = ((current + direction) % channels.size + channels.size) % channels.size
        now = System.currentTimeMillis()
        miniEpgRevision++
    }

    fun digitFromKeyCode(keyCode: Int): Int? = when (keyCode) {
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> keyCode - KeyEvent.KEYCODE_0
        in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> keyCode - KeyEvent.KEYCODE_NUMPAD_0
        else -> null
    }

    BackHandler {
        if (digitBuffer.isNotEmpty()) {
            digitBuffer = ""
        } else if (miniEpgIndex != null) {
            miniEpgIndex = null
        } else if (drawer != PlayerDrawer.None) {
            drawer = PlayerDrawer.None
        } else if (showOsd) {
            showOsd = false
            playerFocus.requestFocus()
        } else {
            onExit()
        }
    }
    // Focus moves into a drawer as soon as it opens — no animation delay.
    // Waiting out the slide-in left focus on the player, so quick D-pad
    // presses leaked through to channel surf / OSD behind the flyout.
    LaunchedEffect(channel.id, drawer) {
        when (drawer) {
            PlayerDrawer.None -> playerFocus.requestFocus()
            PlayerDrawer.Channels -> {
                val expandedPrefixes = ppvChannelPrefix(channel)?.let { prefix ->
                    collapsedPpvPrefixes - prefix
                } ?: collapsedPpvPrefixes
                collapsedPpvPrefixes = expandedPrefixes
                val focusIndex = ppvDrawerRows(channels, expandedPrefixes)
                    .indexOfFirst { it.second?.id == channel.id }
                    .coerceAtLeast(0)
                runCatching { channelListState.scrollToItem((focusIndex - 2).coerceAtLeast(0)) }
                runCatching { selectedChannelFocus.requestFocus() }
            }
            PlayerDrawer.Services -> {
                // One frame for the drawer content to attach, then focus.
                withFrameNanos { }
                runCatching { firstServiceFocus.requestFocus() }
            }
            PlayerDrawer.Apps -> {
                withFrameNanos { }
                runCatching { firstAppDrawerFocus.requestFocus() }
            }
            PlayerDrawer.Recent -> {
                withFrameNanos { }
                runCatching { firstRecentFocus.requestFocus() }
            }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .focusRequester(playerFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                val keyCode = event.nativeKeyEvent.keyCode

                if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_BUTTON_B) {
                    if (digitBuffer.isNotEmpty()) {
                        digitBuffer = ""
                        return@onPreviewKeyEvent true
                    } else if (miniEpgIndex != null) {
                        miniEpgIndex = null
                        return@onPreviewKeyEvent true
                    } else if (drawer != PlayerDrawer.None) {
                        drawer = PlayerDrawer.None
                        playerFocus.requestFocus()
                        return@onPreviewKeyEvent true
                    } else if (showOsd) {
                        showOsd = false
                        playerFocus.requestFocus()
                        return@onPreviewKeyEvent true
                    } else if (keyCode == KeyEvent.KEYCODE_BUTTON_B) {
                        onExit()
                        return@onPreviewKeyEvent true
                    }
                }

                // Mini EPG open: UP/DOWN browse, OK tunes; anything else closes it and works as usual.
                val miniIdx = miniEpgIndex
                if (miniIdx != null && drawer == PlayerDrawer.None && !showOsd) {
                    when (keyCode) {
                        // D-pad follows the on-screen stack (previous above, next below);
                        // CH+/CH- keep their usual meaning (higher / lower channel).
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_CHANNEL_DOWN,
                        KeyEvent.KEYCODE_BUTTON_L1 -> { stepMiniEpg(-1); return@onPreviewKeyEvent true }
                        KeyEvent.KEYCODE_DPAD_DOWN,
                        KeyEvent.KEYCODE_CHANNEL_UP,
                        KeyEvent.KEYCODE_BUTTON_R1 -> { stepMiniEpg(1); return@onPreviewKeyEvent true }
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER,
                        KeyEvent.KEYCODE_BUTTON_A -> {
                            val target = channels.getOrNull(miniIdx)
                            miniEpgIndex = null
                            if (target != null && !isSameChannel(target, channel)) onTune(target)
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            miniEpgIndex = null
                            return@onPreviewKeyEvent true
                        }
                        else -> miniEpgIndex = null
                    }
                }

                // Direct 0-9 channel number entry & instant Last Channel flip when no drawer is open
                if (drawer == PlayerDrawer.None) {
                    if (keyCode == KeyEvent.KEYCODE_LAST_CHANNEL) {
                        digitBuffer = ""
                        showOsd = false
                        onPreviousChannel()
                        return@onPreviewKeyEvent true
                    }
                    val digit = digitFromKeyCode(keyCode)
                    if (digit != null) {
                        if (digit == 0 && digitBuffer.isEmpty()) {
                            // Pressing 0 alone instantly flips to the previous channel
                            showOsd = false
                            onPreviousChannel()
                        } else if (digitBuffer.length < 4) {
                            showOsd = false
                            digitBuffer += digit.toString()
                            digitRevision++
                        }
                        return@onPreviewKeyEvent true
                    }
                }

                // When OSD is shown and no drawer is active, allow D-pad to navigate OSD buttons!
                if (showOsd && drawer == PlayerDrawer.None) {
                    osdRevision++
                    when (keyCode) {
                        // Banner only: OK reveals the option cells; other D-pad keys just keep it up.
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER,
                        KeyEvent.KEYCODE_BUTTON_A -> if (!osdOptionsVisible) {
                            osdOptionsVisible = true
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_DPAD_DOWN -> if (!osdOptionsVisible) {
                            return@onPreviewKeyEvent true
                        }
                        // Back hides the cells first, then the OSD.
                        KeyEvent.KEYCODE_BACK,
                        KeyEvent.KEYCODE_BUTTON_B -> {
                            if (osdOptionsVisible) {
                                osdOptionsVisible = false
                                playerFocus.requestFocus()
                            } else {
                                showOsd = false
                                playerFocus.requestFocus()
                            }
                            return@onPreviewKeyEvent true
                        }
                        // With the cells up, Up belongs to them (it moves into the More row).
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            if (osdOptionsVisible) return@onPreviewKeyEvent false
                            showOsd = false
                            playerFocus.requestFocus()
                            return@onPreviewKeyEvent true
                        }
                    }
                    when (keyCode) {
                        KeyEvent.KEYCODE_CHANNEL_UP,
                        KeyEvent.KEYCODE_BUTTON_R1 -> {
                            showOsd = false
                            playerFocus.requestFocus()
                            openMiniEpg()
                            stepMiniEpg(1)
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_CHANNEL_DOWN,
                        KeyEvent.KEYCODE_BUTTON_L1 -> {
                            showOsd = false
                            playerFocus.requestFocus()
                            openMiniEpg()
                            stepMiniEpg(-1)
                            return@onPreviewKeyEvent true
                        }
                        // Allow D-Pad navigation and click into OSD action buttons:
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER,
                        KeyEvent.KEYCODE_BUTTON_A,
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            return@onPreviewKeyEvent false
                        }
                        else -> {
                            return@onPreviewKeyEvent false
                        }
                    }
                }

                when (keyCode) {
                    // repeatCount guard: holding the key that closed a drawer
                    // must not immediately reopen one on key repeat.
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (drawer == PlayerDrawer.None && event.nativeKeyEvent.repeatCount == 0) {
                            now = System.currentTimeMillis()
                            digitBuffer = ""
                            showOsd = false
                            drawer = PlayerDrawer.Channels
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (drawer == PlayerDrawer.None && event.nativeKeyEvent.repeatCount == 0) {
                            now = System.currentTimeMillis()
                            digitBuffer = ""
                            showOsd = false
                            drawer = PlayerDrawer.Services
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_BUTTON_A -> {
                        if (drawer == PlayerDrawer.None) {
                            if (digitBuffer.isNotEmpty()) {
                                val target = matchedDigitChannel
                                digitBuffer = ""
                                if (target != null && !isSameChannel(target, channel)) onTune(target)
                            } else {
                                now = System.currentTimeMillis()
                                showOsd = true
                            }
                            true
                        } else false
                    }
                    // UP / DOWN open the Mini EPG on the current channel (it replaces the old surfer bar).
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (drawer == PlayerDrawer.None && event.nativeKeyEvent.repeatCount == 0) {
                            openMiniEpg()
                            true
                        } else drawer == PlayerDrawer.None
                    }
                    // CH+ / CH- open it already one channel up / down.
                    KeyEvent.KEYCODE_CHANNEL_UP,
                    KeyEvent.KEYCODE_BUTTON_R1 -> {
                        if (drawer == PlayerDrawer.None) {
                            openMiniEpg()
                            stepMiniEpg(1)
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN,
                    KeyEvent.KEYCODE_BUTTON_L1 -> {
                        if (drawer == PlayerDrawer.None) {
                            openMiniEpg()
                            stepMiniEpg(-1)
                            true
                        } else false
                    }
                    // Some full remotes / gamepads have MENU / START / Y — send it to Stream Options.
                    KeyEvent.KEYCODE_MENU,
                    KeyEvent.KEYCODE_BUTTON_START,
                    KeyEvent.KEYCODE_BUTTON_Y -> {
                        if (drawer == PlayerDrawer.None && event.nativeKeyEvent.repeatCount == 0) {
                            now = System.currentTimeMillis()
                            digitBuffer = ""
                            showOsd = false
                            drawer = PlayerDrawer.Services
                            true
                        } else false
                    }
                    else -> false
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(drawer, showOsd) {
                    detectTapGestures(onTap = {
                        if (drawer != PlayerDrawer.None) {
                            drawer = PlayerDrawer.None
                        } else {
                            now = System.currentTimeMillis()
                            showOsd = !showOsd
                        }
                    })
                }
        )

        // Mini EPG (UP/DOWN or CH+/CH-): previous / selected / next channel, now + next 2 hours
        AnimatedVisibility(
            visible = drawer == PlayerDrawer.None && !showOsd && miniEpgIndex != null,
            // 1.52.2.20: flat, full-width, docked above the ticker when ticker is enabled.
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (sportsTickerEnabled) 44.dp else 0.dp),
            enter = fadeIn(animationSpec = tween(150)) + slideInVertically(animationSpec = tween(150)) { it / 2 },
            exit = fadeOut(animationSpec = tween(200)) + slideOutVertically(animationSpec = tween(200)) { it / 2 }
        ) {
            val idx = miniEpgIndex
            if (idx != null && channels.isNotEmpty()) {
                val size = channels.size
                val selectedCh = channels[idx.coerceIn(0, size - 1)]
                com.glztv.app.ui.components.DtvMiniEpgBar(
                    previous = if (size > 1) channels[(idx - 1 + size) % size] else null,
                    selected = selectedCh,
                    next = if (size > 2) channels[(idx + 1) % size] else null,
                    tunedChannel = channel,
                    guide = guide,
                    nowMillis = now,
                    countdownProgress = surfCountdown.value
                )
            }
        }

        // New Year's Eve: a tag for the last six hours, the theme's countdown for the last 15 minutes, fireworks at midnight.
        val nyeAllowed = nyePreviewSec != null || !com.glztv.app.ui.components.newYearCountdownHidden
        if (nyeAllowed && nyeCountdown is com.glztv.app.ui.components.NewYearCountdownState.Celebration) com.glztv.app.ui.components.NewYearFireworks()
        val showNyeCornerBug = nyeAllowed && nyeCountdown != com.glztv.app.ui.components.NewYearCountdownState.None &&
            (nyeCountdown as? com.glztv.app.ui.components.NewYearCountdownState.OsdOnly)?.showsTag != false &&
            !showOsd && drawer == PlayerDrawer.None && digitBuffer.isEmpty()
        AnimatedVisibility(
            visible = showNyeCornerBug,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 24.dp, end = 32.dp),
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(350))
        ) {
            com.glztv.app.ui.components.NewYearCorner(nyeCountdown)
        }

        // Smart Stream Unavailable Quick-Recovery Banner with 1-click Next Working Channel
        AnimatedVisibility(
            visible = streamUnavailableBanner && drawer == PlayerDrawer.None && !showOsd && miniEpgIndex == null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (sportsTickerEnabled) 52.dp else 24.dp),
            enter = fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 }
        ) {
            val nextWorking = remember(channel.id, channels) {
                if (channels.size <= 1) null
                else {
                    val curIdx = currentChannelIndex()
                    channels[(curIdx + 1) % channels.size]
                }
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(DtvChrome.CardFill.copy(alpha = 0.94f))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column {
                    Text(
                        text = "${channel.name} isn't working right now",
                        color = DtvChrome.PrimaryText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "We keep trying. It comes back by itself when it can.",
                        color = DtvChrome.SecondaryText,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (nextWorking != null) {
                    Button(
                        onClick = {
                            streamUnavailableBanner = false
                            onClearStreamUnavailable()
                            onTune(nextWorking)
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = DtvChrome.ElectricBlue,
                            contentColor = DtvChrome.OnAccent
                        ),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "Go to ${nextWorking.number.ifBlank { nextWorking.name }}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Direct 0-9 Channel Number Entry HUD (top-right)
        AnimatedVisibility(
            visible = drawer == PlayerDrawer.None && digitBuffer.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 24.dp, end = 36.dp),
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(180))
        ) {
            DtvChannelNumberHud(
                digits = digitBuffer,
                matchedChannel = matchedDigitChannel,
                guide = guide
            )
        }

        // Smooth Bottom App Drawer (triggered from OSD "Apps" button)
        AnimatedVisibility(
            visible = drawer == PlayerDrawer.Apps,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(animationSpec = tween(220)) + slideInVertically(animationSpec = tween(220)) { it },
            exit = fadeOut(animationSpec = tween(200)) + slideOutVertically(animationSpec = tween(200)) { it }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(DtvChrome.osdPanel, DtvChrome.osdPanel)
                        )
                    )
                    .drawerFocusContainment(firstAppDrawerFocus, KeyEvent.KEYCODE_DPAD_DOWN) {
                        drawer = PlayerDrawer.None
                    }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Apps",
                        color = DtvChrome.PrimaryText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "OK to open, Back to close",
                        color = DtvChrome.SecondaryText,
                        fontSize = 14.sp
                    )
                }
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp),
                    contentPadding = PaddingValues(horizontal = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(entertainmentApps, key = { _, app -> "bottom-app-${app.packageName}" }) { index, app ->
                        val launchIntent = remember(app.packageName) {
                            findAppLaunchIntent(context, app.packageName)
                        }
                        val bannerBitmap = remember(app.packageName) {
                            val pm = context.packageManager
                            (runCatching { pm.getApplicationBanner(app.packageName) }.getOrNull()
                                ?: runCatching { pm.getApplicationIcon(app.packageName) }.getOrNull())
                                ?.let { drawable ->
                                    runCatching {
                                        val w = drawable.intrinsicWidth.coerceIn(128, 320)
                                        val h = drawable.intrinsicHeight.coerceIn(128, 180)
                                        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                                        val canvas = android.graphics.Canvas(bmp)
                                        drawable.setBounds(0, 0, w, h)
                                        drawable.draw(canvas)
                                        bmp.asImageBitmap()
                                    }.getOrNull()
                                }
                        }
                        var isFocused by remember(app.packageName) { mutableStateOf(false) }
                        val appInteraction = remember(app.packageName) { MutableInteractionSource() }
                        val openApp = {
                            drawer = PlayerDrawer.None
                            GlzHubManager.reportLaunchedApp(prefs, app.name, app.packageName)
                            scope.launch(Dispatchers.IO) {
                                GlzHubManager.heartbeat(prefs, client)
                            }
                            launchEntertainmentApp(context, app.packageName, launchIntent)
                        }
                        Box(
                            modifier = Modifier
                                .then(if (index == 0) Modifier.focusRequester(firstAppDrawerFocus) else Modifier)
                                .width(164.dp)
                                .height(92.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            app.accent.copy(alpha = 0.92f),
                                            app.accent.copy(alpha = 0.50f),
                                            DtvChrome.CellFill
                                        )
                                    )
                                )
                                .border(
                                    width = if (isFocused) 2.5.dp else 1.dp,
                                    color = if (isFocused) DtvChrome.ElectricBlue else DtvChrome.Divider,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .onFocusChanged { isFocused = it.isFocused }
                                .onKeyEvent { keyEvent ->
                                    if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                        when (keyEvent.nativeKeyEvent.keyCode) {
                                            KeyEvent.KEYCODE_DPAD_CENTER,
                                            KeyEvent.KEYCODE_ENTER,
                                            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                                openApp()
                                                return@onKeyEvent true
                                            }
                                            KeyEvent.KEYCODE_DPAD_UP -> {
                                                drawer = PlayerDrawer.None
                                                playerFocus.requestFocus()
                                                return@onKeyEvent true
                                            }
                                        }
                                    }
                                    false
                                }
                                .clickable(interactionSource = appInteraction, indication = null, onClick = openApp)
                        ) {
                            if (bannerBitmap != null) {
                                Image(
                                    bitmap = bannerBitmap,
                                    contentDescription = app.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = app.name,
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(horizontal = 10.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, DtvOnVideo.ScreenBg.copy(alpha = 0.80f), DtvOnVideo.ScreenBg.copy(alpha = 0.93f))
                                        )
                                    )
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = app.name,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = drawer == PlayerDrawer.Channels,
            enter = panelEnter(fromLeft = true),
            exit = panelExit(fromLeft = true),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            val drawerWidth = if (maxWidth < 520.dp) maxWidth * .88f else 430.dp
            Box(
                Modifier
                    .width(drawerWidth)
                    .fillMaxHeight()
                    .background(DtvPanelBgGradient)
                    .drawerFocusContainment(selectedChannelFocus, KeyEvent.KEYCODE_DPAD_RIGHT) {
                        drawer = PlayerDrawer.None
                    }
            ) {

                Column(Modifier.fillMaxSize()) {
                    // DirecTV Glossy Dark Channel Header Bar
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(DtvPanelHeaderGradient)
                            .padding(horizontal = 20.dp, vertical = 16.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GoogleTvChannelLogo(
                                channel = channel,
                                size = 44.dp,
                                guide = guide,
                                shape = RoundedCornerShape(6.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        channel.number.ifBlank { "Live" },
                                        color = DtvPanelPrimaryText,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (channel.id in favorites) {
                                        Spacer(Modifier.width(8.dp))
                                        Icon(
                                            Icons.Default.Star,
                                            contentDescription = "Favorite",
                                            tint = GoogleTvTokens.StarGold,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    channel.name,
                                    color = DtvPanelSecondaryText,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                androidx.compose.foundation.Image(
                                    painter = androidx.compose.ui.res.painterResource(id = com.glztv.app.ui.theme.GlzLogo.bug),
                                    contentDescription = "GlzTV",
                                    contentScale = ContentScale.Fit,
                                    alpha = 0.78f,
                                    modifier = Modifier.height(14.dp)
                                )
                                Text(
                                    text = com.glztv.app.ui.theme.formatDtvCompactTime(now),
                                    color = DtvPanelPrimaryText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text(
                            currentProgramme?.title ?: "Live Broadcast",
                            color = DtvPanelPrimaryText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    initialDelayMillis = 1200,
                                    velocity = 34.dp
                                )
                        )
                        currentProgramme?.let { prog ->
                            val start = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(prog.startMillis))
                            val end = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(prog.endMillis))
                            val progProgress = ((now - prog.startMillis).toFloat() / (prog.endMillis - prog.startMillis).coerceAtLeast(1L)).coerceIn(0f, 1f)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "$start - $end",
                                color = DtvPanelSecondaryText,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(DtvChrome.PrimaryText.copy(alpha = 0.14f))
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(progProgress)
                                        .fillMaxHeight()
                                        .background(DtvPanelBlue)
                                )
                            }
                        }
                    }

                    // Section Strip
                    DrawerSectionLabel(
                        if (selectingMultiViewChannel) "Pick the second channel"
                        else "${channels.size} channels"
                    )

                    // DirecTV-Style Dense Hairline-Separated Channels List
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = channelListState,
                        contentPadding = PaddingValues(bottom = 20.dp)
                    ) {
                        itemsIndexed(
                            drawerRows,
                            key = { index, row -> row.second?.let { "ch-drawer-$index-${it.id}" } ?: "ppv-drawer-${row.first}" }
                        ) { _, row ->
                            val prefix = row.first
                            val item = row.second
                            if (item == null && prefix != null) {
                                val groupedCount = channels.count { ppvChannelPrefix(it) == prefix }
                                val collapsed = prefix in collapsedPpvPrefixes
                                var headerFocused by remember(prefix) { mutableStateOf(false) }
                                val headerInteraction = remember(prefix) { MutableInteractionSource() }
                                val label = prefix
                                val toggleGroup = {
                                    collapsedPpvPrefixes = if (collapsed) {
                                        collapsedPpvPrefixes - prefix
                                    } else {
                                        collapsedPpvPrefixes + prefix
                                    }
                                }
                                Column(Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 2.dp)
                                            .focusRing(headerFocused, 10.dp, 2.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (headerFocused) DtvChrome.FocusFill else DtvChrome.CellFill)
                                            .onFocusChanged { headerFocused = it.isFocused }
                                            .onKeyEvent { keyEvent ->
                                                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                                    when (keyEvent.nativeKeyEvent.keyCode) {
                                                        KeyEvent.KEYCODE_DPAD_CENTER,
                                                        KeyEvent.KEYCODE_ENTER,
                                                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                                            toggleGroup()
                                                            return@onKeyEvent true
                                                        }
                                                    }
                                                }
                                                false
                                            }
                                            .clickable(
                                                interactionSource = headerInteraction,
                                                indication = null,
                                                onClick = toggleGroup
                                            )
                                    ) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 20.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                prefix,
                                                color = DtvPanelBlue,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.width(34.dp)
                                            )
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    label,
                                                    color = if (headerFocused) DtvChrome.PrimaryText else DtvPanelPrimaryText,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    "$groupedCount channel${if (groupedCount == 1) "" else "s"}",
                                                    fontSize = 11.sp,
                                                    color = DtvPanelSecondaryText
                                                )
                                            }
                                            Icon(
                                                if (collapsed) Icons.Default.ChevronRight else Icons.Default.KeyboardArrowDown,
                                                contentDescription = if (collapsed) "Expand channel $prefix" else "Collapse channel $prefix",
                                                tint = if (headerFocused) DtvChrome.PrimaryText else DtvPanelSecondaryText,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            } else if (item != null) {
                                val isTuned = item.id == channel.id
                                var isFocused by remember(item.id) { mutableStateOf(false) }
                                val rowInteraction = remember(item.id) { MutableInteractionSource() }
                                val itemProgramme = remember(item.id, guide, now) {
                                    guide.nowProgrammeForChannel(item, now)
                                }
                                val selectItem = {
                                    if (selectingMultiViewChannel) {
                                        onAddToMultiView(item)
                                        selectingMultiViewChannel = false
                                    } else {
                                        onTune(item)
                                    }
                                    drawer = PlayerDrawer.None
                                }

                                Column(Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (isTuned) Modifier.focusRequester(selectedChannelFocus) else Modifier)
                                            .padding(horizontal = 12.dp, vertical = 2.dp)
                                            .focusRing(isFocused, 10.dp, 2.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                when {
                                                    isFocused -> DtvChrome.FocusFill
                                                    isTuned -> DtvPanelBlue.copy(alpha = 0.16f)
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .onFocusChanged { isFocused = it.isFocused }
                                            .onKeyEvent { keyEvent ->
                                                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                                    when (keyEvent.nativeKeyEvent.keyCode) {
                                                        KeyEvent.KEYCODE_DPAD_CENTER,
                                                        KeyEvent.KEYCODE_ENTER,
                                                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                                            selectItem()
                                                            return@onKeyEvent true
                                                        }
                                                    }
                                                }
                                                false
                                            }
                                            .clickable(
                                                interactionSource = rowInteraction,
                                                indication = null,
                                                onClick = selectItem
                                            )
                                    ) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                item.number.ifBlank { "—" },
                                                color = when {
                                                    isFocused -> DtvChrome.PrimaryText
                                                    isTuned -> DtvPanelBlue
                                                    else -> DtvPanelSecondaryText
                                                },
                                                fontSize = 16.sp,
                                                fontWeight = if (isFocused || isTuned) FontWeight.SemiBold else FontWeight.Medium,
                                                maxLines = 1,
                                                modifier = Modifier.widthIn(min = 50.dp).padding(end = 6.dp)
                                            )
                                            GoogleTvChannelLogo(
                                                channel = item,
                                                size = 34.dp,
                                                guide = guide,
                                                shape = RoundedCornerShape(4.dp)
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    item.name,
                                                    color = if (isFocused) DtvChrome.PrimaryText else DtvPanelPrimaryText,
                                                    fontSize = 16.sp,
                                                    fontWeight = if (isFocused || isTuned) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    itemProgramme?.title ?: "No guide information",
                                                    fontSize = 14.sp,
                                                    color = if (isFocused) DtvPanelPrimaryText.copy(alpha = 0.72f) else DtvPanelSecondaryText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (isTuned) {
                                                Spacer(Modifier.width(8.dp))
                                                Box(
                                                    Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(DtvPanelBlue)
                                                )
                                            } else if (item.id in favorites) {
                                                Spacer(Modifier.width(8.dp))
                                                Icon(
                                                    Icons.Default.Star,
                                                    contentDescription = null,
                                                    tint = GoogleTvTokens.StarGold,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = drawer == PlayerDrawer.Services,
            enter = panelEnter(fromLeft = false),
            exit = panelExit(fromLeft = false),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            val drawerWidth = if (maxWidth < 520.dp) maxWidth * .92f else 420.dp
            Box(
                Modifier
                    .width(drawerWidth)
                    .fillMaxHeight()
                    .background(DtvPanelBgGradient)
                    .drawerFocusContainment(firstServiceFocus, KeyEvent.KEYCODE_DPAD_LEFT) {
                        drawer = PlayerDrawer.None
                    }
            ) {

                Column(Modifier.fillMaxSize()) {
                    // DirecTV Glossy Dark Header Bar
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(DtvPanelHeaderGradient)
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    ) {
                        Text(
                            "Options",
                            color = DtvPanelPrimaryText,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "${channel.number}  ${channel.name}".trim(),
                            color = DtvPanelSecondaryText,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        // --- PLAYBACK CONTROLS ---
                        item { DrawerSectionLabel("PLAYBACK CONTROLS") }
                        item {
                            Column {
                                GoogleTvDrawerActionRow(
                                    title = "Previous channel",
                                    subtitle = "Go back to the last one you watched",
                                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                                    onClick = { onPreviousChannel(); drawer = PlayerDrawer.None },
                                    modifier = Modifier.fillMaxWidth().focusRequester(firstServiceFocus)
                                )
                                GoogleTvDrawerActionRow(
                                    title = "Recent channels",
                                    subtitle = "See what you watched",
                                    icon = Icons.Default.History,
                                    onClick = { now = System.currentTimeMillis(); drawer = PlayerDrawer.Recent },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                GoogleTvDrawerActionRow(
                                    title = "Add to Multi-View",
                                    subtitle = "Watch two channels side by side",
                                    icon = Icons.Default.Dashboard,
                                    onClick = { now = System.currentTimeMillis(); selectingMultiViewChannel = true; drawer = PlayerDrawer.Channels },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                GoogleTvDrawerActionRow(
                                    title = if (showDiagnostics) "Hide stream details" else "Stream details",
                                    subtitle = if (showDiagnostics) "Showing now" else "Bitrate, codecs and dropped frames",
                                    icon = Icons.Default.Info,
                                    active = showDiagnostics,
                                    onClick = { showDiagnostics = !showDiagnostics },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                GoogleTvDrawerActionRow(
                                    title = if (sportsTickerEnabled) "Hide the ticker" else "Show the ticker",
                                    subtitle = if (sportsTickerEnabled) "Showing now" else "Scores, news and weather along the bottom",
                                    icon = Icons.Default.SportsBasketball,
                                    active = sportsTickerEnabled,
                                    onClick = { onToggleSportsTicker() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                if (nyeCountdown != com.glztv.app.ui.components.NewYearCountdownState.None && nyePreviewSec == null) {
                                    val hidden = com.glztv.app.ui.components.newYearCountdownHidden
                                    GoogleTvDrawerActionRow(
                                        title = if (hidden) "Show the New Year countdown" else "Hide the New Year countdown",
                                        subtitle = if (hidden) "Hidden" else "In the corner from 6 PM",
                                        icon = Icons.Default.Star,
                                        active = !hidden,
                                        onClick = { com.glztv.app.ui.components.newYearCountdownHidden = !hidden },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                                GoogleTvDrawerActionRow(
                                    title = if (nyePreviewSec != null) "Stop the preview" else "Preview New Year's countdown",
                                    subtitle = if (nyePreviewSec != null) "Playing now" else "Ten seconds and the fireworks, in this theme",
                                    icon = Icons.Default.Star,
                                    active = nyePreviewSec != null,
                                    onClick = {
                                        if (nyePreviewSec != null) {
                                            nyePreviewSec = null
                                        } else {
                                            nyePreviewSec = 0
                                            drawer = PlayerDrawer.None
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (playbackControls.audioTracks.isNotEmpty()) {
                            item { DrawerSectionLabel("AUDIO TRACKS") }
                            item {
                                Column {
                                    playbackControls.audioTracks.forEach { track ->
                                        GoogleTvDrawerActionRow(
                                            title = track.label,
                                            subtitle = if (track.selected) "Currently selected" else "Select audio feed",
                                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                                            active = track.selected,
                                            onClick = { playbackControls.chooseAudio(track.id) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        item { DrawerSectionLabel("CAPTIONS") }
                        item {
                            Column {
                                GoogleTvDrawerActionRow(
                                    title = "Off",
                                    subtitle = if (!captionsEnabled) "Captions disabled" else "Turn off captions",
                                    icon = Icons.Default.ClosedCaption,
                                    active = !captionsEnabled,
                                    onClick = { playbackControls.chooseSubtitle(null) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                playbackControls.subtitleTracks.forEach { track ->
                                    val isSelected = track.selected && captionsEnabled
                                    GoogleTvDrawerActionRow(
                                        title = track.label,
                                        subtitle = if (isSelected) "Active captions" else "Select subtitle language",
                                        icon = Icons.Default.ClosedCaption,
                                        active = isSelected,
                                        onClick = { playbackControls.chooseSubtitle(track.id) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showDiagnostics && drawer == PlayerDrawer.Services) {
            PlaybackDiagnosticsPanel(
                diagnostics = playbackControls.diagnostics,
                speedTestResult = speedTestResult,
                onRunSpeedTest = onRunSpeedTest?.let { action -> { action(channel.streamUrl) } },
                modifier = Modifier.align(Alignment.TopStart).padding(30.dp)
            )
        }

        if (drawer == PlayerDrawer.Recent) {
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .drawerFocusContainment(firstRecentFocus, KeyEvent.KEYCODE_DPAD_DOWN) {
                        drawer = PlayerDrawer.None
                    }
                    .background(DtvChrome.osdPanel)
                    .padding(vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 32.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Recent channels",
                        color = DtvChrome.PrimaryText,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Text("OK to watch, Back to close", color = DtvChrome.SecondaryText, fontSize = 14.sp)
                }
                if (recentChannels.isEmpty()) {
                    Text(
                        "Nothing here yet. Channels you watch show up here.",
                        color = DtvChrome.SecondaryText,
                        fontSize = 15.sp,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(horizontal = 32.dp, vertical = 4.dp)
                ) {
                    itemsIndexed(recentChannels, key = { index, recent -> "recent-${recent.id}-$index" }) { index, recent ->
                        val programme = guide.forChannel(recent)
                            .firstOrNull { it.startMillis <= now && it.endMillis > now }
                        // The row lays out after the panel, so the first card takes focus itself.
                        if (index == 0) {
                            LaunchedEffect(Unit) { runCatching { firstRecentFocus.requestFocus() } }
                        }
                        var isFocused by remember(recent.id) { mutableStateOf(false) }
                        val shape = RoundedCornerShape(10.dp)
                        Row(
                            Modifier
                                .width(224.dp)
                                .then(if (index == 0) Modifier.focusRequester(firstRecentFocus) else Modifier)
                                .focusRing(isFocused, 10.dp)
                                .clip(shape)
                                .background(if (isFocused) DtvChrome.FocusFill else DtvChrome.CardFill)
                                .tvPressable(
                                    onFocus = { isFocused = it },
                                    onClick = {
                                        onTune(recent)
                                        drawer = PlayerDrawer.None
                                    }
                                )
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            GoogleTvChannelLogo(recent, 36.dp, guide, shape = RoundedCornerShape(6.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    recent.name,
                                    color = DtvChrome.PrimaryText,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 16.sp
                                )
                                Text(
                                    programme?.title ?: "Live now",
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 14.sp,
                                    color = DtvChrome.SecondaryText
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── Bluebird Unified Bottom Broadcast Deck: [OSD Channel Banner + 8-Tab Strip] → [44 dp Ticker] ──
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .then(if (fullHeight) Modifier.fillMaxHeight() else Modifier)
        ) {
            val osd: @Composable () -> Unit = {
                AnimatedVisibility(
                    visible = drawer == PlayerDrawer.None && showOsd,
                    enter = fadeIn(animationSpec = tween(180)) + if (sidePanel) androidx.compose.animation.slideInHorizontally(tween(180)) { -it / 4 } else slideInVertically(animationSpec = tween(180)) { if (fullHeight) it / 12 else it / 2 },
                    exit = fadeOut(animationSpec = tween(260)) + if (sidePanel) androidx.compose.animation.slideOutHorizontally(tween(260)) { -it / 4 } else slideOutVertically(animationSpec = tween(260)) { if (fullHeight) it / 12 else it / 2 }
                ) {
                    GoogleTvPlayerOsd(
                        channel = channel,
                        currentProgramme = currentProgramme,
                        nextProgramme = nextProgramme,
                        guide = guide,
                        now = now,
                        isFavorite = channel.id in favorites,
                        captionsEnabled = captionsEnabled,
                        captionLanguage = captionLanguage,
                        diagnostics = playbackControls.diagnostics,
                        firstButtonFocusRequester = osdActionFocus,
                        showOptions = osdOptionsVisible,
                        onToggleFavorite = { onToggleFavorite?.invoke(channel.id) },
                        onToggleCaptions = {
                            val newEnabled = !captionsEnabled
                            onCaptionsChanged(newEnabled, captionLanguage)
                        },
                        onOpenAudioSelector = {
                            showOsd = false
                            drawer = PlayerDrawer.Services
                        },
                        onOpenApps = {
                            showOsd = false
                            drawer = PlayerDrawer.Apps
                        },
                        onOpenGuide = {
                            showOsd = false
                            onExit()
                        },
                        onOpenChannels = {
                            showOsd = false
                            selectingMultiViewChannel = false
                            drawer = PlayerDrawer.Channels
                        },
                        onOpenMultiView = {
                            showOsd = false
                            now = System.currentTimeMillis()
                            selectingMultiViewChannel = true
                            drawer = PlayerDrawer.Channels
                        },
                        sleepTimerRemainingMinutes = sleepTimerRemainingMinutes,
                        onCycleSleepTimer = {
                            osdRevision++
                            onCycleSleepTimer()
                        },
                        nyeCountdown = nyeCountdown,
                        onInteraction = {
                            osdRevision++
                        },
                        sportsGames = sportsGames,
                        yourChannels = yourChannels,
                        reminderIds = reminderIds,
                        onTune = { target ->
                            showOsd = false
                            if (!isSameChannel(target, channel)) onTune(target)
                        },
                        onToggleReminder = onToggleReminder,
                        modifier = if (measuredPanel) Modifier.onSizeChanged { panelHeight = with(density) { it.height.toDp() } } else Modifier
                    )
                }
            }
            // The box keeps its height while the panel slides away, so the ticker under it never moves.
            if (fullHeight) Box(Modifier.weight(1f).fillMaxWidth()) { osd() } else osd()

            // Optional ESPN BottomLine-style Live Sports Score Ticker
            AnimatedVisibility(
                visible = sportsTickerEnabled &&
                    drawer == PlayerDrawer.None,
                enter = fadeIn(animationSpec = tween(180)) + slideInVertically(animationSpec = tween(180)) { it },
                exit = fadeOut(animationSpec = tween(180)) + slideOutVertically(animationSpec = tween(180)) { it }
            ) {
                DtvSportsTickerBar(
                    games = sportsGames,
                    weather = weather,
                    trafficIncidents = trafficIncidents,
                    headlines = headlines,
                    options = tickerOptions
                )
            }
        }
    }
}
