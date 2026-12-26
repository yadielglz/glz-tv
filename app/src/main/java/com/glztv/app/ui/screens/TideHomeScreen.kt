package com.glztv.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.GuestExperience
import com.glztv.app.data.SportsChannelMatcher
import com.glztv.app.data.SportsGame
import com.glztv.app.model.TrafficIncident
import com.glztv.app.ui.components.FocusWhenOpen
import com.glztv.app.ui.components.LivePlayingChips
import com.glztv.app.ui.components.LookTag
import com.glztv.app.ui.components.ShowArt
import com.glztv.app.ui.components.isTravelTime
import com.glztv.app.ui.components.listedTitle
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.formatDtvCompactTime
import kotlinx.coroutines.delay

/**
 * Home of the Tide theme. The channel you were watching goes on full screen behind it: the player is drawn under this
 * screen, so nothing here may paint the whole ground while [liveState] is set. With nothing on, the picture is the one
 * of the show in focus.
 */
@Composable
fun TideHomeScreen(
    channels: List<Channel>,
    guide: EpgGuide,
    sportsGames: List<SportsGame>,
    resumeChannel: Channel?,
    favorites: Set<String>,
    recentChannels: List<Channel>,
    experience: GuestExperience,
    trafficIncidents: List<TrafficIncident>,
    liveState: HomeLiveState?,
    onWatchChannel: (Channel) -> Unit,
    onOpenProfile: () -> Unit,
    topBar: @Composable () -> Unit,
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
    val list = remember(channels, favorites) { ceibaChannels(channels, resumeChannel, recentChannels, favorites, max = 24) }
    var shownId by remember { mutableStateOf<String?>(null) }
    val shown = list.firstOrNull { it.id == shownId } ?: list.firstOrNull()
    FocusWhenOpen(firstFocus, ready = list.isNotEmpty())

    val pad = LocalTvViewport.current.safeHorizontal.coerceAtLeast(24.dp)
    val ground = DtvChrome.ScreenBg
    val light = GlzLooks.palette.isLight
    Box(modifier.fillMaxSize()) {
        if (liveState == null) {
            Box(Modifier.fillMaxSize().background(ground))
            if (shown != null) {
                val prog = remember(shown.id, guide, now) { guide.nowProgrammeForChannel(shown, now) }
                key(shown.id, prog?.iconUrl) {
                    ShowArt(shown, prog?.iconUrl, guide, Modifier.fillMaxSize(), logoFraction = 0.24f, logoAlignment = BiasAlignment(0.75f, -0.35f))
                }
            }
        }
        // Dark text (the light accent) needs nearly solid ground under it.
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to ground.copy(alpha = if (light) 0.94f else 0.80f), 0.11f to ground.copy(alpha = if (light) 0.90f else 0.50f), 0.22f to ground.copy(alpha = 0f),
                    0.32f to ground.copy(alpha = 0f), 0.46f to ground.copy(alpha = if (light) 0.93f else 0.70f), 0.64f to ground.copy(alpha = 0.95f), 0.72f to ground, 1f to ground
                )
            )
        )
        Column(Modifier.fillMaxSize()) {
            topBar()
            Spacer(Modifier.weight(1f))
            if (shown != null) Row(
                Modifier.fillMaxWidth().padding(horizontal = pad), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                val prog = remember(shown.id, guide, now) { guide.nowProgrammeForChannel(shown, now) }
                val title = remember(shown.id, guide, sportsGames, now) { SportsChannelMatcher.resolveChannelShowTitle(shown, guide, sportsGames, now) }
                val game = remember(shown.id, guide, sportsGames, now) { SportsChannelMatcher.findMatchingGameForChannel(shown, guide, sportsGames, now) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                        if (game?.isLive == true || prog?.isLive == true) LookTag("Live", fontSize = 13.sp)
                        Text(
                            listOfNotNull(shown.name, shown.number.takeIf(String::isNotBlank)?.let { "channel $it" }, prog?.let { "until ${formatDtvCompactTime(it.endMillis)}" }).joinToString(", "),
                            color = DtvChrome.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(listedTitle(title, prog, shown), color = DtvChrome.PrimaryText, fontSize = 38.sp, lineHeight = 42.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (liveState != null && liveState.channel.id != shown.id) {
                        val playing = remember(liveState.channel.id, guide, now) { guide.nowProgrammeForChannel(liveState.channel, now)?.title }
                        Text("Still playing: ${playing ?: liveState.channel.name}", color = DtvChrome.ElectricBlueSoft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (liveState != null) LivePlayingChips(liveState, Modifier.padding(bottom = 4.dp))
                val travel = trafficIncidents.filter { it.isTravelTime && it.minutes > 0 }.maxByOrNull { it.delayMinutes }
                if (travel != null) TidePill(Icons.Default.DirectionsCar, "${travel.route.ifBlank { travel.summary }}, ${travel.minutes} min", null)
                if (!experience.wifiName.isNullOrBlank()) TidePill(Icons.Default.Wifi, "Guest Wi-Fi", onOpenProfile)
            }
            Text("On now for you", color = DtvChrome.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = pad, top = 16.dp))
            LazyRow(
                contentPadding = PaddingValues(start = pad, end = pad, top = 9.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                itemsIndexed(list, key = { _, ch -> ch.id }) { index, ch ->
                    val prog = remember(ch.id, guide, now) { guide.nowProgrammeForChannel(ch, now) }
                    val game = remember(ch.id, guide, sportsGames, now) { SportsChannelMatcher.findMatchingGameForChannel(ch, guide, sportsGames, now) }
                    val title = remember(ch.id, guide, sportsGames, now) { SportsChannelMatcher.resolveChannelShowTitle(ch, guide, sportsGames, now) }
                    HomeArtCard(
                        title = listedTitle(title, prog, ch),
                        subtitle = when {
                            ch.id == liveState?.channel?.id -> "${ch.name}, watching now"
                            prog != null -> "${ch.name}, until ${formatDtvCompactTime(prog.endMillis)}"
                            else -> ch.name
                        },
                        progress = prog?.let { (now - it.startMillis).toFloat() / (it.endMillis - it.startMillis).coerceAtLeast(1L) },
                        onClick = { if (ch.id == liveState?.channel?.id) liveState.onExpand() else onWatchChannel(ch) },
                        modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                        onFocused = { shownId = ch.id }
                    ) { ShowArt(ch, prog?.iconUrl, guide, Modifier.fillMaxSize(), game = game) }
                }
            }
            bottomBar()
        }
    }
}

@Composable
private fun TidePill(icon: ImageVector, text: String, onClick: (() -> Unit)?) {
    val palette = GlzLooks.palette
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(palette.radius))
            .background(if (focused) palette.accent else palette.surfaceLater)
            .then(if (onClick != null) Modifier.tvPressable({ focused = it }, onClick) else Modifier)
            .padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, tint = if (focused) palette.onAccent else palette.gold, modifier = Modifier.size(18.dp))
        Text(
            text, color = if (focused) palette.onAccent else palette.primaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 230.dp)
        )
    }
}
