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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.ui.i18n.LocalGlzStrings
import com.glztv.app.ui.screens.drawHorizon
import com.glztv.app.ui.screens.newYearScene
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvOnVideo
import com.glztv.app.ui.theme.GlzLayout
import com.glztv.app.ui.theme.GlzLayouts
import com.glztv.app.ui.theme.GlzTimeZoneSync
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * New Year's Eve, codename "medianoche". Each theme counts down in its own way (Caribe: the sun comes up; Flamboyan:
 * blocks; Coqui: one tall number; Ceiba: a tree ring that closes; Tide: water that rises; Malecon: lamps on the seawall;
 * Paseo: numbers that walk by, both in NewYearStreets.kt), small in the player's corner
 * and large on the screensaver. Everything is drawn over a picture, so colors come from [DtvOnVideo].
 */

const val NEW_YEAR_PREVIEW_SEC = 24

/** "Hide the New Year countdown" in the player's options. Until the app starts again. */
var newYearCountdownHidden by mutableStateOf(false)

sealed interface NewYearCountdownState {
    data object None : NewYearCountdownState
    data class OsdOnly(val targetYear: Int, val formattedHms: String, val remainingSec: Int) : NewYearCountdownState {
        /** The last six hours: a small tag in the corner. */
        val showsTag: Boolean get() = remainingSec <= 6 * 3600
    }
    data class Final15Min(
        val targetYear: Int,
        val formattedMs: String,
        val remainingSec: Int,
        val isFinalTen: Boolean
    ) : NewYearCountdownState
    data class Celebration(val targetYear: Int) : NewYearCountdownState
}

/**
 * Where New Year's Eve stands, by the site's clock:
 * - Dec 31 until 23:45 -> OsdOnly (in the player panel; from 18:00 also a tag in the corner)
 * - Dec 31, 23:45:00..23:59:59 -> Final15Min (the theme's countdown in the corner)
 * - Jan 1,  00:00:00..00:02:00 -> Celebration
 * - previewElapsedSec != null  -> a demo: ten seconds, then the celebration
 */
fun computeNewYearCountdown(
    nowMillis: Long = System.currentTimeMillis(),
    previewElapsedSec: Int? = null
): NewYearCountdownState {
    val cal = Calendar.getInstance(GlzTimeZoneSync.activeTimeZone()).apply { timeInMillis = nowMillis }
    val year = cal.get(Calendar.YEAR)

    if (previewElapsedSec != null) {
        val targetYear = year + 1
        return when {
            previewElapsedSec in 0..9 -> {
                val rem = 10 - previewElapsedSec
                NewYearCountdownState.Final15Min(
                    targetYear = targetYear,
                    formattedMs = String.format(Locale.US, "0:%02d", rem),
                    remainingSec = rem,
                    isFinalTen = true
                )
            }
            previewElapsedSec in 10..NEW_YEAR_PREVIEW_SEC -> NewYearCountdownState.Celebration(targetYear)
            else -> NewYearCountdownState.None
        }
    }

    val month = cal.get(Calendar.MONTH)
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    val minute = cal.get(Calendar.MINUTE)
    val second = cal.get(Calendar.SECOND)

    // Jan 1, 00:00:00 .. 00:02:00 -> Midnight Celebration
    if (month == Calendar.JANUARY && day == 1 && hour == 0 && (minute < 2 || (minute == 2 && second == 0))) {
        return NewYearCountdownState.Celebration(targetYear = year)
    }

    // Dec 31 -> Countdown to midnight
    if (month == Calendar.DECEMBER && day == 31) {
        val secondsElapsedToday = hour * 3600 + minute * 60 + second
        val remainingSec = (86_400 - secondsElapsedToday).coerceAtLeast(1)
        val targetYear = year + 1
        return if (remainingSec <= 900) {
            val mins = remainingSec / 60
            val secs = remainingSec % 60
            NewYearCountdownState.Final15Min(
                targetYear = targetYear,
                formattedMs = String.format(Locale.US, "%d:%02d", mins, secs),
                remainingSec = remainingSec,
                isFinalTen = remainingSec <= 10
            )
        } else {
            val hrs = remainingSec / 3600
            val mins = (remainingSec % 3600) / 60
            val secs = remainingSec % 60
            NewYearCountdownState.OsdOnly(
                targetYear = targetYear,
                formattedHms = String.format(Locale.US, "%d:%02d:%02d", hrs, mins, secs),
                remainingSec = remainingSec
            )
        }
    }

    return NewYearCountdownState.None
}

internal val NewYearDigits = TextStyle(fontFeatureSettings = "tnum")
internal val NewYearOnPicture = TextStyle(fontFeatureSettings = "tnum", shadow = Shadow(Color(0xB3000000), Offset(0f, 2f), 10f))

internal data class NewYearText(val label: String, val value: String)

/** "2027 in" / "5:42:10", and "Happy New Year" / "2027" after midnight. */
@Composable
internal fun newYearText(state: NewYearCountdownState): NewYearText? {
    val spanish = LocalGlzStrings.current.languageCode == "es"
    fun until(year: Int) = if (spanish) "$year en" else "$year in"
    return when (state) {
        is NewYearCountdownState.OsdOnly -> NewYearText(until(state.targetYear), state.formattedHms)
        is NewYearCountdownState.Final15Min -> NewYearText(until(state.targetYear), if (state.isFinalTen) "${state.remainingSec}" else state.formattedMs)
        is NewYearCountdownState.Celebration -> NewYearText(if (spanish) "Feliz año nuevo" else "Happy New Year", "${state.targetYear}")
        NewYearCountdownState.None -> null
    }
}

/** How much of the last six hours is gone, and from 23:45 how much of the last 15 minutes. */
internal fun newYearProgress(state: NewYearCountdownState): Float = when (state) {
    is NewYearCountdownState.Final15Min -> 1f - state.remainingSec / 900f
    is NewYearCountdownState.Celebration -> 1f
    is NewYearCountdownState.OsdOnly -> (1f - state.remainingSec / (6 * 3600f)).coerceAtLeast(0f)
    NewYearCountdownState.None -> 0f
}

/** The line in the player's panel, all of December 31. */
@Composable
fun NewYearOsdInlineCountdown(state: NewYearCountdownState, modifier: Modifier = Modifier, onVideo: Boolean = false) {
    val text = newYearText(state) ?: return
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(text.label, color = if (onVideo) DtvOnVideo.SecondaryText else DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1)
        Text(text.value, color = if (onVideo) DtvOnVideo.Gold else DtvChrome.Gold, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, style = NewYearDigits, maxLines = 1)
    }
}

/** What sits in the player's top right corner: a tag for six hours, then the theme's countdown. */
@Composable
fun NewYearCorner(state: NewYearCountdownState, modifier: Modifier = Modifier) {
    // It is there for hours: it moves a little every minute to spare OLED panels.
    val minute = when (state) {
        is NewYearCountdownState.OsdOnly -> state.remainingSec / 60
        is NewYearCountdownState.Final15Min -> state.remainingSec / 60
        else -> 0
    }
    Box(modifier.offset(x = (-(minute % 4) * 2).dp, y = (minute / 4 % 3 * 2).dp)) {
        if (state is NewYearCountdownState.OsdOnly) NewYearTag(state) else NewYearCountdown(state)
    }
}

/** One quiet line with the theme's mark in front. */
@Composable
private fun NewYearTag(state: NewYearCountdownState.OsdOnly) {
    val text = newYearText(state) ?: return
    val layout = GlzLayouts.current
    val shape = RoundedCornerShape(if (layout == GlzLayout.Flamboyan) 6.dp else 20.dp)
    val panel = if (layout == GlzLayout.Tide) Modifier else Modifier
        .clip(shape)
        .background(Brush.horizontalGradient(listOf(DtvOnVideo.Bar.copy(alpha = 0.72f), DtvOnVideo.Bar.copy(alpha = 0.9f))))
        .border(1.dp, Brush.horizontalGradient(listOf(DtvOnVideo.Gold.copy(alpha = 0.7f), DtvOnVideo.Gold.copy(alpha = 0.12f))), shape)
    val style = if (layout == GlzLayout.Tide) NewYearOnPicture else NewYearDigits
    val gone = newYearProgress(state)
    Row(
        panel.padding(start = 10.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(Modifier.size(18.dp)) {
            val gold = DtvOnVideo.Gold
            when (layout) {
                // The sun over the water, a little higher every hour.
                GlzLayout.Caribe -> {
                    val sea = size.height * 0.72f
                    val r = size.width * 0.3f
                    clipRect(bottom = sea) { drawCircle(gold, r, Offset(center.x, sea + r * (0.5f - 1.5f * gone))) }
                    drawLine(gold, Offset(0f, sea), Offset(size.width, sea), 1.5.dp.toPx(), StrokeCap.Round)
                }
                GlzLayout.Malecon -> drawLampMark(gone, gold)
                GlzLayout.Paseo -> drawCardsMark(gold)
                GlzLayout.Flamboyan -> flamboyanColors.forEachIndexed { i, color ->
                    val w = size.width / 3.6f
                    drawRect(color, Offset(i * w * 1.3f, 0f), Size(w, size.height))
                }
                GlzLayout.Coqui -> {
                    drawRect(gold.copy(alpha = 0.3f), Offset(center.x - 2.dp.toPx(), 0f), Size(4.dp.toPx(), size.height))
                    drawRect(gold, Offset(center.x - 2.dp.toPx(), size.height * (1f - gone)), Size(4.dp.toPx(), size.height * gone))
                }
                GlzLayout.Ceiba -> drawRing(gone, gold, 2.5.dp.toPx())
                GlzLayout.Tide -> drawWave(size.height * (0.8f - 0.5f * gone), gold, 2.dp.toPx(), 1f, 2.dp.toPx(), 0f)
            }
        }
        Text(text.label, color = Color.White.copy(alpha = 0.85f), fontSize = 14.sp, style = style, maxLines = 1)
        Text(text.value, color = DtvOnVideo.Gold, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, style = style, maxLines = 1)
    }
}

/** The theme's countdown. [scale] 1 fits the player's corner; the screensaver asks for more and draws no panel behind it. */
@Composable
fun NewYearCountdown(state: NewYearCountdownState, modifier: Modifier = Modifier, scale: Float = 1f) {
    val text = newYearText(state) ?: return
    val progress = newYearProgress(state)
    val beat = newYearBeat(state)
    Box(modifier) {
        when (GlzLayouts.current) {
            GlzLayout.Malecon -> MaleconCountdown(state, text, scale, beat)
            GlzLayout.Paseo -> PaseoCountdown(state, text, scale, beat)
            GlzLayout.Caribe -> CaribeCountdown(text, progress, scale, beat)
            GlzLayout.Flamboyan -> FlamboyanCountdown(state, text, if (scale > 1f) scale * 0.86f else 1f, beat)
            GlzLayout.Coqui -> CoquiCountdown(state, text, progress, scale, beat)
            GlzLayout.Ceiba -> CeibaCountdown(text, progress, scale, beat)
            GlzLayout.Tide -> TideCountdown(text, progress, scale, beat)
        }
    }
}

/** The last ten seconds land one by one. */
@Composable
internal fun newYearBeat(state: NewYearCountdownState): Modifier {
    val pop = remember { Animatable(1f) }
    val second = (state as? NewYearCountdownState.Final15Min)?.takeIf { it.isFinalTen }?.remainingSec
    LaunchedEffect(second) {
        if (second != null) {
            pop.snapTo(1.22f)
            pop.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        } else pop.snapTo(1f)
    }
    return Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }
}

private fun Modifier.countdownPanel(scale: Float, padding: Dp): Modifier =
    if (scale > 1f) this
    else clip(RoundedCornerShape(14.dp)).background(DtvOnVideo.Bar.copy(alpha = 0.9f)).padding(padding)

@Composable
internal fun NewYearLabel(text: String, scale: Float, modifier: Modifier = Modifier) = Text(
    text, color = Color.White.copy(alpha = 0.9f), fontSize = if (scale > 1f) 26.sp else 14.sp, fontWeight = FontWeight.Medium,
    style = NewYearOnPicture, maxLines = 1, modifier = modifier
)

/** The new year's sun comes up out of the sea. On the screensaver the whole screen is that sea. */
@Composable
private fun CaribeCountdown(text: NewYearText, progress: Float, scale: Float, beat: Modifier) {
    val words = @Composable {
        NewYearLabel(text.label, scale)
        Text(
            text.value, color = Color.White, fontSize = (44 * scale).sp, lineHeight = (46 * scale).sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.8 * scale).sp, style = NewYearOnPicture, maxLines = 1,
            modifier = beat.graphicsLayer { transformOrigin = TransformOrigin(0f, 0.5f) }
        )
    }
    if (scale > 1f) Column { words() }
    else Box(Modifier.size(232.dp, 116.dp).clip(RoundedCornerShape(14.dp))) {
        Canvas(Modifier.fillMaxSize()) { drawHorizon(newYearScene(progress)) }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, bottom = 8.dp)) { words() }
    }
}

/** White on each is at least 4.5 to 1. */
private val flamboyanColors = listOf(Color(0xFFB23A2E), Color(0xFF94600E), Color(0xFF1F6F5C))

/** Minutes, seconds and the year side by side, like its Home. */
@Composable
private fun FlamboyanCountdown(state: NewYearCountdownState, text: NewYearText, scale: Float, beat: Modifier) {
    val spanish = LocalGlzStrings.current.languageCode == "es"
    val year = when (state) {
        is NewYearCountdownState.Final15Min -> state.targetYear
        is NewYearCountdownState.Celebration -> state.targetYear
        is NewYearCountdownState.OsdOnly -> state.targetYear
        else -> return
    }
    val left = when (state) {
        is NewYearCountdownState.Final15Min -> state.remainingSec
        is NewYearCountdownState.OsdOnly -> state.remainingSec
        else -> 0
    }
    val blocks = when {
        state is NewYearCountdownState.Celebration -> listOf(text.label to "", "" to "$year")
        left <= 10 -> listOf((if (spanish) "segundos" else "seconds") to "$left", "$year" to "")
        left > 900 -> listOf((if (spanish) "horas" else "hours") to "${left / 3600}", "min" to two(left % 3600 / 60), (if (spanish) "seg" else "sec") to two(left % 60))
        else -> listOf("min" to "${left / 60}", (if (spanish) "seg" else "sec") to two(left % 60), "" to "$year")
    }
    Row(Modifier.height((74 * scale).dp).clip(RoundedCornerShape((10 * scale).dp))) {
        blocks.forEachIndexed { i, (label, value) ->
            val words = value.any(Char::isLetter) || value.isEmpty() || value.length == 4
            Column(
                Modifier.fillMaxHeight().widthIn(min = (72 * scale).dp).background(flamboyanColors[if (i == blocks.lastIndex) 2 else i]).padding(horizontal = (10 * scale).dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (value.isNotEmpty()) Text(
                    value, color = Color.White, fontSize = ((if (words) 24 else 36) * scale).sp, lineHeight = ((if (words) 28 else 40) * scale).sp,
                    fontWeight = FontWeight.Bold, style = NewYearDigits, maxLines = 1, modifier = if (i == 0 && left in 1..10) beat else Modifier
                )
                if (label.isNotEmpty()) Text(
                    label, color = Color.White, fontSize = ((if (value.isEmpty()) (if (scale > 1f && label.length > 4) 16f else 24f) else if (scale > 1f) 9f else 13f) * scale).sp,
                    fontWeight = if (value.isEmpty()) FontWeight.Bold else FontWeight.Medium, maxLines = 1
                )
            }
        }
    }
}

private fun two(value: Int) = value.toString().padStart(2, '0')

/** One tall number, minutes over seconds, and a bar that fills beside it. */
@Composable
private fun CoquiCountdown(state: NewYearCountdownState, text: NewYearText, progress: Float, scale: Float, beat: Modifier) {
    val parts = text.value.split(":")
    Row(
        Modifier.countdownPanel(scale, 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((10 * minOf(scale, 2f)).dp)
    ) {
        Canvas(Modifier.width((5 * scale).dp).height((if (state is NewYearCountdownState.Celebration) 56 * scale else 104 * scale).dp)) {
            val r = CornerRadius(size.width / 2)
            drawRoundRect(Color.White.copy(alpha = 0.22f), cornerRadius = r)
            drawRoundRect(DtvOnVideo.Gold, Offset(0f, size.height * (1f - progress)), Size(size.width, size.height * progress), r)
        }
        Column {
            NewYearLabel(text.label, scale)
            if (parts.size == 1) Text(
                text.value, color = DtvOnVideo.Gold, fontSize = ((if (state is NewYearCountdownState.Celebration) 34 else 72) * scale).sp,
                lineHeight = ((if (state is NewYearCountdownState.Celebration) 38 else 76) * scale).sp, fontWeight = FontWeight.Bold,
                style = if (scale > 1f) NewYearOnPicture else NewYearDigits, maxLines = 1, modifier = beat
            )
            else {
                Text(parts.dropLast(1).joinToString(":"), color = Color.White, fontSize = (48 * scale).sp, lineHeight = (46 * scale).sp, fontWeight = FontWeight.Bold, style = if (scale > 1f) NewYearOnPicture else NewYearDigits, maxLines = 1)
                Text(parts.last(), color = DtvOnVideo.Gold, fontSize = (34 * scale).sp, lineHeight = (36 * scale).sp, fontWeight = FontWeight.Bold, style = if (scale > 1f) NewYearOnPicture else NewYearDigits, maxLines = 1)
            }
        }
    }
}

/** Another ring on the tree: the outer one closes at midnight. */
@Composable
private fun CeibaCountdown(text: NewYearText, progress: Float, scale: Float, beat: Modifier) {
    Box(Modifier.size((132 * scale).dp).clip(CircleShape).background(DtvOnVideo.Bar.copy(alpha = if (scale > 1f) 0.55f else 0.9f)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding((6 * scale).dp)) {
            val gold = DtvOnVideo.Gold
            for (i in 1..3) drawCircle(gold.copy(alpha = 0.2f - i * 0.045f), size.minDimension / 2 - i * 5 * scale * density, style = Stroke(1.dp.toPx() * scale))
            drawRing(progress, gold, 4 * scale * density)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text.label, color = Color.White.copy(alpha = 0.9f), fontSize = (if (scale > 1f) 9.5f * scale else 13f).sp, maxLines = 1)
            Text(text.value, color = Color.White, fontSize = ((if (text.value.length > 5) 25 else 32) * scale).sp, lineHeight = (36 * scale).sp, fontWeight = FontWeight.Bold, style = NewYearDigits, maxLines = 1, modifier = beat)
        }
    }
}

/** No panel: the number stands in the picture and the water rises over it. */
@Composable
private fun TideCountdown(text: NewYearText, progress: Float, scale: Float, beat: Modifier) {
    Column(horizontalAlignment = if (scale > 1f) Alignment.Start else Alignment.End) {
        NewYearLabel(text.label, scale)
        Box {
            Text(
                text.value, color = Color.White, fontSize = (52 * scale).sp, lineHeight = (56 * scale).sp, fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End, style = NewYearOnPicture, maxLines = 1,
                modifier = beat.waterInside(progress, DtvOnVideo.Gold)
            )
        }
    }
}

/** Colors what is drawn, up to a wavy line that is at the bottom at 0 and over the top at 1. */
private fun Modifier.waterInside(level: Float, color: Color): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        // Only where the digits are: the picture around them stays as it is.
        val top = size.height * (0.92f - 0.9f * level)
        val water = wave(top, size.height * 0.03f, 2f, 0f).apply {
            lineTo(size.width, size.height)
            lineTo(0f, size.height)
            close()
        }
        drawPath(water, color, blendMode = BlendMode.SrcAtop)
    }

private fun DrawScope.drawRing(progress: Float, color: Color, width: Float) {
    val inset = width / 2
    val box = Size(size.width - width, size.height - width)
    drawArc(color.copy(alpha = 0.28f), 0f, 360f, false, Offset(inset, inset), box, style = Stroke(width))
    drawArc(color, -90f, 360f * progress, false, Offset(inset, inset), box, style = Stroke(width, cap = StrokeCap.Round))
}

private fun DrawScope.drawWave(y: Float, color: Color, amplitude: Float, waves: Float, width: Float, phase: Float) {
    drawPath(wave(y, amplitude, waves, phase), color, style = Stroke(width, cap = StrokeCap.Round))
}

private fun DrawScope.wave(y: Float, amplitude: Float, waves: Float, phase: Float) = Path().apply {
    val steps = 24
    for (i in 0..steps) {
        val x = size.width * i / steps
        val at = y + amplitude * sin((i.toFloat() / steps * waves + phase) * 2 * PI).toFloat()
        if (i == 0) moveTo(x, at) else lineTo(x, at)
    }
}

internal data class Spark(val x: Float, val y: Float, val alpha: Float, val color: Int)

private const val BURST_EVERY = 0.7f
private const val BURST_LIFE = 2.2f
private const val SPARKS = 26

/** Every spark at [seconds], as fractions of the screen's width and height. Worked out, not simulated: nothing is kept between frames. */
internal fun fireworkSparks(seconds: Float, until: Float): List<Spark> {
    val sparks = ArrayList<Spark>(SPARKS * 4)
    val newest = (seconds / BURST_EVERY).toInt()
    for (burst in maxOf(0, newest - 3)..newest) {
        val born = burst * BURST_EVERY
        val age = (seconds - born) / BURST_LIFE
        if (age !in 0f..1f || born > until - BURST_LIFE) continue
        // Spread over the upper half, away from the last one.
        val cx = 0.12f + ((burst * 37 + 11) % 76) / 100f
        val cy = 0.12f + ((burst * 23 + 5) % 30) / 100f
        val reach = 0.1f + (burst % 3) * 0.025f
        val out = 1f - (1f - age) * (1f - age) * (1f - age)
        for (i in 0 until SPARKS) {
            val angle = 2 * PI * i / SPARKS + burst
            val far = reach * out * (if (i % 2 == 0) 1f else 0.62f)
            sparks += Spark(cx + (cos(angle) * far).toFloat(), cy + (sin(angle) * far).toFloat() * 1.7f + 0.09f * age * age, (1f - age) * (1f - age * 0.4f), burst % 4)
        }
    }
    return sparks
}

/** Fireworks over whatever is on: for [seconds], or as long as it stays on screen. Nothing is drawn or run afterwards. */
@Composable
fun NewYearFireworks(modifier: Modifier = Modifier, seconds: Float = 14f) {
    var at by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var start = 0L
        while (at < seconds) withFrameNanos { now ->
            if (start == 0L) start = now
            at = (now - start) / 1_000_000_000f
        }
    }
    if (at >= seconds) return
    val gold = DtvOnVideo.Gold
    val colors = remember(gold) { listOf(gold, Color(0xFFFF8A70), Color(0xFF7FE0D2), Color.White) }
    Canvas(modifier.fillMaxSize()) {
        fireworkSparks(at, seconds).forEach {
            val spot = Offset(it.x * size.width, it.y * size.height)
            drawCircle(colors[it.color].copy(alpha = it.alpha * 0.3f), 8.dp.toPx(), spot)
            drawCircle(colors[it.color].copy(alpha = it.alpha), 3.dp.toPx(), spot)
        }
    }
}
