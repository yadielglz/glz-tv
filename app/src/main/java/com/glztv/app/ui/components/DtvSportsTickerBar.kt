package com.glztv.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.data.SportsGame
import com.glztv.app.model.ForecastDay
import com.glztv.app.model.WeatherInfo
import com.glztv.app.ui.theme.BarlowCondensedFontFamily
import com.glztv.app.ui.theme.DtvChrome
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface TickerSlideContent {
    data class CategoryIntro(val title: String, val subtitle: String, val accent: Color) : TickerSlideContent
    data class SectionIntro(val badge: String, val subtitle: String, val accent: Color, val isLive: Boolean = false) : TickerSlideContent
    data class Game(val game: SportsGame) : TickerSlideContent
    data class WeatherCurrent(val weather: WeatherInfo) : TickerSlideContent
    data class WeatherForecast(val days: List<ForecastDay>) : TickerSlideContent
}

private data class TickerSlide(
    val category: String,
    val itemIndex: Int,
    val itemCount: Int,
    val durationMs: Long,
    val content: TickerSlideContent
) {
    val isBumper: Boolean
        get() = content is TickerSlideContent.CategoryIntro || content is TickerSlideContent.SectionIntro
}

private val LEAGUE_DISPLAY_ORDER = listOf(
    "NFL", "NBA", "MLB", "NHL", "NCAAF", "NCAAB", "WNBA", "MLS", "EPL", "UCL", "UFC", "BOXING"
)

private fun categoryAccentColor(category: String): Color = when (category.uppercase(Locale.US)) {
    "WEATHER" -> Color(0xFF38BDF8)
    "NBA", "WNBA" -> Color(0xFFE06D22)
    "NFL", "NCAAF" -> Color(0xFF1F7A4C)
    "MLB" -> Color(0xFFC82838)
    "NHL" -> Color(0xFF2E86DE)
    "MLS", "EPL", "UCL", "SOCCER" -> Color(0xFF16A085)
    "UFC", "BOXING" -> Color(0xFFD63031)
    else -> DtvChrome.ElectricBlue
}

private fun compactWeatherGlyph(code: Int): String = when (code) {
    0 -> "☀"
    1, 2 -> "⛅"
    3 -> "☁"
    45, 48 -> "🌫"
    in 51..67, in 80..82 -> "🌧"
    in 71..77, in 85..86 -> "❄"
    in 95..99 -> "⛈"
    else -> "⛅"
}

private fun weatherConditionLabel(code: Int): String = when (code) {
    0 -> "Clear"
    1 -> "Mostly Clear"
    2 -> "Partly Cloudy"
    3 -> "Overcast"
    45, 48 -> "Fog"
    in 51..57 -> "Drizzle"
    in 61..67 -> "Rain"
    in 71..77, in 85..86 -> "Snow"
    in 80..82 -> "Showers"
    in 95..99 -> "Thunderstorms"
    else -> "Fair"
}

private fun shortDayLabel(rawDate: String): String {
    val trimmed = rawDate.trim()
    if (trimmed.length <= 4) return trimmed.uppercase(Locale.US)
    return runCatching {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(trimmed)
        if (parsed != null) SimpleDateFormat("EEE", Locale.US).format(parsed).uppercase(Locale.US)
        else trimmed.take(3).uppercase(Locale.US)
    }.getOrDefault(trimmed.take(3).uppercase(Locale.US))
}

/**
 * ESPN BottomLine-style 32dp broadcast ticker for fullscreen Live TV:
 *
 * [ GLZ SPORTS ] [ ☀ 78° | 8:04 PM ] [ NBA ]     [ NBA ▸ SCORES & SCHEDULE ] -> [ ● LIVE ] -> Games -> [ FINAL ] -> Games -> [ TODAY ] -> Games
 * [ GLZ SPORTS ] [ ☀ 78° | 8:04 PM ] [ WEATHER ] [ WEATHER ▸ CURRENT & 3-DAY FORECAST ] -> Current Conditions -> 3-Day Forecast
 */
@Composable
fun DtvSportsTickerBar(
    games: List<SportsGame>,
    weather: WeatherInfo? = null,
    modifier: Modifier = Modifier
) {
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }
    val clockFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val clockText = remember(nowMillis) { clockFmt.format(Date(nowMillis)) }

    // Build ESPN BottomLine sequence: Category Intro -> LIVE -> FINAL (last 6h) -> TODAY -> Next Category -> WEATHER
    val slides = remember(games, weather, nowMillis / 60_000L) {
        val eligible = games.filter { game ->
            game.isLive || game.isUpcoming || game.endedWithinHours(6, nowMillis)
        }
        val grouped = eligible.groupBy { it.subLeague.ifBlank { it.league }.uppercase(Locale.US) }
        val sortedLeagues = grouped.entries.sortedWith(
            compareByDescending<Map.Entry<String, List<SportsGame>>> { entry ->
                entry.value.any { it.isLive }
            }.thenBy { entry ->
                val idx = LEAGUE_DISPLAY_ORDER.indexOf(entry.key)
                if (idx >= 0) idx else 999
            }.thenBy { it.key }
        )
        buildList {
            for ((league, leagueGames) in sortedLeagues) {
                val accent = categoryAccentColor(league)
                val liveGames = leagueGames.filter { it.isLive }
                val finalGames = leagueGames.filter { it.isFinal }
                val todayGames = leagueGames.filter { it.isUpcoming }

                // 1. Category intro bumper before scores
                add(
                    TickerSlide(
                        category = league,
                        itemIndex = 0,
                        itemCount = 0,
                        durationMs = 2_200L,
                        content = TickerSlideContent.CategoryIntro(
                            title = league,
                            subtitle = when {
                                liveGames.isNotEmpty() -> "LIVE SCORES & TODAY'S SCHEDULE"
                                finalGames.isNotEmpty() -> "FINAL SCORES & TODAY'S SCHEDULE"
                                else -> "TODAY'S MATCHUPS"
                            },
                            accent = accent
                        )
                    )
                )

                // 2. LIVE section bumper + live games
                if (liveGames.isNotEmpty()) {
                    add(
                        TickerSlide(
                            category = league,
                            itemIndex = 0,
                            itemCount = 0,
                            durationMs = 2_000L,
                            content = TickerSlideContent.SectionIntro(
                                badge = "LIVE",
                                subtitle = if (liveGames.size == 1) "1 GAME IN PROGRESS" else "${liveGames.size} GAMES IN PROGRESS",
                                accent = Color(0xFFFF3B30),
                                isLive = true
                            )
                        )
                    )
                    liveGames.forEachIndexed { idx, game ->
                        add(
                            TickerSlide(
                                category = league,
                                itemIndex = idx,
                                itemCount = liveGames.size,
                                durationMs = 6_000L,
                                content = TickerSlideContent.Game(game)
                            )
                        )
                    }
                }

                // 3. Recent FINAL scores (ended within last 6 hours)
                if (finalGames.isNotEmpty()) {
                    add(
                        TickerSlide(
                            category = league,
                            itemIndex = 0,
                            itemCount = 0,
                            durationMs = 2_000L,
                            content = TickerSlideContent.SectionIntro(
                                badge = "FINAL",
                                subtitle = if (finalGames.size == 1) "RECENT FINAL" else "${finalGames.size} RECENT FINALS",
                                accent = Color(0xFF94A3B8),
                                isLive = false
                            )
                        )
                    )
                    finalGames.forEachIndexed { idx, game ->
                        add(
                            TickerSlide(
                                category = league,
                                itemIndex = idx,
                                itemCount = finalGames.size,
                                durationMs = 6_000L,
                                content = TickerSlideContent.Game(game)
                            )
                        )
                    }
                }

                // 4. TODAY section bumper + upcoming games
                if (todayGames.isNotEmpty()) {
                    add(
                        TickerSlide(
                            category = league,
                            itemIndex = 0,
                            itemCount = 0,
                            durationMs = 2_000L,
                            content = TickerSlideContent.SectionIntro(
                                badge = "TODAY",
                                subtitle = if (todayGames.size == 1) "1 UPCOMING GAME" else "${todayGames.size} UPCOMING GAMES",
                                accent = DtvChrome.ElectricBlue,
                                isLive = false
                            )
                        )
                    )
                    todayGames.forEachIndexed { idx, game ->
                        add(
                            TickerSlide(
                                category = league,
                                itemIndex = idx,
                                itemCount = todayGames.size,
                                durationMs = 6_000L,
                                content = TickerSlideContent.Game(game)
                            )
                        )
                    }
                }
            }

            // 5. WEATHER category (Intro bumper -> Current Conditions -> 3-Day Forecast)
            if (weather != null) {
                // Skip index 0 (today) when 4+ days are available so we show a true 3-day upcoming forecast
                val forecastDays = if (weather.forecast.size >= 4) {
                    weather.forecast.drop(1).take(3)
                } else {
                    weather.forecast.take(3)
                }
                val weatherSlideCount = if (forecastDays.isNotEmpty()) 2 else 1

                add(
                    TickerSlide(
                        category = "WEATHER",
                        itemIndex = 0,
                        itemCount = 0,
                        durationMs = 2_200L,
                        content = TickerSlideContent.CategoryIntro(
                            title = "WEATHER",
                            subtitle = if (forecastDays.isNotEmpty()) "CURRENT CONDITIONS & 3-DAY FORECAST" else "CURRENT CONDITIONS",
                            accent = Color(0xFF38BDF8)
                        )
                    )
                )
                add(
                    TickerSlide(
                        category = "WEATHER",
                        itemIndex = 0,
                        itemCount = weatherSlideCount,
                        durationMs = 6_000L,
                        content = TickerSlideContent.WeatherCurrent(weather)
                    )
                )
                if (forecastDays.isNotEmpty()) {
                    add(
                        TickerSlide(
                            category = "WEATHER",
                            itemIndex = 1,
                            itemCount = weatherSlideCount,
                            durationMs = 6_500L,
                            content = TickerSlideContent.WeatherForecast(forecastDays)
                        )
                    )
                }
            }
        }
    }

    var slideIndex by remember(slides.size) { mutableIntStateOf(0) }
    val safeIndex = slideIndex.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
    val currentSlide = slides.getOrNull(safeIndex)

    LaunchedEffect(slides.size, safeIndex) {
        if (slides.size <= 1) return@LaunchedEffect
        val waitMs = slides.getOrNull(safeIndex)?.durationMs ?: 6_000L
        delay(waitMs)
        slideIndex = (safeIndex + 1) % slides.size
    }

    val hasLive = remember(games) { games.any { it.isLive } }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xF2080B10), Color(0xF50D121B), Color(0xF2080B10))
                )
            )
    ) {
        // Subtle 1dp top broadcast hairline
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .align(Alignment.TopCenter)
                .background(DtvChrome.ElectricBlue.copy(alpha = 0.55f))
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. GLZ SPORTS brand anchor
            Row(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            listOf(DtvChrome.ElectricBlue, Color(0xFF0062B8))
                        )
                    )
                    .fillMaxHeight()
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (hasLive) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFF4D4D))
                    )
                }
                Text(
                    text = "GLZ SPORTS",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.9.sp
                )
            }

            // 2. Weather & Live Clock block
            Row(
                modifier = Modifier
                    .background(Color(0xFF141B26))
                    .fillMaxHeight()
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (weather != null) {
                    Text(
                        text = "${compactWeatherGlyph(weather.weatherCode)} ${weather.temperature}°",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.3.sp,
                        maxLines = 1
                    )
                    Box(
                        Modifier
                            .width(1.dp)
                            .height(12.dp)
                            .background(Color.White.copy(alpha = 0.22f))
                    )
                }
                Text(
                    text = clockText,
                    color = DtvChrome.SecondaryText,
                    fontSize = 12.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.4.sp,
                    maxLines = 1
                )
            }

            // Crisp divider
            Box(
                Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(Color.White.copy(alpha = 0.14f))
            )

            // 3. Active Category Pill (Sport or WEATHER, flips smoothly when category changes)
            if (currentSlide != null) {
                AnimatedContent(
                    targetState = currentSlide.category,
                    transitionSpec = {
                        (slideInVertically(tween(280)) { it } + fadeIn(tween(220))) togetherWith
                            (slideOutVertically(tween(220)) { -it } + fadeOut(tween(180)))
                    },
                    label = "ticker_category"
                ) { category ->
                    val accent = categoryAccentColor(category)
                    Row(
                        modifier = Modifier
                            .background(Color(0xFF1A2230))
                            .fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(accent)
                        )
                        Text(
                            text = category,
                            color = Color.White,
                            fontSize = 12.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.9.sp,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )
                    }
                }

                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(Color.White.copy(alpha = 0.14f))
                )

                // 4. ESPN BottomLine Content Area (horizontal sweep for bumpers, vertical flip for scores/weather)
                AnimatedContent(
                    targetState = currentSlide,
                    transitionSpec = {
                        if (targetState.isBumper) {
                            (slideInHorizontally(tween(340)) { -it / 3 } + fadeIn(tween(280))) togetherWith
                                (slideOutHorizontally(tween(240)) { it / 3 } + fadeOut(tween(180)))
                        } else {
                            (slideInVertically(tween(320)) { it } + fadeIn(tween(260))) togetherWith
                                (slideOutVertically(tween(260)) { -it } + fadeOut(tween(200)))
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    label = "ticker_content"
                ) { slide ->
                    when (val content = slide.content) {
                        is TickerSlideContent.CategoryIntro -> TickerCategoryBumper(
                            title = content.title,
                            subtitle = content.subtitle,
                            accent = content.accent
                        )
                        is TickerSlideContent.SectionIntro -> TickerSectionBumper(
                            badge = content.badge,
                            subtitle = content.subtitle,
                            accent = content.accent,
                            isLive = content.isLive
                        )
                        else -> Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight()
                                .padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            when (content) {
                                is TickerSlideContent.Game -> TickerGameItem(
                                    game = content.game,
                                    modifier = Modifier.weight(1f)
                                )
                                is TickerSlideContent.WeatherCurrent -> TickerWeatherCurrentItem(
                                    weather = content.weather,
                                    modifier = Modifier.weight(1f)
                                )
                                is TickerSlideContent.WeatherForecast -> TickerWeatherForecastItem(
                                    days = content.days,
                                    modifier = Modifier.weight(1f)
                                )
                                else -> Unit
                            }
                            if (slide.itemCount > 1) {
                                Text(
                                    text = "${slide.itemIndex + 1}/${slide.itemCount}",
                                    color = DtvChrome.MutedText,
                                    fontSize = 11.sp,
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "NO LIVE OR RECENT GAMES",
                    color = DtvChrome.MutedText,
                    fontSize = 12.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
            }
        }
    }
}

@Composable
private fun TickerCategoryBumper(
    title: String,
    subtitle: String,
    accent: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .background(
                Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0.34f), accent.copy(alpha = 0.12f), Color.Transparent)
                )
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 14.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.1.sp
        )
        Text(
            text = "▸",
            color = accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.Black
        )
        Text(
            text = subtitle,
            color = Color(0xFFE2E8F0),
            fontSize = 12.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TickerSectionBumper(
    badge: String,
    subtitle: String,
    accent: Color,
    isLive: Boolean
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .background(
                Brush.horizontalGradient(
                    listOf(accent.copy(alpha = 0.22f), Color.Transparent)
                )
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(3.dp))
                .background(accent)
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isLive) {
                Box(
                    Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
            Text(
                text = badge,
                color = Color.White,
                fontSize = 11.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.9.sp
            )
        }
        Text(
            text = subtitle,
            color = Color.White,
            fontSize = 12.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.7.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TickerWeatherCurrentItem(
    weather: WeatherInfo,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = weather.location.ifBlank { "CURRENT" }.uppercase(Locale.US),
            color = Color(0xFF38BDF8),
            fontSize = 13.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            Modifier
                .width(1.dp)
                .height(12.dp)
                .background(Color.White.copy(alpha = 0.22f))
        )
        Text(
            text = "${compactWeatherGlyph(weather.weatherCode)} ${weather.temperature}° ${weatherConditionLabel(weather.weatherCode)}",
            color = Color.White,
            fontSize = 14.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            maxLines = 1
        )
        Text(
            text = "·  Feels ${weather.feelsLike}°",
            color = DtvChrome.SecondaryText,
            fontSize = 12.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        if (weather.humidity > 0) {
            Text(
                text = "·  Humidity ${weather.humidity}%",
                color = DtvChrome.MutedText,
                fontSize = 12.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        if (weather.windSpeedMph > 0) {
            Text(
                text = "·  Wind ${weather.windSpeedMph} mph ${weather.windDirection}",
                color = DtvChrome.MutedText,
                fontSize = 12.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TickerWeatherForecastItem(
    days: List<ForecastDay>,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "3-DAY",
            color = Color(0xFF38BDF8),
            fontSize = 12.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Black,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
        Box(
            Modifier
                .width(1.dp)
                .height(12.dp)
                .background(Color.White.copy(alpha = 0.22f))
        )
        days.forEachIndexed { idx, day ->
            if (idx > 0) {
                Text(
                    text = "·",
                    color = DtvChrome.MutedText,
                    fontSize = 12.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
            val rainPart = if (day.precipitationChance >= 20) " ${day.precipitationChance}%" else ""
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = shortDayLabel(day.date),
                    color = DtvChrome.SecondaryText,
                    fontSize = 12.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = "${compactWeatherGlyph(day.weatherCode)} ${day.high}°/${day.low}°$rainPart",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun TickerGameItem(
    game: SportsGame,
    modifier: Modifier = Modifier
) {
    val awayNum = game.awayTeam.score.toIntOrNull()
    val homeNum = game.homeTeam.score.toIntOrNull()
    val hasScores = (game.isLive || game.isFinal) && awayNum != null && homeNum != null
    val awayLeading = hasScores && (game.awayTeam.winner || awayNum > homeNum)
    val homeLeading = hasScores && (game.homeTeam.winner || homeNum > awayNum)

    val awayColor = when {
        awayLeading -> Color.White
        homeLeading -> DtvChrome.MutedText
        else -> DtvChrome.PrimaryText
    }
    val homeColor = when {
        homeLeading -> Color.White
        awayLeading -> DtvChrome.MutedText
        else -> DtvChrome.PrimaryText
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (game.isLive) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Color(0xFFFF4D4D))
            )
        }
        Text(
            text = if (hasScores) "${game.awayTeam.rankedShortName} ${game.awayTeam.score}" else game.awayTeam.rankedShortName,
            color = awayColor,
            fontSize = 14.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = if (awayLeading || !hasScores) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = if (hasScores) "-" else "at",
            color = DtvChrome.MutedText,
            fontSize = 12.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        Text(
            text = if (hasScores) "${game.homeTeam.score} ${game.homeTeam.rankedShortName}" else game.homeTeam.rankedShortName,
            color = homeColor,
            fontSize = 14.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = if (homeLeading || !hasScores) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (game.clockPeriodLabel.isNotBlank()) {
            Box(
                Modifier
                    .width(1.dp)
                    .height(12.dp)
                    .background(Color.White.copy(alpha = 0.22f))
            )
            Text(
                text = game.clockPeriodLabel,
                color = when {
                    game.isLive -> DtvChrome.ElectricBlueSoft
                    game.isFinal -> Color(0xFFD0D7E2)
                    else -> DtvChrome.MutedText
                },
                fontSize = 12.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.4.sp,
                maxLines = 1
            )
        }
        if (game.primaryBroadcast.isNotBlank() && !game.isFinal) {
            Text(
                text = "·  ${game.primaryBroadcast}",
                color = DtvChrome.MutedText,
                fontSize = 11.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.3.sp,
                maxLines = 1
            )
        }
    }
}
