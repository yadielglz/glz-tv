package com.glztv.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.ui.theme.BarlowCondensedFontFamily
import com.glztv.app.ui.theme.DtvChrome
import java.util.Calendar
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val CHAMPAGNE_GOLD = Color(0xFFFFD43B)
private val CHAMPAGNE_SOFT = Color(0xFFFDE68A)

sealed interface NewYearCountdownState {
    data object None : NewYearCountdownState
    data class OsdOnly(val targetYear: Int, val formattedHms: String) : NewYearCountdownState
    data class Final15Min(
        val targetYear: Int,
        val formattedMs: String,
        val remainingSec: Int,
        val isFinalTen: Boolean
    ) : NewYearCountdownState
    data class Celebration(val targetYear: Int) : NewYearCountdownState
}

/**
 * Pure device-clock New Year's Eve state resolver:
 * - Dec 31, 00:00:00..23:44:59 -> OsdOnly (shown inline in OSD)
 * - Dec 31, 23:45:00..23:59:59 -> Final15Min (top-right corner broadcast bug)
 * - Jan 1,  00:00:00..00:02:00 -> Celebration (top-right corner broadcast bug for 2 min)
 * - previewElapsedSec != null  -> 15s live demo (0..9s ticks 00:10..00:01, 10..15s shows Celebration)
 */
fun computeNewYearCountdown(
    nowMillis: Long = System.currentTimeMillis(),
    previewElapsedSec: Int? = null
): NewYearCountdownState {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    val year = cal.get(Calendar.YEAR)

    if (previewElapsedSec != null) {
        val targetYear = year + 1
        return when {
            previewElapsedSec in 0..9 -> {
                val rem = 10 - previewElapsedSec
                NewYearCountdownState.Final15Min(
                    targetYear = targetYear,
                    formattedMs = String.format(Locale.US, "00:%02d", rem),
                    remainingSec = rem,
                    isFinalTen = true
                )
            }
            previewElapsedSec in 10..15 -> NewYearCountdownState.Celebration(targetYear)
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
                formattedMs = String.format(Locale.US, "%02d:%02d", mins, secs),
                remainingSec = remainingSec,
                isFinalTen = remainingSec <= 10
            )
        } else {
            val hrs = remainingSec / 3600
            val mins = (remainingSec % 3600) / 60
            val secs = remainingSec % 60
            NewYearCountdownState.OsdOnly(
                targetYear = targetYear,
                formattedHms = String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
            )
        }
    }

    return NewYearCountdownState.None
}

/**
 * Pill-free inline broadcast countdown strip for the Player OSD on Dec 31.
 */
@Composable
fun NewYearOsdInlineCountdown(
    state: NewYearCountdownState,
    modifier: Modifier = Modifier
) {
    val labelAndTime = when (state) {
        is NewYearCountdownState.OsdOnly -> "${state.targetYear} IN" to state.formattedHms
        is NewYearCountdownState.Final15Min -> "${state.targetYear} IN" to state.formattedMs
        is NewYearCountdownState.Celebration -> "HAPPY NEW YEAR" to "${state.targetYear}"
        NewYearCountdownState.None -> return
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .width(1.5.dp)
                .height(14.dp)
                .background(CHAMPAGNE_GOLD.copy(alpha = 0.75f))
        )
        Text(
            text = labelAndTime.first,
            color = CHAMPAGNE_SOFT,
            fontSize = 11.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp,
            maxLines = 1
        )
        Text(
            text = labelAndTime.second,
            color = CHAMPAGNE_GOLD,
            fontSize = 14.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.8.sp,
            maxLines = 1
        )
    }
}

/**
 * Sharp-edged (2dp) pill-free broadcast corner bug for the final 15 minutes of Dec 31
 * and the 2-minute midnight celebration on Jan 1.
 */
@Composable
fun NewYearCornerBroadcastBug(
    state: NewYearCountdownState,
    modifier: Modifier = Modifier
) {
    if (state !is NewYearCountdownState.Final15Min && state !is NewYearCountdownState.Celebration) return

    val transition = rememberInfiniteTransition(label = "nye_bug_anim")
    val pulseScale by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (state is NewYearCountdownState.Final15Min && state.isFinalTen) 1.08f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "nye_pulse_scale"
    )
    val shimmerPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(2_200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "nye_shimmer"
    )

    val shape = RoundedCornerShape(2.dp)
    Box(
        modifier = modifier
            .widthIn(min = 136.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xEB101622), Color(0xF2080B12))
                )
            )
            .border(1.dp, CHAMPAGNE_GOLD.copy(alpha = 0.45f), shape)
    ) {
        // Subtle animated golden sparkle particles during midnight celebration
        if (state is NewYearCountdownState.Celebration) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val seeds = listOf(0.14f, 0.28f, 0.45f, 0.62f, 0.78f, 0.90f)
                seeds.forEachIndexed { idx, rx ->
                    val angle = shimmerPhase + idx * 1.1f
                    val x = w * rx + cos(angle.toDouble()).toFloat() * 6f
                    val y = h * (0.25f + 0.55f * ((idx % 3) / 2f)) + sin(angle.toDouble()).toFloat() * 5f
                    val alpha = (0.35f + 0.55f * ((sin(angle.toDouble()).toFloat() + 1f) / 2f)).coerceIn(0f, 1f)
                    drawCircle(
                        color = if (idx % 2 == 0) CHAMPAGNE_GOLD.copy(alpha = alpha) else Color.White.copy(alpha = alpha * 0.8f),
                        radius = if (idx % 2 == 0) 2.5f else 1.8f,
                        center = Offset(x, y)
                    )
                }
            }
        }

        Column(modifier = Modifier.widthIn(min = 136.dp)) {
            // Sharp 2dp champagne-gold top broadcast bar
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(
                        Brush.horizontalGradient(
                            listOf(CHAMPAGNE_GOLD, CHAMPAGNE_SOFT, CHAMPAGNE_GOLD)
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                when (state) {
                    is NewYearCountdownState.Final15Min -> {
                        Text(
                            text = "NEW YEAR ${state.targetYear}",
                            color = DtvChrome.SecondaryText,
                            fontSize = 10.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            maxLines = 1
                        )
                        Text(
                            text = state.formattedMs,
                            color = CHAMPAGNE_GOLD,
                            fontSize = 26.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.2.sp,
                            maxLines = 1,
                            modifier = Modifier.graphicsLayer {
                                scaleX = pulseScale
                                scaleY = pulseScale
                            }
                        )
                    }
                    is NewYearCountdownState.Celebration -> {
                        Text(
                            text = "HAPPY NEW YEAR",
                            color = CHAMPAGNE_SOFT,
                            fontSize = 11.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.3.sp,
                            maxLines = 1
                        )
                        Text(
                            text = "${state.targetYear}",
                            color = CHAMPAGNE_GOLD,
                            fontSize = 28.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.5.sp,
                            maxLines = 1
                        )
                    }
                    else -> Unit
                }
            }
        }
    }
}
