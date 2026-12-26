package com.glztv.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Wifi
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.GlzHubManager
import com.glztv.app.GuestExperience
import com.glztv.app.Programme
import com.glztv.app.data.SportsChannelMatcher
import com.glztv.app.data.SportsGame
import com.glztv.app.model.TrafficIncident
import com.glztv.app.model.WeatherInfo
import com.glztv.app.ui.components.FocusWhenOpen
import com.glztv.app.ui.components.LivePlayingChips
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.components.LookTag
import com.glztv.app.ui.components.ShowArt
import com.glztv.app.ui.components.ShowKind
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.components.isTravelTime
import com.glztv.app.ui.components.listedTitle
import com.glztv.app.ui.components.resolveDtvWeatherVisual
import com.glztv.app.ui.components.showKind
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.components.weatherConditionLabel
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvOnVideo
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.GlzTimeZoneSync
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.formatDtvCompactTime
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.TimeZone

private const val MINUTE = 60_000L
private const val HALF_HOUR = 30 * MINUTE

internal data class ComingUp(val channel: Channel, val programme: Programme)

/** When the third column of Home starts: 6 PM, or two hours from now once that is later, on the half hour. */
internal fun tonightStart(now: Long, zone: TimeZone): Long {
    val six = Calendar.getInstance(zone).apply {
        timeInMillis = now
        set(Calendar.HOUR_OF_DAY, 18); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val later = now + 2 * 60 * MINUTE
    return maxOf(six, later - Math.floorMod(later, HALF_HOUR))
}

/**
 * Shows that start in [from, to), one per title and in the order they start. When there are more than fit, sports and
 * movies win a place first: a rerun can wait.
 */
internal fun comingUp(channels: List<Channel>, guide: EpgGuide, from: Long, to: Long, max: Int, skip: Set<String> = emptySet()): List<ComingUp> {
    val seen = skip.mapTo(HashSet()) { it.trim().lowercase() }
    val all = channels.withIndex().flatMap { (rank, ch) ->
        guide.forChannel(ch).filter { it.startMillis in from until to && it.title.isNotBlank() }.map { rank to ComingUp(ch, it) }
    }
    val order = compareBy<Pair<Int, ComingUp>>(
        { (_, up) -> if (showKind(up.programme, up.channel) in setOf(ShowKind.Sports, ShowKind.Movies)) 0 else 1 }, { it.first }, { it.second.programme.startMillis }
    )
    // One show per channel first, so that a single favorite can't fill the column.
    val picked = all.sortedWith(order).filter { seen.add(it.second.programme.title.trim().lowercase()) }
    val one = picked.distinctBy { it.second.channel.id }
    return (one + picked.filterNot { it in one }).take(max).map { it.second }.sortedBy { it.programme.startMillis }
}

/**
 * Home of the Flamboyan theme: today in three columns, now, next and tonight. OK on a show that is on opens it, and on
 * a later one sets a reminder. The channel that plays shows its live picture in the big card, as in Caribe.
 */
@Composable
fun FlamboyanHomeScreen(
    channels: List<Channel>,
    guide: EpgGuide,
    sportsGames: List<SportsGame>,
    resumeChannel: Channel?,
    favorites: Set<String>,
    recentChannels: List<Channel>,
    experience: GuestExperience,
    weather: WeatherInfo?,
    trafficIncidents: List<TrafficIncident>,
    liveState: HomeLiveState?,
    reminders: List<GlzHubManager.ProgramReminder>,
    onToggleReminder: (Channel, Programme) -> Unit,
    onWatchChannel: (Channel) -> Unit,
    onOpenWeather: () -> Unit,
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
    val list = remember(channels, favorites) { ceibaChannels(channels, resumeChannel, recentChannels, favorites, max = 30) }
    val main = liveState?.channel ?: list.firstOrNull()
    val zone = GlzTimeZoneSync.activeTimeZone()
    val slot = now - Math.floorMod(now, HALF_HOUR)
    val nextFrom = slot + HALF_HOUR
    val tonight = remember(slot, zone) { tonightStart(slot, zone) }
    val travel = trafficIncidents.filter { it.isTravelTime && it.minutes > 0 }.maxByOrNull { it.delayMinutes }
    val hasWifi = !experience.wifiName.isNullOrBlank()
    val tonightRows = 5 - (if (weather != null || travel != null) 2 else 0) - (if (hasWifi) 1 else 0)
    val next = remember(list, guide, slot) { comingUp(list, guide, slot + 1, tonight, 5) }
    val evening = remember(list, guide, slot, tonightRows) { comingUp(list, guide, tonight, tonight + 5 * 60 * MINUTE, tonightRows, next.map { it.programme.title }.toSet()) }
    val reminderIds = remember(reminders) { reminders.map { it.id }.toSet() }
    FocusWhenOpen(firstFocus, ready = main != null)

    // The picture of the channel that plays is under this screen: the ground leaves a hole for it.
    var hole by remember { mutableStateOf<Rect?>(null) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val latestLive by rememberUpdatedState(liveState)
    LaunchedEffect(liveState == null) { if (liveState == null) hole = null }
    DisposableEffect(Unit) { onDispose { latestLive?.onFrame?.invoke(null) } }
    val ground = DtvChrome.ScreenBg
    val radius = GlzLooks.palette.cardRadius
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
        Box(Modifier.fillMaxWidth().background(GlzLooks.palette.bar)) { topBar() }
        Row(
            Modifier.weight(1f).fillMaxWidth().padding(start = pad, end = pad, top = 12.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            DayColumn("Now", formatDtvCompactTime(now), extra = { if (liveState != null) LivePlayingChips(liveState) }) {
                if (main != null) NowCard(
                    main, guide, sportsGames, now, liveState,
                    onHole = { hole = it; latestLive?.onFrame?.invoke(it) },
                    onClick = { if (liveState != null) liveState.onExpand() else onWatchChannel(main) },
                    modifier = Modifier.weight(3f).fillMaxWidth().focusRequester(firstFocus)
                )
                list.filter { it.id != main?.id }.take(2).forEach { ch ->
                    val prog = remember(ch.id, guide, now) { guide.nowProgrammeForChannel(ch, now) }
                    val title = remember(ch.id, guide, sportsGames, now) { SportsChannelMatcher.resolveChannelShowTitle(ch, guide, sportsGames, now) }
                    DayRow(
                        listedTitle(title, prog, ch), prog?.let { "${ch.name}, until ${formatDtvCompactTime(it.endMillis)}" } ?: ch.name,
                        prog?.let { showKind(it, ch) } ?: ShowKind.Shows, false
                    ) { onWatchChannel(ch) }
                }
            }
            DayColumn("Next", "from ${formatDtvCompactTime(nextFrom)}") { LaterRows(next, 5, reminderIds, onToggleReminder) }
            val isTonight = remember(tonight, now) {
                val c = Calendar.getInstance(zone)
                c.timeInMillis = now; val today = c.get(Calendar.DAY_OF_YEAR)
                c.timeInMillis = tonight; today == c.get(Calendar.DAY_OF_YEAR)
            }
            DayColumn(if (isTonight) "Tonight" else "Later", "from ${formatDtvCompactTime(tonight)}") {
                LaterRows(evening, tonightRows, reminderIds, onToggleReminder)
                if (weather != null || travel != null) Row(Modifier.weight(2f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    if (weather != null) {
                        val today = weather.forecast.firstOrNull()
                        FactCard(
                            resolveDtvWeatherVisual(weather.weatherCode, com.glztv.app.ui.components.isLocalNight()).first,
                            today?.let { "${it.low}° low" } ?: "${weather.temperature}°", weatherConditionLabel(today?.weatherCode ?: weather.weatherCode),
                            GlzLooks.palette.accent, GlzLooks.palette.onAccent, Modifier.weight(1f).fillMaxHeight(), onOpenWeather
                        )
                    }
                    if (travel != null) FactCard(
                        Icons.Default.DirectionsCar, "${travel.minutes} min", travel.route.ifBlank { travel.summary },
                        GlzLooks.palette.gold, GlzLooks.palette.onGold, Modifier.weight(1f).fillMaxHeight(), null
                    )
                }
                if (hasWifi) WifiRow(onOpenProfile)
            }
        }
        bottomBar()
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.DayColumn(title: String, sub: String, extra: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth().height(29.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = DtvChrome.PrimaryText, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(sub, color = DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f).padding(start = 8.dp, top = 3.dp))
            extra()
        }
        content()
    }
}

@Composable
private fun ColumnScope.LaterRows(shows: List<ComingUp>, rows: Int, reminderIds: Set<String>, onToggleReminder: (Channel, Programme) -> Unit) {
    shows.forEach { (ch, prog) ->
        val reminded = GlzHubManager.reminderId(GlzHubManager.canonicalChannelKey(ch.id.ifBlank { ch.name }), prog.startMillis) in reminderIds
        DayRow(prog.title, "${formatDtvCompactTime(prog.startMillis)}, ${ch.name}", showKind(prog, ch), reminded) { onToggleReminder(ch, prog) }
    }
    if (shows.isEmpty()) Text("Nothing in the guide yet", color = DtvChrome.SecondaryText, fontSize = 15.sp, modifier = Modifier.weight(rows.toFloat()))
    else if (shows.size < rows) Spacer(Modifier.weight((rows - shows.size).toFloat()))
}

@Composable
private fun ColumnScope.DayRow(title: String, sub: String, kind: ShowKind, reminded: Boolean, onClick: () -> Unit) {
    val palette = GlzLooks.palette
    var focused by remember { mutableStateOf(false) }
    Row(
        Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(palette.radius))
            .background(if (focused) palette.accent else palette.surfaceLater)
            .tvPressable({ focused = it }, onClick).padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.size(width = 8.dp, height = 30.dp).clip(RoundedCornerShape(2.dp)).background(if (focused) palette.onAccent else kind.color))
        Column(Modifier.weight(1f)) {
            Text(title, color = if (focused) palette.onAccent else palette.primaryText, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (reminded) "$sub, reminder set" else sub, color = if (focused) palette.onAccent.copy(alpha = 0.85f) else palette.secondaryText,
                fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (reminded) Icon(Icons.Default.NotificationsActive, null, tint = if (focused) palette.onAccent else palette.gold, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun NowCard(
    channel: Channel, guide: EpgGuide, games: List<SportsGame>, now: Long, liveState: HomeLiveState?,
    onHole: (Rect?) -> Unit, onClick: () -> Unit, modifier: Modifier
) {
    val radius = GlzLooks.palette.cardRadius
    var focused by remember { mutableStateOf(false) }
    val prog = remember(channel.id, guide, now) { guide.nowProgrammeForChannel(channel, now) }
    val title = remember(channel.id, guide, games, now) { SportsChannelMatcher.resolveChannelShowTitle(channel, guide, games, now) }
    val game = remember(channel.id, guide, games, now) { SportsChannelMatcher.findMatchingGameForChannel(channel, guide, games, now) }
    val shade = DtvOnVideo.ScreenBg
    Box(
        modifier.focusRing(focused, radius).clip(RoundedCornerShape(radius))
            .onGloballyPositioned { if (liveState != null) onHole(Rect(it.positionInRoot(), Size(it.size.width.toFloat(), it.size.height.toFloat()))) }
            .tvPressable({ focused = it }, onClick)
    ) {
        if (liveState == null) ShowArt(channel, prog?.iconUrl, guide, Modifier.fillMaxSize(), game = game, logoAlignment = androidx.compose.ui.BiasAlignment(0f, -0.4f))
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to shade.copy(alpha = 0.80f), 1f to shade.copy(alpha = 0.95f)))
                .padding(start = 14.dp, end = 14.dp, top = 40.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (game?.isLive == true || prog?.isLive == true) LookTag("Live", DtvOnVideo.LiveRed, fontSize = 12.sp)
                Text(listOf(channel.name, channel.number).filter(String::isNotBlank).joinToString(", "), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(listedTitle(title, prog, channel), color = Color.White, fontSize = 23.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (prog != null) LookProgress((now - prog.startMillis).toFloat() / (prog.endMillis - prog.startMillis).coerceAtLeast(1L), Modifier.fillMaxWidth(), onVideo = true)
        }
    }
}

@Composable
private fun FactCard(icon: ImageVector, title: String, sub: String, fill: Color, text: Color, modifier: Modifier, onClick: (() -> Unit)?) {
    val radius = GlzLooks.palette.cardRadius
    var focused by remember { mutableStateOf(false) }
    Column(
        // The card has the focus color itself, so its ring is the color of the text around it.
        modifier.then(if (focused) Modifier.border(3.dp, DtvChrome.PrimaryText, RoundedCornerShape(radius)) else Modifier)
            .clip(RoundedCornerShape(radius)).background(fill)
            .then(if (onClick != null) Modifier.tvPressable({ focused = it }, onClick) else Modifier).padding(horizontal = 13.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(icon, null, tint = text, modifier = Modifier.size(24.dp))
        Column {
            Text(title, color = text, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(sub, color = text, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun ColumnScope.WifiRow(onClick: () -> Unit) {
    val palette = GlzLooks.palette
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(palette.radius)
    Row(
        Modifier.weight(1f).fillMaxWidth().clip(shape).background(if (focused) palette.accent else Color.Transparent)
            .border(1.5.dp, if (focused) palette.accent else palette.surfaceFocus, shape).tvPressable({ focused = it }, onClick).padding(horizontal = 13.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Default.Wifi, null, tint = if (focused) palette.onAccent else palette.gold, modifier = Modifier.size(22.dp))
        Column {
            Text("Guest Wi-Fi", color = if (focused) palette.onAccent else palette.primaryText, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text("Open for the password", color = if (focused) palette.onAccent else palette.secondaryText, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1)
        }
    }
}
