package com.glztv.app.ui.screens

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.GlzHubManager
import com.glztv.app.Programme
import com.glztv.app.data.SportsChannelMatcher
import com.glztv.app.data.SportsGame
import com.glztv.app.ui.components.LookChip
import com.glztv.app.ui.components.LookTag
import com.glztv.app.ui.components.ShowArt
import com.glztv.app.ui.components.listedTitle
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.GlzPalette
import com.glztv.app.ui.theme.GlzTimeZoneSync
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.formatDtvCompactTime

/*
 * What Home, the guide and the watching panel of the Malecon theme share: the same three hours of channels in rows, and
 * a menu of words along the bottom.
 */

internal const val MALECON_HALF_HOUR = 30 * 60_000L
internal const val MALECON_SLOTS = 6
internal const val MALECON_SPAN = MALECON_SLOTS * MALECON_HALF_HOUR
private val CHANNEL_COLUMN = 172.dp

/** Half hours over the rows, with [head] above the channel names. */
@Composable
internal fun MaleconTimes(start: Long, modifier: Modifier = Modifier, palette: GlzPalette = GlzLooks.palette, head: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.width(CHANNEL_COLUMN), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp), content = head)
        repeat(MALECON_SLOTS) {
            Text(
                formatDtvCompactTime(start + it * MALECON_HALF_HOUR), color = palette.secondaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, modifier = Modifier.weight(1f)
            )
        }
    }
}

/** One channel and its shows. OK on a show that is on watches it, on a later one sets a reminder. */
@Composable
internal fun MaleconRow(
    channel: Channel, guide: EpgGuide, start: Long, end: Long, now: Long, reminderIds: Set<String>, height: Dp,
    onFocused: (Programme?) -> Unit,
    onWatch: () -> Unit,
    onToggleReminder: ((Programme) -> Unit)?,
    modifier: Modifier = Modifier,
    firstFocus: FocusRequester? = null,
    tuned: Boolean = false,
    favorite: Boolean = false,
    palette: GlzPalette = GlzLooks.palette
) {
    val cells = remember(channel.id, guide, start, end) { guideCells(guide.forChannel(channel), start, end) }
    val channelKey = remember(channel.id, channel.name) { GlzHubManager.canonicalChannelKey(channel.id.ifBlank { channel.name }) }
    Row(modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.width(CHANNEL_COLUMN - 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (channel.number.isNotBlank()) Text(channel.number, color = if (tuned) palette.accentSoft else palette.primaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(
                channel.name, color = if (tuned) palette.accentSoft else palette.secondaryText, fontSize = 14.sp, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
            )
            if (favorite) Icon(Icons.Default.Star, "Favorite", tint = palette.gold, modifier = Modifier.size(13.dp))
        }
        cells.forEachIndexed { at, cell ->
            val show = cell.programme
            val later = show != null && show.startMillis > now
            TimeCell(
                title = show?.title?.ifBlank { null } ?: channel.eventTitle.takeIf { cells.size == 1 && it.isNotBlank() } ?: "No listing",
                reminded = later && show != null && GlzHubManager.reminderId(channelKey, show.startMillis) in reminderIds,
                palette = palette,
                onFocused = { onFocused(show) },
                onClick = { if (later && show != null && onToggleReminder != null) onToggleReminder(show) else onWatch() },
                modifier = Modifier.weight((cell.endMillis - cell.startMillis).toFloat()).fillMaxHeight()
                    .then(if (at == 0 && firstFocus != null) Modifier.focusRequester(firstFocus) else Modifier)
            )
        }
    }
}

@Composable
private fun TimeCell(title: String, reminded: Boolean, palette: GlzPalette, onFocused: () -> Unit, onClick: () -> Unit, modifier: Modifier) {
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

/** The menu along the bottom. Coming from above lands on its first entry, not on whichever is nearest. */
@Composable
internal fun MaleconMenu(places: List<HomePlace>, first: FocusRequester, active: String? = null) {
    val palette = GlzLooks.palette
    val pad = LocalTvViewport.current.safeHorizontal.coerceAtLeast(24.dp)
    LazyRow(
        Modifier.fillMaxWidth().height(46.dp).background(palette.bar)
            .focusProperties { onEnter = { runCatching { first.requestFocus() } } }.focusGroup(),
        contentPadding = PaddingValues(horizontal = pad - 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        itemsIndexed(places, key = { _, place -> place.label }) { index, place ->
            MaleconWord(place.label, palette, place.onOpen, if (index == 0) Modifier.focusRequester(first) else Modifier, marked = place.label == active)
        }
    }
}

@Composable
internal fun MaleconWord(label: String, palette: GlzPalette, onClick: () -> Unit, modifier: Modifier = Modifier, marked: Boolean = false, onFocus: () -> Unit = {}) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.height(34.dp).clip(RoundedCornerShape(palette.radius)).background(if (focused) palette.accent else Color.Transparent)
            .tvPressable({ if (it && !focused) onFocus(); focused = it }, onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = if (focused) palette.onAccent else if (marked) palette.accentSoft else palette.primaryText, fontSize = 15.sp,
            fontWeight = if (focused || marked) FontWeight.Bold else FontWeight.Medium, maxLines = 1
        )
    }
}

/** Malecon's guide: the same page as its Home, with every channel. */
@Composable
internal fun MaleconGuide(
    channels: List<Channel>, categories: List<String>, category: String, onCategory: (String) -> Unit,
    guide: EpgGuide, games: List<SportsGame>, now: Long, tuned: Channel?, favorites: Set<String>, onToggleFavorite: (String) -> Unit,
    reminderIds: Set<String>, onWatch: (Channel) -> Unit, onToggleReminder: ((Channel, Programme) -> Unit)?,
    listState: LazyListState, firstRow: Int, firstFocus: FocusRequester, places: List<HomePlace>, modifier: Modifier
) {
    val palette = GlzLooks.palette
    val ground = palette.ground
    val pad = LocalTvViewport.current.safeHorizontal.coerceAtLeast(24.dp)
    val menuFocus = remember { FocusRequester() }
    val chipFocus = remember { FocusRequester() }
    var focus by remember { mutableStateOf<Pair<Channel, Programme?>?>(null) }
    var slot by remember { mutableIntStateOf(0) }
    val lastListing = remember(channels, guide) { channels.take(40).maxOfOrNull { guide.forChannel(it).lastOrNull()?.endMillis ?: 0L } ?: 0L }
    val start = now - Math.floorMod(now, MALECON_HALF_HOUR) + slot * MALECON_HALF_HOUR
    val end = start + MALECON_SPAN

    val shown = focus?.first?.takeIf { it in channels } ?: channels.getOrNull(firstRow)
    val onNow = shown?.let { ch -> remember(ch.id, guide, now) { guide.nowProgrammeForChannel(ch, now) } }
    val prog = focus?.takeIf { it.first === shown }?.second ?: onNow
    val isNow = prog == null || now in prog.startMillis until prog.endMillis

    Box(modifier.fillMaxSize().background(ground)) {
        Box(Modifier.align(Alignment.TopEnd).size(302.dp, 170.dp)) {
            if (shown != null) key(shown.id, prog?.iconUrl) { ShowArt(shown, prog?.iconUrl, guide, Modifier.fillMaxSize(), logoFraction = 0.4f) }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to ground, 0.4f to ground.copy(alpha = 0f))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.7f to ground.copy(alpha = 0f), 1f to ground)))
        }
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth(0.68f).height(110.dp).padding(start = pad, top = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (shown != null) {
                    val game = remember(shown.id, guide, games, now) { SportsChannelMatcher.findMatchingGameForChannel(shown, guide, games, now) }.takeIf { isNow }
                    val title = if (isNow) listedTitle(remember(shown.id, guide, games, now) { SportsChannelMatcher.resolveChannelShowTitle(shown, guide, games, now) }, prog, shown) else prog?.title.orEmpty()
                    Row(Modifier.height(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (isNow && (game?.isLive == true || prog?.isLive == true)) LookTag("Live", fontSize = 13.sp)
                        Text(
                            listOf(shown.number, shown.name).filter(String::isNotBlank).joinToString("  "), color = palette.secondaryText, fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                        )
                        val isFavorite = shown.id in favorites
                        LookChip(
                            null, { onToggleFavorite(shown.id) }, height = 24.dp, selected = isFavorite,
                            icon = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites"
                        )
                    }
                    Text(title, color = palette.primaryText, fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val line = listOfNotNull(
                        prog?.let { if (isNow) "Until ${formatDtvCompactTime(it.endMillis)}" else "${formatDtvCompactTime(it.startMillis)} to ${formatDtvCompactTime(it.endMillis)}" },
                        homeScoreLine(game) ?: prog?.description?.takeIf(String::isNotBlank)
                    ).joinToString(". ")
                    if (line.isNotBlank()) Text(line, color = palette.secondaryText, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            LazyRow(
                Modifier.fillMaxWidth(0.7f)
                    // Up from the groups is the short way to the menu: the list is long.
                    .onPreviewKeyEvent { e ->
                        val up = e.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_UP && e.nativeKeyEvent.action == KeyEvent.ACTION_DOWN
                        if (up) runCatching { menuFocus.requestFocus() }
                        up
                    }
                    .focusProperties { onEnter = { runCatching { chipFocus.requestFocus() } } }.focusGroup(),
                contentPadding = PaddingValues(start = pad, end = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(categories, key = { it }) { cat ->
                    val selected = cat.equals(category, true)
                    LookChip(
                        if (cat == "ALL") "All" else guideCategoryLabel(cat), { onCategory(cat) }, if (selected) Modifier.focusRequester(chipFocus) else Modifier,
                        selected = selected, height = 30.dp, fontSize = 14.sp
                    )
                }
            }
            MaleconTimes(start, Modifier.padding(start = pad, end = pad, top = 6.dp, bottom = 4.dp).height(26.dp)) {
                val zone = GlzTimeZoneSync.activeTimeZone()
                Text(
                    remember(start / 3_600_000L, now / 3_600_000L, zone) { maleconDay(start, now, zone) }, color = palette.primaryText, fontSize = 14.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(end = 4.dp)
                )
                if (slot > 0) LookChip("‹", { slot = (slot - 2).coerceAtLeast(0) }, height = 26.dp, contentDescription = "Earlier")
                if (end < lastListing) LookChip("›", { slot += 2 }, height = 26.dp, contentDescription = "Later")
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(start = pad, end = pad, bottom = 8.dp)) {
                if (channels.isEmpty()) Text(
                    if (category == "FAVORITES") "No favorites yet. Pick a channel, then the star above." else "No channels here right now.",
                    color = palette.secondaryText, fontSize = 16.sp, modifier = Modifier.align(Alignment.Center)
                )
                val rows = ((maxHeight + 5.dp) / 38.dp).toInt().coerceAtLeast(1)
                val rowHeight = (maxHeight - 5.dp * (rows - 1)) / rows
                LazyColumn(Modifier.fillMaxSize(), state = listState, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    itemsIndexed(channels, key = { index, ch -> "epg-$index-${ch.id}" }) { index, ch ->
                        MaleconRow(
                            ch, guide, start, end, now, reminderIds, rowHeight,
                            onFocused = { focus = ch to it }, onWatch = { onWatch(ch) },
                            onToggleReminder = onToggleReminder?.let { toggle -> { toggle(ch, it) } },
                            firstFocus = firstFocus.takeIf { index == firstRow }, tuned = ch.id == tuned?.id, favorite = ch.id in favorites
                        )
                    }
                }
            }
            MaleconMenu(places, menuFocus, active = "All channels")
        }
    }
}

/** "Today", or "Mon 4" once the hours shown are another day's. */
internal fun maleconDay(start: Long, now: Long, zone: java.util.TimeZone): String {
    val day = java.text.SimpleDateFormat("EEE d", java.util.Locale.getDefault()).apply { timeZone = zone }
    return day.format(java.util.Date(start)).let { if (it == day.format(java.util.Date(now))) "Today" else it }
}
