package com.glztv.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.Programme
import com.glztv.app.ui.theme.BarlowCondensedFontFamily
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.formatDtvCompactTime

/** How far ahead the Mini EPG shows programmes. */
const val MINI_EPG_WINDOW_MS = 2L * 60 * 60 * 1000

// 1.52.1.60 flat Mini EPG: same surfaces and focus language as the bluebird OSD.
private val MiniEpgSurface = Color(0xF20A0D13)
private val MiniEpgHairline = Color.White.copy(alpha = 0.09f)
private val MiniEpgDivider = Color(0xBF2B3038)
private val MiniEpgNowCell = Color(0xFF111722)
private val MiniEpgSelectedNowCell = Color(0xFF0E1C2E)

/**
 * Mini EPG opened with UP/DOWN (or CH+/CH-) while watching: a channel surfer that shows three
 * stacked channels (previous, selected, next), each with what's on now and the next 2 hours.
 * UP/DOWN surf, staying on a channel tunes to it when the countdown runs out, OK tunes right
 * away, BACK closes. Flat, full width, docked to the bottom edge.
 */
@Composable
fun DtvMiniEpgBar(
    previous: Channel?,
    selected: Channel,
    next: Channel?,
    tunedChannel: Channel,
    guide: EpgGuide,
    nowMillis: Long,
    modifier: Modifier = Modifier,
    /** 1 → 0 over the dwell time; the selected channel is tuned when it reaches 0. */
    countdownProgress: Float = 1f
) {
    val windowEnd = nowMillis + MINI_EPG_WINDOW_MS
    val switching = !(selected.id == tunedChannel.id && selected.streamUrl == tunedChannel.streamUrl)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MiniEpgSurface)
    ) {
        // Hairline top edge; the surf countdown runs along it as a 3 dp blue bar.
        Box(
            Modifier
                .fillMaxWidth()
                .height(3.dp)
                .background(MiniEpgHairline)
        ) {
            Box(
                Modifier
                    .fillMaxWidth(if (switching) countdownProgress.coerceIn(0f, 1f) else 1f)
                    .height(3.dp)
                    .background(if (switching) DtvChrome.ElectricBlue else Color.Transparent)
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 36.dp, end = 36.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "GUIDE",
                color = DtvChrome.ElectricBlueSoft,
                fontSize = 14.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.6.sp,
                modifier = Modifier.width(CHANNEL_COLUMN_WIDTH)
            )
            Text(
                text = "${formatDtvCompactTime(nowMillis)} – ${formatDtvCompactTime(windowEnd)}",
                color = DtvChrome.SecondaryText,
                fontSize = 14.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (switching) "▲▼ Surf    OK Watch now    Back Close" else "▲▼ Surf    Back Close",
                color = DtvChrome.MutedText,
                fontSize = 13.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.SemiBold
            )
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(MiniEpgDivider))
        listOfNotNull(
            previous?.let { it to false },
            selected to true,
            next?.let { it to false }
        ).forEach { (channel, isSelected) ->
            MiniEpgRow(
                channel = channel,
                isSelected = isSelected,
                isTuned = channel.id == tunedChannel.id && channel.streamUrl == tunedChannel.streamUrl,
                guide = guide,
                nowMillis = nowMillis,
                windowEnd = windowEnd
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(MiniEpgDivider))
        }
        Box(Modifier.height(4.dp))
    }
}

private val CHANNEL_COLUMN_WIDTH = 260.dp

@Composable
private fun MiniEpgRow(
    channel: Channel,
    isSelected: Boolean,
    isTuned: Boolean,
    guide: EpgGuide,
    nowMillis: Long,
    windowEnd: Long
) {
    val programmes = remember(channel.id, channel.streamUrl, guide, nowMillis / 60_000L) {
        guide.forChannel(channel)
            .filter { it.endMillis > nowMillis && it.startMillis < windowEnd }
            .sortedBy { it.startMillis }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isSelected) 58.dp else 46.dp)
            .background(if (isSelected) Color.Black else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Selected row: 4 dp blue edge, the OSD's focus bar turned on its side.
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(if (isSelected) DtvChrome.ElectricBlue else Color.Transparent)
        )
        Row(
            Modifier
                .width(CHANNEL_COLUMN_WIDTH)
                .fillMaxHeight()
                .padding(start = 28.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = channel.number.ifBlank { "—" },
                color = if (isSelected) Color.White else DtvChrome.SecondaryText,
                fontSize = if (isSelected) 18.sp else 16.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.width(40.dp)
            )
            GoogleTvChannelLogo(
                channel = channel,
                size = if (isSelected) 36.dp else 30.dp,
                guide = guide,
                shape = RoundedCornerShape(4.dp)
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = channel.name,
                    color = if (isSelected) Color.White else DtvChrome.PrimaryText,
                    fontSize = if (isSelected) 17.sp else 15.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isTuned) {
                    com.glztv.app.ui.theme.DtvBadge(
                        text = "WATCHING",
                        color = Color(0xFFDC2626),
                        dot = true,
                        height = 18.dp
                    )
                }
            }
        }
        Box(Modifier.width(1.dp).fillMaxHeight().background(MiniEpgDivider))
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(end = 32.dp)
        ) {
            if (programmes.isEmpty()) {
                MiniEpgBlock(
                    title = channel.eventTitle.takeIf { it.isNotBlank() } ?: "No guide information",
                    timeLabel = "",
                    isNow = true,
                    isSelected = isSelected,
                    progress = null,
                    modifier = Modifier.weight(1f)
                )
            } else {
                programmes.forEachIndexed { index, prog ->
                    val clippedStart = maxOf(prog.startMillis, nowMillis)
                    val clippedEnd = minOf(prog.endMillis, windowEnd)
                    val share = ((clippedEnd - clippedStart).toFloat() / MINI_EPG_WINDOW_MS).coerceAtLeast(0.06f)
                    val isNow = prog.startMillis <= nowMillis
                    if (index > 0) {
                        Box(Modifier.width(1.dp).fillMaxHeight().background(MiniEpgDivider))
                    }
                    MiniEpgBlock(
                        title = prog.title.ifBlank { "Untitled" },
                        timeLabel = if (isNow) "Until ${formatDtvCompactTime(prog.endMillis)}" else formatDtvCompactTime(prog.startMillis),
                        isNow = isNow,
                        isSelected = isSelected,
                        progress = if (isNow) progressOf(prog, nowMillis) else null,
                        modifier = Modifier.weight(share)
                    )
                }
            }
        }
    }
}

private fun progressOf(prog: Programme, nowMillis: Long): Float =
    ((nowMillis - prog.startMillis).toFloat() / (prog.endMillis - prog.startMillis).coerceAtLeast(1L)).coerceIn(0f, 1f)

/** One flat programme cell: title over time, with a 2 dp progress line along the bottom for "now". */
@Composable
private fun MiniEpgBlock(
    title: String,
    timeLabel: String,
    isNow: Boolean,
    isSelected: Boolean,
    progress: Float?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .background(
                when {
                    isNow && isSelected -> MiniEpgSelectedNowCell
                    isNow -> MiniEpgNowCell
                    else -> Color.Transparent
                }
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                color = when {
                    isNow -> Color.White
                    isSelected -> DtvChrome.PrimaryText
                    else -> DtvChrome.SecondaryText
                },
                fontSize = if (isSelected) 16.sp else 14.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = if (isNow) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (timeLabel.isNotBlank()) {
                Text(
                    text = timeLabel,
                    color = if (isNow) DtvChrome.ElectricBlueSoft else DtvChrome.MutedText,
                    fontSize = 12.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
        if (progress != null) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.10f))
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progress)
                        .height(2.dp)
                        .background(DtvChrome.ElectricBlue)
                )
            }
        }
    }
}
