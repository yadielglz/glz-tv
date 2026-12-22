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
import androidx.compose.foundation.layout.widthIn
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

private const val MINI_EPG_SLOT_MS = 30L * 60 * 1000
private const val MINI_EPG_SLOTS = 4

/** The Mini EPG starts on the :00 or :30 before now, so what's on now always has a full column. */
internal fun miniEpgStart(nowMillis: Long): Long = nowMillis - Math.floorMod(nowMillis, MINI_EPG_SLOT_MS)

/** A run of half-hour columns showing one programme, or no guide data when [programme] is null. */
internal data class MiniEpgCell(val programme: Programme?, val slots: Int)

/**
 * Fits programmes to half-hour columns: each column shows the programme that fills most of it, except the
 * current column, which always shows what's on now. Odd start times (11:50) keep their real time in the label.
 */
internal fun miniEpgCells(programmes: List<Programme>, nowMillis: Long): List<MiniEpgCell> {
    val start = miniEpgStart(nowMillis)
    val cells = mutableListOf<MiniEpgCell>()
    repeat(MINI_EPG_SLOTS) { slot ->
        val from = start + slot * MINI_EPG_SLOT_MS
        fun overlap(p: Programme) = minOf(p.endMillis, from + MINI_EPG_SLOT_MS) - maxOf(p.startMillis, from)
        val onNow = if (slot == 0) programmes.lastOrNull { nowMillis >= it.startMillis && nowMillis < it.endMillis } else null
        val shown = onNow ?: programmes.filter { it.endMillis > nowMillis && overlap(it) > 0 }.maxByOrNull(::overlap)
        val last = cells.lastOrNull()
        if (last != null && last.programme == shown) cells[cells.lastIndex] = last.copy(slots = last.slots + 1)
        else cells += MiniEpgCell(shown, 1)
    }
    return cells
}

// 1.52.1.60 flat Mini EPG: same surfaces and focus language as the bluebird OSD.
private val MiniEpgSurface = Color(0xF20A0D13)
private val MiniEpgHairline = Color.White.copy(alpha = 0.09f)
private val MiniEpgDivider = Color(0xBF2B3038)
private val MiniEpgNowCell = Color(0xFF111722)
private val MiniEpgSelectedNowCell = Color(0xFF0E1C2E)

/**
 * Mini EPG opened with UP/DOWN (or CH+/CH-) while watching: a channel surfer that shows three
 * stacked channels (previous, selected, next), each with what's on now and the next 2 hours in
 * half-hour columns.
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
    val windowStart = miniEpgStart(nowMillis)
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
                .padding(top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                Modifier
                    .width(EDGE_WIDTH + CHANNEL_COLUMN_WIDTH)
                    .padding(start = EDGE_WIDTH + 28.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "GUIDE",
                    color = DtvChrome.ElectricBlueSoft,
                    fontSize = 14.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.6.sp,
                    maxLines = 1
                )
                Text(
                    text = if (switching) "▲▼ Surf   OK Watch" else "▲▼ Surf   Back Close",
                    color = DtvChrome.MutedText,
                    fontSize = 13.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            // One time per half-hour column, lined up with the cells below.
            Row(Modifier.weight(1f).padding(start = 1.dp, end = GRID_END_PADDING)) {
                repeat(MINI_EPG_SLOTS) { slot ->
                    Text(
                        text = formatDtvCompactTime(windowStart + slot * MINI_EPG_SLOT_MS),
                        color = if (slot == 0) Color.White else DtvChrome.SecondaryText,
                        fontSize = 14.sp,
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.weight(1f).padding(start = 12.dp)
                    )
                }
            }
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
                nowMillis = nowMillis
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(MiniEpgDivider))
        }
        Box(Modifier.height(4.dp))
    }
}

private val EDGE_WIDTH = 4.dp
private val CHANNEL_COLUMN_WIDTH = 280.dp
private val GRID_END_PADDING = 32.dp

@Composable
private fun MiniEpgRow(
    channel: Channel,
    isSelected: Boolean,
    isTuned: Boolean,
    guide: EpgGuide,
    nowMillis: Long
) {
    val cells = remember(channel.id, channel.streamUrl, guide, nowMillis / 60_000L) {
        miniEpgCells(guide.forChannel(channel), nowMillis)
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
                .width(EDGE_WIDTH)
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
                softWrap = false,
                // A minimum, not a fixed width: wide fonts and long numbers must never lose a digit.
                modifier = Modifier.widthIn(min = 48.dp)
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
                .padding(end = GRID_END_PADDING)
        ) {
            cells.forEachIndexed { index, (prog, slots) ->
                val isNow = if (prog == null) cells.size == 1 else nowMillis >= prog.startMillis && nowMillis < prog.endMillis
                // The divider sits inside the cell, so columns line up in every row and with the times above.
                Row(Modifier.weight(slots.toFloat()).fillMaxHeight()) {
                    if (index > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(MiniEpgDivider))
                    MiniEpgBlock(
                        title = when {
                            prog != null -> prog.title.ifBlank { "Untitled" }
                            cells.size == 1 -> channel.eventTitle.ifBlank { "No guide information" }
                            else -> "No guide information"
                        },
                        timeLabel = when {
                            prog == null -> ""
                            isNow -> "Now · until ${formatDtvCompactTime(prog.endMillis)}"
                            else -> formatDtvCompactTime(prog.startMillis)
                        },
                        isNow = isNow,
                        isSelected = isSelected,
                        progress = if (isNow && prog != null) progressOf(prog, nowMillis) else null,
                        modifier = Modifier.weight(1f)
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
