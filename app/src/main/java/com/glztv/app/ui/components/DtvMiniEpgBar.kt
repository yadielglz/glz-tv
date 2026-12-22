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
import com.glztv.app.ui.theme.GlzLooks
import androidx.compose.ui.draw.clip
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
            .background(DtvChrome.osdPanel)
            .padding(start = EDGE, end = EDGE, top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(ROW_GAP)
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (switching) "OK to watch now" else "Up or down to browse",
                color = if (switching) DtvChrome.ElectricBlueSoft else DtvChrome.SecondaryText,
                fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                modifier = Modifier.width(CHANNEL_COLUMN)
            )
            // One time per half-hour column, lined up with the blocks below.
            repeat(MINI_EPG_SLOTS) { slot ->
                Text(
                    formatDtvCompactTime(windowStart + slot * MINI_EPG_SLOT_MS),
                    color = DtvChrome.SecondaryText, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1,
                    modifier = Modifier.weight(1f).padding(start = 12.dp)
                )
            }
        }
        listOfNotNull(previous?.let { it to false }, selected to true, next?.let { it to false }).forEach { (channel, isSelected) ->
            MiniEpgRow(
                channel = channel,
                isSelected = isSelected,
                isTuned = channel.id == tunedChannel.id && channel.streamUrl == tunedChannel.streamUrl,
                guide = guide,
                nowMillis = nowMillis,
                countdown = countdownProgress.takeIf { isSelected && switching }
            )
        }
    }
}

private val EDGE = 36.dp
private val CHANNEL_COLUMN = 188.dp
private val ROW_GAP = 6.dp

@Composable
private fun MiniEpgRow(
    channel: Channel,
    isSelected: Boolean,
    isTuned: Boolean,
    guide: EpgGuide,
    nowMillis: Long,
    /** Time left before the selected channel is tuned by itself, or null when it is already on. */
    countdown: Float?
) {
    val cells = remember(channel.id, channel.streamUrl, guide, nowMillis / 60_000L) {
        miniEpgCells(guide.forChannel(channel), nowMillis)
    }
    Row(Modifier.fillMaxWidth().height(if (isSelected) 60.dp else 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.width(CHANNEL_COLUMN).padding(end = 12.dp)) {
            Text(
                channel.name, fontSize = if (isSelected) 17.sp else 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold,
                color = if (isTuned) DtvChrome.ElectricBlueSoft else if (isSelected) DtvChrome.PrimaryText else DtvChrome.SecondaryText,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                listOfNotNull(channel.number.ifBlank { null }, "watching".takeIf { isTuned }).joinToString(", "),
                color = DtvChrome.SecondaryText, fontSize = if (isSelected) 14.sp else 13.sp, lineHeight = 17.sp, maxLines = 1, softWrap = false
            )
            if (countdown != null) {
                Box(Modifier.padding(top = 4.dp)) { LookProgress(countdown.coerceIn(0f, 1f)) }
            }
        }
        cells.forEach { (prog, slots) ->
            val isNow = if (prog == null) cells.size == 1 else nowMillis >= prog.startMillis && nowMillis < prog.endMillis
            // The gap sits inside the block's share, so columns line up in every row and with the times above.
            Box(Modifier.weight(slots.toFloat()).fillMaxHeight().padding(end = ROW_GAP)) {
                MiniEpgBlock(
                    title = when {
                        prog != null -> prog.title.ifBlank { "Untitled" }
                        cells.size == 1 -> channel.eventTitle.ifBlank { "No guide information" }
                        else -> "No guide information"
                    },
                    timeLabel = when {
                        prog == null -> ""
                        isNow -> "until ${formatDtvCompactTime(prog.endMillis)}"
                        else -> formatDtvCompactTime(prog.startMillis)
                    },
                    isNow = isNow,
                    isSelected = isSelected,
                    progress = if (isNow && prog != null) progressOf(prog, nowMillis) else null
                )
            }
        }
    }
}

private fun progressOf(prog: Programme, nowMillis: Long): Float =
    ((nowMillis - prog.startMillis).toFloat() / (prog.endMillis - prog.startMillis).coerceAtLeast(1L)).coerceIn(0f, 1f)

/** One programme block, as in the Guide. The selected channel's current show takes the focus color. */
@Composable
private fun MiniEpgBlock(title: String, timeLabel: String, isNow: Boolean, isSelected: Boolean, progress: Float?) {
    val lit = isNow && isSelected
    Box(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(GlzLooks.palette.radius))
            .background(if (lit) DtvChrome.ElectricBlue else if (isNow) DtvChrome.CellFill else DtvChrome.CardFill)
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalArrangement = Arrangement.Center) {
            Text(
                title, maxLines = 1, overflow = TextOverflow.Ellipsis,
                color = if (lit) DtvChrome.OnAccent else if (isSelected || isNow) DtvChrome.PrimaryText else DtvChrome.SecondaryText,
                fontSize = if (isSelected) 16.sp else 14.sp, lineHeight = if (isSelected) 20.sp else 17.sp, fontWeight = FontWeight.SemiBold
            )
            if (timeLabel.isNotBlank()) {
                Text(
                    timeLabel, maxLines = 1, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium,
                    color = if (lit) DtvChrome.OnAccent.copy(alpha = 0.75f) else DtvChrome.SecondaryText
                )
            }
        }
        if (progress != null) Box(Modifier.align(Alignment.BottomStart)) { LookProgress(progress, onLight = lit) }
    }
}
