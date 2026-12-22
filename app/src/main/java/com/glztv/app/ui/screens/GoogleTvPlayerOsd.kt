package com.glztv.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.Programme
import com.glztv.app.player.PlaybackDiagnostics
import com.glztv.app.ui.components.GoogleTvChannelLogo
import com.glztv.app.ui.theme.DtvBadge
import com.glztv.app.ui.theme.DtvBadgeStyle
import com.glztv.app.ui.theme.GoogleTvTokens
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.formatDtvCompactTime
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.components.LookTag
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.vector.ImageVector
import java.util.Locale

private data class DtvOsdTab(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val indicatorColor: Color? = null,
    val onClick: () -> Unit
)

/**
 * Watching controls: one flush panel above the ticker with the channel, the show and its progress,
 * and (after OK) a row of labeled buttons. Info and More open upward.
 */
@Composable
fun GoogleTvPlayerOsd(
    channel: Channel,
    currentProgramme: Programme?,
    nextProgramme: Programme?,
    guide: EpgGuide? = null,
    now: Long,
    isFavorite: Boolean = false,
    captionsEnabled: Boolean = false,
    captionLanguage: String = "en",
    diagnostics: PlaybackDiagnostics? = null,
    firstButtonFocusRequester: FocusRequester? = null,
    /** 1.52.1.60: banner only until OK; then the option cells slide in. */
    showOptions: Boolean = true,
    onToggleFavorite: () -> Unit = {},
    onToggleCaptions: () -> Unit = {},
    onOpenAudioSelector: () -> Unit = {},
    onOpenApps: () -> Unit = {},
    onOpenGuide: () -> Unit = {},
    onOpenChannels: () -> Unit = {},
    onOpenMultiView: () -> Unit = {},
    sleepTimerRemainingMinutes: Int? = null,
    onCycleSleepTimer: () -> Unit = {},
    nyeCountdown: com.glztv.app.ui.components.NewYearCountdownState = com.glztv.app.ui.components.NewYearCountdownState.None,
    onInteraction: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val viewport = LocalTvViewport.current
    var showInfoPanel by remember(channel.id) { mutableStateOf(false) }

    fun formatCompactTime(millis: Long) = formatDtvCompactTime(millis)

    val progress = currentProgramme?.let {
        ((now - it.startMillis).toFloat() / (it.endMillis - it.startMillis).coerceAtLeast(1L))
            .coerceIn(0f, 1f)
    } ?: 0f

    val displayTitle = currentProgramme?.title?.takeIf { it.isNotBlank() }
        ?: channel.eventTitle?.takeIf { it.isNotBlank() }
        ?: channel.name

    // Six buttons + More; Sleep, Apps and Channels are behind More, which opens above the banner.
    var showMore by remember(channel.id) { mutableStateOf(false) }
    LaunchedEffect(showOptions) { if (!showOptions) showMore = false }
    val tabs = listOf(
        DtvOsdTab(
            id = "guide",
            label = "Guide",
            icon = Icons.Outlined.ViewList,
            onClick = {
                onInteraction()
                onOpenGuide()
            }
        ),
        DtvOsdTab(
            id = "info",
            label = "Info",
            icon = Icons.Outlined.Info,
            indicatorColor = if (showInfoPanel) DtvChrome.ElectricBlueSoft else null,
            onClick = {
                onInteraction()
                showInfoPanel = !showInfoPanel
            }
        ),
        DtvOsdTab(
            id = "cc",
            label = "Captions",
            icon = if (captionsEnabled) Icons.Filled.ClosedCaption else Icons.Outlined.ClosedCaption,
            indicatorColor = if (captionsEnabled) DtvChrome.ElectricBlueSoft else null,
            onClick = {
                onInteraction()
                onToggleCaptions()
            }
        ),
        DtvOsdTab(
            id = "audio",
            label = "Audio",
            icon = Icons.AutoMirrored.Outlined.VolumeUp,
            onClick = {
                onInteraction()
                onOpenAudioSelector()
            }
        ),
        DtvOsdTab(
            id = "multiview",
            label = "Multi-View",
            icon = Icons.Outlined.GridView,
            onClick = {
                onInteraction()
                onOpenMultiView()
            }
        ),
        DtvOsdTab(
            id = "favorite",
            label = "Favorite",
            icon = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
            indicatorColor = if (isFavorite) DtvChrome.Gold else null,
            onClick = {
                onInteraction()
                onToggleFavorite()
            }
        ),
        DtvOsdTab(
            id = "more",
            label = if (showMore) "Close" else "More",
            icon = Icons.Outlined.MoreHoriz,
            indicatorColor = if (showMore) DtvChrome.ElectricBlueSoft else null,
            onClick = {
                onInteraction()
                showMore = !showMore
            }
        )
    )

    val moreTabs = listOf(
        DtvOsdTab(
            id = "sleep",
            label = if (sleepTimerRemainingMinutes != null) "Sleep ${sleepTimerRemainingMinutes}m" else "Sleep",
            icon = Icons.Outlined.Bedtime,
            indicatorColor = if (sleepTimerRemainingMinutes != null) DtvChrome.ElectricBlueSoft else null,
            onClick = {
                onInteraction()
                onCycleSleepTimer()
            }
        ),
        DtvOsdTab(
            id = "apps",
            label = "Apps",
            icon = Icons.Outlined.Apps,
            onClick = {
                onInteraction()
                onOpenApps()
            }
        ),
        DtvOsdTab(
            id = "channels",
            label = "Channels",
            icon = Icons.Outlined.Tv,
            onClick = {
                onInteraction()
                onOpenChannels()
            }
        )
    )
    val moreRequesters = remember(moreTabs.size) { List(moreTabs.size) { FocusRequester() } }
    LaunchedEffect(showMore) {
        if (showMore) {
            kotlinx.coroutines.delay(60)
            runCatching { moreRequesters.first().requestFocus() }
        }
    }

    val focusRequesters = remember(tabs.size, firstButtonFocusRequester) {
        List(tabs.size) { index ->
            // Bluebird: default focus lands on "Guide" (index 0) when opening the bottom-docked OSD.
            if (index == 0 && firstButtonFocusRequester != null) firstButtonFocusRequester
            else FocusRequester()
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // ── 0. Upward-Expanding Program Info Panel (when "Info" is toggled) ───────
        AnimatedVisibility(
            visible = showInfoPanel,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(DtvChrome.osdPanel)
                        .padding(
                            horizontal = viewport.safeHorizontal.coerceAtLeast(36.dp),
                            vertical = 14.dp
                        )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(28.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1.4f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val description = currentProgramme?.description?.takeIf { it.isNotBlank() }
                                ?: "Live broadcast on ${channel.name}."
                            Text(
                                text = description,
                                color = DtvChrome.PrimaryText.copy(alpha = 0.90f),
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                diagnostics?.videoQualityBadge()
                                    ?.takeIf { it != "LIVE" }
                                    ?.let { DtvSpecBadge(it) }
                                diagnostics?.fpsBadge()
                                    ?.let { DtvSpecBadge(it) }
                                diagnostics?.audioChannelBadge()
                                    ?.let { DtvSpecBadge(it) }
                                if (captionsEnabled) {
                                    DtvSpecBadge("CC ${captionLanguage.uppercase()}", accent = true)
                                }
                            }
                        }

                        if (nextProgramme != null) {
                            Column(
                                modifier = Modifier.weight(0.6f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Up next",
                                    color = DtvChrome.ElectricBlueSoft,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = nextProgramme.title,
                                    color = DtvChrome.PrimaryText,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatCompactTime(nextProgramme.startMillis)} - ${formatCompactTime(nextProgramme.endMillis)}",
                                    color = DtvChrome.SecondaryText,
                                    fontSize = 13.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // ── 0b. More row (Audio · Apps · Channels): same flat cells, above the banner ─
        AnimatedVisibility(
            visible = showMore && showOptions,
            enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
            exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
        ) {
            Column(Modifier.fillMaxWidth().background(DtvChrome.osdPanel)) {
                Spacer(Modifier.height(12.dp))
                OsdCellRow(
                    items = moreTabs,
                    requesters = moreRequesters,
                    compact = viewport.isCompactHeight,
                    upTarget = null,
                    downTarget = focusRequesters[tabs.lastIndex],
                    onInteraction = onInteraction
                )
            }
        }

        // ── 1. Channel, show and how far along it is ─────────────────────
        val pad = viewport.safeHorizontal.coerceAtLeast(30.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(DtvChrome.osdPanel)
                .padding(start = pad, end = pad, top = 14.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.width(132.dp).padding(end = 14.dp)) {
                val hasNumber = channel.number.isNotBlank()
                Text(
                    if (hasNumber) channel.number else channel.name,
                    color = DtvChrome.PrimaryText,
                    fontSize = if (!hasNumber || channel.number.length > 4) 24.sp else 34.sp,
                    lineHeight = 36.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                if (hasNumber) Text(
                    channel.name, color = DtvChrome.SecondaryText, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LookTag("Live", fontSize = 13.sp)
                    Text(
                        displayTitle, color = DtvChrome.PrimaryText, fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                        modifier = Modifier.weight(1f).basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1200, velocity = 36.dp)
                    )
                    com.glztv.app.ui.components.NewYearOsdInlineCountdown(state = nyeCountdown)
                    if (currentProgramme != null) {
                        val left = ((currentProgramme.endMillis - now) / 60_000L).coerceAtLeast(0L)
                        Text(
                            if (left >= 60) "${left / 60}h ${left % 60}m left" else "${left}m left",
                            color = DtvChrome.SecondaryText, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1
                        )
                    }
                }
                LookProgress(progress, Modifier.fillMaxWidth(), height = 4.dp)
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        listOfNotNull(
                            currentProgramme?.let { "${formatCompactTime(it.startMillis)} to ${formatCompactTime(it.endMillis)}" } ?: "Live broadcast",
                            sleepTimerRemainingMinutes?.let { "sleep in ${it}m" }
                        ).joinToString(", "),
                        color = DtvChrome.SecondaryText, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.weight(1f)
                    )
                    if (nextProgramme != null) Text(
                        "Next: ${nextProgramme.title}", color = DtvChrome.SecondaryText, fontSize = 15.sp, fontWeight = FontWeight.Medium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 340.dp)
                    )
                }
            }
            // Logo, clock and date: always here, with or without the ticker below.
            Column(
                Modifier.padding(start = 26.dp),
                horizontalAlignment = Alignment.End
            ) {
                androidx.compose.foundation.Image(
                    painter = androidx.compose.ui.res.painterResource(id = com.glztv.app.R.drawable.glztv_logo_horizontal),
                    contentDescription = "GlzTV",
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                    modifier = Modifier.height(18.dp)
                )
                Text(
                    formatCompactTime(now), color = DtvChrome.PrimaryText, fontSize = 24.sp, lineHeight = 29.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(top = 4.dp)
                )
                Text(
                    remember(now / 60_000L) { java.text.SimpleDateFormat("EEE M/d", java.util.Locale.getDefault()).format(java.util.Date(now)) },
                    color = DtvChrome.SecondaryText, fontSize = 14.sp, lineHeight = 17.sp, maxLines = 1
                )
            }
        }

        // ── 2. Flat Options Strip: 6 primary cells + More (revealed with OK) ───────
        AnimatedVisibility(
            visible = showOptions,
            enter = fadeIn(tween(160)) + expandVertically(tween(160), expandFrom = Alignment.Top),
            exit = fadeOut(tween(120)) + shrinkVertically(tween(120), shrinkTowards = Alignment.Top)
        ) {
            OsdCellRow(
                items = tabs,
                requesters = focusRequesters,
                compact = viewport.isCompactHeight,
                upTarget = if (showMore) moreRequesters.first() else null,
                downTarget = null,
                onInteraction = onInteraction
            )
        }

    }
}

/** One flat row of equal OSD cells with D-pad left/right wiring (used by the strip and the More row). */
@Composable
private fun OsdCellRow(
    items: List<DtvOsdTab>,
    requesters: List<FocusRequester>,
    compact: Boolean,
    upTarget: FocusRequester?,
    downTarget: FocusRequester?,
    onInteraction: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (downTarget == null) Modifier.background(DtvChrome.osdPanel) else Modifier)
            .padding(start = LocalTvViewport.current.safeHorizontal.coerceAtLeast(30.dp), end = LocalTvViewport.current.safeHorizontal.coerceAtLeast(30.dp), bottom = 11.dp)
            .height(if (compact) 38.dp else 42.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { index, tab ->
            val requester = requesters[index]
            val prevRequester = if (index > 0) requesters[index - 1] else null
            val nextRequester = if (index < items.lastIndex) requesters[index + 1] else null

            DtvStripTabItem(
                tab = tab,
                compact = compact,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .focusRequester(requester)
                    .focusProperties {
                        left = prevRequester ?: requester
                        right = nextRequester ?: requester
                        down = downTarget ?: requester
                        if (upTarget != null) up = upTarget
                    }
                    .onKeyEvent { keyEvent ->
                        if (keyEvent.nativeKeyEvent.action == android.view.KeyEvent.ACTION_DOWN) {
                            when (keyEvent.nativeKeyEvent.keyCode) {
                                android.view.KeyEvent.KEYCODE_DPAD_LEFT -> {
                                    onInteraction()
                                    if (prevRequester != null) runCatching { prevRequester.requestFocus() }
                                    return@onKeyEvent true
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                    onInteraction()
                                    if (nextRequester != null) runCatching { nextRequester.requestFocus() }
                                    return@onKeyEvent true
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_UP -> {
                                    if (upTarget != null) {
                                        onInteraction()
                                        runCatching { upTarget.requestFocus() }
                                        return@onKeyEvent true
                                    }
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_DOWN -> {
                                    if (downTarget != null) {
                                        onInteraction()
                                        runCatching { downTarget.requestFocus() }
                                        return@onKeyEvent true
                                    }
                                }
                                android.view.KeyEvent.KEYCODE_DPAD_CENTER,
                                android.view.KeyEvent.KEYCODE_ENTER,
                                android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                                android.view.KeyEvent.KEYCODE_SPACE -> {
                                    tab.onClick()
                                    return@onKeyEvent true
                                }
                            }
                        }
                        false
                    },
                onFocus = onInteraction
            )

        }
    }
}

@Composable
private fun DtvStripTabItem(
    tab: DtvOsdTab,
    compact: Boolean,
    modifier: Modifier = Modifier,
    onFocus: () -> Unit = {}
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }

    val fg = if (isFocused) DtvChrome.OnAccent else DtvChrome.PrimaryText
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(GlzLooks.palette.radius))
            .background(if (isFocused) DtvChrome.ElectricBlue else GlzLooks.palette.surface)
            .onFocusChanged {
                val nowFocused = it.isFocused
                if (nowFocused && !isFocused) onFocus()
                isFocused = nowFocused
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = tab.onClick)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(tab.icon, null, tint = if (isFocused) fg else tab.indicatorColor ?: fg, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            tab.label, color = fg, fontSize = if (compact) 13.sp else 15.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun DtvSpecBadge(text: String, accent: Boolean = false) {
    DtvBadge(
        text = text,
        color = if (accent) DtvChrome.ElectricBlueSoft else DtvChrome.MutedText,
        style = if (accent) DtvBadgeStyle.Tint else DtvBadgeStyle.Outline,
        height = 20.dp
    )
}
