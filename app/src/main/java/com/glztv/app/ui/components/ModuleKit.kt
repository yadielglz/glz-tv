package com.glztv.app.ui.components

import android.view.KeyEvent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** What the Stage, Index and Dial themes of Movies, Radio and Apps share. */

private const val HOLD_MILLIS = 550L

internal fun isOkKey(code: Int) =
    code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER

/** 1 to 9 on a remote's number keys, or null. */
internal fun numberKey(code: Int): Int? = when (code) {
    in KeyEvent.KEYCODE_1..KeyEvent.KEYCODE_9 -> code - KeyEvent.KEYCODE_0
    in KeyEvent.KEYCODE_NUMPAD_1..KeyEvent.KEYCODE_NUMPAD_9 -> code - KeyEvent.KEYCODE_NUMPAD_0
    else -> null
}

/**
 * OK and hold OK. It acts when OK is let go, and only if it was also pressed here: the end of the press that opened
 * this screen, or moved the focus here, does nothing.
 */
fun Modifier.tvHoldable(onFocus: (Boolean) -> Unit, onClick: () -> Unit, onHold: (() -> Unit)? = null): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    val click by rememberUpdatedState(onClick)
    val hold by rememberUpdatedState(onHold)
    val press = remember { HeldPress() }
    this
        .onFocusChanged {
            if (!it.isFocused) press.end()
            onFocus(it.isFocused)
        }
        .onPreviewKeyEvent { event ->
            val native = event.nativeKeyEvent
            if (!isOkKey(native.keyCode)) return@onPreviewKeyEvent false
            if (native.action == KeyEvent.ACTION_DOWN && native.repeatCount == 0) {
                press.end()
                press.armed = true
                if (hold != null) press.job = scope.launch {
                    delay(HOLD_MILLIS)
                    press.armed = false
                    hold?.invoke()
                }
            } else if (native.action == KeyEvent.ACTION_UP) {
                val pressedHere = press.armed
                press.end()
                if (pressedHere) click()
            }
            true
        }
        .clickable(interactionSource = interaction, indication = null) { click() }
}

private class HeldPress {
    var armed = false
    var job: Job? = null
    fun end() {
        armed = false
        job?.cancel()
        job = null
    }
}

/** Left and right change [index] inside one focusable strip. At its ends the focus moves on. */
fun Modifier.stepWithDpad(index: Int, count: Int, onIndex: (Int) -> Unit): Modifier = onPreviewKeyEvent { event ->
    val step = when (event.nativeKeyEvent.keyCode) {
        KeyEvent.KEYCODE_DPAD_LEFT -> -1
        KeyEvent.KEYCODE_DPAD_RIGHT -> 1
        else -> 0
    }
    val next = index + step
    if (step == 0 || next !in 0 until count) false
    else {
        if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) onIndex(next)
        true
    }
}

/** What OK and hold OK do on the focused item. */
@Composable
fun OkHints(ok: String, hold: String?, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) = Text(
    listOfNotNull(ok, hold).joinToString("  ·  "), color = DtvChrome.ElectricBlueSoft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
    maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align, modifier = modifier
)

/** Categories at the left of Index. Moving over one selects it; coming back from the list lands on the selected one. */
@Composable
fun <T> IndexMenu(
    entries: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, selectedFocus: FocusRequester,
    modifier: Modifier = Modifier, bottomPadding: Dp = 20.dp
) {
    val list = rememberLazyListState(entries.indexOf(selected).coerceAtLeast(0))
    LazyColumn(
        modifier.focusProperties { onEnter = { runCatching { selectedFocus.requestFocus() } } }.focusGroup(),
        state = list,
        contentPadding = PaddingValues(top = 6.dp, bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items(entries) { entry ->
            val isSelected = entry == selected
            var focused by remember { mutableStateOf(false) }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(40.dp)
                    .then(if (isSelected) Modifier.focusRequester(selectedFocus) else Modifier)
                    .clip(RoundedCornerShape(GlzLooks.palette.radius))
                    .background(if (focused) DtvChrome.ElectricBlue else if (isSelected) DtvChrome.CellFill else DtvChrome.ScreenBg)
                    .tvHoldable({ now ->
                        if (now && !focused && !isSelected) onSelect(entry)
                        focused = now
                    }, { onSelect(entry) })
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    label(entry), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (focused) DtvChrome.OnAccent else if (isSelected) DtvChrome.ElectricBlueSoft else DtvChrome.SecondaryText
                )
            }
        }
    }
}

/** A row of the details panel in Index: "Open", "Hide". */
@Composable
fun PanelAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(GlzLooks.palette.radius))
            .background(if (focused) DtvChrome.ElectricBlue else DtvChrome.CellFill)
            .tvHoldable({ focused = it }, onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            label, color = if (focused) DtvChrome.OnAccent else DtvChrome.PrimaryText, fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

/** Categories on a tape under a fixed needle. */
@Composable
fun DialTape(labels: List<String>, index: Int, onIndex: (Int) -> Unit, modifier: Modifier = Modifier, spacing: Dp = 164.dp) {
    var focused by remember { mutableStateOf(false) }
    val at by animateFloatAsState(index.toFloat(), spring(stiffness = 500f), label = "tape")
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(68.dp)
            .stepWithDpad(index, labels.size, onIndex)
            .tvHoldable({ focused = it }, {})
            .clipToBounds()
    ) {
        val center = maxWidth / 2
        DialTicks(Modifier.fillMaxWidth().height(22.dp).align(Alignment.TopStart), tick = spacing / 10, every = 5) { at * 10 }
        val spacingPx = with(LocalDensity.current) { spacing.toPx() }
        for (i in (index - 6).coerceAtLeast(0)..(index + 6).coerceAtMost(labels.lastIndex)) {
            val current = i == index
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = (center - spacing / 2).coerceAtLeast(0.dp))
                    .width(spacing)
                    .graphicsLayer { translationX = (i - at) * spacingPx },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    labels[i], fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (current && focused) DtvChrome.OnAccent else if (current) DtvChrome.ElectricBlueSoft else DtvChrome.SecondaryText,
                    modifier = Modifier
                        .clip(RoundedCornerShape(GlzLooks.palette.radius))
                        .background(if (current && focused) DtvChrome.ElectricBlue else DtvChrome.ScreenBg)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }
        DialNeedle(Modifier.align(Alignment.TopCenter).height(28.dp))
    }
}

@Composable
fun DialNeedle(modifier: Modifier = Modifier) =
    Box(modifier.width(4.dp).clip(RoundedCornerShape(2.dp)).background(DtvChrome.LiveRed))

/** Ticks that slide under the needle. [at] is the tick in the middle; every [every]th one is long. */
@Composable
fun DialTicks(modifier: Modifier, tick: Dp, every: Int, at: () -> Float) {
    val long = DtvChrome.MutedText
    val short = DtvChrome.FocusFill
    Canvas(modifier) {
        val middle = at()
        val step = tick.toPx()
        val half = (size.width / 2 / step).roundToInt() + 1
        for (i in middle.roundToInt() - half..middle.roundToInt() + half) {
            val isLong = Math.floorMod(i, every) == 0
            val h = if (isLong) size.height else size.height * 0.62f
            drawRect(if (isLong) long else short, Offset(size.width / 2 + (i - middle) * step - 1.dp.toPx(), size.height - h), Size(2.dp.toPx(), h))
        }
    }
}

/**
 * Pictures that slide through a fixed middle. One focusable strip draws the ones around [index], so a long list costs
 * no more than a short one.
 */
@Composable
fun DialReel(
    count: Int, index: Int, onIndex: (Int) -> Unit, onOk: () -> Unit, onHold: (() -> Unit)?, itemKey: (Int) -> Any,
    modifier: Modifier = Modifier, width: Dp = 176.dp, height: Dp = 264.dp, content: @Composable (Int) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val at = animateFloatAsState(index.toFloat(), spring(stiffness = 420f), label = "reel")
    val radius = GlzLooks.palette.radius
    Box(
        modifier
            .fillMaxWidth()
            .height(height + 10.dp)
            .stepWithDpad(index, count, onIndex)
            .tvHoldable({ focused = it }, onOk, onHold)
            .clipToBounds(),
        contentAlignment = Alignment.Center
    ) {
        // The farthest first, so that the one in the middle is on top.
        val around = ((index - REEL_SIDE).coerceAtLeast(0)..(index + REEL_SIDE).coerceAtMost(count - 1)).sortedByDescending { abs(it - index) }
        for (i in around) androidx.compose.runtime.key(itemKey(i)) {
            Box(
                Modifier
                    .width(width)
                    .height(height)
                    .graphicsLayer {
                        val away = i - at.value
                        translationX = reelOffset(away) * width.toPx()
                        val scale = reelScale(away)
                        scaleX = scale
                        scaleY = scale
                        alpha = reelAlpha(away)
                    }
                    .focusRing(focused && i == index, radius)
                    .clip(RoundedCornerShape(radius))
                    .background(DtvChrome.CellFill)
            ) { content(i) }
        }
    }
}

private const val REEL_SIDE = 4
private val REEL_OFFSETS = floatArrayOf(0f, 0.98f, 1.84f, 2.6f, 3.3f)
private val REEL_SCALES = floatArrayOf(1f, 0.81f, 0.76f, 0.6f, 0.5f)
private val REEL_ALPHAS = floatArrayOf(1f, 1f, 0.75f, 0.5f, 0f)

private fun between(steps: FloatArray, away: Float): Float {
    val d = abs(away).coerceAtMost((steps.size - 1).toFloat())
    val low = d.toInt().coerceAtMost(steps.size - 2)
    return steps[low] + (steps[low + 1] - steps[low]) * (d - low)
}

/** Places of the reel's pictures, in widths from the middle. */
internal fun reelOffset(away: Float): Float = between(REEL_OFFSETS, away) * if (away < 0) -1 else 1
internal fun reelScale(away: Float): Float = between(REEL_SCALES, away)
internal fun reelAlpha(away: Float): Float = between(REEL_ALPHAS, away)

/** Loading, or why a screen is empty. */
@Composable
fun ModuleEmpty(text: String, modifier: Modifier = Modifier) = Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Row { Text(text, color = DtvChrome.SecondaryText, fontSize = 16.sp) }
}
