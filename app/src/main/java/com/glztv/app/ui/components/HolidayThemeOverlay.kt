package com.glztv.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.sin

val LocalHolidayThemeEnabled = compositionLocalOf { false }

object HolidayThemePalette {
    val Crimson = Color(0xFFC81E3A)
    val Gold = Color(0xFFFFD43B)
    val FrostWhite = Color(0xFFE2F1FF)
    val TopAccentGradient = Brush.horizontalGradient(
        listOf(Crimson, Gold, Crimson)
    )
}

private data class SnowFlakeSeed(
    val xFrac: Float,
    val yOffset: Float,
    val radiusPx: Float,
    val speedFactor: Float,
    val swayAmpPx: Float,
    val phaseOffset: Float,
    val alpha: Float
)

/**
 * Lightweight, GPU-friendly falling snow overlay for Home, Guide header, and Ambient Screensaver
 * when Holiday Theme is enabled in Settings (off by default). Never rendered over fullscreen video.
 */
@Composable
fun HolidaySnowfallOverlay(
    modifier: Modifier = Modifier,
    flakeCount: Int = 38
) {
    val flakes = remember(flakeCount) {
        List(flakeCount) { i ->
            val seed = (i * 7919 + 104729) % 1000
            val seed2 = (i * 4253 + 31337) % 1000
            SnowFlakeSeed(
                xFrac = seed / 1000f,
                yOffset = seed2 / 1000f,
                radiusPx = 1.6f + (i % 4) * 0.9f,
                speedFactor = 0.65f + (i % 5) * 0.18f,
                swayAmpPx = 8f + (i % 4) * 5f,
                phaseOffset = (i * 0.85f),
                alpha = 0.22f + (i % 4) * 0.14f
            )
        }
    }

    val transition = rememberInfiniteTransition(label = "holiday_snowfall")
    val tick by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "snow_tick"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        flakes.forEach { flake ->
            val yFrac = (flake.yOffset + tick * flake.speedFactor) % 1f
            val sway = sin((tick * 2.0 * PI + flake.phaseOffset)).toFloat() * flake.swayAmpPx
            val x = (flake.xFrac * w + sway).coerceIn(0f, w)
            val y = yFrac * h
            drawCircle(
                color = HolidayThemePalette.FrostWhite.copy(alpha = flake.alpha),
                radius = flake.radiusPx,
                center = Offset(x, y)
            )
        }
    }
}
