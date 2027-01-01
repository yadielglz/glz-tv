package com.glztv.app.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Radio
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsFootball
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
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
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.data.SportsChannelMatcher
import com.glztv.app.data.SportsGame
import com.glztv.app.model.WeatherInfo
import com.glztv.app.ui.components.FocusWhenOpen
import com.glztv.app.ui.components.LivePlayingChips
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.components.LookTag
import com.glztv.app.ui.components.ShowArt
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.components.isLocalNight
import com.glztv.app.ui.components.listedTitle
import com.glztv.app.ui.components.resolveDtvWeatherVisual
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.components.weatherTintForLook
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvNavTab
import com.glztv.app.ui.theme.DtvOnVideo
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.GlzWordmark
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.formatDtvCompactTime
import kotlinx.coroutines.delay

/** One card of the street. White text has to read on [color]. */
class PaseoCard(val label: String, val sub: String, val icon: ImageVector, val color: Color, val onOpen: () -> Unit)

private val CARD = 150.dp
private val CARD_FOCUSED = 200.dp
private val CARD_NOW = 430.dp
private val GAP = 16.dp

/** How far the row moves so that card [focused] stands in the middle of [width]. [widths] are the cards as they are then. */
internal fun paseoOffset(widths: List<Dp>, focused: Int, width: Dp, gap: Dp): Dp =
    widths.take(focused).fold(width / 2 - widths[focused] / 2) { x, card -> x - card - gap }

/**
 * Home of the Paseo theme: one street of large cards. What's on stands in the middle when it opens, and left and right
 * walk to everything else; there is nothing to find above or below, apart from mute and stop while a channel plays.
 */
@Composable
fun PaseoHomeScreen(
    channel: Channel?,
    guide: EpgGuide,
    sportsGames: List<SportsGame>,
    weather: WeatherInfo?,
    liveState: HomeLiveState?,
    onWatchChannel: (Channel) -> Unit,
    onOpenGuide: () -> Unit,
    before: List<PaseoCard>,
    after: List<PaseoCard>,
    bottomBar: @Composable () -> Unit,
    firstFocus: FocusRequester,
    modifier: Modifier = Modifier
) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }
    val middle = before.size
    val count = before.size + 1 + after.size
    var at by remember(middle, count) { mutableStateOf(middle) }
    FocusWhenOpen(firstFocus)

    // The picture of the channel that plays is under this screen: the ground leaves a hole for it.
    var hole by remember { mutableStateOf<Rect?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val latestLive by rememberUpdatedState(liveState)
    LaunchedEffect(liveState == null) { if (liveState == null) hole = null }
    DisposableEffect(Unit) { onDispose { latestLive?.onFrame?.invoke(null) } }
    val ground = DtvChrome.ScreenBg
    val palette = GlzLooks.palette
    val radius = palette.cardRadius
    val pad = LocalTvViewport.current.safeHorizontal.coerceAtLeast(24.dp)

    Column(
        modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }.drawBehind {
            val cut = hole
            if (liveState == null || cut == null) drawRect(ground) else drawPath(
                Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, size.width, size.height))
                    addRoundRect(RoundRect(cut.translate(-origin.x, -origin.y), CornerRadius(radius.toPx())))
                },
                ground
            )
        }
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = pad, end = pad, top = 20.dp).height(44.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlzWordmark(34.dp)
            Spacer(Modifier.weight(1f))
            if (liveState != null) LivePlayingChips(liveState, Modifier.padding(end = 10.dp))
            if (weather != null) {
                val (icon, tint) = resolveDtvWeatherVisual(weather.weatherCode, isLocalNight())
                Icon(icon, null, tint = weatherTintForLook(tint), modifier = Modifier.size(24.dp))
                Text("${weather.temperature}°", color = palette.secondaryText, fontSize = 19.sp, fontWeight = FontWeight.Medium, maxLines = 1)
            }
            Text(formatDtvCompactTime(now), color = palette.primaryText, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 12.dp))
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val tall = (maxHeight - 20.dp).coerceIn(160.dp, 352.dp)
            val low = tall * 0.85f
            val widths = List(count) { if (it == middle) CARD_NOW else if (it == at) CARD_FOCUSED else CARD }
            val x by animateDpAsState(paseoOffset(widths, at, maxWidth, GAP), tween(260), label = "paseo")
            Row(
                // Wider than the screen, and measured that way: cards outside it can still take the focus.
                Modifier.align(Alignment.CenterStart).offset { androidx.compose.ui.unit.IntOffset(x.roundToPx(), 0) }.wrapContentWidth(Alignment.Start, unbounded = true),
                horizontalArrangement = Arrangement.spacedBy(GAP), verticalAlignment = Alignment.CenterVertically
            ) {
                before.forEachIndexed { i, card -> PlaceCard(card, i == at, tall, low) { at = i } }
                NowOnPaseo(
                    channel, guide, sportsGames, now, liveState, tall,
                    onHole = { hole = it; latestLive?.onFrame?.invoke(it) },
                    onFocused = { at = middle },
                    onClick = { if (liveState != null) liveState.onExpand() else if (channel != null) onWatchChannel(channel) else onOpenGuide() },
                    modifier = Modifier.focusRequester(firstFocus)
                )
                after.forEachIndexed { i, card -> PlaceCard(card, middle + 1 + i == at, tall, low) { at = middle + 1 + i } }
            }
        }
        Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(count) { i ->
                Box(Modifier.size(if (i == at) 26.dp else 8.dp, 8.dp).clip(RoundedCornerShape(4.dp)).background(if (i == at) palette.accent else palette.surfaceFocus))
            }
        }
        Text(
            if (at == middle) "Press OK to watch. Left and right for everything else." else "Press OK to open.",
            color = palette.secondaryText, fontSize = 17.sp, maxLines = 1, modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 12.dp, bottom = 18.dp)
        )
        bottomBar()
    }
}

@Composable
private fun PlaceCard(card: PaseoCard, selected: Boolean, tall: Dp, low: Dp, onFocused: () -> Unit) {
    val radius = GlzLooks.palette.cardRadius
    var focused by remember { mutableStateOf(false) }
    val width by animateDpAsState(if (selected) CARD_FOCUSED else CARD, tween(260), label = "width")
    val height by animateDpAsState(if (selected) tall else low, tween(260), label = "height")
    Column(
        Modifier.size(width, height).focusRing(focused, radius).clip(RoundedCornerShape(radius)).background(card.color)
            .tvPressable({ focused = it; if (it) onFocused() }, card.onOpen).padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(card.icon, null, tint = Color.White, modifier = Modifier.size(34.dp))
        Column {
            Text(card.label, color = Color.White, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (card.sub.isNotBlank()) Text(card.sub, color = Color.White, fontSize = 15.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun NowOnPaseo(
    channel: Channel?, guide: EpgGuide, games: List<SportsGame>, now: Long, liveState: HomeLiveState?, tall: Dp,
    onHole: (Rect?) -> Unit, onFocused: () -> Unit, onClick: () -> Unit, modifier: Modifier
) {
    val radius = GlzLooks.palette.cardRadius
    val shade = DtvOnVideo.ScreenBg
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.size(CARD_NOW, tall).focusRing(focused, radius).clip(RoundedCornerShape(radius))
            .onGloballyPositioned { if (liveState != null) onHole(Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat()))) }
            .tvPressable({ focused = it; if (it) onFocused() }, onClick)
    ) {
        if (channel == null) {
            Box(Modifier.fillMaxSize().background(GlzLooks.palette.surface), contentAlignment = Alignment.Center) {
                Text("No channels yet", color = GlzLooks.palette.primaryText, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            }
            return@Box
        }
        val prog = remember(channel.id, guide, now) { guide.nowProgrammeForChannel(channel, now) }
        val title = remember(channel.id, guide, games, now) { SportsChannelMatcher.resolveChannelShowTitle(channel, guide, games, now) }
        val game = remember(channel.id, guide, games, now) { SportsChannelMatcher.findMatchingGameForChannel(channel, guide, games, now) }
        if (liveState == null) ShowArt(channel, prog?.iconUrl, guide, Modifier.fillMaxSize(), game = game, logoAlignment = BiasAlignment(0f, -0.4f))
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to shade.copy(alpha = 0.80f), 1f to shade.copy(alpha = 0.95f)))
                .padding(start = 24.dp, end = 24.dp, top = 48.dp, bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (game?.isLive == true || prog?.isLive == true) LookTag("Live", DtvOnVideo.LiveRed, fontSize = 13.sp)
            Text(listedTitle(title, prog, channel), color = Color.White, fontSize = 30.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                prog?.let { "${channel.name}, until ${formatDtvCompactTime(it.endMillis)}" } ?: channel.name,
                color = Color.White, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (prog != null) LookProgress((now - prog.startMillis).toFloat() / (prog.endMillis - prog.startMillis).coerceAtLeast(1L), Modifier.fillMaxWidth().padding(top = 3.dp), onVideo = true)
        }
    }
}

/** What stands left of what's on, nearest last. */
internal fun paseoBefore(titles: Int, channels: Int, open: (DtvNavTab) -> Unit): List<PaseoCard> = listOfNotNull(
    PaseoCard("VOD", "$titles to watch", Icons.Outlined.Movie, Color(0xFF5B3A86)) { open(DtvNavTab.Movies) }.takeIf { titles > 0 },
    PaseoCard("Guide", "$channels channels", Icons.Outlined.ViewList, Color(0xFF1B4F8A)) { open(DtvNavTab.Guide) }
)

/** What stands right of it. A waiting update comes last, Wi-Fi only where the place has one. */
internal fun paseoAfter(
    liveGames: Int, sportsBar: Boolean, wifi: String, update: String?, open: (DtvNavTab) -> Unit,
    onOpenWifi: () -> Unit, onOpenSettings: () -> Unit, onOpenUpdate: () -> Unit
): List<PaseoCard> = listOfNotNull(
    PaseoCard("Sports", if (liveGames == 0) "Scores and schedule" else if (liveGames == 1) "1 game live" else "$liveGames games live", Icons.Outlined.SportsFootball, Color(0xFF9C3A22)) { open(DtvNavTab.Sports) },
    PaseoCard("Apps", "Streaming", Icons.Outlined.Apps, Color(0xFF236040)) { open(DtvNavTab.Apps) },
    PaseoCard("Radio", "Stations and music", Icons.Outlined.Radio, Color(0xFF8A4A10)) { open(DtvNavTab.Radio) },
    PaseoCard("Wi-Fi", wifi, Icons.Outlined.Wifi, Color(0xFF17635F), onOpenWifi).takeIf { wifi.isNotBlank() },
    PaseoCard("Sports Bar", "Several games at once", Icons.Outlined.LiveTv, Color(0xFF97305C)) { open(DtvNavTab.SportsBar) }.takeIf { sportsBar },
    PaseoCard("Settings", "", Icons.Outlined.Settings, Color(0xFF4A4E57), onOpenSettings),
    update?.let { PaseoCard(it, "", Icons.Outlined.SystemUpdate, Color(0xFF4A4E57), onOpenUpdate) }
)
