package com.glztv.app.ui.screens

import com.glztv.app.ui.theme.GlzLooks
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.model.ForecastDay
import com.glztv.app.model.HourlyForecast
import com.glztv.app.model.WeatherInfo
import com.glztv.app.ui.theme.DtvActionButton
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvSectionHeader
import com.glztv.app.ui.theme.LocalTvViewport
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Non-Scrollable DirecTV Broadcast Weather Channel Screen (v1.48.4.25).
 *
 * - Shared DirecTV HD Top Command Bar (`Weather` tab active).
 * - Glossy Dark Broadcast Hero Banner with borderless inline telemetry (Humidity, Wind, UV, Pressure).
 * - Non-scrollable Hourly Forecast strip + 3-Day Outlook table fitting cleanly on one TV screen.
 */
@Composable
fun WeatherScreen(
    weather: WeatherInfo?,
    location: String,
    loading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    topBar: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val viewport = LocalTvViewport.current
    val horizontalPad = viewport.safeHorizontal.coerceAtLeast(28.dp)

    val inputFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val dayFmt = remember { SimpleDateFormat("EEEE", Locale.getDefault()) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DtvChrome.ScreenBg)
    ) {
        // 1. Shared DirecTV HD Top Command Bar
        topBar?.invoke()

        if (loading && weather == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = DtvChrome.ElectricBlue, strokeWidth = 2.5.dp)
            }
        } else if (weather == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = error ?: "Weather data unavailable for ${location.ifBlank { "current location" }}",
                        color = DtvChrome.SecondaryText,
                        fontSize = 14.sp
                    )
                    DtvActionButton(label = "Retry", primary = true, onClick = onRefresh)
                }
            }
        } else {
            val today = weather.forecast.firstOrNull()
            Column(
                Modifier.fillMaxWidth().weight(1f).padding(horizontal = horizontalPad).padding(top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    com.glztv.app.ui.components.DtvWeatherIcon(
                        weatherCode = weather.weatherCode, size = 64.dp, contentDescription = weatherLabel(weather.weatherCode)
                    )
                    Text(
                        "${weather.temperature}°", color = DtvChrome.PrimaryText, fontSize = 62.sp, lineHeight = 66.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 16.dp, end = 20.dp)
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            weatherLabel(weather.weatherCode), color = DtvChrome.PrimaryText,
                            fontSize = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 1
                        )
                        Text(
                            weather.location.ifBlank { location }, color = DtvChrome.SecondaryText,
                            fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        if (today != null) {
                            Text("High ${today.high}°, low ${today.low}°", color = DtvChrome.SecondaryText, fontSize = 16.sp, maxLines = 1)
                        }
                    }
                    DtvActionButton(label = if (loading) "Updating" else "Refresh", onClick = onRefresh)
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    WeatherFact("Feels like", "${weather.feelsLike}°", Modifier.weight(1f))
                    WeatherFact("Humidity", "${weather.humidity}%", Modifier.weight(1f))
                    WeatherFact("Wind", "${weather.windSpeedMph} mph ${weather.windDirection}", Modifier.weight(1f))
                    WeatherFact("UV index", String.format(Locale.US, "%.0f", weather.uvIndex), Modifier.weight(1f))
                    WeatherFact("Pressure", "${weather.pressureHpa} hPa", Modifier.weight(1f))
                }
                if (weather.hourly.isNotEmpty()) {
                    WeatherColumns("Next hours", weather.hourly.take(8), Modifier.weight(1f)) { hour ->
                        WeatherColumn(
                            top = hour.timeLabel, code = hour.weatherCode, main = "${hour.temperature}°", low = null, rain = hour.precipitationChance,
                            isNight = com.glztv.app.ui.components.isNightHourLabel(hour.timeLabel)
                        )
                    }
                }
                if (weather.forecast.isNotEmpty()) {
                    WeatherColumns("Next days", weather.forecast.take(5), Modifier.weight(1f)) { day ->
                        val label = remember(day.date) {
                            if (day == today) "Today"
                            else runCatching { dayFmt.format(requireNotNull(inputFmt.parse(day.date))) }.getOrDefault(day.date)
                        }
                        WeatherColumn(top = label, code = day.weatherCode, main = "${day.high}°", low = "${day.low}°", rain = day.precipitationChance)
                    }
                }
            }
        }
    }
}

@Composable
private fun WeatherFact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(GlzLooks.palette.cardRadius)).background(DtvChrome.CardFill).padding(horizontal = 14.dp, vertical = 7.dp)) {
        Text(label, color = DtvChrome.SecondaryText, fontSize = 13.sp, lineHeight = 17.sp, maxLines = 1)
        Text(value, color = DtvChrome.PrimaryText, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun <T> WeatherColumns(title: String, items: List<T>, modifier: Modifier, cell: @Composable (T) -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DtvSectionHeader(title, horizontalPad = 0.dp)
        Row(Modifier.fillMaxWidth().weight(1f, fill = false), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items.forEach { item -> Box(Modifier.weight(1f)) { cell(item) } }
        }
    }
}

@Composable
private fun WeatherColumn(top: String, code: Int, main: String, low: String?, rain: Int, isNight: Boolean = false) {
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 132.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(GlzLooks.palette.cardRadius))
            .background(DtvChrome.CellFill)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        Text(top, color = DtvChrome.SecondaryText, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        com.glztv.app.ui.components.DtvWeatherIcon(weatherCode = code, size = 26.dp, isNight = isNight)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(main, color = DtvChrome.PrimaryText, fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (low != null) Text(low, color = DtvChrome.SecondaryText, fontSize = 16.sp, lineHeight = 21.sp, maxLines = 1)
        }
        Text(if (rain > 0) "$rain% rain" else "Dry", color = if (rain > 0) DtvChrome.ElectricBlueSoft else DtvChrome.SecondaryText, fontSize = 13.sp, lineHeight = 16.sp, maxLines = 1)
    }
}

private fun weatherLabel(code: Int): String = when (code) {
    0 -> "Clear"
    1 -> "Mainly Clear"
    2 -> "Partly Cloudy"
    3 -> "Overcast"
    45, 48 -> "Fog"
    51, 53, 55 -> "Drizzle"
    61, 63, 65 -> "Rain"
    71, 73, 75 -> "Snow"
    80, 81, 82 -> "Rain Showers"
    95, 96, 99 -> "Thunderstorm"
    else -> "Fair"
}
