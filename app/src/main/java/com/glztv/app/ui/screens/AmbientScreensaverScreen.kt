package com.glztv.app.ui.screens

import com.glztv.app.ui.theme.DtvOnVideo
import com.glztv.app.ui.theme.sentenceCase
import com.glztv.app.ui.theme.GlzTimeZoneSync
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.Canvas
import com.glztv.app.ui.theme.DtvChrome
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glztv.app.model.WeatherInfo
import com.glztv.app.ui.components.NewYearCountdown
import com.glztv.app.ui.components.NewYearCountdownState
import com.glztv.app.ui.components.NewYearFireworks
import com.glztv.app.ui.components.NewYearOsdInlineCountdown
import com.glztv.app.ui.components.NewYearPage
import com.glztv.app.ui.components.computeNewYearCountdown
import com.glztv.app.ui.components.hasNewYearPage
import com.glztv.app.ui.components.newYearProgress
import com.glztv.app.ui.i18n.LocalGlzStrings
import com.glztv.app.ui.theme.GlzLayouts
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Screensaver: the property's own video or picture when there is one, otherwise a drawn Caribbean
 * horizon whose sky follows the time of day and the weather. Big clock, weather and what the radio
 * is playing sit over the sea. Cheap to run: the scene is static, the clock ticks every 10 s and
 * everything drifts a few pixels every 45 s to protect OLED screens.
 */
@Composable
fun AmbientScreensaverScreen(
    weather: WeatherInfo?,
    guestName: String,
    radioPlaying: Boolean = false,
    radioStationName: String? = null,
    radioGenre: String? = null,
    radioLogoUrl: String? = null,
    propertyImageUrl: String? = null,
    videoBackdrop: (@Composable () -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    clock: () -> Long = System::currentTimeMillis
) {
    val strings = LocalGlzStrings.current
    val focusRequester = remember { FocusRequester() }

    var nowMillis by remember { mutableLongStateOf(clock()) }
    var driftStep by remember { mutableIntStateOf(0) }

    // Every 10 seconds; every second only while New Year's countdown is on screen.
    LaunchedEffect(Unit) {
        while (true) {
            val state = computeNewYearCountdown(clock())
            // Around midnight on December 30 and 31 the state changes within ten seconds at most.
            delay(if (state == NewYearCountdownState.None) 10_000L else 1_000L)
            nowMillis = clock()
        }
    }

    // Subtle OLED burn-in protection shift every 45 seconds
    LaunchedEffect(Unit) {
        while (true) {
            delay(45_000L)
            driftStep = (driftStep + 1) % 8
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    BackHandler(onBack = onDismiss)

    val driftOffsets = remember {
        listOf(
            0f to 0f, 8f to 4f, 12f to -4f, 4f to -8f,
            -8f to -4f, -12f to 4f, -4f to 8f, 4f to 4f
        )
    }
    val targetOffset = driftOffsets[driftStep]
    val driftX by animateFloatAsState(
        targetValue = targetOffset.first,
        animationSpec = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
        label = "oled-drift-x"
    )
    val driftY by animateFloatAsState(
        targetValue = targetOffset.second,
        animationSpec = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
        label = "oled-drift-y"
    )

    val timeFormat = remember { SimpleDateFormat("h:mm", Locale.getDefault()) }
    val dateFormat = remember { SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()) }
    // The site's time zone can arrive after the screensaver started, so set it on every tick.
    val zone = GlzTimeZoneSync.activeTimeZone()
    val time = timeFormat.apply { timeZone = zone }.format(Date(nowMillis))
    val date = dateFormat.apply { timeZone = zone }.format(Date(nowMillis))
    val hour = Calendar.getInstance(zone).apply { timeInMillis = nowMillis }.get(Calendar.HOUR_OF_DAY)
    val greeting = when (hour) {
        in 5..11 -> strings.goodMorning
        in 12..17 -> strings.goodAfternoon
        else -> strings.goodEvening
    }
    val hello = greeting.lowercase().replaceFirstChar { it.titlecase() }
    val named = guestName.isNotBlank() && !guestName.equals("Guest", ignoreCase = true) && !guestName.equals("Viewer", ignoreCase = true)
    val scene = remember(hour, weather?.weatherCode) { horizonScene(hour, weather?.weatherCode) }
    val newYear = remember(nowMillis) { computeNewYearCountdown(nowMillis) }
    val newYearTakesOver = newYear is NewYearCountdownState.Final15Min || newYear is NewYearCountdownState.Celebration ||
        (newYear as? NewYearCountdownState.OsdOnly)?.showsTag == true
    val hasPicture = videoBackdrop != null || !propertyImageUrl.isNullOrBlank()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .clickable(onClick = onDismiss)
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    onDismiss()
                    true
                } else {
                    false
                }
            }
    ) {
        if (videoBackdrop != null) {
            videoBackdrop()
        } else if (!propertyImageUrl.isNullOrBlank()) {
            AsyncImage(propertyImageUrl, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            // In the last 15 minutes the year's first sun comes up, in every theme.
            Canvas(Modifier.fillMaxSize()) {
                drawHorizon(if (newYear is NewYearCountdownState.Final15Min || newYear is NewYearCountdownState.Celebration) newYearScene(newYearProgress(newYear)) else scene)
            }
        }
        if (hasPicture) {
            // Pictures vary, so darken where the text sits.
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color(0x88000000), 0.3f to Color(0x22000000), 0.55f to Color(0x44000000), 1f to Color(0xE6000000))
                )
            )
        }

        // Malecon and Paseo have a page of their own for the last fifteen minutes.
        val newYearPage = hasNewYearPage(GlzLayouts.current, newYear)
        if (newYearPage) NewYearPage(newYear, Modifier.graphicsLayer { translationX = driftX; translationY = driftY })
        if (newYear is NewYearCountdownState.Celebration) NewYearFireworks(seconds = 120f)
        if (newYearPage) return@Box

        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = 52.dp, vertical = 40.dp)
                .graphicsLayer {
                    translationX = driftX
                    translationY = driftY
                }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (named) "$hello, $guestName" else hello,
                    color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Text(strings.screensaverPrompt.sentenceCase(), color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                Column(Modifier.weight(1f)) {
                    if (radioPlaying && !radioStationName.isNullOrBlank()) {
                        AmbientRadio(radioStationName.substringAfter("|").trim(), radioGenre, radioLogoUrl)
                        Spacer(Modifier.height(10.dp))
                    }
                    if (newYearTakesOver) {
                        // The countdown gets the clock's place, and the time goes beside the date.
                        NewYearCountdown(newYear, scale = 2.4f)
                        Text("$time, $date", color = Color.White.copy(alpha = 0.85f), fontSize = 22.sp, fontWeight = FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(top = 10.dp))
                        return@Column
                    }
                    Text(time, color = Color.White, fontSize = 116.sp, lineHeight = 116.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-3).sp, maxLines = 1)
                    Text(date, color = Color.White.copy(alpha = 0.85f), fontSize = 24.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                    NewYearOsdInlineCountdown(newYear, Modifier.padding(top = 6.dp), onVideo = true)
                }
                if (weather != null) AmbientWeather(weather)
            }
        }
    }
}

@Composable
private fun AmbientRadio(station: String, genre: String?, logoUrl: String?) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        RadioArt(logoUrl, station, 44.dp)
        Column {
            Text(station, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!genre.isNullOrBlank()) Text(genre, color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, maxLines = 1)
        }
        com.glztv.app.ui.components.AnimatedEqualizerBars(active = true, color = DtvOnVideo.ElectricBlueSoft, height = 18.dp)
    }
}

/** Now, and the next three days. */
@Composable
private fun AmbientWeather(weather: WeatherInfo) {
    val inputFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val dayFmt = remember { SimpleDateFormat("EEE", Locale.getDefault()) }
    Column(horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            com.glztv.app.ui.components.DtvWeatherIcon(weatherCode = weather.weatherCode, onDark = true, size = 48.dp, contentDescription = null)
            Text("${weather.temperature}°", color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Text(
            "${ambientWeatherDescription(weather.weatherCode)} in ${weather.location.substringBefore(",")}".takeIf { weather.location.isNotBlank() }
                ?: ambientWeatherDescription(weather.weatherCode),
            color = Color.White.copy(alpha = 0.85f), fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1
        )
        val days = weather.forecast.drop(1).take(3)
        if (days.isNotEmpty()) {
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                days.forEach { day ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Text(
                            runCatching { dayFmt.format(requireNotNull(inputFmt.parse(day.date))) }.getOrDefault(day.date.takeLast(2)),
                            color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp
                        )
                        com.glztv.app.ui.components.DtvWeatherIcon(weatherCode = day.weatherCode, onDark = true, size = 20.dp, isNight = false)
                        Text("${day.high}°", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

internal data class HorizonScene(val skyTop: Color, val skyLow: Color, val seaNear: Color, val disc: Color?, val discHeight: Float, val glitter: Float = 1f)

/** Sky for the hour; clouds and rain grey it and hide the sun or moon. [HorizonScene.discHeight] is 0 at the horizon, 1 at the top. */
internal fun horizonScene(hour: Int, weatherCode: Int?): HorizonScene {
    val clear = when (hour) {
        in 5..7 -> HorizonScene(Color(0xFF1B3F5C), Color(0xFFF0A070), Color(0xFF0B3036), Color(0xFFFFE0B0), 0.06f)
        in 8..15 -> HorizonScene(Color(0xFF0D4F6C), Color(0xFF5DB4B2), Color(0xFF083C44), Color(0xFFFFF2C8), 0.55f)
        in 16..19 -> HorizonScene(Color(0xFF2A2752), Color(0xFFE07A45), Color(0xFF0C2B33), Color(0xFFFFC27A), 0.08f)
        else -> HorizonScene(Color(0xFF041019), Color(0xFF12485A), Color(0xFF041A20), Color(0xFFE8EEF0), 0.5f)
    }
    if (weatherCode == null || weatherCode < 3) return clear
    return clear.copy(
        skyTop = lerp(clear.skyTop, Color(0xFF1A2C33), 0.6f),
        skyLow = lerp(clear.skyLow, Color(0xFF3E5A60), 0.65f),
        disc = null
    )
}

/** New Year's Eve: night at 0, the sun just out of the sea at 1, under a sky that stays dark enough for the fireworks. */
internal fun newYearScene(progress: Float): HorizonScene {
    val night = horizonScene(0, null)
    val dawn = horizonScene(6, null)
    // Most of the light comes in the last minutes.
    val light = progress * progress * 0.5f
    return HorizonScene(
        skyTop = lerp(night.skyTop, dawn.skyTop, light), skyLow = lerp(night.skyLow, dawn.skyLow, light),
        seaNear = lerp(night.seaNear, dawn.seaNear, light), disc = dawn.disc, discHeight = -0.24f + 0.42f * progress, glitter = progress * progress
    )
}

internal fun DrawScope.drawHorizon(scene: HorizonScene) {
    val horizon = size.height * 0.56f
    drawRect(Brush.verticalGradient(listOf(scene.skyTop, scene.skyLow), endY = horizon), size = Size(size.width, horizon))
    val x = size.width * 0.68f
    val r = size.height * 0.085f
    val y = horizon - scene.discHeight * (horizon - r * 2)
    if (scene.disc != null) clipRect(bottom = horizon) {
        drawCircle(Brush.radialGradient(listOf(scene.disc.copy(alpha = 0.35f), Color.Transparent), Offset(x, y), r * 5), r * 5, Offset(x, y))
        drawCircle(scene.disc, r, Offset(x, y))
    }
    drawRect(
        Brush.verticalGradient(listOf(lerp(scene.skyLow, scene.seaNear, 0.6f), scene.seaNear), startY = horizon, endY = size.height * 0.86f),
        topLeft = Offset(0f, horizon), size = Size(size.width, size.height - horizon)
    )
    // Light on the water: bars under the sun or moon that widen, thicken and fade towards the viewer.
    if (scene.disc != null) repeat(9) { i ->
        val t = i / 8f
        val w = r * (1.5f + 2.6f * t) * (if (i % 2 == 0) 1f else 0.66f)
        val h = size.height * (0.004f + 0.006f * t)
        drawRoundRect(
            scene.disc.copy(alpha = (0.5f * (1f - t) + 0.05f) * scene.glitter),
            topLeft = Offset(x - w / 2 + r * 0.22f * (if (i % 3 == 0) -1 else 1) * t, horizon + size.height * (0.012f + 0.27f * t * (0.4f + 0.6f * t))),
            size = Size(w, h), cornerRadius = CornerRadius(h / 2, h / 2)
        )
    }
}

private fun ambientWeatherDescription(code: Int): String = when (code) {
    0 -> "Clear"
    1 -> "Mostly clear"
    2 -> "Partly cloudy"
    3 -> "Overcast"
    45, 48 -> "Foggy"
    in 51..57 -> "Light drizzle"
    in 61..67, in 80..82 -> "Rain"
    in 71..77, 85, 86 -> "Snow"
    in 95..99 -> "Thunderstorms"
    else -> "Fair"
}
