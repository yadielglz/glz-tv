package com.glztv.app.ui.screens

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.GlzHubManager
import com.glztv.app.Programme
import com.glztv.app.data.SportsChannelMatcher
import com.glztv.app.data.SportsGame
import com.glztv.app.model.WeatherInfo
import com.glztv.app.ui.components.FocusWhenOpen
import com.glztv.app.ui.components.LivePlayingChips
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.components.LookTag
import com.glztv.app.ui.components.ShowArt
import com.glztv.app.ui.components.listedTitle
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.GlzWordmark
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.formatDtvCompactTime
import kotlinx.coroutines.delay

/** One place to go from Home: an entry of Malecon's menu or a card of Paseo. */
class HomePlace(val label: String, val onOpen: () -> Unit)

private const val HALF_HOUR = 30 * 60_000L
private const val SLOTS = 6
private const val MALECON_CHANNELS = 6

/**
 * Home of the Malecon theme: Home and guide in one. Your channels for the next three hours, under the picture of what's
 * on, and the menu along the bottom. OK on a show that is on opens it, and on a later one sets a reminder. Few rows on
 * purpose: the menu is under them, and the whole guide is one of its entries.
 */
@Composable
fun MaleconHomeScreen(
    channels: List<Channel>,
    guide: EpgGuide,
    sportsGames: List<SportsGame>,
    resumeChannel: Channel?,
    favorites: Set<String>,
    recentChannels: List<Channel>,
    weather: WeatherInfo?,
    liveState: HomeLiveState?,
    reminders: List<GlzHubManager.ProgramReminder>,
    onToggleReminder: (Channel, Programme) -> Unit,
    onWatchChannel: (Channel) -> Unit,
    places: List<HomePlace>,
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
    val list = remember(channels, favorites) { ceibaChannels(channels, resumeChannel, recentChannels, favorites, max = MALECON_CHANNELS) }
    val start = now - Math.floorMod(now, HALF_HOUR)
    val end = start + SLOTS * HALF_HOUR
    val reminderIds = remember(reminders) { reminders.map { it.id }.toSet() }
    var focus by remember { mutableStateOf<Pair<String, Programme?>?>(null) }
    val shown = list.firstOrNull { it.id == focus?.first } ?: list.firstOrNull()
    val onNow = shown?.let { ch -> remember(ch.id, guide, now) { guide.nowProgrammeForChannel(ch, now) } }
    val prog = focus?.takeIf { it.first == shown?.id }?.second ?: onNow
    val isNow = prog == null || now in prog.startMillis until prog.endMillis
    FocusWhenOpen(firstFocus, ready = list.isNotEmpty())

    // The picture of the channel that plays is under this screen: the ground leaves a hole for it.
    var hole by remember { mutableStateOf<Rect?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val latestLive by rememberUpdatedState(liveState)
    LaunchedEffect(liveState == null) { if (liveState == null) hole = null }
    DisposableEffect(Unit) { onDispose { latestLive?.onFrame?.invoke(null) } }
    val ground = DtvChrome.ScreenBg
    val palette = GlzLooks.palette
    val pad = LocalTvViewport.current.safeHorizontal.coerceAtLeast(24.dp)
    val menuFocus = remember { FocusRequester() }

    BoxWithConstraints(
        modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }.drawBehind {
            val cut = hole
            if (liveState == null || cut == null) drawRect(ground) else drawPath(
                Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, size.width, size.height))
                    addRect(cut.translate(-origin.x, -origin.y))
                },
                ground
            )
        }
    ) {
        val pictureWidth = maxWidth * 0.54f
        val pictureHeight = pictureWidth * 9 / 16
        val infoWidth = maxWidth * 0.52f
        val infoHeight = pictureHeight - 16.dp
        Box(
            Modifier.align(Alignment.TopEnd).size(pictureWidth, pictureHeight).onGloballyPositioned {
                if (liveState != null) Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat())).let { r -> hole = r; latestLive?.onFrame?.invoke(r) }
            }
        ) {
            if (liveState == null && shown != null) key(shown.id, prog?.iconUrl) {
                ShowArt(shown, prog?.iconUrl, guide, Modifier.fillMaxSize(), logoFraction = 0.34f)
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to ground, 0.34f to ground.copy(alpha = 0f))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.76f to ground.copy(alpha = 0f), 1f to ground)))
        }
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.width(infoWidth).height(infoHeight).padding(start = pad, top = 20.dp)) {
                Row(Modifier.height(30.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    GlzWordmark(28.dp)
                    Text(formatDtvCompactTime(now), color = palette.primaryText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    if (weather != null) Text("${weather.temperature}°", color = palette.secondaryText, fontSize = 15.sp, maxLines = 1)
                    if (liveState != null) LivePlayingChips(liveState)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp, Alignment.CenterVertically)) {
                    if (shown != null) {
                        val game = remember(shown.id, guide, sportsGames, now) { SportsChannelMatcher.findMatchingGameForChannel(shown, guide, sportsGames, now) }
                        val title = if (isNow) listedTitle(remember(shown.id, guide, sportsGames, now) { SportsChannelMatcher.resolveChannelShowTitle(shown, guide, sportsGames, now) }, prog, shown) else prog?.title.orEmpty()
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (isNow && (game?.isLive == true || prog?.isLive == true)) LookTag("Live", fontSize = 13.sp)
                            Text(
                                listOf(shown.number, shown.name).filter(String::isNotBlank).joinToString("  "), color = palette.secondaryText,
                                fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(title, color = palette.primaryText, fontSize = 32.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val line = listOfNotNull(
                            homeScoreLine(game).takeIf { isNow },
                            prog?.let { if (isNow) "Until ${formatDtvCompactTime(it.endMillis)}" else "${formatDtvCompactTime(it.startMillis)} to ${formatDtvCompactTime(it.endMillis)}" }
                        ).joinToString(". ")
                        if (line.isNotBlank()) Text(line, color = palette.secondaryText, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (isNow && prog != null) LookProgress((now - prog.startMillis).toFloat() / (prog.endMillis - prog.startMillis).coerceAtLeast(1L), Modifier.width(300.dp))
                        if (liveState != null && liveState.channel.id != shown.id) Text(
                            "Still playing: ${liveState.channel.name}", color = palette.accentSoft, fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = pad), verticalAlignment = Alignment.CenterVertically) {
                Text("Your channels", color = palette.primaryText, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.width(172.dp))
                repeat(SLOTS) { Text(formatDtvCompactTime(start + it * HALF_HOUR), color = palette.secondaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.weight(1f)) }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(start = pad, end = pad, top = 6.dp, bottom = 8.dp)) {
                // As many whole rows as fit: fewer when the ticker takes its place.
                val rows = ((maxHeight + 6.dp) / 42.dp).toInt().coerceIn(1, 4)
                val rowHeight = (maxHeight - 6.dp * (rows - 1)) / rows
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    itemsIndexed(list, key = { _, ch -> ch.id }) { index, ch ->
                        val cells = remember(ch.id, guide, start) { guideCells(guide.forChannel(ch), start, end) }
                        Row(
                            Modifier.fillMaxWidth().height(rowHeight).then(
                                // Up from the first row is the short way to the menu.
                                if (index == 0) Modifier.onPreviewKeyEvent { e ->
                                    val up = e.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_UP && e.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && liveState == null
                                    if (up) runCatching { menuFocus.requestFocus() }
                                    up
                                } else Modifier
                            ),
                            horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(Modifier.width(166.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (ch.number.isNotBlank()) Text(ch.number, color = palette.primaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                                Text(ch.name, color = palette.secondaryText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            }
                            cells.forEachIndexed { at, cell ->
                                val show = cell.programme
                                val later = show != null && show.startMillis > now
                                TimeCell(
                                    title = show?.title?.ifBlank { null } ?: "No listing",
                                    reminded = show != null && GlzHubManager.reminderId(GlzHubManager.canonicalChannelKey(ch.id.ifBlank { ch.name }), show.startMillis) in reminderIds,
                                    onFocused = { focus = ch.id to show },
                                    onClick = {
                                        if (later && show != null) onToggleReminder(ch, show)
                                        else if (ch.id == liveState?.channel?.id) liveState.onExpand() else onWatchChannel(ch)
                                    },
                                    modifier = Modifier.weight((cell.endMillis - cell.startMillis).toFloat()).fillMaxHeight()
                                        .then(if (index == 0 && at == 0) Modifier.focusRequester(firstFocus) else Modifier)
                                )
                            }
                        }
                    }
                }
            }
            Row(
                // From any show above, Down lands on the first entry instead of whichever is nearest.
                Modifier.fillMaxWidth().height(46.dp).background(palette.bar).padding(horizontal = pad - 12.dp)
                    .focusProperties { onEnter = { runCatching { menuFocus.requestFocus() } } }.focusGroup(),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                places.forEachIndexed { index, place -> MenuWord(place, if (index == 0) Modifier.focusRequester(menuFocus) else Modifier) }
            }
            bottomBar()
        }
    }
}

@Composable
private fun TimeCell(title: String, reminded: Boolean, onFocused: () -> Unit, onClick: () -> Unit, modifier: Modifier) {
    val palette = GlzLooks.palette
    var focused by remember { mutableStateOf(false) }
    val text = if (focused) palette.onAccent else palette.primaryText
    Row(
        modifier.clip(RoundedCornerShape(palette.radius)).background(if (focused) palette.accent else palette.surface)
            .tvPressable({ focused = it; if (it) onFocused() }, onClick).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (reminded) Icon(Icons.Default.NotificationsActive, "Reminder set", tint = if (focused) palette.onAccent else palette.gold, modifier = Modifier.size(15.dp))
        Text(title, color = text, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun MenuWord(place: HomePlace, modifier: Modifier) {
    val palette = GlzLooks.palette
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.height(34.dp).clip(RoundedCornerShape(palette.radius)).background(if (focused) palette.accent else Color.Transparent)
            .tvPressable({ focused = it }, place.onOpen).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(place.label, color = if (focused) palette.onAccent else palette.primaryText, fontSize = 15.sp, fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium, maxLines = 1) }
}
