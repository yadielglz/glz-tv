package com.glztv.app.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.glztv.app.Channel
import com.glztv.app.EpgCategoryBucket
import com.glztv.app.EpgGuide
import com.glztv.app.GlzHubManager
import com.glztv.app.Programme
import com.glztv.app.R
import com.glztv.app.resolveEpgCategoryBucket
import com.glztv.app.ui.components.GoogleTvChannelLogo
import com.glztv.app.ui.components.resolveLiveEventSportDrawable
import com.glztv.app.ui.theme.BarlowCondensedFontFamily
import com.glztv.app.ui.theme.DtvBadge
import com.glztv.app.ui.theme.DtvBadgeStyle
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvProgressBar
import com.glztv.app.ui.theme.DtvSegmentedStripBar
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.formatDtvCompactTime
import kotlinx.coroutines.delay
import java.util.Locale

private data class EpgBucketStyle(
    val label: String,
    val accent: Color,
    val cellBg: Color,
    val liveCellBg: Color
)

private fun epgBucketStyle(bucket: EpgCategoryBucket): EpgBucketStyle = when (bucket) {
    EpgCategoryBucket.SPORTS -> EpgBucketStyle(
        label = "SPORTS",
        accent = Color(0xFF22C55E),
        cellBg = Color(0xFF0E1C16),
        liveCellBg = Color(0xFF13281F)
    )
    EpgCategoryBucket.MOVIES -> EpgBucketStyle(
        label = "MOVIES",
        accent = Color(0xFFA855F7),
        cellBg = Color(0xFF191224),
        liveCellBg = Color(0xFF221732)
    )
    EpgCategoryBucket.NEWS -> EpgBucketStyle(
        label = "NEWS",
        accent = Color(0xFF38BDF8),
        cellBg = Color(0xFF0D1924),
        liveCellBg = Color(0xFF122333)
    )
    EpgCategoryBucket.KIDS -> EpgBucketStyle(
        label = "KIDS",
        accent = Color(0xFFF59E0B),
        cellBg = Color(0xFF1F190E),
        liveCellBg = Color(0xFF2B2212)
    )
    EpgCategoryBucket.ENTERTAINMENT -> EpgBucketStyle(
        label = "ENTERTAINMENT",
        accent = Color(0xFFEC4899),
        cellBg = Color(0xFF1E121B),
        liveCellBg = Color(0xFF291725)
    )
    EpgCategoryBucket.GENERAL -> EpgBucketStyle(
        label = "GENERAL",
        accent = DtvChrome.ElectricBlue,
        cellBg = Color(0xFF0E1116),
        liveCellBg = Color(0xFF171C24)
    )
}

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

/**
 * Authentic DirecTV HD Live Program Guide.
 *
 * Features:
 * - Shared DirecTV HD Top Command Bar (`Guide` tab active).
 * - Optional translucent overlay mode (`liveBackdropActive`) floating smoothly over persistent live playback.
 * - Split-Top Program Info Banner with Programme Artwork (fallback to channel logo),
 *   category accent & LIVE/NEW/HD/4K badges, and Upcoming Show Reminders.
 * - Color-coded Rectangular 1dp-Bordered EPG Grid with Sticky Channel Column,
 *   Synchronized Time-Window Stepper, and Electric-Blue Vertical "NOW" Line.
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
    previewContent: (@Composable () -> Unit)? = null,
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

    val halfHour = 30 * 60 * 1000L
    val visibleSlots = if (viewport.widthDp >= 1180.dp) 5 else 4
    val maxOffsetSlots = 12
    var timelineOffsetSlots by remember { mutableStateOf(0) }
    val baseTimelineStart = now - (now % halfHour)
    val timelineStart = baseTimelineStart + timelineOffsetSlots * halfHour
    val timelineEnd = timelineStart + visibleSlots * halfHour
    val channelColumnWidth = viewport.guideChannelColWidth.coerceAtLeast(188.dp)

    val displayActiveProg = displayChannel?.let { ch ->
        focusedProgramme ?: remember(ch.id, guide, now) {
            guide.nowProgrammeForChannel(ch, now)
        }
    }
    val screenRootBg = if (liveBackdropActive) Color(0xB8070B14) else DtvChrome.ScreenBg
    val bannerBgBrush = if (liveBackdropActive) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to Color(0xCC0D131F),
                0.55f to Color(0xA6080D17),
                1.00f to Color(0x8A060A12)
            )
        )
    } else {
        DtvChrome.BannerGradient
    }
    val timelineHeaderBrush = if (liveBackdropActive) {
        Brush.verticalGradient(
            colorStops = arrayOf(
                0.00f to Color(0xC4161C28),
                1.00f to Color(0xB20D121B)
            )
        )
    } else {
        DtvChrome.StripGradient
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenRootBg)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
                    keyEvent.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_MENU
                ) {
                    selectedCategory = if (selectedCategory == "FAVORITES") "ALL" else "FAVORITES"
                    true
                } else false
            }
    ) {
        // 1. Shared DirecTV HD Top Command Bar
        topBar?.invoke()

        // 2. Classic DirecTV Split-Top Info Banner + Programme Artwork (or optional previewContent)
        val bannerHeight = if (viewport.isCompactHeight) 136.dp else 156.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(bannerHeight)
                .background(bannerBgBrush)
        ) {
            if (com.glztv.app.ui.components.LocalHolidayThemeEnabled.current) {
                com.glztv.app.ui.components.HolidaySnowfallOverlay(
                    modifier = Modifier.fillMaxSize(),
                    flakeCount = 18
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPad, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Selected Channel + Show Synopsis + Metadata Badges
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    if (displayChannel != null) {
                        val activeProg = displayActiveProg
                        val isFav = displayChannel.id in favorites
                        val bucket = remember(activeProg?.category, displayChannel.group) {
                            resolveEpgCategoryBucket(activeProg?.category.orEmpty(), displayChannel.group)
                        }
                        val bucketStyle = remember(bucket) { epgBucketStyle(bucket) }
                        val qualityBadge = remember(activeProg?.quality) {
                            normalizeEpgQualityBadge(activeProg?.quality.orEmpty())
                        }
                        val progProgress = activeProg?.let {
                            ((now - it.startMillis).toFloat() / (it.endMillis - it.startMillis).coerceAtLeast(1L))
                                .coerceIn(0f, 1f)
                        } ?: 0f

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                GoogleTvChannelLogo(
                                    channel = displayChannel,
                                    size = 30.dp,
                                    guide = guide,
                                    shape = RoundedCornerShape(3.dp)
                                )
                                Text(
                                    text = displayChannel.number.ifBlank { "LIVE" },
                                    color = DtvChrome.ElectricBlueSoft,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = displayChannel.name,
                                    color = DtvChrome.PrimaryText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (bucket != EpgCategoryBucket.GENERAL) {
                                    DtvBadge(
                                        text = bucketStyle.label,
                                        color = bucketStyle.accent,
                                        style = DtvBadgeStyle.Tint,
                                        height = 20.dp
                                    )
                                }
                                if (activeProg?.isLive == true) {
                                    DtvBadge(
                                        text = "LIVE",
                                        color = Color(0xFFDC2626),
                                        height = 20.dp
                                    )
                                }
                                if (activeProg?.isNew == true) {
                                    DtvBadge(
                                        text = "NEW",
                                        color = Color(0xFFFFB020),
                                        height = 20.dp
                                    )
                                }
                                if (qualityBadge != null) {
                                    DtvBadge(
                                        text = qualityBadge,
                                        color = if (qualityBadge == "4K") Color(0xFFA855F7) else Color(0xFF4A525E),
                                        style = if (qualityBadge == "4K") DtvBadgeStyle.Tint else DtvBadgeStyle.Outline,
                                        height = 20.dp
                                    )
                                }
                                DtvGuideFavPill(
                                    isFavorite = isFav,
                                    onClick = { onToggleFavorite(displayChannel.id) }
                                )
                                if (activeProg != null && activeProg.startMillis > now && onToggleReminder != null) {
                                    val chKey = GlzHubManager.canonicalChannelKey(displayChannel.id.ifBlank { displayChannel.name })
                                    val remId = GlzHubManager.reminderId(chKey, activeProg.startMillis)
                                    DtvGuideReminderPill(
                                        isReminded = remId in reminderIds,
                                        onClick = { onToggleReminder(displayChannel, activeProg) }
                                    )
                                }
                            }

                            val isViewingCurrentSlot = focusedProgramme == null ||
                                (focusedProgramme!!.startMillis <= now && focusedProgramme!!.endMillis >= now)
                            val enrichedCurrentTitle = remember(displayChannel, guide, sportsGames, now) {
                                com.glztv.app.data.SportsChannelMatcher.resolveChannelShowTitle(
                                    displayChannel, guide, sportsGames, now
                                )
                            }
                            val resolvedTitle = if (isViewingCurrentSlot) {
                                enrichedCurrentTitle
                            } else {
                                focusedProgramme?.title?.takeIf { it.isNotBlank() } ?: enrichedCurrentTitle
                            }
                            Text(
                                text = resolvedTitle,
                                color = Color.White,
                                fontSize = if (viewport.isCompactHeight) 18.sp else 21.sp,
                                fontWeight = FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            val timeRange = activeProg?.let {
                                "${formatDtvCompactTime(it.startMillis)} - ${formatDtvCompactTime(it.endMillis)}"
                            } ?: "Live Broadcast"
                            Text(
                                text = buildList {
                                    add(timeRange)
                                    activeProg?.category?.takeIf { it.isNotBlank() }?.let { add(it) }
                                        ?: displayChannel.group.takeIf { it.isNotBlank() }?.let { add(it) }
                                }.joinToString("  ·  "),
                                color = DtvChrome.SecondaryText,
                                fontSize = 12.sp,
                                maxLines = 1
                            )

                            activeProg?.description?.takeIf { it.isNotBlank() }?.let { desc ->
                                Text(
                                    text = desc,
                                    color = DtvChrome.PrimaryText.copy(alpha = 0.84f),
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (activeProg != null && now in activeProg.startMillis..activeProg.endMillis) {
                                DtvProgressBar(progress = progProgress, modifier = Modifier.width(240.dp))
                            }
                            if (liveBackdropActive && activeTunedChannel != null) {
                                Text(
                                    text = "LIVE: ${activeTunedChannel.name} · BACK TO FULLSCREEN",
                                    color = DtvChrome.ElectricBlueSoft,
                                    fontSize = 10.sp,
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.6.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Right: Framed 16:9 Programme Artwork (falling back to Channel Logo) or optional previewContent
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(4.dp))
                        .clipToBounds()
                        .background(if (liveBackdropActive) Color(0x99080D16) else Color(0xFF0A0E14))
                        .border(1.dp, DtvChrome.Divider, RoundedCornerShape(4.dp))
                ) {
                    if (previewContent != null) {
                        previewContent()
                    } else if (displayChannel != null) {
                        DtvGuideBannerArtwork(
                            channel = displayChannel,
                            programme = displayActiveProg,
                            guide = guide,
                            liveBackdropActive = liveBackdropActive
                        )
                    }
                }
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .align(Alignment.BottomCenter)
                    .background(DtvChrome.Divider)
            )
        }

        // 3. Collapsible DirecTV Category Filter Bar (under Hero Banner)
        DtvGuideCategoryToggleBar(
            selectedCategory = selectedCategory,
            channelCount = filteredChannels.size,
            expanded = categoriesExpanded,
            horizontalPad = horizontalPad,
            translucent = liveBackdropActive,
            onToggle = { categoriesExpanded = !categoriesExpanded }
        )
        AnimatedVisibility(
            visible = categoriesExpanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            DtvSegmentedStripBar(
                items = categories,
                selectedItem = selectedCategory,
                onSelect = { cat ->
                    selectedCategory = cat
                    categoriesExpanded = false
                }
            )
        }

        // 4. DirecTV HD Rectangular EPG Grid
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = horizontalPad)
        ) {
            val availableTimelineWidth = (maxWidth - channelColumnWidth).coerceAtLeast(240.dp)
            val slotWidth = availableTimelineWidth / visibleSlots

            Column(Modifier.fillMaxSize()) {
                // Timeline Header Row
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(34.dp)
                        .background(timelineHeaderBrush),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Channel Column Header with Time Stepper
                    Row(
                        Modifier
                            .width(channelColumnWidth)
                            .fillMaxHeight()
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            if (timelineOffsetSlots == 0) "ON NOW" else "+${timelineOffsetSlots * 30}m",
                            color = DtvChrome.ElectricBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            DtvGuideTimeButton(
                                label = "◀",
                                enabled = timelineOffsetSlots > 0,
                                onClick = { timelineOffsetSlots = (timelineOffsetSlots - 2).coerceAtLeast(0) }
                            )
                            if (timelineOffsetSlots > 0) {
                                DtvGuideTimeButton(
                                    label = "NOW",
                                    enabled = true,
                                    onClick = { timelineOffsetSlots = 0 }
                                )
                            }
                            DtvGuideTimeButton(
                                label = "▶",
                                enabled = timelineOffsetSlots < maxOffsetSlots,
                                onClick = { timelineOffsetSlots = (timelineOffsetSlots + 2).coerceAtMost(maxOffsetSlots) }
                            )
                        }
                    }

                    Box(Modifier.width(1.dp).fillMaxHeight().background(DtvChrome.Divider))

                    // Time Slot Columns
                    Row(
                        Modifier
                            .width(availableTimelineWidth)
                            .fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (slot in 0 until visibleSlots) {
                            val slotTime = timelineStart + slot * halfHour
                            Box(
                                modifier = Modifier
                                    .width(slotWidth)
                                    .fillMaxHeight()
                                    .padding(horizontal = 10.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = formatDtvCompactTime(slotTime),
                                    color = if (slot == 0 && timelineOffsetSlots == 0) Color.White else DtvChrome.SecondaryText,
                                    fontSize = 12.sp,
                                    fontWeight = if (slot == 0 && timelineOffsetSlots == 0) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                            if (slot < visibleSlots - 1) {
                                Box(Modifier.width(1.dp).fillMaxHeight().background(DtvChrome.Divider.copy(alpha = 0.7f)))
                            }
                        }
                    }
                }

                Box(Modifier.fillMaxWidth().height(1.dp).background(DtvChrome.Divider))

                // Grid Body + Vertical NOW Needle
                Box(Modifier.fillMaxSize()) {
                    if (filteredChannels.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No channels in this category.",
                                color = DtvChrome.SecondaryText,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            itemsIndexed(
                                filteredChannels,
                                key = { index, ch -> "dtv-epg-$index-${ch.id}" }
                            ) { index, ch ->
                                val rowProgs = remember(ch.id, guide, timelineStart, timelineEnd) {
                                    guide.forChannel(ch).filter { prog ->
                                        prog.endMillis > timelineStart && prog.startMillis < timelineEnd
                                    }
                                }
                                DtvGuideChannelRow(
                                    channel = ch,
                                    programmes = rowProgs,
                                    guide = guide,
                                    isTuned = ch.id == activeTunedChannel?.id,
                                    isFavorite = ch.id in favorites,
                                    now = now,
                                    timelineStart = timelineStart,
                                    timelineEnd = timelineEnd,
                                    channelColumnWidth = channelColumnWidth,
                                    timelineWidth = availableTimelineWidth,
                                    translucent = liveBackdropActive,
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

                    // Electric-Blue Vertical NOW Needle
                    if (now in timelineStart..timelineEnd) {
                        val fraction = ((now - timelineStart).toFloat() / (timelineEnd - timelineStart).coerceAtLeast(1L))
                            .coerceIn(0f, 1f)
                        val density = LocalDensity.current
                        val needleX = with(density) {
                            (channelColumnWidth + availableTimelineWidth * fraction).roundToPx()
                        }
                        Box(
                            modifier = Modifier
                                .offset { IntOffset(needleX, 0) }
                                .width(2.dp)
                                .fillMaxHeight()
                                .background(DtvChrome.ElectricBlue.copy(alpha = 0.85f))
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DtvGuideBannerArtwork(
    channel: Channel,
    programme: Programme?,
    guide: EpgGuide,
    liveBackdropActive: Boolean
) {
    val context = LocalContext.current
    val progIconUrl = programme?.iconUrl?.trim()?.takeIf { it.isNotBlank() }
    val channelLogoUrl = remember(channel.id, channel.logoUrl, guide) {
        channel.logoUrl.takeIf { it.isNotBlank() } ?: guide.logoForChannel(channel)
    }
    val sportBadgeRes = remember(channel.id, channel.name, channel.group, channel.eventTitle) {
        if (channel.isLiveEvent()) resolveLiveEventSportDrawable(channel) else null
    }
    var progArtLoaded by remember(progIconUrl) { mutableStateOf(false) }
    var progArtFailed by remember(progIconUrl) { mutableStateOf(false) }

    val bucket = remember(programme?.category, channel.group) {
        resolveEpgCategoryBucket(programme?.category.orEmpty(), channel.group)
    }
    val style = remember(bucket) { epgBucketStyle(bucket) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    listOf(
                        style.liveCellBg.copy(alpha = if (liveBackdropActive) 0.88f else 1f),
                        Color(0xFF0A0E16)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        if (progIconUrl != null && !progArtFailed) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(progIconUrl)
                    .build(),
                contentDescription = programme?.title ?: channel.name,
                contentScale = ContentScale.Crop,
                onSuccess = { progArtLoaded = true },
                onError = { progArtFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        }
        if (progIconUrl == null || progArtFailed || !progArtLoaded) {
            if (sportBadgeRes != null) {
                Image(
                    painter = painterResource(id = sportBadgeRes),
                    contentDescription = channel.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (!channelLogoUrl.isNullOrBlank()) {
                GoogleTvChannelLogo(
                    channel = channel,
                    size = 76.dp,
                    guide = guide,
                    shape = RoundedCornerShape(6.dp)
                )
            } else {
                Text(
                    text = channel.monogram.ifBlank { channel.name.take(3).uppercase(Locale.ROOT) },
                    color = DtvChrome.PrimaryText,
                    fontSize = 24.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        // Subtle bottom scrim + channel number pill
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.62f to Color.Transparent,
                            1.0f to Color(0xCC06090F)
                        )
                    )
                )
        )
        if (liveBackdropActive) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xCC06090F))
                    .border(0.75.dp, DtvChrome.ElectricBlueSoft.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(DtvChrome.LiveRed)
                )
                Text(
                    text = "LIVE",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
            }
        }
    }
}

@Composable
private fun EpgMetaPill(
    text: String,
    bg: Color,
    fg: Color,
    borderColor: Color = Color.Transparent,
    compact: Boolean = false
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(bg)
            .then(
                if (borderColor != Color.Transparent) {
                    Modifier.border(0.75.dp, borderColor, RoundedCornerShape(3.dp))
                } else Modifier
            )
            .padding(
                horizontal = if (compact) 4.dp else 6.dp,
                vertical = if (compact) 1.dp else 2.dp
            )
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = if (compact) 8.5.sp else 9.5.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun DtvGuideChannelRow(
    channel: Channel,
    programmes: List<Programme>,
    guide: EpgGuide,
    isTuned: Boolean,
    isFavorite: Boolean,
    now: Long,
    timelineStart: Long,
    timelineEnd: Long,
    channelColumnWidth: Dp,
    timelineWidth: Dp,
    translucent: Boolean = false,
    reminderIds: Set<String> = emptySet(),
    firstCellFocusRequester: FocusRequester?,
    onFocusCell: (Programme?) -> Unit,
    onWatch: () -> Unit,
    onToggleReminder: ((Programme) -> Unit)? = null
) {
    val rowHeight = 54.dp
    val totalDuration = (timelineEnd - timelineStart).coerceAtLeast(1L).toFloat()
    val canonicalChKey = remember(channel.id, channel.name) {
        GlzHubManager.canonicalChannelKey(channel.id.ifBlank { channel.name })
    }
    val fallbackBucket = remember(channel.group) {
        resolveEpgCategoryBucket("", channel.group)
    }

    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(rowHeight),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Fixed Left Channel Identity Cell (Full-Height Left-Edge Logo Bleed + Number + Call Sign)
            DtvGuideChannelIdentityCell(
                channel = channel,
                guide = guide,
                isTuned = isTuned,
                isFavorite = isFavorite,
                translucent = translucent,
                width = channelColumnWidth
            )

            Box(Modifier.width(1.dp).fillMaxHeight().background(DtvChrome.Divider))

            // Programme Cells Track
            Row(
                modifier = Modifier
                    .width(timelineWidth)
                    .fillMaxHeight()
            ) {
                if (programmes.isEmpty()) {
                    DtvGuideProgrammeCell(
                        title = channel.eventTitle ?: channel.name,
                        subtitle = "Live Broadcast",
                        isLiveNow = true,
                        bucket = fallbackBucket,
                        translucent = translucent,
                        width = timelineWidth,
                        focusRequester = firstCellFocusRequester,
                        onFocus = { onFocusCell(null) },
                        onClick = onWatch
                    )
                } else {
                    var cursor = timelineStart
                    var firstAttached = false
                    for (prog in programmes) {
                        val clampedStart = prog.startMillis.coerceIn(timelineStart, timelineEnd)
                        val clampedEnd = prog.endMillis.coerceIn(timelineStart, timelineEnd)
                        if (clampedEnd <= clampedStart) continue

                        if (clampedStart > cursor) {
                            val gapFrac = (clampedStart - cursor) / totalDuration
                            val gapWidth = (timelineWidth * gapFrac).coerceAtLeast(12.dp)
                            DtvGuideProgrammeCell(
                                title = channel.name,
                                subtitle = "",
                                isLiveNow = false,
                                bucket = fallbackBucket,
                                translucent = translucent,
                                width = gapWidth,
                                focusRequester = if (!firstAttached) { firstAttached = true; firstCellFocusRequester } else null,
                                onFocus = { onFocusCell(null) },
                                onClick = onWatch
                            )
                        }

                        val frac = (clampedEnd - clampedStart) / totalDuration
                        val cellWidth = (timelineWidth * frac).coerceAtLeast(24.dp)
                        val isLiveNow = now in prog.startMillis..prog.endMillis
                        val isUpcoming = prog.startMillis > now
                        val isReminded = isUpcoming && GlzHubManager.reminderId(canonicalChKey, prog.startMillis) in reminderIds
                        val progFrac = if (isLiveNow) {
                            ((now - prog.startMillis).toFloat() / (prog.endMillis - prog.startMillis).coerceAtLeast(1L))
                                .coerceIn(0f, 1f)
                        } else 0f
                        val sub = "${formatDtvCompactTime(prog.startMillis)} - ${formatDtvCompactTime(prog.endMillis)}"
                        val bucket = resolveEpgCategoryBucket(prog.category, channel.group)
                        val qualityBadge = normalizeEpgQualityBadge(prog.quality)
                        DtvGuideProgrammeCell(
                            title = prog.title,
                            subtitle = sub,
                            isLiveNow = isLiveNow,
                            isReminded = isReminded,
                            progress = progFrac,
                            bucket = bucket,
                            isLiveBadge = prog.isLive,
                            isNewBadge = prog.isNew,
                            qualityBadge = qualityBadge,
                            translucent = translucent,
                            width = cellWidth,
                            focusRequester = if (!firstAttached) { firstAttached = true; firstCellFocusRequester } else null,
                            onFocus = { onFocusCell(prog) },
                            onClick = {
                                if (isUpcoming && onToggleReminder != null) {
                                    onToggleReminder(prog)
                                } else {
                                    onWatch()
                                }
                            }
                        )
                        cursor = clampedEnd
                    }
                    if (cursor < timelineEnd) {
                        val remFrac = (timelineEnd - cursor) / totalDuration
                        val remWidth = (timelineWidth * remFrac).coerceAtLeast(12.dp)
                        DtvGuideProgrammeCell(
                            title = "Programming TBA",
                            subtitle = "",
                            isLiveNow = false,
                            bucket = fallbackBucket,
                            translucent = translucent,
                            width = remWidth,
                            focusRequester = null,
                            onFocus = { onFocusCell(null) },
                            onClick = onWatch
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(DtvChrome.RowDivider))
    }
}

@Composable
private fun DtvGuideProgrammeCell(
    title: String,
    subtitle: String,
    isLiveNow: Boolean,
    width: Dp,
    focusRequester: FocusRequester?,
    onFocus: () -> Unit,
    onClick: () -> Unit,
    isReminded: Boolean = false,
    progress: Float = 0f,
    bucket: EpgCategoryBucket = EpgCategoryBucket.GENERAL,
    isLiveBadge: Boolean = false,
    isNewBadge: Boolean = false,
    qualityBadge: String? = null,
    translucent: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val style = remember(bucket) { epgBucketStyle(bucket) }
    val baseBg = when {
        isFocused -> Color(0xFF05080F)
        isReminded -> Color(0xFF131D2B)
        isLiveNow -> style.liveCellBg
        else -> style.cellBg
    }
    val bg = if (translucent && !isFocused) baseBg.copy(alpha = 0.80f) else baseBg
    val showBadges = width >= 96.dp && (isLiveBadge || isNewBadge || qualityBadge != null)

    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
            .background(bg)
            .border(
                width = if (isFocused) 2.dp else 0.5.dp,
                color = if (isFocused) DtvChrome.ElectricBlue else DtvChrome.RowDivider
            )
            .onFocusChanged {
                val focused = it.isFocused
                if (focused && !isFocused) onFocus()
                isFocused = focused
            }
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
        // Subtle category color accent stripe along left edge
        if (bucket != EpgCategoryBucket.GENERAL && !isFocused) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(3.dp)
                    .fillMaxHeight()
                    .background(style.accent.copy(alpha = if (isLiveNow) 0.90f else 0.58f))
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 10.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (isReminded) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = "Reminder set",
                        tint = DtvChrome.Gold,
                        modifier = Modifier.size(12.dp)
                    )
                }
                Text(
                    text = title,
                    color = if (isFocused) Color.White else DtvChrome.PrimaryText,
                    fontSize = 13.sp,
                    fontWeight = if (isFocused || isLiveNow) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (showBadges) {
                    if (isLiveBadge) {
                        EpgMetaPill(
                            text = "LIVE",
                            bg = DtvChrome.LiveRed,
                            fg = Color.White,
                            compact = true
                        )
                    }
                    if (isNewBadge && width >= 120.dp) {
                        EpgMetaPill(
                            text = "NEW",
                            bg = Color(0xFFF59E0B),
                            fg = Color(0xFF0A0D12),
                            compact = true
                        )
                    }
                    if (qualityBadge != null && width >= 140.dp) {
                        EpgMetaPill(
                            text = qualityBadge,
                            bg = if (qualityBadge == "4K") Color(0xFF7C3AED) else Color(0xFF1D4ED8),
                            fg = Color.White,
                            compact = true
                        )
                    }
                }
            }
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = if (isFocused) DtvChrome.ElectricBlueSoft else DtvChrome.MutedText,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (isLiveNow && progress > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.08f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .fillMaxHeight()
                        .background(if (bucket != EpgCategoryBucket.GENERAL) style.accent else DtvChrome.ElectricBlue)
                )
            }
        }
    }
}

@Composable
private fun DtvGuideTimeButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(2.dp))
            .background(if (isFocused) Color.Black else Color(0xFF1A1E26))
            .border(1.dp, if (isFocused) DtvChrome.ElectricBlue else DtvChrome.Divider, RoundedCornerShape(2.dp))
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { keyEvent ->
                if (enabled && keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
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
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 7.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            color = when {
                !enabled -> DtvChrome.MutedText.copy(alpha = 0.4f)
                isFocused -> Color.White
                else -> DtvChrome.PrimaryText
            },
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DtvGuideFavPill(
    isFavorite: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (isFocused) Color.Black else Color(0xFF171B22))
            .border(1.dp, if (isFocused) DtvChrome.ElectricBlue else DtvChrome.Divider, RoundedCornerShape(3.dp))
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
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarOutline,
            contentDescription = "Favorite",
            tint = if (isFavorite) DtvChrome.Gold else DtvChrome.SecondaryText,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = if (isFavorite) "Favorited" else "Favorite",
            color = if (isFocused) Color.White else DtvChrome.SecondaryText,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun DtvGuideReminderPill(
    isReminded: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(
                when {
                    isFocused -> Color.Black
                    isReminded -> Color(0xFF16263A)
                    else -> Color(0xFF171B22)
                }
            )
            .border(
                width = 1.dp,
                color = when {
                    isFocused -> DtvChrome.ElectricBlue
                    isReminded -> DtvChrome.ElectricBlueSoft
                    else -> DtvChrome.Divider
                },
                shape = RoundedCornerShape(3.dp)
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
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (isReminded) Icons.Default.NotificationsActive else Icons.Outlined.Notifications,
            contentDescription = if (isReminded) "Reminder Set" else "Remind Me",
            tint = if (isReminded) DtvChrome.Gold else DtvChrome.ElectricBlueSoft,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = if (isReminded) "Reminder Set" else "Remind Me",
            color = if (isFocused || isReminded) Color.White else DtvChrome.SecondaryText,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun DtvGuideCategoryToggleBar(
    selectedCategory: String,
    channelCount: Int,
    expanded: Boolean,
    horizontalPad: Dp,
    translucent: Boolean = false,
    onToggle: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val barBg = when {
        isFocused -> Color.Black
        translucent -> Color(0xB80E1420)
        else -> Color(0xFF10141C)
    }
    Column(Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
                .background(barBg)
                .onFocusChanged { isFocused = it.isFocused }
                .onKeyEvent { keyEvent ->
                    if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                        when (keyEvent.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                onToggle()
                                return@onKeyEvent true
                            }
                        }
                    }
                    false
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onToggle
                )
                .padding(horizontal = horizontalPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .height(11.dp)
                        .background(if (isFocused || expanded) DtvChrome.ElectricBlue else DtvChrome.ElectricBlueSoft)
                )
                Text(
                    text = "CATEGORIES",
                    color = DtvChrome.MutedText,
                    fontSize = 11.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = selectedCategory,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                )
                Text(
                    text = "($channelCount ch)",
                    color = DtvChrome.SecondaryText,
                    fontSize = 11.sp
                )
            }
            Text(
                text = if (expanded) "Hide Categories ▲" else "Filter Categories ▾",
                color = if (isFocused || expanded) DtvChrome.ElectricBlue else DtvChrome.SecondaryText,
                fontSize = 11.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.4.sp
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (isFocused) 2.dp else 1.dp)
                .background(if (isFocused) DtvChrome.ElectricBlue else DtvChrome.Divider)
        )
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

@Composable
private fun DtvGuideChannelIdentityCell(
    channel: Channel,
    guide: EpgGuide,
    isTuned: Boolean,
    isFavorite: Boolean,
    width: Dp,
    translucent: Boolean = false
) {
    val baseCellBg = if (isTuned) Color(0xFF102033) else Color(0xFF101318)
    val cellBg = if (translucent) baseCellBg.copy(alpha = 0.84f) else baseCellBg
    val context = LocalContext.current
    val sportBadgeRes = remember(channel.id, channel.name, channel.group, channel.eventTitle) {
        if (channel.isLiveEvent()) resolveLiveEventSportDrawable(channel) else null
    }
    val logoUrl = remember(channel.id, channel.logoUrl, guide) {
        channel.logoUrl.takeIf { it.isNotBlank() } ?: guide.logoForChannel(channel)
    }
    val logoModel = remember(logoUrl, channel.headers) {
        if (logoUrl.isNullOrBlank()) null
        else if (channel.headers.isEmpty()) logoUrl
        else {
            val headersBuilder = NetworkHeaders.Builder()
            channel.headers.forEach { (k, v) -> headersBuilder.set(k, v) }
            ImageRequest.Builder(context)
                .data(logoUrl)
                .httpHeaders(headersBuilder.build())
                .build()
        }
    }
    var remoteLoaded by remember(logoModel) { mutableStateOf(false) }
    val displayLabel = remember(channel.id, channel.name, channel.callSign) { epgDisplayLabel(channel) }

    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .background(cellBg)
            .clipToBounds()
    ) {
        // Left-edge full-height logo bleed fading smoothly into cell background
        Box(
            modifier = Modifier
                .width(66.dp)
                .fillMaxHeight()
                .align(Alignment.CenterStart)
                .clipToBounds()
        ) {
            if (sportBadgeRes != null) {
                Image(
                    painter = painterResource(id = sportBadgeRes),
                    contentDescription = "${channel.name} logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (logoModel != null) {
                AsyncImage(
                    model = logoModel,
                    contentDescription = "${channel.name} logo",
                    contentScale = ContentScale.Fit,
                    onSuccess = { remoteLoaded = true },
                    onError = { remoteLoaded = false },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 6.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
                )
            }
            if (sportBadgeRes == null && !remoteLoaded) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF161C26)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = channel.monogram.ifBlank { "TV" },
                        color = DtvChrome.SecondaryText,
                        fontSize = 13.sp,
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            // Smooth right-edge fade into cell background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.00f to Color.Transparent,
                                0.58f to Color.Transparent,
                                1.00f to cellBg
                            )
                        )
                    )
            )
        }

        // Right side: Channel Number + Broadcast Call Sign (or full name) + Favorite Star
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 64.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.Center
            ) {
                if (channel.number.isNotBlank()) {
                    Text(
                        text = channel.number,
                        color = if (isTuned) DtvChrome.ElectricBlueSoft else DtvChrome.SecondaryText,
                        fontSize = 12.sp,
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                        maxLines = 1
                    )
                }
                Text(
                    text = displayLabel,
                    color = if (isTuned) Color.White else DtvChrome.PrimaryText,
                    fontSize = 13.sp,
                    fontWeight = if (isTuned) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isFavorite) {
                Icon(
                    Icons.Default.Star,
                    contentDescription = null,
                    tint = DtvChrome.Gold,
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}


