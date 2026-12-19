package com.glztv.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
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

private val MiniEpgGradient = Brush.verticalGradient(
    listOf(Color(0xF20B1220), Color(0xF5070B14))
)

/**
 * Mini EPG opened with DOWN while watching: a channel surfer that shows three stacked channels
 * (previous, selected, next), each with what's on now and the next 2 hours. UP/DOWN surf, staying
 * on a channel tunes to it when the countdown runs out (like the Channel Surfer), OK tunes right
 * away, BACK closes.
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
            .widthIn(max = 1100.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(MiniEpgGradient)
            .border(1.dp, DtvChrome.Divider, RoundedCornerShape(4.dp))
    ) {
        // Top accent doubles as the surf countdown when the selected channel isn't the one playing.
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (switching) Color.White.copy(alpha = 0.12f) else DtvChrome.ElectricBlue)
        ) {
            if (switching) {
                Box(
                    Modifier
                        .fillMaxWidth(countdownProgress.coerceIn(0f, 1f))
                        .height(2.dp)
                        .background(DtvChrome.ElectricBlue)
                )
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "GUIDE",
                color = DtvChrome.ElectricBlueSoft,
                fontSize = 12.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.width(CHANNEL_COLUMN_WIDTH)
            )
            Text(
                text = "NOW · ${formatDtvCompactTime(nowMillis)} – ${formatDtvCompactTime(windowEnd)}",
                color = DtvChrome.SecondaryText,
                fontSize = 12.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (switching) "▲▼ SURF · OK WATCH NOW · BACK CLOSE" else "▲▼ SURF · BACK CLOSE",
                color = DtvChrome.MutedText,
                fontSize = 11.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.SemiBold
            )
        }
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
        }
        Box(Modifier.height(6.dp))
    }
}

private val CHANNEL_COLUMN_WIDTH = 230.dp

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
    val rowShape = RoundedCornerShape(3.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .height(if (isSelected) 54.dp else 44.dp)
            .clip(rowShape)
            .background(if (isSelected) DtvChrome.ElectricBlue.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.04f))
            .then(if (isSelected) Modifier.border(1.5.dp, DtvChrome.ElectricBlue, rowShape) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            Modifier
                .width(CHANNEL_COLUMN_WIDTH)
                .fillMaxHeight()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = channel.number.ifBlank { "—" },
                color = DtvChrome.ElectricBlueSoft,
                fontSize = 14.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            GoogleTvChannelLogo(
                channel = channel,
                size = if (isSelected) 36.dp else 30.dp,
                guide = guide,
                shape = RoundedCornerShape(3.dp)
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = channel.name,
                    color = Color.White,
                    fontSize = if (isSelected) 15.sp else 13.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isTuned) {
                    Text(
                        text = "● WATCHING",
                        color = Color(0xFFFF4D4D),
                        fontSize = 10.sp,
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }
        Row(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .padding(vertical = 4.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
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
                programmes.forEach { prog ->
                    val clippedStart = maxOf(prog.startMillis, nowMillis)
                    val clippedEnd = minOf(prog.endMillis, windowEnd)
                    val share = ((clippedEnd - clippedStart).toFloat() / MINI_EPG_WINDOW_MS).coerceAtLeast(0.06f)
                    val isNow = prog.startMillis <= nowMillis
                    MiniEpgBlock(
                        title = prog.title.ifBlank { "Untitled" },
                        timeLabel = if (isNow) "NOW · until ${formatDtvCompactTime(prog.endMillis)}" else formatDtvCompactTime(prog.startMillis),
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

@Composable
private fun MiniEpgBlock(
    title: String,
    timeLabel: String,
    isNow: Boolean,
    isSelected: Boolean,
    progress: Float?,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(2.dp)
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clip(shape)
            .background(
                when {
                    isNow && isSelected -> Color(0xFF1E3A5F)
                    isNow -> Color(0xFF162236)
                    else -> Color(0xFF0F1826)
                }
            )
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = title,
            color = if (isNow) Color.White else DtvChrome.SecondaryText,
            fontSize = 13.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = if (isNow) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (timeLabel.isNotBlank()) {
            Text(
                text = timeLabel,
                color = if (isNow) DtvChrome.ElectricBlueSoft else DtvChrome.MutedText,
                fontSize = 10.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        if (progress != null) {
            Box(
                Modifier
                    .padding(top = 2.dp)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.15f))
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
