package com.glztv.app.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.GlzHubManager
import com.glztv.app.Programme
import com.glztv.app.data.SportsChannelMatcher
import com.glztv.app.data.SportsGame
import com.glztv.app.ui.components.LookChip
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.components.ShowArt
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.components.listedTitle
import com.glztv.app.ui.components.tvHoldable
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.theme.DtvOnVideo
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.GlzWordmark
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.formatDtvCompactTime
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.sign

private val CARD = 190.dp
private val CARD_BIG = 430.dp
private val GAP = 16.dp

/** Holding left or right walks faster and faster: there can be hundreds of channels. */
internal fun paseoStep(repeat: Int): Int = if (repeat > 30) 8 else if (repeat > 12) 3 else 1

/** The channel a typed number means: that one, or the first that starts with it. -1 when there is none. */
internal fun paseoJump(numbers: List<String>, typed: String): Int =
    numbers.indexOf(typed).takeIf { it >= 0 } ?: numbers.indexOfFirst { it.startsWith(typed) }

/** Where a card [away] from the middle has its center, measured from the middle. */
internal fun paseoCardCenter(away: Float): Dp {
    val far = abs(away)
    val first = (CARD_BIG + CARD) / 2 + GAP
    return (if (far <= 1f) first * far else first + (CARD + GAP) * (far - 1f)) * sign(away)
}

/**
 * Paseo's guide: one channel at a time. Left and right (or a number) change the channel, up are the groups and down is
 * what comes later on it. OK watches, holding OK makes it a favorite.
 */
@Composable
internal fun PaseoGuide(
    channels: List<Channel>, categories: List<String>, category: String, onCategory: (String) -> Unit,
    guide: EpgGuide, games: List<SportsGame>, now: Long, favorites: Set<String>, onToggleFavorite: (String) -> Unit,
    reminderIds: Set<String>, onWatch: (Channel) -> Unit, onToggleReminder: ((Channel, Programme) -> Unit)?,
    firstChannel: Int, firstFocus: FocusRequester, modifier: Modifier
) {
    val palette = GlzLooks.palette
    val pad = LocalTvViewport.current.safeHorizontal.coerceAtLeast(24.dp)
    val groupFocus = remember { FocusRequester() }
    var wanted by remember(category) { mutableIntStateOf(firstChannel) }
    val at = wanted.coerceIn(0, channels.lastIndex.coerceAtLeast(0))
    val channel = channels.getOrNull(at)
    var focused by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    LaunchedEffect(typed) {
        if (typed.isNotEmpty()) {
            delay(1_800L)
            typed = ""
        }
    }
    val walk = remember { Animatable(at.toFloat()) }
    LaunchedEffect(at) {
        // A long way is not walked: only the last two cards of it.
        if (abs(at - walk.value) > 4f) walk.snapTo(at - 2f * sign(at - walk.value))
        walk.animateTo(at.toFloat(), tween(240))
    }

    Column(modifier.fillMaxSize().background(palette.ground)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = pad).height(72.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            GlzWordmark(34.dp)
            LazyRow(
                Modifier.weight(1f).focusProperties { onEnter = { runCatching { groupFocus.requestFocus() } } }.focusGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                items(categories, key = { it }) { cat ->
                    val selected = cat.equals(category, true)
                    LookChip(
                        if (cat == "ALL") "All" else guideCategoryLabel(cat),
                        { onCategory(cat); runCatching { firstFocus.requestFocus() } },
                        if (selected) Modifier.focusRequester(groupFocus) else Modifier, selected = selected, height = 36.dp, fontSize = 16.sp
                    )
                }
            }
            Text(formatDtvCompactTime(now), color = palette.primaryText, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        BoxWithConstraints(
            Modifier.weight(1f).fillMaxWidth().clipToBounds()
                .focusRequester(firstFocus)
                .onPreviewKeyEvent { e ->
                    val event = e.nativeKeyEvent
                    val code = event.keyCode
                    val digit = when (code) {
                        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_0
                        in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> code - KeyEvent.KEYCODE_NUMPAD_0
                        else -> null
                    }
                    val way = when (code) {
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_CHANNEL_DOWN -> -1
                        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_CHANNEL_UP -> 1
                        else -> 0
                    }
                    if (digit == null && way == 0) return@onPreviewKeyEvent false
                    if (event.action == KeyEvent.ACTION_DOWN) {
                        // From "wanted", not from what is drawn: keys can come faster than frames.
                        if (way != 0) wanted = (wanted.coerceIn(0, channels.lastIndex.coerceAtLeast(0)) + way * paseoStep(event.repeatCount)).coerceIn(0, channels.lastIndex.coerceAtLeast(0))
                        else if (digit != null && event.repeatCount == 0) {
                            typed = (typed + digit).takeLast(5)
                            paseoJump(channels.map { it.number.trim() }, typed).takeIf { it >= 0 }?.let { wanted = it }
                        }
                    }
                    true
                }
                .tvHoldable({ focused = it }, { channel?.let(onWatch) }, { channel?.let { onToggleFavorite(it.id) } }),
            contentAlignment = Alignment.Center
        ) {
            val tall = (maxHeight - 20.dp).coerceIn(140.dp, 276.dp)
            if (channels.isEmpty()) Box(
                Modifier.size(CARD_BIG, tall).focusRing(focused, palette.cardRadius).clip(RoundedCornerShape(palette.cardRadius)).background(palette.surface).padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    if (category == "FAVORITES") "No favorites yet. Hold OK on a channel to add it." else "No channels here right now.",
                    color = palette.primaryText, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold
                )
            }
            val from = (floor(walk.value).toInt() - 2).coerceAtLeast(0)
            val to = (ceil(walk.value).toInt() + 2).coerceAtMost(channels.lastIndex)
            for (i in from..to) key(i, channels[i].id) {
                val away = i - walk.value
                val near = (1f - abs(away)).coerceIn(0f, 1f)
                ChannelCard(
                    channels[i], guide, games, now, big = i == at, favorite = channels[i].id in favorites,
                    Modifier.offset { IntOffset(paseoCardCenter(i - walk.value).roundToPx(), 0) }
                        .size(lerp(CARD, CARD_BIG, near), lerp(tall * 0.84f, tall, near)).focusRing(focused && i == at, palette.cardRadius)
                )
            }
        }
        val later = remember(channel?.id, guide, now) { channel?.let { ch -> guide.forChannel(ch).filter { it.startMillis > now }.take(2) }.orEmpty() }
        Row(Modifier.fillMaxWidth().padding(start = pad, end = pad, top = 14.dp).height(64.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (channel != null) later.forEach { show ->
                val reminded = GlzHubManager.reminderId(GlzHubManager.canonicalChannelKey(channel.id.ifBlank { channel.name }), show.startMillis) in reminderIds
                LaterCard(show, if (reminded) "Reminder set" else "Later on ${channel.name}", reminded) { onToggleReminder?.invoke(channel, show) }
            }
            if (later.size == 1) Spacer(Modifier.weight(1f))
            if (channel != null && later.isEmpty()) Text("Nothing listed for later on ${channel.name}", color = palette.secondaryText, fontSize = 16.sp, modifier = Modifier.align(Alignment.CenterVertically))
        }
        Text(
            if (typed.isNotEmpty()) "Channel $typed" else "Left and right change the channel, down goes to what’s later. Hold OK for favorites.",
            color = if (typed.isNotEmpty()) palette.accentSoft else palette.secondaryText, fontSize = 16.sp, maxLines = 1,
            modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 18.dp, bottom = 22.dp)
        )
    }
}

@Composable
private fun ChannelCard(channel: Channel, guide: EpgGuide, games: List<SportsGame>, now: Long, big: Boolean, favorite: Boolean, modifier: Modifier) {
    val shade = DtvOnVideo.ScreenBg
    val prog = remember(channel.id, guide, now) { guide.nowProgrammeForChannel(channel, now) }
    val title = remember(channel.id, guide, games, now) { SportsChannelMatcher.resolveChannelShowTitle(channel, guide, games, now) }
    Box(modifier.clip(RoundedCornerShape(GlzLooks.palette.cardRadius))) {
        ShowArt(channel, prog?.iconUrl, guide, Modifier.fillMaxSize(), logoAlignment = BiasAlignment(0f, -0.4f))
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to shade.copy(alpha = 0.80f), 1f to shade.copy(alpha = 0.95f)))
                .padding(start = if (big) 22.dp else 14.dp, end = if (big) 22.dp else 14.dp, top = 40.dp, bottom = if (big) 18.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (big) 6.dp else 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    listOf(channel.number, channel.name).filter(String::isNotBlank).joinToString("  "), color = Color.White, fontSize = if (big) 17.sp else 14.sp,
                    fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                )
                if (favorite) Icon(Icons.Default.Star, "Favorite", tint = DtvOnVideo.Gold, modifier = Modifier.size(if (big) 17.dp else 14.dp))
            }
            Text(
                listedTitle(title, prog, channel), color = Color.White, fontSize = if (big) 28.sp else 17.sp, lineHeight = if (big) 33.sp else 21.sp,
                fontWeight = FontWeight.Bold, maxLines = if (big) 2 else 1, overflow = TextOverflow.Ellipsis
            )
            if (big && prog != null) Text("On now, until ${formatDtvCompactTime(prog.endMillis)}", color = Color.White, fontSize = 16.sp, maxLines = 1)
            if (prog != null) LookProgress((now - prog.startMillis).toFloat() / (prog.endMillis - prog.startMillis).coerceAtLeast(1L), Modifier.fillMaxWidth(), onVideo = true)
        }
    }
}

@Composable
private fun RowScope.LaterCard(show: Programme, sub: String, reminded: Boolean, onClick: () -> Unit) {
    val palette = GlzLooks.palette
    var focused by remember { mutableStateOf(false) }
    val text = if (focused) palette.onAccent else palette.primaryText
    Row(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(palette.cardRadius)).background(if (focused) palette.accent else palette.surface)
            .tvPressable({ focused = it }, onClick).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(formatDtvCompactTime(show.startMillis), color = if (focused) text else palette.accentSoft, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Column(Modifier.weight(1f)) {
            Text(show.title, color = text, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (focused && !reminded) "Press OK for a reminder" else sub, color = if (focused) text else palette.secondaryText, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (reminded) Icon(Icons.Default.NotificationsActive, null, tint = if (focused) text else palette.gold, modifier = Modifier.size(20.dp))
    }
}
