package com.glztv.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.Programme
import com.glztv.app.R
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.components.LookTag
import com.glztv.app.ui.components.NewYearCountdownState
import com.glztv.app.ui.components.NewYearOsdInlineCountdown
import com.glztv.app.ui.components.keepDpadInside
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.formatDtvCompactTime

/*
 * The watching panels of Malecon and Paseo. Both lie on the picture over a shade, so they are always light on dark,
 * whatever the accent (GlzLooks.darkPalette).
 */

/** What both panels say about the channel. */
internal class OsdShow(
    val channel: Channel, val title: String, val current: Programme?, val next: Programme?, val progress: Float, val now: Long,
    val live: Boolean, val score: String?, val sleepMinutes: Int?, val countdown: NewYearCountdownState,
    /** Set while "Info" is on. */
    val description: String?, val badges: List<String>
)

/** One requester per button. Changing to the other list ("More", "Back") puts the focus where it belongs in it. */
@Composable
private fun listRequesters(tabs: List<DtvOsdTab>, listKey: Boolean, firstFocus: FocusRequester): List<FocusRequester> {
    val spares = remember { List(8) { FocusRequester() } }
    val requesters = tabs.indices.map { if (it == 0) firstFocus else spares[it] }
    var opened by remember { mutableStateOf(listKey) }
    LaunchedEffect(listKey) {
        if (opened != listKey) {
            opened = listKey
            runCatching { (if (listKey) requesters.first() else requesters.last()).requestFocus() }
        }
    }
    return requesters
}

/** Malecon: your channels' next three hours over the picture, and the buttons as words along the bottom. */
@Composable
internal fun MaleconOsd(
    show: OsdShow, guide: EpgGuide?, channels: List<Channel>, reminderIds: Set<String>,
    onTune: (Channel) -> Unit, onToggleReminder: ((Channel, Programme) -> Unit)?,
    tabs: List<DtvOsdTab>, listKey: Boolean, showOptions: Boolean, firstFocus: FocusRequester, onInteraction: () -> Unit, modifier: Modifier
) {
    val palette = GlzLooks.darkPalette
    val ground = palette.ground
    val pad = LocalTvViewport.current.safeHorizontal.coerceAtLeast(24.dp)
    val requesters = listRequesters(tabs, listKey, firstFocus)
    Column(
        modifier.fillMaxWidth()
            .background(Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.34f to ground.copy(alpha = 0.90f), 1f to ground.copy(alpha = 0.97f)))
            .keepDpadInside()
    ) {
        Row(Modifier.fillMaxWidth().padding(start = pad, end = pad, top = 40.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f).padding(end = 20.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                OsdChannelLine(show, 15)
                Text(
                    show.title, color = palette.primaryText, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Bold, maxLines = 1,
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1200, velocity = 36.dp)
                )
                Text(osdLine(show), color = palette.secondaryText, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!showOptions) LookProgress(show.progress, Modifier.fillMaxWidth().padding(top = 3.dp), onVideo = true)
            }
            Image(painterResource(R.drawable.glztv_logo_horizontal), "GlzTV", Modifier.height(28.dp))
            Text(formatDtvCompactTime(show.now), color = palette.primaryText, fontSize = 17.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 14.dp))
        }
        if (!showOptions) return@Column
        Box(Modifier.fillMaxWidth().height(136.dp).padding(horizontal = pad)) {
            if (show.description != null) OsdDescription(show, 4, TextAlign.Start)
            else if (guide != null) Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                val start = show.now - Math.floorMod(show.now, MALECON_HALF_HOUR)
                MaleconTimes(start, Modifier.height(20.dp), palette) { Text("Your channels", color = palette.primaryText, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
                channels.take(3).forEach { ch ->
                    MaleconRow(
                        ch, guide, start, start + MALECON_SPAN, show.now, reminderIds, 32.dp,
                        onFocused = { onInteraction() }, onWatch = { onTune(ch) }, onToggleReminder = onToggleReminder?.let { toggle -> { toggle(ch, it) } },
                        tuned = ch.id == show.channel.id, palette = palette
                    )
                }
            }
        }
        Row(
            // From the channels above, Down lands on the first word.
            Modifier.fillMaxWidth().height(46.dp).background(palette.bar)
                .focusProperties { onEnter = { if (requestedFocusDirection == FocusDirection.Down) runCatching { firstFocus.requestFocus() } } }.focusGroup()
                .padding(horizontal = pad - 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            tabs.forEachIndexed { i, tab ->
                MaleconWord(
                    tab.label, palette, tab.onClick,
                    Modifier.focusRequester(requesters[i]).focusProperties {
                        left = requesters.getOrNull(i - 1) ?: FocusRequester.Cancel
                        right = requesters.getOrNull(i + 1) ?: FocusRequester.Cancel
                    },
                    marked = tab.indicatorColor != null, onFocus = onInteraction
                )
            }
        }
    }
}

/** Paseo: the show in the middle and six round buttons under it. Only the one in focus is large. */
@Composable
internal fun PaseoOsd(
    show: OsdShow, tabs: List<DtvOsdTab>, listKey: Boolean, showOptions: Boolean, firstFocus: FocusRequester, onInteraction: () -> Unit,
    /** For the part at the bottom: its height is what the captions stay above. */
    modifier: Modifier
) {
    val palette = GlzLooks.darkPalette
    val ground = palette.ground
    val requesters = listRequesters(tabs, listKey, firstFocus)
    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.align(Alignment.TopEnd).padding(top = 24.dp, end = 32.dp).clip(RoundedCornerShape(12.dp)).background(palette.bar.copy(alpha = 0.9f)).padding(horizontal = 15.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Image(painterResource(R.drawable.glztv_logo_horizontal), "GlzTV", Modifier.height(26.dp))
            Text(formatDtvCompactTime(show.now), color = palette.primaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        Column(
            modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to ground.copy(alpha = 0f), 0.40f to ground.copy(alpha = 0.88f), 1f to ground.copy(alpha = 0.97f)))
                .padding(start = 60.dp, end = 60.dp, top = 56.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            OsdChannelLine(show, 17)
            Text(show.title, color = palette.primaryText, fontSize = 38.sp, lineHeight = 44.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (show.description != null) Box(Modifier.widthIn(max = 640.dp)) { OsdDescription(show, 3, TextAlign.Center) }
            else Text(osdLine(show), color = palette.secondaryText, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LookProgress(show.progress, Modifier.padding(top = 6.dp, bottom = if (showOptions) 10.dp else 6.dp).width(430.dp), onVideo = true)
            if (showOptions) Row(Modifier.height(106.dp).keepDpadInside(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tabs.forEachIndexed { i, tab ->
                    var focused by remember(tab.id) { mutableStateOf(false) }
                    Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            Modifier.size(if (focused) 76.dp else 62.dp)
                                .focusRequester(requesters[i])
                                .focusProperties {
                                    left = requesters.getOrNull(i - 1) ?: FocusRequester.Cancel
                                    right = requesters.getOrNull(i + 1) ?: FocusRequester.Cancel
                                }
                                .clip(CircleShape).background(if (focused) palette.accent else palette.surface)
                                .tvPressable({ if (it && !focused) onInteraction(); focused = it }, tab.onClick),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(tab.icon, null, tint = if (focused) palette.onAccent else if (tab.indicatorColor != null) palette.gold else palette.primaryText, modifier = Modifier.size(if (focused) 34.dp else 28.dp))
                        }
                        Text(tab.label, color = palette.primaryText, fontSize = if (focused) 17.sp else 15.sp, lineHeight = 21.sp, fontWeight = if (focused) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun OsdChannelLine(show: OsdShow, size: Int) {
    val palette = GlzLooks.darkPalette
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        if (show.live) LookTag("Live", palette.liveRed, fontSize = 13.sp)
        Text(
            listOf(show.channel.number, show.channel.name).filter(String::isNotBlank).joinToString("  "), color = palette.primaryText, fontSize = size.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
        )
        NewYearOsdInlineCountdown(show.countdown, onVideo = true)
    }
}

/** "San Juan leads 4 to 2. Until 10:30p. Next: Postgame. Sleep in 30m." */
internal fun osdLine(show: OsdShow): String = listOfNotNull(
    show.score ?: "Live broadcast".takeIf { show.current == null },
    show.current?.let { "Until ${formatDtvCompactTime(it.endMillis)}" },
    show.next?.let { "Next: ${it.title}" },
    show.sleepMinutes?.let { "Sleep in ${it}m" }
).joinToString(". ")

@Composable
private fun OsdDescription(show: OsdShow, lines: Int, align: TextAlign) {
    val palette = GlzLooks.darkPalette
    Column(horizontalAlignment = if (align == TextAlign.Center) Alignment.CenterHorizontally else Alignment.Start, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(show.description.orEmpty(), color = palette.primaryText, fontSize = 16.sp, lineHeight = 21.sp, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align, modifier = Modifier.widthIn(max = 720.dp))
        val facts = listOfNotNull(
            show.current?.let { "${formatDtvCompactTime(it.startMillis)} to ${formatDtvCompactTime(it.endMillis)}" }, show.next?.let { "Next: ${it.title}" }
        ) + show.badges
        Text(facts.joinToString("   "), color = palette.secondaryText, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
