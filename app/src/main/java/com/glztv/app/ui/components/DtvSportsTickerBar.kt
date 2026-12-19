package com.glztv.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glztv.app.R
import com.glztv.app.data.SportsGame
import com.glztv.app.model.ForecastDay
import com.glztv.app.model.NewsHeadline
import com.glztv.app.model.TrafficIncident
import com.glztv.app.model.WeatherInfo
import com.glztv.app.ui.theme.BarlowCondensedFontFamily
import com.glztv.app.ui.theme.DtvChrome
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private val LEAD_SCORE_YELLOW = Color(0xFFFFD43B)

/** Games shown per league section (Live / Today / Upcoming) in one pass through the ticker. */
private const val MAX_GAMES_PER_SECTION = 6

/** News headlines per pass; later passes continue with the next ones. */
private const val HEADLINES_PER_PASS = 3

/** Alternates local and national headlines so each pass mixes both. */
private fun mixHeadlines(headlines: List<NewsHeadline>): List<NewsHeadline> {
    val local = headlines.filter { it.scope == "local" }
    val national = headlines.filter { it.scope != "local" }
    return buildList {
        for (i in 0 until maxOf(local.size, national.size)) {
            local.getOrNull(i)?.let(::add)
            national.getOrNull(i)?.let(::add)
        }
    }
}

/** Up to [max] items, starting further along on each [cycle] so every item gets its turn. */
private fun <T> List<T>.rotatingWindow(cycle: Int, max: Int): List<T> {
    if (size <= max) return this
    val start = ((cycle.toLong() * max) % size).toInt()
    return List(max) { this[(start + it) % size] }
}

private sealed interface TickerSlideContent {
    data object BrandPulse : TickerSlideContent
    data class CategoryIntro(val title: String, val subtitle: String, val accent: Color) : TickerSlideContent
    data class SectionIntro(val badge: String, val subtitle: String, val accent: Color, val isLive: Boolean = false) : TickerSlideContent
    data class Game(val game: SportsGame) : TickerSlideContent
    data class WeatherCurrent(val weather: WeatherInfo) : TickerSlideContent
    data class WeatherForecast(val days: List<ForecastDay>) : TickerSlideContent
    data class Traffic(val incident: TrafficIncident) : TickerSlideContent
    data class News(val headline: NewsHeadline) : TickerSlideContent
}

private data class TickerSlide(
    val category: String,
    val itemIndex: Int,
    val itemCount: Int,
    val durationMs: Long,
    val content: TickerSlideContent,
    val sectionBadge: String? = null
) {
    val isBumper: Boolean
        get() = content is TickerSlideContent.BrandPulse ||
            content is TickerSlideContent.CategoryIntro ||
            content is TickerSlideContent.SectionIntro
}

/**
 * Exact user-defined broadcast order:
 * 1. GLZ TV Centered Logo Wave Intro (6.5s) -> 2. College Football -> 3. College Basketball ->
 * 4. NHL -> 5. NBA -> 6. NFL -> 7. MLB (if applicable) -> 8. Formula 1 (if applicable) ->
 * 9. Weather (Current, 3-Day, 6.6s) -> 10. Traffic (near location, 6.6s)
 */
private val LEAGUE_DISPLAY_ORDER = listOf(
    "NCAAF", "NCAAB", "NHL", "NBA", "NFL", "MLB", "F1"
)

private fun categoryFullTitle(category: String): String = when (category.uppercase(Locale.US)) {
    "NCAAF" -> "COLLEGE FOOTBALL"
    "NCAAB" -> "COLLEGE BASKETBALL"
    "F1" -> "FORMULA 1"
    "GLZ TV" -> "GLZ TV"
    else -> category.uppercase(Locale.US)
}

private fun categoryAccentColor(category: String): Color = when (category.uppercase(Locale.US)) {
    "GLZ TV" -> DtvChrome.ElectricBlue
    "WEATHER" -> Color(0xFF38BDF8)
    "TRAFFIC" -> Color(0xFFF59E0B)
    "NEWS" -> Color(0xFFE11D48)
    "NCAAF" -> Color(0xFF1F7A4C)
    "NCAAB" -> Color(0xFFD97706)
    "NHL" -> Color(0xFF2E86DE)
    "NBA", "WNBA" -> Color(0xFFE06D22)
    "NFL" -> Color(0xFF16A34A)
    "MLB" -> Color(0xFFC82838)
    "F1" -> Color(0xFFE10600)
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

private fun isSameLocalDay(timeMillis: Long, nowMillis: Long): Boolean {
    if (timeMillis <= 0L) return true
    val calA = Calendar.getInstance().apply { timeInMillis = timeMillis }
    val calB = Calendar.getInstance().apply { timeInMillis = nowMillis }
    return calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
        calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
}

data class TickerDisplayOptions(
    val showSports: Boolean = true,
    val showTime: Boolean = true,
    val showLocation: Boolean = true,
    val showWeather: Boolean = true,
    val showTraffic: Boolean = true,
    val showNews: Boolean = true
)

/**
 * ESPN BottomLine-style 32dp broadcast ticker for fullscreen Live TV, Multi-View & Home:
 * - Centered pulsing GLZ TV logo with animated broadcast waves (6.5s intro)
 * - 4.5s per sports slide (with 16dp team logos + Yellow lead scores), 6.6s per Weather/Traffic slide
 * - Configurable Sports, Time, Location, Weather, and Traffic visibility via TickerDisplayOptions
 */
@Composable
fun DtvSportsTickerBar(
    games: List<SportsGame>,
    weather: WeatherInfo? = null,
    trafficIncidents: List<TrafficIncident> = emptyList(),
    options: TickerDisplayOptions = TickerDisplayOptions(),
    modifier: Modifier = Modifier,
    headlines: List<NewsHeadline> = emptyList()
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

    // Which pass through the ticker this is. Busy nights have dozens of games per league, so each
    // pass shows at most MAX_GAMES_PER_SECTION per section and the next pass continues with the rest.
    // That keeps a full loop short enough that Weather and Traffic (at the end) always come around.
    var cycle by remember { mutableIntStateOf(0) }

    val slides = remember(games, weather, trafficIncidents, headlines, options, nowMillis / 60_000L, cycle) {
        val upcomingHorizon = nowMillis + 16L * 3600_000L
        val eligible = if (options.showSports) {
            games.filter { game ->
                game.isLive ||
                    game.endedWithinHours(6, nowMillis) ||
                    (game.isUpcoming && (game.startTimeMillis == 0L || game.startTimeMillis <= upcomingHorizon))
            }
        } else {
            emptyList()
        }
        val grouped = eligible.groupBy { it.subLeague.ifBlank { it.league }.uppercase(Locale.US) }

        buildList {
            // 1. Centered GLZ TV Logo Pulse + Animated Broadcast Waves Intro (6.5s)
            add(
                TickerSlide(
                    category = "GLZ TV",
                    itemIndex = 0,
                    itemCount = 0,
                    durationMs = 6_500L,
                    content = TickerSlideContent.BrandPulse
                )
            )

            // 2-8. Sports in exact broadcast order (skipping leagues with no games)
            for (league in LEAGUE_DISPLAY_ORDER) {
                val leagueGames = grouped[league].orEmpty()
                if (leagueGames.isEmpty()) continue
                val accent = categoryAccentColor(league)

                val liveGames = leagueGames.filter { it.isLive }.rotatingWindow(cycle, MAX_GAMES_PER_SECTION)
                val todayGames = leagueGames.filter { game ->
                    !game.isLive && (
                        game.endedWithinHours(6, nowMillis) ||
                            (game.isUpcoming && isSameLocalDay(game.startTimeMillis, nowMillis))
                        )
                }.rotatingWindow(cycle, MAX_GAMES_PER_SECTION)
                val upcomingGames = leagueGames.filter { game ->
                    game.isUpcoming &&
                        !isSameLocalDay(game.startTimeMillis, nowMillis) &&
                        game.startTimeMillis in nowMillis..upcomingHorizon
                }.rotatingWindow(cycle, MAX_GAMES_PER_SECTION)

                // Category intro bumper before scores
                add(
                    TickerSlide(
                        category = league,
                        itemIndex = 0,
                        itemCount = 0,
                        durationMs = 2_000L,
                        content = TickerSlideContent.CategoryIntro(
                            title = categoryFullTitle(league),
                            subtitle = "SCORES & SCHEDULE",
                            accent = accent
                        )
                    )
                )

                // Transition 1: Live Now
                if (liveGames.isNotEmpty()) {
                    add(
                        TickerSlide(
                            category = league,
                            itemIndex = 0,
                            itemCount = 0,
                            durationMs = 1_900L,
                            content = TickerSlideContent.SectionIntro(
                                badge = "LIVE NOW",
                                subtitle = "",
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
                                durationMs = 4_500L,
                                content = TickerSlideContent.Game(game),
                                sectionBadge = "LIVE NOW"
                            )
                        )
                    }
                }

                // Transition 2: Today (no other words)
                if (todayGames.isNotEmpty()) {
                    add(
                        TickerSlide(
                            category = league,
                            itemIndex = 0,
                            itemCount = 0,
                            durationMs = 1_900L,
                            content = TickerSlideContent.SectionIntro(
                                badge = "TODAY",
                                subtitle = "",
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
                                durationMs = 4_500L,
                                content = TickerSlideContent.Game(game),
                                sectionBadge = "TODAY"
                            )
                        )
                    }
                }

                // Transition 3: Upcoming (next 12-16 hrs)
                if (upcomingGames.isNotEmpty()) {
                    add(
                        TickerSlide(
                            category = league,
                            itemIndex = 0,
                            itemCount = 0,
                            durationMs = 1_900L,
                            content = TickerSlideContent.SectionIntro(
                                badge = "UPCOMING",
                                subtitle = "NEXT 16 HRS",
                                accent = Color(0xFF64748B),
                                isLive = false
                            )
                        )
                    )
                    upcomingGames.forEachIndexed { idx, game ->
                        add(
                            TickerSlide(
                                category = league,
                                itemIndex = idx,
                                itemCount = upcomingGames.size,
                                durationMs = 4_500L,
                                content = TickerSlideContent.Game(game),
                                sectionBadge = "UPCOMING"
                            )
                        )
                    }
                }
            }

            // 9. Weather (Current at 6.6s, 5-Day Forecast at 8.5s)
            if (options.showWeather && weather != null) {
                val forecastDays = if (weather.forecast.size >= 6) {
                    weather.forecast.drop(1).take(5)
                } else {
                    weather.forecast.take(5)
                }
                val weatherSlideCount = if (forecastDays.isNotEmpty()) 2 else 1

                add(
                    TickerSlide(
                        category = "WEATHER",
                        itemIndex = 0,
                        itemCount = 0,
                        durationMs = 2_000L,
                        content = TickerSlideContent.CategoryIntro(
                            title = "WEATHER",
                            subtitle = if (forecastDays.isNotEmpty()) "CURRENT & 5-DAY FORECAST" else "CURRENT CONDITIONS",
                            accent = Color(0xFF38BDF8)
                        )
                    )
                )
                add(
                    TickerSlide(
                        category = "WEATHER",
                        itemIndex = 0,
                        itemCount = weatherSlideCount,
                        durationMs = 6_600L,
                        content = TickerSlideContent.WeatherCurrent(weather)
                    )
                )
                if (forecastDays.isNotEmpty()) {
                    add(
                        TickerSlide(
                            category = "WEATHER",
                            itemIndex = 1,
                            itemCount = weatherSlideCount,
                            durationMs = 8_500L,
                            content = TickerSlideContent.WeatherForecast(forecastDays)
                        )
                    )
                }
            }

            // 10. Live Traffic (only shown when real incidents or a confirmed live clear status exist)
            if (options.showTraffic && trafficIncidents.isNotEmpty()) {
                val trafficSubtitle = if (options.showLocation) {
                    weather?.location?.takeIf { it.isNotBlank() }?.let { "NEAR ${it.uppercase(Locale.US)}" } ?: "LOCAL ROADS"
                } else {
                    "LOCAL ROADS"
                }
                add(
                    TickerSlide(
                        category = "TRAFFIC",
                        itemIndex = 0,
                        itemCount = 0,
                        durationMs = 2_000L,
                        content = TickerSlideContent.CategoryIntro(
                            title = "TRAFFIC",
                            subtitle = trafficSubtitle,
                            accent = Color(0xFFF59E0B)
                        )
                    )
                )
                trafficIncidents.forEachIndexed { idx, incident ->
                    add(
                        TickerSlide(
                            category = "TRAFFIC",
                            itemIndex = idx,
                            itemCount = trafficIncidents.size,
                            durationMs = 6_600L,
                            content = TickerSlideContent.Traffic(incident)
                        )
                    )
                }
            }

            // 11. News headlines (3 per pass, local and national; Spanish for Puerto Rico)
            val passHeadlines = if (options.showNews) mixHeadlines(headlines).rotatingWindow(cycle, HEADLINES_PER_PASS) else emptyList()
            if (passHeadlines.isNotEmpty()) {
                val spanish = passHeadlines.all { it.lang == "es" }
                add(
                    TickerSlide(
                        category = "NEWS",
                        itemIndex = 0,
                        itemCount = 0,
                        durationMs = 2_000L,
                        content = TickerSlideContent.CategoryIntro(
                            title = if (spanish) "NOTICIAS" else "NEWS",
                            subtitle = if (spanish) "LOCALES Y NACIONALES" else "LOCAL & NATIONAL HEADLINES",
                            accent = Color(0xFFE11D48)
                        )
                    )
                )
                passHeadlines.forEachIndexed { idx, headline ->
                    add(
                        TickerSlide(
                            category = "NEWS",
                            itemIndex = idx,
                            itemCount = passHeadlines.size,
                            durationMs = 7_000L,
                            content = TickerSlideContent.News(headline)
                        )
                    )
                }
            }
        }
    }

    // Not keyed on slides.size: scores refresh every minute and games go live or final, which changes
    // the slide count. Resetting to 0 on every change kept the ticker stuck replaying the first leagues,
    // so Weather and Traffic at the end were never reached.
    var slideIndex by remember { mutableIntStateOf(0) }
    val safeIndex = slideIndex.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
    val currentSlide = slides.getOrNull(safeIndex)
    LaunchedEffect(slides.size, safeIndex) {
        if (slides.size <= 1) return@LaunchedEffect
        val waitMs = slides.getOrNull(safeIndex)?.durationMs ?: 4_500L
        delay(waitMs)
        val next = safeIndex + 1
        if (next >= slides.size) {
            slideIndex = 0
            cycle++
        } else {
            slideIndex = next
        }
    }

    val hasLive = remember(games) { games.any { it.isLive } }
    val holidayEnabled = LocalHolidayThemeEnabled.current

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
        // Subtle top broadcast hairline (festive crimson-gold when Holiday Theme is active)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (holidayEnabled) 1.5.dp else 1.dp)
                .align(Alignment.TopCenter)
                .then(
                    if (holidayEnabled) Modifier.background(HolidayThemePalette.TopAccentGradient)
                    else Modifier.background(DtvChrome.ElectricBlue.copy(alpha = 0.55f))
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. GLZ TV logo brand anchor
            Row(
                modifier = Modifier
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF102847), Color(0xFF071426))
                        )
                    )
                    .fillMaxHeight(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .width(3.dp)
                        .fillMaxHeight()
                        .background(DtvChrome.ElectricBlue)
                )
                Row(
                    modifier = Modifier.padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (hasLive) {
                        PulsingLiveDot(color = Color(0xFFFF4D4D), size = 6.dp)
                    }
                    Image(
                        painter = painterResource(id = R.drawable.glztv_logo_horizontal),
                        contentDescription = "GLZ TV",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(17.dp)
                    )
                }
                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(DtvChrome.ElectricBlue.copy(alpha = 0.65f))
                )
            }

            // 2. Location, Weather & Live Clock block (collapses cleanly if all hidden)
            val anchorLocation = if (options.showLocation) {
                weather?.location?.substringBefore(",")?.trim()?.takeIf { it.isNotBlank() }?.uppercase(Locale.US)
            } else null
            val showAnchorWeather = options.showWeather && weather != null
            val showAnchorTime = options.showTime
            val showInfoBlock = anchorLocation != null || showAnchorWeather || showAnchorTime

            if (showInfoBlock) {
                Row(
                    modifier = Modifier
                        .background(Color(0xFF141B26))
                        .fillMaxHeight()
                        .padding(horizontal = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (anchorLocation != null) {
                        Text(
                            text = anchorLocation,
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (showAnchorWeather || showAnchorTime) {
                            Box(
                                Modifier
                                    .width(1.dp)
                                    .height(12.dp)
                                    .background(Color.White.copy(alpha = 0.22f))
                            )
                        }
                    }
                    if (showAnchorWeather && weather != null) {
                        Text(
                            text = "${compactWeatherGlyph(weather.weatherCode)} ${weather.temperature}°",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.3.sp,
                            maxLines = 1
                        )
                        if (showAnchorTime) {
                            Box(
                                Modifier
                                    .width(1.dp)
                                    .height(12.dp)
                                    .background(Color.White.copy(alpha = 0.22f))
                            )
                        }
                    }
                    if (showAnchorTime) {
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
                }

                // Crisp divider
                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .background(Color.White.copy(alpha = 0.14f))
                )
            }

            // 3. Active Category Pill (hidden during centered GLZ TV wave intro so intro spans cleanly)
            if (currentSlide != null) {
                if (currentSlide.content !is TickerSlideContent.BrandPulse) {
                    AnimatedContent(
                        targetState = currentSlide.category,
                        transitionSpec = {
                            (slideInVertically(tween(260)) { it } + fadeIn(tween(200))) togetherWith
                                (slideOutVertically(tween(200)) { -it } + fadeOut(tween(160)))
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
                }

                // 3b. Persistent LIVE NOW / TODAY / UPCOMING badge next to sport during game slides
                AnimatedContent(
                    targetState = currentSlide.sectionBadge,
                    transitionSpec = {
                        (slideInVertically(tween(240)) { it } + fadeIn(tween(180))) togetherWith
                            (slideOutVertically(tween(180)) { -it } + fadeOut(tween(140)))
                    },
                    label = "ticker_section_badge"
                ) { badge ->
                    if (badge != null) {
                        val isLiveBadge = badge == "LIVE NOW"
                        val badgeBg = when (badge) {
                            "LIVE NOW" -> Color(0xFFD92D20)
                            "TODAY" -> Color(0xFF0057A3)
                            else -> Color(0xFF334155)
                        }
                        Row(
                            modifier = Modifier.fillMaxHeight(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .background(badgeBg)
                                    .fillMaxHeight()
                                    .padding(horizontal = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (isLiveBadge) {
                                    PulsingLiveDot(color = Color.White, size = 5.dp)
                                }
                                Text(
                                    text = badge,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1
                                )
                            }
                            Box(
                                Modifier
                                    .width(1.dp)
                                    .fillMaxHeight()
                                    .background(Color.White.copy(alpha = 0.14f))
                            )
                        }
                    }
                }

                // 4. ESPN BottomLine Content Area + Bottom Countdown Hairline
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    AnimatedContent(
                        targetState = currentSlide,
                        transitionSpec = {
                            if (targetState.content is TickerSlideContent.BrandPulse || initialState.content is TickerSlideContent.BrandPulse) {
                                fadeIn(tween(380)) togetherWith fadeOut(tween(300))
                            } else if (targetState.isBumper) {
                                (slideInHorizontally(tween(320)) { -it / 3 } + fadeIn(tween(260))) togetherWith
                                    (slideOutHorizontally(tween(220)) { it / 3 } + fadeOut(tween(160)))
                            } else {
                                (slideInVertically(tween(300)) { it } + fadeIn(tween(240))) togetherWith
                                    (slideOutVertically(tween(240)) { -it } + fadeOut(tween(180)))
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        label = "ticker_content"
                    ) { slide ->
                        when (val content = slide.content) {
                            is TickerSlideContent.BrandPulse -> TickerBrandPulseBumper()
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
                            is TickerSlideContent.Game -> TickerItemRow(
                                itemIndex = slide.itemIndex,
                                itemCount = slide.itemCount
                            ) {
                                TickerGameItem(game = content.game, modifier = Modifier.weight(1f))
                            }
                            is TickerSlideContent.WeatherCurrent -> TickerItemRow(
                                itemIndex = slide.itemIndex,
                                itemCount = slide.itemCount
                            ) {
                                TickerWeatherCurrentItem(
                                    weather = content.weather,
                                    showLocation = options.showLocation,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            is TickerSlideContent.WeatherForecast -> TickerItemRow(
                                itemIndex = slide.itemIndex,
                                itemCount = slide.itemCount
                            ) {
                                TickerWeatherForecastItem(days = content.days, modifier = Modifier.weight(1f))
                            }
                            is TickerSlideContent.Traffic -> TickerItemRow(
                                itemIndex = slide.itemIndex,
                                itemCount = slide.itemCount
                            ) {
                                TickerTrafficItem(incident = content.incident, modifier = Modifier.weight(1f))
                            }
                            is TickerSlideContent.News -> TickerItemRow(
                                itemIndex = slide.itemIndex,
                                itemCount = slide.itemCount
                            ) {
                                TickerNewsItem(headline = content.headline, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TickerItemRow(
    itemIndex: Int,
    itemCount: Int,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        content()
        if (itemCount > 1) {
            Text(
                text = "${itemIndex + 1}/$itemCount",
                color = DtvChrome.MutedText,
                fontSize = 11.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

/**
 * Centered GLZ TV logo pulsing over smooth animated electric-blue broadcast sine waves (6.5s intro).
 */
@Composable
private fun TickerBrandPulseBumper() {
    val transition = rememberInfiniteTransition(label = "glz_wave_intro")
    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2_400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val pulseScale by transition.animateFloat(
        initialValue = 0.93f,
        targetValue = 1.07f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFF071326),
                        Color(0xFF0E2647),
                        Color(0xFF071326)
                    )
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        // Animated layered broadcast sine waves flowing behind the centered logo
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val centerY = h / 2f
            val step = 10f

            fun drawWave(amplitude: Float, freq: Float, phaseShift: Float, strokePx: Float, color: Color) {
                val path = Path()
                var x = 0f
                var first = true
                while (x <= w) {
                    val norm = (x / w) * freq * (2.0 * PI).toFloat()
                    val y = centerY + sin((norm - wavePhase + phaseShift).toDouble()).toFloat() * amplitude
                    if (first) {
                        path.moveTo(x, y)
                        first = false
                    } else {
                        path.lineTo(x, y)
                    }
                    x += step
                }
                drawPath(path = path, color = color, style = Stroke(width = strokePx))
            }

            drawWave(h * 0.30f, 2.2f, 0f, 2.4f, DtvChrome.ElectricBlue.copy(alpha = 0.45f))
            drawWave(h * 0.22f, 3.1f, 1.8f, 1.8f, Color(0xFF38BDF8).copy(alpha = 0.38f))
            drawWave(h * 0.16f, 4.0f, 3.4f, 1.2f, Color.White.copy(alpha = 0.20f))
        }

        // Centered pulsing GLZ TV logo
        Image(
            painter = painterResource(id = R.drawable.glztv_logo_horizontal),
            contentDescription = "GLZ TV",
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .height(19.dp)
                .graphicsLayer {
                    scaleX = pulseScale
                    scaleY = pulseScale
                    alpha = pulseAlpha
                }
        )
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
                    listOf(accent.copy(alpha = 0.36f), accent.copy(alpha = 0.12f), Color.Transparent)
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
        if (subtitle.isNotBlank()) {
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
                    listOf(accent.copy(alpha = 0.24f), Color.Transparent)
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
                .padding(horizontal = 9.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (isLive) {
                PulsingLiveDot(color = Color.White, size = 5.dp)
            }
            Text(
                text = badge,
                color = Color.White,
                fontSize = 12.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.9.sp
            )
        }
        if (subtitle.isNotBlank()) {
            Text(
                text = subtitle,
                color = Color(0xFFE2E8F0),
                fontSize = 12.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TickerTrafficItem(
    incident: TrafficIncident,
    modifier: Modifier = Modifier
) {
    val dotColor = when (incident.severity) {
        "MAJOR" -> Color(0xFFFF4D4D)
        "CLEAR" -> Color(0xFF22C55E)
        else -> Color(0xFFF59E0B)
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = incident.road,
            color = LEAD_SCORE_YELLOW,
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
            text = incident.summary,
            color = Color.White,
            fontSize = 13.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.3.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TickerNewsItem(
    headline: NewsHeadline,
    modifier: Modifier = Modifier
) {
    val scope = when {
        headline.scope == "local" -> "LOCAL"
        headline.lang == "es" -> "NACIONAL"
        else -> "NATIONAL"
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = scope,
            color = LEAD_SCORE_YELLOW,
            fontSize = 13.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            maxLines = 1
        )
        Box(
            Modifier
                .width(1.dp)
                .height(12.dp)
                .background(Color.White.copy(alpha = 0.22f))
        )
        Text(
            text = headline.title,
            color = Color.White,
            fontSize = 13.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.3.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (headline.source.isNotBlank()) {
            Text(
                text = headline.source,
                color = DtvChrome.MutedText,
                fontSize = 11.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun TickerWeatherCurrentItem(
    weather: WeatherInfo,
    showLocation: Boolean = true,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (showLocation) weather.location.ifBlank { "CURRENT" }.uppercase(Locale.US) else "LOCAL",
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
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = "5-DAY",
            color = Color(0xFF38BDF8),
            fontSize = 11.sp,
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
                    fontSize = 11.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
            val rainPart = if (day.precipitationChance >= 30) " ${day.precipitationChance}%" else ""
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = shortDayLabel(day.date),
                    color = DtvChrome.SecondaryText,
                    fontSize = 11.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Text(
                    text = "${compactWeatherGlyph(day.weatherCode)} ${day.high}°/${day.low}°$rainPart",
                    color = Color.White,
                    fontSize = 11.sp,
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

    val awayNameColor = when {
        awayLeading -> Color.White
        homeLeading -> DtvChrome.MutedText
        else -> DtvChrome.PrimaryText
    }
    val homeNameColor = when {
        homeLeading -> Color.White
        awayLeading -> DtvChrome.MutedText
        else -> DtvChrome.PrimaryText
    }
    val awayScoreColor = when {
        awayLeading -> LEAD_SCORE_YELLOW
        homeLeading -> DtvChrome.MutedText
        else -> Color.White
    }
    val homeScoreColor = when {
        homeLeading -> LEAD_SCORE_YELLOW
        awayLeading -> DtvChrome.MutedText
        else -> Color.White
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (game.isLive) {
            PulsingLiveDot(color = Color(0xFFFF4D4D), size = 6.dp)
        }
        if (game.awayTeam.logoUrl.isNotBlank()) {
            AsyncImage(
                model = game.awayTeam.logoUrl,
                contentDescription = game.awayTeam.abbreviation,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(16.dp)
            )
        }
        Text(
            text = game.awayTeam.rankedShortName,
            color = awayNameColor,
            fontSize = 14.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = if (awayLeading || !hasScores) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (hasScores) {
            Text(
                text = game.awayTeam.score,
                color = awayScoreColor,
                fontSize = 14.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = if (awayLeading) FontWeight.Black else FontWeight.SemiBold,
                maxLines = 1
            )
        }
        Text(
            text = if (hasScores) "-" else "at",
            color = DtvChrome.MutedText,
            fontSize = 12.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
        if (hasScores) {
            Text(
                text = game.homeTeam.score,
                color = homeScoreColor,
                fontSize = 14.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = if (homeLeading) FontWeight.Black else FontWeight.SemiBold,
                maxLines = 1
            )
        }
        Text(
            text = game.homeTeam.rankedShortName,
            color = homeNameColor,
            fontSize = 14.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = if (homeLeading || !hasScores) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (game.homeTeam.logoUrl.isNotBlank()) {
            AsyncImage(
                model = game.homeTeam.logoUrl,
                contentDescription = game.homeTeam.abbreviation,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(16.dp)
            )
        }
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
