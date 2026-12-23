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
import com.glztv.app.ui.components.LookChip
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.components.LookTag
import com.glztv.app.ui.components.ShowArt
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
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
    liveBackdropActive: Boolean = false,
    reminders: List<GlzHubManager.ProgramReminder> = emptyList(),
    onToggleReminder: ((Channel, Programme) -> Unit)? = null,
    topBar: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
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
        delay(140L)
        runCatching { topChannelFocusRequester.requestFocus() }
    }

    LaunchedEffect(filteredChannels) {
        if (focusedChannel != null && focusedChannel !in filteredChannels) {
            focusedChannel = filteredChannels.firstOrNull()
            focusedProgramme = null
        }
    }

    val displayChannel = focusedChannel ?: activeTunedChannel ?: filteredChannels.firstOrNull()
    val viewport = LocalTvViewport.current
    val horizontalPad = viewport.safeHorizontal.coerceAtLeast(24.dp)
    val categoryFocus = remember { FocusRequester() }

    val halfHour = 30 * 60 * 1000L
    val visibleSlots = if (viewport.widthDp >= 1180.dp) 5 else 4
    val maxOffsetSlots = 12
    var timelineOffsetSlots by remember { mutableStateOf(0) }
    val baseTimelineStart = now - (now % halfHour)
    val timelineStart = baseTimelineStart + timelineOffsetSlots * halfHour
    val timelineEnd = timelineStart + visibleSlots * halfHour
    val channelColumnWidth = viewport.guideChannelColWidth.coerceAtLeast(188.dp)

    val nowOnDisplay = displayChannel?.let { ch -> remember(ch.id, guide, now) { guide.nowProgrammeForChannel(ch, now) } }
    val shownProg = focusedProgramme ?: nowOnDisplay
    val shownIsNow = shownProg == null || now in shownProg.startMillis..shownProg.endMillis
    val shownGame = displayChannel?.let { ch ->
        remember(ch.id, guide, sportsGames, now) { SportsChannelMatcher.findMatchingGameForChannel(ch, guide, sportsGames, now) }
    }.takeIf { shownIsNow }
    val ground = DtvChrome.ScreenBg
    val showsLivePicture = liveBackdropActive && shownIsNow && displayChannel?.id == activeTunedChannel?.id

    Box(
        modifier
            .fillMaxSize()
            .then(if (liveBackdropActive) Modifier else Modifier.background(ground))
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                    keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU
                ) {
                    selectedCategory = if (selectedCategory == "FAVORITES") "ALL" else "FAVORITES"
                    true
                } else false
            }
    ) {
        // Picture, then the ground fading over it from the left and from below.
        if (!showsLivePicture && displayChannel != null) {
            key(displayChannel.id, shownProg?.iconUrl) {
                ShowArt(
                    displayChannel, shownProg?.iconUrl, guide,
                    Modifier.align(Alignment.TopEnd).fillMaxWidth(0.62f).height(290.dp),
                    game = shownGame, logoFraction = 0.30f, logoAlignment = Alignment.TopCenter.let { androidx.compose.ui.BiasAlignment(0.35f, -0.35f) }
                )
            }
        }
        BoxWithConstraints(Modifier.fillMaxSize()) {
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
        if (com.glztv.app.ui.components.LocalHolidayThemeEnabled.current) {
            com.glztv.app.ui.components.HolidaySnowfallOverlay(modifier = Modifier.fillMaxWidth().height(200.dp), flakeCount = 18)
        }

        Column(Modifier.fillMaxSize()) {
            topBar?.invoke()

            // Details of whatever is focused
            Column(
                Modifier.fillMaxWidth(0.66f).height(if (viewport.isCompactHeight) 104.dp else 116.dp).padding(start = horizontalPad, top = 6.dp),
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
                        title.ifBlank { displayChannel.name }, color = DtvChrome.PrimaryText, fontSize = 32.sp, lineHeight = 37.sp,
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    val detail = homeScoreLine(shownGame) ?: shownProg?.description?.takeIf { it.isNotBlank() } ?: shownProg?.category.orEmpty()
                    if (detail.isNotBlank()) Text(
                        detail, color = DtvChrome.PrimaryText, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(0.86f)
                    )
                }
            }

            AnimatedVisibility(categoriesExpanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 5.dp),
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

            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f).padding(horizontal = horizontalPad)) {
                val timelineWidth = (maxWidth - channelColumnWidth).coerceAtLeast(240.dp)
                val slotWidth = timelineWidth / visibleSlots
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier.width(channelColumnWidth).padding(end = 10.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            LookChip(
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
    }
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
    onFocusCell: (Programme?) -> Unit,
    onWatch: () -> Unit,
    onToggleReminder: ((Programme) -> Unit)?
) {
    val channelKey = remember(channel.id, channel.name) { GlzHubManager.canonicalChannelKey(channel.id.ifBlank { channel.name }) }
    val label = remember(channel.id, channel.name, channel.callSign) { epgDisplayLabel(channel) }
    val cells = remember(programmes, timelineStart, timelineEnd) { guideCells(programmes, timelineStart, timelineEnd) }
    val span = (timelineEnd - timelineStart).toFloat()
    Row(Modifier.fillMaxWidth().height(54.dp).padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(channelColumnWidth).padding(end = 10.dp)) {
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
        Column(
            Modifier.fillMaxSize().padding(horizontal = if (narrow) 6.dp else 13.dp),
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
