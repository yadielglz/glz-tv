package com.glztv.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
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
import com.glztv.app.model.WeatherInfo
import com.glztv.app.ui.components.ChannelMark
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.components.LookTag
import com.glztv.app.ui.components.ShowArt
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.components.isLocalNight
import com.glztv.app.ui.components.isTravelTime
import com.glztv.app.ui.components.resolveDtvWeatherVisual
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.components.weatherConditionLabel
import com.glztv.app.ui.components.weatherTintForLook
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.formatDtvCompactTime
import kotlinx.coroutines.delay

/** Your channels, best guess first: what was on last, then recent, favorites, and the rest of the lineup. */
internal fun ceibaChannels(channels: List<Channel>, resume: Channel?, recent: List<Channel>, favorites: Set<String>, max: Int = 40): List<Channel> =
    (listOfNotNull(resume) + recent.take(8) + channels.filter { it.id in favorites } + channels)
        .distinctBy { it.id }.take(max)

/** "1h 39m left", "12m left". */
internal fun timeLeft(endMillis: Long, now: Long): String {
    val minutes = ((endMillis - now + 59_999L) / 60_000L).coerceAtLeast(0L)
    return if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m left" else "${minutes}m left"
}

/**
 * Home of the `ceiba` look (2.1): your channels in a list, and beside it the picture of what's on the one in focus.
 * Only still pictures: no video runs behind or inside this screen, so small boxes keep up. A channel that is already
 * playing goes on with its sound.
 */
@Composable
fun CeibaHomeScreen(
    channels: List<Channel>,
    guide: EpgGuide,
    sportsGames: List<SportsGame>,
    resumeChannel: Channel?,
    favorites: Set<String>,
    recentChannels: List<Channel>,
    experience: GuestExperience,
    weather: WeatherInfo?,
    trafficIncidents: List<TrafficIncident>,
    playingChannelId: String?,
    onWatchChannel: (Channel) -> Unit,
    onOpenWeather: () -> Unit,
    onOpenProfile: () -> Unit,
    menu: @Composable () -> Unit,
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
    // The order stays put while Home is open: a list that moves under the remote is hard to use.
    val list = remember(channels, favorites) { ceibaChannels(channels, resumeChannel, recentChannels, favorites) }
    var shownId by remember { mutableStateOf<String?>(null) }
    val shown = list.firstOrNull { it.id == shownId } ?: list.firstOrNull()
    LaunchedEffect(list.isNotEmpty()) {
        delay(100)
        runCatching { firstFocus.requestFocus() }
    }

    Column(modifier.fillMaxSize().background(DtvChrome.ScreenBg)) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            menu()
            Column(Modifier.weight(1f).fillMaxHeight().padding(start = 21.dp, end = 36.dp, top = 21.dp)) {
                Row(Modifier.fillMaxWidth().height(33.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Your channels", color = DtvChrome.PrimaryText, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (weather != null) {
                        val (icon, tint) = resolveDtvWeatherVisual(weather.weatherCode, isLocalNight())
                        Icon(icon, null, tint = weatherTintForLook(tint), modifier = Modifier.size(19.dp))
                        Text("${weather.temperature}°", color = DtvChrome.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp, end = 16.dp))
                    }
                    Text(formatDtvCompactTime(now), color = DtvChrome.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                Row(Modifier.weight(1f).fillMaxWidth().padding(top = 9.dp), horizontalArrangement = Arrangement.spacedBy(19.dp)) {
                    LazyColumn(
                        Modifier.width(369.dp).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(top = 3.dp, bottom = 12.dp)
                    ) {
                        itemsIndexed(list, key = { _, ch -> ch.id }) { index, ch ->
                            CeibaChannelRow(
                                ch, guide, sportsGames, now, playing = ch.id == playingChannelId,
                                modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                                onFocused = { shownId = ch.id }, onClick = { onWatchChannel(ch) }
                            )
                        }
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (shown != null) CeibaShowPanel(shown, guide, sportsGames, now, Modifier.weight(1f))
                        CeibaLocalCards(weather, trafficIncidents, experience, onOpenWeather, onOpenProfile)
                    }
                }
            }
        }
        bottomBar()
    }
}

@Composable
private fun CeibaChannelRow(
    channel: Channel, guide: EpgGuide, games: List<SportsGame>, now: Long, playing: Boolean,
    modifier: Modifier, onFocused: () -> Unit, onClick: () -> Unit
) {
    val palette = GlzLooks.palette
    var focused by remember { mutableStateOf(false) }
    val prog = remember(channel.id, guide, now) { guide.nowProgrammeForChannel(channel, now) }
    val title = remember(channel.id, guide, games, now) { SportsChannelMatcher.resolveChannelShowTitle(channel, guide, games, now) }
    val game = remember(channel.id, guide, games, now) { SportsChannelMatcher.findMatchingGameForChannel(channel, guide, games, now) }
    Row(
        modifier
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(palette.cardRadius))
            .background(if (focused) palette.accent else palette.surface)
            .tvPressable({ focused = it; if (it) onFocused() }, onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            // On the aqua row the box has to be dark itself: most logos are made for dark backgrounds.
            Modifier.size(width = 50.dp, height = 36.dp).clip(RoundedCornerShape(6.dp)).background(if (focused) palette.onAccent else palette.logoFill).padding(4.dp),
            contentAlignment = Alignment.Center
        ) { ChannelMark(channel, guide, Modifier.fillMaxSize(), textSize = 13.sp) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title.ifBlank { channel.name }, color = if (focused) palette.onAccent else palette.primaryText, fontSize = 16.sp, lineHeight = 19.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                listOf(channel.number.trim(), channel.name, if (playing) "playing" else "").filter(String::isNotBlank).joinToString(", "),
                color = if (focused) palette.onAccent.copy(alpha = 0.85f) else palette.secondaryText,
                fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (prog != null) LookProgress(
                (now - prog.startMillis).toFloat() / (prog.endMillis - prog.startMillis).coerceAtLeast(1L),
                Modifier.fillMaxWidth().padding(top = 2.dp), height = 3.dp, onLight = focused
            )
        }
        ShowArt(channel, prog?.iconUrl, guide, Modifier.size(width = 78.dp, height = 45.dp).clip(RoundedCornerShape(6.dp)), game = game)
    }
}

@Composable
private fun CeibaShowPanel(channel: Channel, guide: EpgGuide, games: List<SportsGame>, now: Long, modifier: Modifier) {
    val prog = remember(channel.id, guide, now) { guide.nowProgrammeForChannel(channel, now) }
    val next = remember(channel.id, guide, prog?.endMillis) { prog?.let { guide.nextProgrammeForChannel(channel, it.endMillis - 1) } }
    val title = remember(channel.id, guide, games, now) { SportsChannelMatcher.resolveChannelShowTitle(channel, guide, games, now) }
    val game = remember(channel.id, guide, games, now) { SportsChannelMatcher.findMatchingGameForChannel(channel, guide, games, now) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ShowArt(channel, prog?.iconUrl, guide, Modifier.weight(1f).fillMaxWidth().padding(bottom = 5.dp).clip(RoundedCornerShape(12.dp)), game = game)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            if (game?.isLive == true) LookTag("Live", fontSize = 13.sp)
            if (prog != null) Text(
                "${formatDtvCompactTime(prog.startMillis)} to ${formatDtvCompactTime(prog.endMillis)}, ${timeLeft(prog.endMillis, now)}",
                color = DtvChrome.SecondaryText, fontSize = 15.sp, maxLines = 1
            )
        }
        Text(title.ifBlank { channel.name }, color = DtvChrome.PrimaryText, fontSize = 27.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (next != null) Text("Next: ${next.title}, ${formatDtvCompactTime(next.startMillis)}", color = DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Weather, the drive that matters, and guest Wi-Fi: only the ones this place has. */
@Composable
private fun CeibaLocalCards(weather: WeatherInfo?, traffic: List<TrafficIncident>, experience: GuestExperience, onOpenWeather: () -> Unit, onOpenProfile: () -> Unit) {
    val travel = traffic.filter { it.isTravelTime && it.minutes > 0 }.maxByOrNull { it.delayMinutes }
    if (weather == null && travel == null && experience.wifiName.isNullOrBlank()) return
    Row(Modifier.fillMaxWidth().height(104.dp).padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val cell = Modifier.weight(1f).fillMaxHeight()
        if (weather != null) {
            val today = weather.forecast.firstOrNull()
            val (icon, tint) = resolveDtvWeatherVisual(weather.weatherCode, isLocalNight())
            CeibaCard(icon, weatherTintForLook(tint), today?.let { "${it.high}° / ${it.low}°" } ?: "${weather.temperature}°", weatherConditionLabel(weather.weatherCode), cell, onOpenWeather)
        }
        if (travel != null) CeibaCard(Icons.Default.DirectionsCar, DtvChrome.Gold, "${travel.minutes} min", travel.route.ifBlank { travel.summary }, cell, null)
        if (!experience.wifiName.isNullOrBlank()) CeibaCard(Icons.Default.Wifi, DtvChrome.Gold, "Guest Wi-Fi", "See password", cell, onOpenProfile)
    }
}

@Composable
private fun CeibaCard(icon: ImageVector, tint: Color, title: String, sub: String, modifier: Modifier, onClick: (() -> Unit)?) {
    val radius = GlzLooks.palette.cardRadius
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier
            .focusRing(focused, radius)
            .clip(RoundedCornerShape(radius))
            .background(GlzLooks.palette.surface)
            .then(if (onClick != null) Modifier.tvPressable({ focused = it }, onClick) else Modifier)
            .padding(horizontal = 11.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(20.dp))
        Text(title, color = DtvChrome.PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(sub, color = DtvChrome.SecondaryText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
