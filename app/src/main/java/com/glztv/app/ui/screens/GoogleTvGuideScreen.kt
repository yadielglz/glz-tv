package com.glztv.app.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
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
import com.glztv.app.ui.components.ChannelMark
import com.glztv.app.ui.components.FocusWhenOpen
import com.glztv.app.ui.components.LookChip
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.components.LookTag
import com.glztv.app.ui.components.ShowArt
import com.glztv.app.ui.components.ShowKind
import com.glztv.app.ui.components.listedTitle
import com.glztv.app.ui.components.showKind
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLayout
import com.glztv.app.ui.theme.GlzLayouts
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.GlzTimeZoneSync
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.formatDtvCompactTime
import com.glztv.app.ui.theme.sentenceCase
import kotlinx.coroutines.delay
import java.util.Locale

internal fun normalizeEpgQualityBadge(quality: String): String? {
    val q = quality.trim().uppercase(Locale.ROOT)
    if (q.isEmpty()) return null
    return when {
        q.contains("4K") || q.contains("UHD") || q.contains("2160") -> "4K"
        q.contains("HD") || q.contains("1080") || q.contains("720") -> "HD"
        q.contains("SD") -> "SD"
        q.length <= 4 -> q
        else -> null
    }
}

internal fun guideCategoryLabel(category: String): String = if (category == "ALL") "All channels" else category.sentenceCase()

/**
 * TV guide: the focused show's picture (or the live channel, when it's the one selected) fades into the
 * ground at the top right, with its details beside it, above a half-hour grid of plain rounded blocks.
 */
@Composable
fun GoogleTvGuideScreen(
    channels: List<Channel>,
    guide: EpgGuide,
    sportsGames: List<com.glztv.app.data.SportsGame> = emptyList(),
    activeTunedChannel: Channel?,
    favorites: Set<String>,
    onToggleFavorite: (String) -> Unit,
    onWatchChannel: (Channel) -> Unit,
    reminders: List<GlzHubManager.ProgramReminder> = emptyList(),
    onToggleReminder: ((Channel, Programme) -> Unit)? = null,
    topBar: (@Composable () -> Unit)? = null,
    /** Tide only: the channel that plays shows through at the left. */
    liveBehind: Channel? = null,
    /** Malecon only: the menu along the bottom. */
    places: List<HomePlace> = emptyList(),
    modifier: Modifier = Modifier
) {
    val layout = GlzLayouts.current
    val tide = layout == GlzLayout.Tide
    val colorGuide = layout.hasColorGuide
    // Coqui opens on a list of what's on and what's next; the half hours are one chip away.
    var fullSchedule by remember { mutableStateOf(false) }
    val onNowList = layout == GlzLayout.Coqui && !fullSchedule
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var categoriesExpanded by remember { mutableStateOf(false) }
    var focusedChannel by remember { mutableStateOf(activeTunedChannel ?: channels.firstOrNull()) }
    var focusedProgramme by remember { mutableStateOf<Programme?>(null) }
    val reminderIds = remember(reminders) { reminders.map { it.id }.toSet() }

    // Focus lands on the channel that's playing (not the first row) when coming back from the player.
    val topChannelFocusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }

    val validLiveEvents = remember(channels, guide, sportsGames, now) {
        com.glztv.app.data.SportsChannelMatcher.filterValidLiveEvents(channels, guide, sportsGames, now)
    }
    val validLiveEventKeys = remember(validLiveEvents) {
        validLiveEvents.map { "${it.id}|${it.streamUrl}" }.toSet()
    }
    val hasLiveEvents = validLiveEvents.isNotEmpty()
    val categories = remember(channels, hasLiveEvents) {
        val groups = channels.mapNotNull { it.group.takeIf(String::isNotBlank) }.distinct().filterNot { grp ->
            val u = grp.uppercase()
            (u.contains("EVENT") || u.contains("PPV")) && !hasLiveEvents
        }
        buildList {
            add("ALL")
            add("FAVORITES")
            if (hasLiveEvents) add("LIVE EVENTS")
            add("RECENT")
            addAll(groups.filterNot { it.equals("LIVE EVENTS", ignoreCase = true) || it.equals("ALL", ignoreCase = true) })
        }
    }

    val filteredChannels = remember(channels, selectedCategory, favorites, validLiveEvents, validLiveEventKeys) {
        val cleanChannels = channels.filter { ch ->
            !ch.isLiveEvent() || "${ch.id}|${ch.streamUrl}" in validLiveEventKeys
        }
        when (selectedCategory) {
            "ALL" -> cleanChannels
            "FAVORITES" -> cleanChannels.filter { it.id in favorites }
            "LIVE EVENTS" -> validLiveEvents
            "RECENT" -> cleanChannels.take(15)
            else -> cleanChannels.filter { it.group.equals(selectedCategory, ignoreCase = true) }
        }
    }

    val tunedRowIndex = remember(filteredChannels, activeTunedChannel?.id, activeTunedChannel?.streamUrl) {
        val tuned = activeTunedChannel ?: return@remember 0
        filteredChannels.indexOfFirst { it.id == tuned.id && it.streamUrl == tuned.streamUrl }
            .takeIf { it >= 0 }
            ?: filteredChannels.indexOfFirst { it.id == tuned.id }.coerceAtLeast(0)
    }
    LaunchedEffect(Unit) {
        // Scroll so the tuned channel sits a couple of rows from the top, then focus its current show.
        if (tunedRowIndex > 0) runCatching { listState.scrollToItem((tunedRowIndex - 2).coerceAtLeast(0)) }
    }
    FocusWhenOpen(topChannelFocusRequester, key = layout, waitMillis = 160L)

    LaunchedEffect(filteredChannels) {
        if (focusedChannel != null && focusedChannel !in filteredChannels) {
            focusedChannel = filteredChannels.firstOrNull()
            focusedProgramme = null
        }
    }

    val favoritesKey = Modifier.onPreviewKeyEvent { keyEvent ->
        if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU) {
            selectedCategory = if (selectedCategory == "FAVORITES") "ALL" else "FAVORITES"
            true
        } else false
    }
    if (layout == GlzLayout.Malecon) {
        MaleconGuide(
            filteredChannels, categories, selectedCategory, { selectedCategory = it }, guide, sportsGames, now, activeTunedChannel, favorites, onToggleFavorite,
            reminderIds, onWatchChannel, onToggleReminder, listState, tunedRowIndex, topChannelFocusRequester, places, modifier.then(favoritesKey)
        )
        return
    }
    if (layout == GlzLayout.Paseo) {
        PaseoGuide(
            filteredChannels, categories, selectedCategory, { selectedCategory = it }, guide, sportsGames, now, favorites, onToggleFavorite,
            reminderIds, onWatchChannel, onToggleReminder, tunedRowIndex, topChannelFocusRequester, modifier.then(favoritesKey)
        )
        return
    }

    val displayChannel = focusedChannel ?: activeTunedChannel ?: filteredChannels.firstOrNull()
    val viewport = LocalTvViewport.current
    val horizontalPad = viewport.safeHorizontal.coerceAtLeast(24.dp)
    val categoryFocus = remember { FocusRequester() }

    val halfHour = 30 * 60 * 1000L
    val visibleSlots = if (tide) 3 else if (viewport.widthDp >= 1180.dp) 5 else 4
    val lastListing = remember(channels, guide) { channels.take(40).maxOfOrNull { guide.forChannel(it).lastOrNull()?.endMillis ?: 0L } ?: 0L }
    val days = if (colorGuide) guideDays(now, lastListing, GlzTimeZoneSync.activeTimeZone()) else emptyList()
    val maxOffsetSlots = maxOf(12, (days.size - 1) * SLOTS_PER_DAY + 12)
    var timelineOffsetSlots by remember { mutableStateOf(0) }
    LaunchedEffect(onNowList) { if (onNowList) { timelineOffsetSlots = 0; focusedProgramme = null } }
    val baseTimelineStart = now - (now % halfHour)
    val timelineStart = baseTimelineStart + timelineOffsetSlots * halfHour
    val timelineEnd = timelineStart + visibleSlots * halfHour
    val channelColumnWidth = when (layout) {
        GlzLayout.Caribe -> viewport.guideChannelColWidth.coerceAtLeast(188.dp)
        GlzLayout.Ceiba -> 150.dp
        else -> 172.dp
    }

    val nowOnDisplay = displayChannel?.let { ch -> remember(ch.id, guide, now) { guide.nowProgrammeForChannel(ch, now) } }
    val shownProg = focusedProgramme ?: nowOnDisplay
    val shownIsNow = shownProg == null || now in shownProg.startMillis..shownProg.endMillis
    val shownGame = displayChannel?.let { ch ->
        remember(ch.id, guide, sportsGames, now) { SportsChannelMatcher.findMatchingGameForChannel(ch, guide, sportsGames, now) }
    }.takeIf { shownIsNow }
    val ground = DtvChrome.ScreenBg

    Box(
        modifier
            .fillMaxSize()
            .then(if (tide && liveBehind != null) Modifier else Modifier.background(ground))
            .then(favoritesKey)
    ) {
        // Picture, then the ground fading over it from the left and from below.
        if (displayChannel != null && !colorGuide && !(tide && liveBehind != null)) {
            key(displayChannel.id, shownProg?.iconUrl) {
                ShowArt(
                    displayChannel, shownProg?.iconUrl, guide,
                    if (tide) Modifier.fillMaxWidth(TIDE_PICTURE).fillMaxHeight() else Modifier.align(Alignment.TopEnd).fillMaxWidth(0.62f).height(290.dp),
                    game = shownGame, logoFraction = 0.30f, logoAlignment = Alignment.TopCenter.let { androidx.compose.ui.BiasAlignment(0.35f, -0.35f) }
                )
            }
        }
        if (tide) {
            val strong = if (GlzLooks.palette.isLight) 0.94f else 0.80f
            Box(
                Modifier.fillMaxWidth(TIDE_PICTURE).fillMaxHeight().background(
                    Brush.verticalGradient(
                        0f to ground.copy(alpha = strong), 0.11f to ground.copy(alpha = strong - 0.1f), 0.24f to ground.copy(alpha = 0f),
                        0.42f to ground.copy(alpha = 0f), 0.62f to ground.copy(alpha = strong), 0.80f to ground.copy(alpha = 0.95f), 1f to ground
                    )
                )
            )
            Box(Modifier.align(Alignment.TopEnd).fillMaxWidth(1f - TIDE_PICTURE).fillMaxHeight().background(ground))
        } else if (!colorGuide) BoxWithConstraints(Modifier.fillMaxSize()) {
            val h = maxHeight
            val topShade = if (GlzLooks.palette.isLight) 0.88f else 0.55f // dark icons need more under them
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(0.38f to ground, 0.62f to ground.copy(alpha = 0.55f), 0.85f to ground.copy(alpha = 0.18f))
                )
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to ground.copy(alpha = topShade), 52.dp / h to ground.copy(alpha = if (GlzLooks.palette.isLight) topShade else 0.216f), 70.dp / h to ground.copy(alpha = 0.10f),
                        120.dp / h to ground.copy(alpha = 0.10f), 236.dp / h to ground, 1f to ground
                    )
                )
            )
        }

        // At the side menu and beside Tide's picture the grid needs less room at its left.
        val gridStart = if (tide || layout.hasSideMenu) 21.dp else horizontalPad
        val details: @Composable () -> Unit = {
            // Details of whatever is focused
            Column(
                if (tide) Modifier.fillMaxWidth().padding(start = horizontalPad, end = 14.dp, bottom = 20.dp)
                else Modifier.fillMaxWidth(0.66f).height(if (viewport.isCompactHeight) 104.dp else 116.dp).padding(start = horizontalPad, top = 6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (displayChannel != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (shownProg?.isLive == true || shownGame?.isLive == true) LookTag("Live")
                        else if (shownProg?.isNew == true) LookTag("New", DtvChrome.Gold, DtvChrome.OnGold)
                        Text(
                            displayChannel.name + (shownProg?.let { ", ${formatDtvCompactTime(it.startMillis)} to ${formatDtvCompactTime(it.endMillis)}" } ?: ""),
                            color = DtvChrome.PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                        )
                        normalizeEpgQualityBadge(shownProg?.quality.orEmpty())?.takeIf { it == "4K" }?.let { LookTag(it, GlzLooks.palette.surface) }
                        val isFav = displayChannel.id in favorites
                        LookChip(
                            null, { onToggleFavorite(displayChannel.id) }, height = 26.dp, selected = isFav,
                            icon = if (isFav) Icons.Default.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (isFav) "Remove from favorites" else "Add to favorites"
                        )
                        if (shownProg != null && shownProg.startMillis > now && onToggleReminder != null) {
                            val set = GlzHubManager.reminderId(
                                GlzHubManager.canonicalChannelKey(displayChannel.id.ifBlank { displayChannel.name }), shownProg.startMillis
                            ) in reminderIds
                            LookChip(
                                if (set) "Reminder set" else "Remind me", { onToggleReminder(displayChannel, shownProg) }, height = 26.dp,
                                fontSize = 12.sp, selected = set,
                                icon = if (set) Icons.Default.NotificationsActive else Icons.Outlined.Notifications
                            )
                        }
                    }
                    val title = if (shownIsNow) SportsChannelMatcher.resolveChannelShowTitle(displayChannel, guide, sportsGames, now)
                    else shownProg?.title.orEmpty()
                    Text(
                        title.ifBlank { displayChannel.name }, color = DtvChrome.PrimaryText, fontSize = if (tide) 27.sp else 32.sp, lineHeight = if (tide) 31.sp else 37.sp,
                        fontWeight = FontWeight.Bold, maxLines = if (tide) 2 else 1, overflow = TextOverflow.Ellipsis
                    )
                    val detail = homeScoreLine(shownGame) ?: shownProg?.description?.takeIf { it.isNotBlank() } ?: shownProg?.category.orEmpty()
                    if (detail.isNotBlank()) Text(
                        detail, color = DtvChrome.PrimaryText, fontSize = 14.sp, lineHeight = 18.sp, maxLines = if (tide) 3 else 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(if (tide) 1f else 0.86f)
                    )
                    if (tide && liveBehind != null && liveBehind.id != displayChannel.id) Text(
                        "Still playing: ${guide.nowProgrammeForChannel(liveBehind, now)?.title ?: liveBehind.name}",
                        color = DtvChrome.ElectricBlueSoft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        val categoryRow: @Composable ColumnScope.() -> Unit = {
            AnimatedVisibility(categoriesExpanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                LazyRow(
                    contentPadding = PaddingValues(start = gridStart, end = horizontalPad, top = 5.dp, bottom = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(categories, key = { "cat-$it" }) { cat ->
                        LookChip(guideCategoryLabel(cat), {
                            runCatching { categoryFocus.requestFocus() }
                            selectedCategory = cat
                            categoriesExpanded = false
                        }, selected = cat.equals(selectedCategory, true), height = 32.dp, fontSize = 14.sp)
                    }
                }
            }
        }
        val grid: @Composable () -> Unit = {
            BoxWithConstraints(Modifier.fillMaxSize().padding(start = gridStart, end = horizontalPad)) {
                val timelineWidth = (maxWidth - channelColumnWidth).coerceAtLeast(240.dp)
                val slotWidth = timelineWidth / visibleSlots
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.width(channelColumnWidth).padding(end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (layout != GlzLayout.Coqui) LookChip(
                                guideCategoryLabel(selectedCategory), { categoriesExpanded = !categoriesExpanded },
                                Modifier.weight(1f, fill = false).focusRequester(categoryFocus), height = 28.dp
                            )
                            if (timelineOffsetSlots > 0) LookChip("‹", { timelineOffsetSlots = (timelineOffsetSlots - 2).coerceAtLeast(0) },
                                height = 28.dp, contentDescription = "Earlier")
                            if (timelineOffsetSlots < maxOffsetSlots) LookChip("›", { timelineOffsetSlots = (timelineOffsetSlots + 2).coerceAtMost(maxOffsetSlots) },
                                height = 28.dp, contentDescription = "Later")
                        }
                        for (slot in 0 until visibleSlots) Text(
                            formatDtvCompactTime(timelineStart + slot * halfHour),
                            color = DtvChrome.PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                            modifier = Modifier.width(slotWidth).padding(start = 13.dp)
                        )
                    }
                    if (filteredChannels.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            if (selectedCategory == "FAVORITES") "No favorites yet. Pick a channel, then the star above." else "No channels here right now.",
                            color = DtvChrome.SecondaryText, fontSize = 16.sp
                        )
                    } else LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 14.dp)) {
                        itemsIndexed(filteredChannels, key = { index, ch -> "epg-$index-${ch.id}" }) { index, ch ->
                            val rowProgs = remember(ch.id, guide, timelineStart, timelineEnd) {
                                guide.forChannel(ch).filter { it.endMillis > timelineStart && it.startMillis < timelineEnd }
                            }
                            GuideRow(
                                channel = ch,
                                programmes = rowProgs,
                                isTuned = ch.id == activeTunedChannel?.id,
                                isFavorite = ch.id in favorites,
                                now = now,
                                timelineStart = timelineStart,
                                timelineEnd = timelineEnd,
                                channelColumnWidth = channelColumnWidth,
                                timelineWidth = timelineWidth,
                                reminderIds = reminderIds,
                                firstCellFocusRequester = if (index == tunedRowIndex) topChannelFocusRequester else null,
                                logoGuide = guide,
                                onFocusCell = { prog ->
                                    focusedChannel = ch
                                    focusedProgramme = prog
                                },
                                onWatch = { onWatchChannel(ch) },
                                onToggleReminder = onToggleReminder?.let { cb -> { prog -> cb(ch, prog) } }
                            )
                        }
                    }
                }
            }
        }

        Column(Modifier.fillMaxSize()) {
            if (layout == GlzLayout.Flamboyan) Box(Modifier.fillMaxWidth().background(GlzLooks.palette.bar)) { topBar?.invoke() } else topBar?.invoke()
            if (tide) Row(Modifier.weight(1f).fillMaxWidth()) {
                Box(Modifier.fillMaxWidth(TIDE_PICTURE).fillMaxHeight(), contentAlignment = Alignment.BottomStart) { details() }
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    categoryRow()
                    Box(Modifier.weight(1f)) { grid() }
                }
            } else {
                if (colorGuide) Row(
                    Modifier.fillMaxWidth().padding(start = gridStart, end = horizontalPad, top = 10.dp).height(32.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (layout == GlzLayout.Coqui) {
                        LookChip("On now", { fullSchedule = false }, selected = onNowList, height = 30.dp, fontSize = 14.sp)
                        LookChip("Full schedule", { fullSchedule = true }, selected = !onNowList, height = 30.dp, fontSize = 14.sp)
                        LookChip(
                            guideCategoryLabel(selectedCategory), { categoriesExpanded = !categoriesExpanded },
                            Modifier.focusRequester(categoryFocus), height = 30.dp, fontSize = 14.sp, icon = Icons.Outlined.FilterList
                        )
                    }
                    if (!onNowList) days.forEachIndexed { i, day ->
                        LookChip(day, { timelineOffsetSlots = i * SLOTS_PER_DAY }, selected = timelineOffsetSlots / SLOTS_PER_DAY == i, height = 30.dp, fontSize = 14.sp)
                    }
                    if (displayChannel != null) {
                        val isFav = displayChannel.id in favorites
                        LookChip(
                            null, { onToggleFavorite(displayChannel.id) }, height = 30.dp, selected = isFav,
                            icon = if (isFav) Icons.Default.Star else Icons.Outlined.StarOutline,
                            contentDescription = if (isFav) "Remove from favorites" else "Add to favorites"
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    // Coqui has two more chips in this row, so its schedule goes without the names of the colors.
                    if (layout != GlzLayout.Coqui) ShowKind.values().forEach { kind ->
                        Box(Modifier.padding(start = 5.dp).size(width = 8.dp, height = 15.dp).clip(RoundedCornerShape(2.dp)).background(kind.color))
                        Text(kind.label, color = DtvChrome.PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                } else details()
                categoryRow()
                Box(Modifier.weight(1f)) {
                    if (!onNowList) grid() else OnNowList(
                        filteredChannels, guide, sportsGames, now, activeTunedChannel?.id, favorites, listState, tunedRowIndex, topChannelFocusRequester,
                        Modifier.padding(start = gridStart, end = horizontalPad),
                        onFocus = { focusedChannel = it; focusedProgramme = null }, onWatch = onWatchChannel
                    )
                }
            }
        }
    }
}

/** Coqui's guide: one line per channel with its number, what's on and what's next. */
@Composable
private fun OnNowList(
    channels: List<Channel>, guide: EpgGuide, games: List<com.glztv.app.data.SportsGame>, now: Long, tunedId: String?, favorites: Set<String>,
    state: androidx.compose.foundation.lazy.LazyListState, firstRow: Int, firstFocus: FocusRequester, modifier: Modifier,
    onFocus: (Channel) -> Unit, onWatch: (Channel) -> Unit
) {
    val palette = GlzLooks.palette
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().height(27.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            @Composable
            fun Head(text: String, width: Modifier) = Text(text, color = palette.secondaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = width)
            Head("Number", Modifier.width(78.dp)); Head("Channel", Modifier.width(150.dp)); Head("On now", Modifier.weight(1f)); Head("Next", Modifier.width(200.dp))
        }
        if (channels.isEmpty()) Text("No channels here right now.", color = palette.secondaryText, fontSize = 16.sp, modifier = Modifier.padding(16.dp))
        LazyColumn(state = state, modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(bottom = 14.dp)) {
            itemsIndexed(channels, key = { index, ch -> "now-$index-${ch.id}" }) { index, ch ->
                var focused by remember { mutableStateOf(false) }
                val prog = remember(ch.id, guide, now) { guide.nowProgrammeForChannel(ch, now) }
                val next = remember(ch.id, guide, now) { guide.nextProgrammeForChannel(ch, prog?.let { it.endMillis - 1 } ?: now) }
                val title = remember(ch.id, guide, games, now) { SportsChannelMatcher.resolveChannelShowTitle(ch, guide, games, now) }
                val text = if (focused) palette.onAccent else palette.primaryText
                Row(
                    Modifier.fillMaxWidth().height(50.dp)
                        .then(if (index == firstRow) Modifier.focusRequester(firstFocus) else Modifier)
                        .clip(RoundedCornerShape(palette.cardRadius)).background(if (focused) palette.accent else palette.surface)
                        .tvPressable({ focused = it; if (it) onFocus(ch) }, { onWatch(ch) }).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ChannelNumber(ch, focused, Modifier.width(78.dp))
                    Row(Modifier.width(150.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            ch.name, color = if (ch.id == tunedId && !focused) palette.accentSoft else text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                        )
                        if (ch.id in favorites) Icon(Icons.Default.Star, "Favorite", tint = if (focused) text else palette.gold, modifier = Modifier.size(13.dp))
                    }
                    Column(Modifier.weight(1f).padding(end = 26.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(listedTitle(title, prog, ch), color = text, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (prog != null) com.glztv.app.ui.components.LookProgress(
                            (now - prog.startMillis).toFloat() / (prog.endMillis - prog.startMillis).coerceAtLeast(1L), Modifier.fillMaxWidth(), height = 4.dp, onLight = focused
                        )
                    }
                    Column(Modifier.width(200.dp)) {
                        if (next != null) {
                            Text(next.title, color = text, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(formatDtvCompactTime(next.startMillis), color = if (focused) palette.onAccent.copy(alpha = 0.85f) else palette.secondaryText, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

/** How much of the screen Tide's guide leaves to the picture. */
private const val TIDE_PICTURE = 0.34f
private const val SLOTS_PER_DAY = 48

/** "Today", "Mon 4", "Tue 5": the days the guide has listings for at this hour, four at most. */
internal fun guideDays(now: Long, lastListing: Long, zone: java.util.TimeZone): List<String> {
    val format = java.text.SimpleDateFormat("EEE d", Locale.US).apply { timeZone = zone }
    val day = 24 * 60 * 60_000L
    return listOf("Today") + (1..3).map { now + it * day }.filter { it < lastListing }.map { format.format(java.util.Date(it)) }
}

/** One block of a guide row; [programme] is null where the guide has no listing. */
internal data class GuideCell(val programme: Programme?, val startMillis: Long, val endMillis: Long)

/** Fills the window with blocks: listings clipped to it, and empty blocks for gaps of five minutes or more. */
internal fun guideCells(programmes: List<Programme>, start: Long, end: Long): List<GuideCell> = buildList {
    val slack = 5 * 60_000L
    var cursor = start
    for (p in programmes) {
        val from = maxOf(p.startMillis, cursor)
        val to = minOf(p.endMillis, end)
        if (to <= from) continue
        if (from - cursor >= slack) add(GuideCell(null, cursor, from))
        val cellStart = if (from - cursor >= slack) from else cursor
        add(GuideCell(p, cellStart, to))
        cursor = to
    }
    if (isEmpty() || end - cursor >= slack) add(GuideCell(null, cursor, end))
    else if (cursor < end) set(lastIndex, last().copy(endMillis = end))
}

@Composable
private fun GuideRow(
    channel: Channel,
    programmes: List<Programme>,
    isTuned: Boolean,
    isFavorite: Boolean,
    now: Long,
    timelineStart: Long,
    timelineEnd: Long,
    channelColumnWidth: Dp,
    timelineWidth: Dp,
    reminderIds: Set<String>,
    firstCellFocusRequester: FocusRequester?,
    logoGuide: EpgGuide,
    onFocusCell: (Programme?) -> Unit,
    onWatch: () -> Unit,
    onToggleReminder: ((Programme) -> Unit)?
) {
    val channelKey = remember(channel.id, channel.name) { GlzHubManager.canonicalChannelKey(channel.id.ifBlank { channel.name }) }
    val label = remember(channel.id, channel.name, channel.callSign) { epgDisplayLabel(channel) }
    val cells = remember(programmes, timelineStart, timelineEnd) { guideCells(programmes, timelineStart, timelineEnd) }
    val span = (timelineEnd - timelineStart).toFloat()
    Row(Modifier.fillMaxWidth().height(54.dp).padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        if (GlzLayouts.current == GlzLayout.Ceiba) Row(
            Modifier.width(channelColumnWidth).padding(end = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Box(
                Modifier.size(width = 46.dp, height = 34.dp).clip(RoundedCornerShape(6.dp)).background(GlzLooks.palette.logoFill).padding(4.dp),
                contentAlignment = Alignment.Center
            ) { ChannelMark(channel, logoGuide, Modifier.fillMaxSize(), textSize = 12.sp) }
            Text(
                channel.number.ifBlank { label }, color = if (isTuned) DtvChrome.ElectricBlueSoft else DtvChrome.PrimaryText, fontSize = 16.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
            )
            if (isFavorite) Icon(Icons.Default.Star, "Favorite", tint = DtvChrome.Gold, modifier = Modifier.size(12.dp))
        } else Column(Modifier.width(channelColumnWidth).padding(end = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    label, color = if (isTuned) DtvChrome.ElectricBlueSoft else DtvChrome.PrimaryText, fontSize = 15.sp, lineHeight = 18.sp,
                    fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (isFavorite) Icon(Icons.Default.Star, "Favorite", tint = DtvChrome.Gold, modifier = Modifier.size(13.dp))
            }
            Text(
                if (isTuned) listOf(channel.number, "watching").filter { it.isNotBlank() }.joinToString(", ") else channel.number,
                color = DtvChrome.SecondaryText, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1
            )
        }
        cells.forEachIndexed { i, cell ->
            val prog = cell.programme
            val isNow = now in cell.startMillis until cell.endMillis
            val upcoming = prog != null && prog.startMillis > now
            GuideBlock(
                title = prog?.title ?: if (programmes.isEmpty()) channel.eventTitle.ifBlank { channel.name } else "No listing",
                time = when {
                    prog == null -> ""
                    isNow -> "until ${formatDtvCompactTime(prog.endMillis)}"
                    else -> formatDtvCompactTime(prog.startMillis)
                },
                kind = prog?.takeIf { GlzLayouts.current.hasColorGuide }?.let { showKind(it, channel).color },
                isNow = isNow,
                isLive = prog?.isLive == true,
                isNew = prog?.isNew == true,
                isReminded = upcoming && prog != null && GlzHubManager.reminderId(channelKey, prog.startMillis) in reminderIds,
                progress = if (isNow && prog != null) (now - prog.startMillis).toFloat() / (prog.endMillis - prog.startMillis).coerceAtLeast(1L) else null,
                width = timelineWidth * ((cell.endMillis - cell.startMillis) / span),
                focusRequester = firstCellFocusRequester.takeIf { i == 0 },
                onFocus = { onFocusCell(prog) },
                onClick = { if (upcoming && prog != null && onToggleReminder != null) onToggleReminder(prog) else onWatch() }
            )
        }
    }
}

@Composable
private fun GuideBlock(
    title: String,
    time: String,
    /** Color for the kind of show, at the left edge; null in themes without it. */
    kind: Color?,
    isNow: Boolean,
    isLive: Boolean,
    isNew: Boolean,
    isReminded: Boolean,
    progress: Float?,
    width: Dp,
    focusRequester: FocusRequester?,
    onFocus: () -> Unit,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val palette = GlzLooks.palette
    val fg = if (focused) palette.onAccent else palette.primaryText
    val narrow = width < 64.dp
    Box(
        Modifier
            .width(width)
            .fillMaxHeight()
            .padding(end = 6.dp)
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .clip(RoundedCornerShape(palette.radius))
            .background(if (focused) palette.accent else if (isNow) palette.surface else palette.surfaceLater)
            .tvPressable({ f -> if (f && !focused) onFocus(); focused = f }, onClick)
    ) {
        if (kind != null) Box(Modifier.width(6.dp).fillMaxHeight().background(if (focused) palette.onAccent else kind))
        Column(
            Modifier.fillMaxSize().padding(start = if (narrow) (if (kind != null) 9.dp else 6.dp) else if (kind != null) 16.dp else 13.dp, end = if (narrow) 6.dp else 13.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isReminded) Icon(Icons.Default.NotificationsActive, "Reminder set", tint = if (focused) fg else palette.gold, modifier = Modifier.size(13.dp))
                Text(
                    title, color = fg, fontSize = 15.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (width >= 120.dp) {
                    if (isLive) LookTag("Live", fontSize = 10.sp)
                    else if (isNew) LookTag("New", palette.gold, DtvChrome.OnGold, 10.sp)
                }
            }
            if (time.isNotBlank() && width >= 78.dp) Text(
                time, color = if (focused) fg.copy(alpha = 0.78f) else palette.secondaryText, fontSize = 12.sp, lineHeight = 15.sp, maxLines = 1
            )
        }
        if (progress != null) LookProgress(progress, Modifier.align(Alignment.BottomStart).fillMaxWidth(), height = 2.dp, onLight = focused)
    }
}

private val ParenthesizedCallSignRegex = Regex(
    "[(\\[]([WKCX][A-Z]{2,3})(?:-(?:TV|DT|HD|CD|LD|LP))?[)\\]]",
    RegexOption.IGNORE_CASE
)
private val SuffixedCallSignRegex = Regex(
    "\\b([WKCX][A-Z]{2,3})-(?:TV|DT|HD|CD|LD|LP)\\b",
    RegexOption.IGNORE_CASE
)
private val IdCallSignRegex = Regex(
    "(?:^|[._-])([wkcx][a-z]{3})(?:[._-]|$)",
    RegexOption.IGNORE_CASE
)
private val CallSignExcludedWords = setOf(
    "WEST", "WILD", "WORD", "WORK", "WINE", "WALL", "WAVE", "WIDE", "WISE", "WING",
    "KIDS", "KING", "KISS", "KICK", "KEEP", "KNOW",
    "CINE", "CLUB", "CITY", "CAFE", "COOK", "COOL", "CARE", "CARS", "CASH", "CAST", "CORE", "CRIME", "CUBA",
    "CNN", "CBS", "CNBC", "XTRA", "XBOX"
)

/**
 * Extracts an explicit 3-4 letter broadcast call sign (e.g. WBAY, WCBS, KTTV, WAPA, WKAQ)
 * when present in the channel name or EPG/channel ID. Leaves cable, music, and event
 * channel names completely untouched when no explicit broadcast call sign exists.
 */
internal fun epgDisplayLabel(channel: Channel): String {
    if (channel.callSign.isNotBlank()) return channel.callSign.trim()
    val name = channel.name.trim()
    val padded = " $name "

    ParenthesizedCallSignRegex.find(padded)?.groupValues?.getOrNull(1)?.uppercase()?.let { code ->
        if (code !in CallSignExcludedWords) return code
    }
    SuffixedCallSignRegex.find(name)?.groupValues?.getOrNull(1)?.uppercase()?.let { code ->
        if (code !in CallSignExcludedWords) return code
    }
    // Check dot-delimited provider IDs such as "abc.wbay.green.bay.wi.us" or "cbs.wfrv.green.bay.wi.us"
    val idLower = channel.id.lowercase()
    if (idLower.endsWith(".us") || idLower.endsWith(".ca") || idLower.endsWith(".pr") || idLower.endsWith(".mx")) {
        IdCallSignRegex.findAll(channel.id).forEach { match ->
            val code = match.groupValues[1].uppercase()
            if (code !in CallSignExcludedWords) return code
        }
    }
    return name
}
