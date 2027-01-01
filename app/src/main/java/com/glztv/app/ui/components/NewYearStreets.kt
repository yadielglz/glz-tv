package com.glztv.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.ui.i18n.LocalGlzStrings
import com.glztv.app.ui.theme.GlzLayout
import com.glztv.app.ui.theme.GlzLayouts
import com.glztv.app.ui.theme.GlzLooks

/*
 * New Year's Eve in the Malecon and Paseo themes: fifteen lamps on the seawall that go on one by one, and a street of
 * numbers that walk by. Small in the player's corner; on the screensaver the last fifteen minutes take the whole screen.
 */

internal const val LAMPS = 15

/** One more every minute from 23:45: the last one goes on a minute before midnight. Before that, over the last six hours. */
internal fun lampsLit(state: NewYearCountdownState): Int = when (state) {
    is NewYearCountdownState.Final15Min -> (LAMPS - state.remainingSec / 60).coerceIn(0, LAMPS)
    else -> (newYearProgress(state) * LAMPS).toInt()
}

/** Five cards, the middle one being now. Null is an empty place. [done] of [of] are behind. */
internal data class WalkingNumbers(val cards: List<String?>, val done: Int, val of: Int)

internal fun walkingNumbers(state: NewYearCountdownState): WalkingNumbers? {
    fun around(now: String, unit: Int, top: Int, year: Int): WalkingNumbers {
        val behind = listOf(unit + 2, unit + 1).map { n -> "$n".takeIf { n <= top } }
        val ahead = ((unit - 1 downTo 1).map { "$it" } + "$year").take(2)
        return WalkingNumbers(behind + now + ahead + List(2 - ahead.size) { null }, (top - unit).coerceIn(0, top - 1), top)
    }
    return when (state) {
        is NewYearCountdownState.Final15Min ->
            if (state.isFinalTen) around("${state.remainingSec}", state.remainingSec, 10, state.targetYear)
            else around(state.formattedMs, state.remainingSec / 60, 15, state.targetYear).let { it.copy(done = (it.done - 1).coerceAtLeast(0)) }
        is NewYearCountdownState.OsdOnly -> around(state.formattedHms, state.remainingSec / 3600, 24, state.targetYear)
        is NewYearCountdownState.Celebration -> WalkingNumbers(listOf(null, null, "${state.targetYear}", null, null), 0, 1)
        NewYearCountdownState.None -> null
    }
}

/** True when the theme has a whole page for this moment on the screensaver. */
internal fun hasNewYearPage(layout: GlzLayout, state: NewYearCountdownState): Boolean =
    (layout == GlzLayout.Malecon || layout == GlzLayout.Paseo) && (state is NewYearCountdownState.Final15Min || state is NewYearCountdownState.Celebration)

/** The whole screen. [shift] moves what stands still for minutes, to spare OLED panels. */
@Composable
internal fun NewYearPage(state: NewYearCountdownState, shift: Modifier = Modifier) {
    if (GlzLayouts.current == GlzLayout.Malecon) MaleconPage(state, shift) else PaseoPage(state, shift)
}

private val LampOn = Color(0xFFFFF0D2)
private val LampGlow = Color(0xFFFFB870)
private val LampOff = Color(0xFF3A2A22)
private val Iron = Color(0xFF0D0806)

/** The seawall at night. [lamp] and [wall] are heights, as parts of the whole; sizes follow the width times [bold]. */
private fun DrawScope.drawSeawall(lit: Int, lamp: Float, wall: Float, bold: Float) {
    val u = size.width / 960f
    val wallY = size.height * wall
    val lampY = size.height * lamp
    drawRect(Brush.verticalGradient(0f to Color(0xFF140D16), wall to Color(0xFF4A2A2E)))
    listOf(120 to .11f, 250 to .2f, 410 to .08f, 560 to .24f, 700 to .13f, 860 to .22f).forEach { (x, y) ->
        drawCircle(Color(0xFFFFE9C8), 1.5f * u * bold, Offset(x * u, y * size.height))
    }
    // The town behind it.
    val step = (wallY - lampY) / 7f
    listOf(70 to 2, 116 to 1, 156 to 4, 250 to 2, 724 to 3, 764 to 4, 814 to 2, 860 to 3).forEach { (x, floors) ->
        drawRect(Color(0xFF22151A), Offset(x * u, wallY - step * floors), Size(48 * u, step * floors))
    }
    drawRect(Color(0xFF1B1220), Offset(0f, wallY), Size(size.width, size.height - wallY))
    drawRect(Color(0xFF6B4C3A), Offset(0f, wallY - 5 * u * bold), Size(size.width, 9 * u * bold))
    repeat(LAMPS) { i -> drawLamp(Offset((46 + i * 62) * u, lampY), wallY, 10 * u * bold, i < lit, (size.height - wallY) * 0.4f) }
}

private fun DrawScope.drawLamp(head: Offset, foot: Float, r: Float, on: Boolean, reflection: Float) {
    if (on) {
        drawCircle(LampGlow.copy(alpha = 0.20f), r * 3f, head)
        drawCircle(LampGlow.copy(alpha = 0.38f), r * 1.7f, head)
        // Its light on the water.
        if (reflection > 0f) listOf(.8f, 1.3f, .7f, 1f).forEachIndexed { i, half ->
            val y = foot + reflection * (0.22f + i * 0.24f)
            drawLine(LampGlow.copy(alpha = 0.5f), Offset(head.x - r * half, y), Offset(head.x + r * half, y), r * 0.3f, StrokeCap.Round)
        }
    }
    drawLine(Iron, Offset(head.x, head.y + r), Offset(head.x, foot), r * 0.5f)
    drawCircle(Iron, r * 1.1f, head)
    drawCircle(if (on) LampOn else LampOff, r * 0.9f, head)
}

/** A single lamp in the tag's corner: brighter every hour. */
internal fun DrawScope.drawLampMark(gone: Float, gold: Color) {
    val head = Offset(center.x, size.height * 0.3f)
    drawCircle(gold.copy(alpha = 0.15f + 0.35f * gone), size.width * 0.5f * (0.6f + 0.4f * gone), head)
    drawLine(gold, head, Offset(center.x, size.height), 2.dp.toPx(), StrokeCap.Round)
    drawCircle(gold, size.width * 0.2f, head)
}

/** Three cards of a street, the middle one lit. */
internal fun DrawScope.drawCardsMark(gold: Color) {
    val w = size.width / 4f
    val r = androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx())
    drawRoundRect(gold.copy(alpha = 0.45f), Offset(0f, size.height * 0.25f), Size(w * 0.8f, size.height * 0.5f), r)
    drawRoundRect(gold, Offset(w * 1.2f, size.height * 0.08f), Size(w * 1.6f, size.height * 0.84f), r)
    drawRoundRect(gold.copy(alpha = 0.45f), Offset(w * 3.2f, size.height * 0.25f), Size(w * 0.8f, size.height * 0.5f), r)
}

/** [scale] over 1 is the screensaver before the last fifteen minutes: no panel, only the words over the lamps. */
@Composable
internal fun MaleconCountdown(state: NewYearCountdownState, text: NewYearText, scale: Float, beat: Modifier) {
    val lit = lampsLit(state)
    val words = @Composable {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((8 * scale).dp)) {
            NewYearLabel(text.label, scale)
            Text(
                text.value, color = Color.White, fontSize = (32 * scale).sp, lineHeight = (36 * scale).sp, fontWeight = FontWeight.Bold, style = NewYearOnPicture,
                maxLines = 1, modifier = beat.graphicsLayer { transformOrigin = TransformOrigin(0f, 0.5f) }
            )
        }
    }
    if (scale > 1f) Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        words()
        Canvas(Modifier.size(460.dp, 46.dp)) {
            val u = size.width / LAMPS
            repeat(LAMPS) { i -> drawLamp(Offset((i + 0.5f) * u, size.height * 0.34f), size.height, 5.dp.toPx(), i < lit, 0f) }
        }
    } else Box(Modifier.size(244.dp, 116.dp).clip(RoundedCornerShape(14.dp))) {
        Canvas(Modifier.fillMaxSize()) { drawSeawall(lit, lamp = 0.57f, wall = 0.82f, bold = 1.7f) }
        Box(Modifier.align(Alignment.TopStart).padding(start = 14.dp, top = 8.dp)) { words() }
    }
}

@Composable
private fun MaleconPage(state: NewYearCountdownState, shift: Modifier) {
    val text = newYearText(state) ?: return
    val spanish = LocalGlzStrings.current.languageCode == "es"
    val lit = lampsLit(state)
    val left = LAMPS - lit
    val year = (state as? NewYearCountdownState.Final15Min)?.targetYear
    val big = (state as? NewYearCountdownState.Final15Min)?.isFinalTen == true || state is NewYearCountdownState.Celebration
    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) { drawSeawall(lit, lamp = 0.363f, wall = 0.598f, bold = 1f) }
        Column(Modifier.fillMaxSize().then(shift).padding(top = 30.dp, bottom = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text.value, color = Color.White, fontSize = if (big) 124.sp else 104.sp, lineHeight = if (big) 128.sp else 108.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-2).sp, style = NewYearOnPicture, maxLines = 1, modifier = newYearBeat(state)
            )
            Spacer(Modifier.weight(1f))
            Text(
                when {
                    year == null -> text.label
                    left == 0 -> if (spanish) "Todos los faroles encendidos" else "Every lamp is lit"
                    spanish -> if (left == 1) "Un farol para el $year" else "$left faroles para el $year"
                    else -> if (left == 1) "1 lamp to $year" else "$left lamps to $year"
                },
                color = Color.White, fontSize = if (year == null) 44.sp else 26.sp, fontWeight = FontWeight.Bold, style = NewYearOnPicture, maxLines = 1
            )
            if (year != null) Text(
                if (left == 0) (if (spanish) "Segundos para el $year" else "Seconds to $year") else if (spanish) "Se enciende uno cada minuto" else "One lights up every minute",
                color = Color.White.copy(alpha = 0.85f), fontSize = 17.sp, style = NewYearOnPicture, maxLines = 1, modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

/** The five cards. Each change, they walk in from the right by one place. */
@Composable
private fun WalkingCards(numbers: WalkingNumbers, small: Dp, middle: Dp, tall: Dp, gap: Dp, beat: Modifier) {
    val palette = GlzLooks.darkPalette
    val walk = remember { Animatable(0f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(numbers.cards[1], numbers.cards[3]) {
        if (first[0]) first[0] = false else {
            walk.snapTo(1f)
            walk.animateTo(0f, tween(380, easing = FastOutSlowInEasing))
        }
    }
    val radius = RoundedCornerShape(tall * 0.047f)
    Row(
        Modifier.wrapContentWidth(unbounded = true).graphicsLayer { translationX = walk.value * (small + gap).toPx() * 0.5f },
        horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically
    ) {
        numbers.cards.forEachIndexed { i, number ->
            val value = number.orEmpty()
            if (i == 2) Box(
                Modifier.size(middle, tall).border(tall * 0.011f, palette.accent, radius).padding(tall * 0.022f).clip(radius).background(palette.surface),
                contentAlignment = Alignment.Center
            ) {
                // As large as the card allows: two digits, a clock or a year.
                val share = when { value.length <= 2 -> 0.60f; value.length <= 4 -> 0.35f; value.length == 5 -> 0.30f; else -> 0.21f }
                val size = (middle.value * share * 1.06f).coerceAtMost(tall.value * 0.68f)
                Text(value, color = palette.accent, fontSize = size.sp, lineHeight = (size * 1.05f).sp, fontWeight = FontWeight.Bold, style = NewYearDigits, maxLines = 1, softWrap = false, modifier = beat)
            } else Box(
                Modifier.size(small, tall * if (i == 1 || i == 3) 0.79f else 0.65f)
                    .alpha(if (number == null) 0f else listOf(0.45f, 0.75f, 1f, 1f, 0.75f)[i])
                    .clip(radius).background(palette.surfaceLater),
                contentAlignment = Alignment.Center
            ) {
                val share = if (value.length <= 2) 0.6f else 0.36f
                Text(value, color = palette.secondaryText, fontSize = (small.value * share).sp, lineHeight = (small.value * share * 1.1f).sp, fontWeight = FontWeight.Bold, style = NewYearDigits, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
internal fun PaseoCountdown(state: NewYearCountdownState, text: NewYearText, scale: Float, beat: Modifier) {
    val numbers = walkingNumbers(state) ?: return
    val cards = @Composable {
        // At the corner the outer two are cut off by the panel.
        WalkingCards(numbers, (34 * scale).dp, (104 * scale).dp, (62 * scale).dp, (6 * scale).dp, beat)
    }
    if (scale > 1f) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        NewYearLabel(text.label, scale)
        cards()
    } else Column(
        Modifier.width(212.dp).clip(RoundedCornerShape(14.dp)).background(GlzLooks.darkPalette.ground.copy(alpha = 0.94f)).padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NewYearLabel(text.label, scale)
        cards()
    }
}

@Composable
private fun PaseoPage(state: NewYearCountdownState, shift: Modifier) {
    val numbers = walkingNumbers(state) ?: return
    val text = newYearText(state) ?: return
    val palette = GlzLooks.darkPalette
    val spanish = LocalGlzStrings.current.languageCode == "es"
    val last = state as? NewYearCountdownState.Final15Min
    Column(Modifier.fillMaxSize().background(palette.ground).then(shift), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
            Text(
                last?.let { if (spanish) "El ${it.targetYear} está a la vuelta" else "${it.targetYear} is around the corner" } ?: text.label,
                color = Color.White, fontSize = if (last == null) 40.sp else 28.sp, fontWeight = FontWeight.Bold, maxLines = 1
            )
        }
        Box(Modifier.fillMaxWidth().height(352.dp), contentAlignment = Alignment.Center) { WalkingCards(numbers, 150.dp, 320.dp, 340.dp, 16.dp, newYearBeat(state)) }
        if (last != null) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(numbers.of) { i ->
                    Box(Modifier.size(if (i == numbers.done) 26.dp else 8.dp, 8.dp).clip(RoundedCornerShape(4.dp)).background(if (i <= numbers.done) palette.accent else palette.surfaceFocus))
                }
            }
            Text(
                if (last.isFinalTen) (if (spanish) "Cada segundo pasa una tarjeta" else "One card passes every second")
                else if (spanish) "Cada minuto pasa una tarjeta" else "One card passes every minute",
                color = palette.secondaryText, fontSize = 17.sp, maxLines = 1
            )
        }
    }
}
