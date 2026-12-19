package com.glztv.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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

private val LEAD_SCORE_YELLOW = Color(0xFFFFD43B)

/** Games per league section (Live / Final / Today / Upcoming) in one pass; the next pass continues with the rest. */
private const val MAX_GAMES_PER_SECTION = 6
private const val LOCAL_HEADLINES_PER_PASS = 4
private const val NATIONAL_HEADLINES_PER_PASS = 4
private const val PR_HEADLINES_PER_PASS = 3

/** Long content pauses, then scrolls left at this speed until it has fully passed under the category tag. */
private const val MARQUEE_START_DELAY_MS = 1_400L
/** Traffic waits longer before scrolling, so there's time to read the road first. */
private const val TRAFFIC_MARQUEE_START_DELAY_MS = 2_500L
private const val MARQUEE_AFTER_EXIT_MS = 250L
private val MARQUEE_VELOCITY = 45.dp
private val CONTENT_EDGE_PADDING = 16.dp

private val TICKER_HEIGHT = 40.dp

/** Up to [max] items, starting further along on each [cycle] so every item gets its turn. */
private fun <T> List<T>.rotatingWindow(cycle: Int, max: Int): List<T> {
    if (size <= max) return this
    val start = ((cycle.toLong() * max) % size).toInt()
    return List(max) { this[(start + it) % size] }
}

/**
 * Where the ticker is: the state/territory for road shields and whether the lineup has Puerto Rico
 * channels (shows the Puerto Rico news section). Provided once near the top of the app.
 */
data class TickerContext(
    val stateCode: String = "",
    val includePuertoRico: Boolean = false
)

val LocalTickerContext = staticCompositionLocalOf { TickerContext() }

/** Two-letter state from a location like "Champions Gate, FL" (PR for Puerto Rico). */
fun tickerStateCode(location: String): String {
    if (Regex("puerto\\s*rico", RegexOption.IGNORE_CASE).containsMatchIn(location)) return "PR"
    return Regex(",\\s*([A-Za-z]{2})\\b").find(location)?.groupValues?.get(1)?.uppercase(Locale.US).orEmpty()
}

/** True when a channel list has Puerto Rico channels. */
fun lineupHasPuertoRico(groupsAndNames: Sequence<String>): Boolean {
    val pr = Regex("(\\bPR\\b|puerto\\s*rico)", RegexOption.IGNORE_CASE)
    return groupsAndNames.any { pr.containsMatchIn(it) }
}

// ── Road shields ──────────────────────────────────────────────────────────────────────────────
// Artwork: OpenStreetMap Americana (CC0 1.0), https://github.com/osm-americana/openstreetmap-americana
// res/drawable/shield_*.xml. Padding boxes (left, right, top, bottom in sign units) follow Americana's
// shield definitions so the number sits inside the sign. Texas, Virginia and Puerto Rico are drawn shapes.

enum class ShieldShape { Rounded, Escutcheon, Rect, GreenSign }

data class RoadShield(
    val kind: String,
    val number: String,
    val drawable: Int?,
    val widthUnits: Float,
    val heightUnits: Float,
    val pad: FloatArray, // left, right, top, bottom
    val textColor: Color,
    val shape: ShieldShape = ShieldShape.Rounded
)

private val FL_TOLL_ROUTES = setOf(
    "91", "112", "408", "414", "417", "429", "451", "453", "528", "538", "568", "570", "589", "618", "821", "836", "874", "878", "924"
)

/** Green guide sign (white text) for county roads and named roads that have no route shield. */
fun greenRoadSign(label: String): RoadShield {
    val text = label.trim().uppercase(Locale.US).take(22)
    return RoadShield("green", text, null, 10f + text.length * 6.2f, 20f, floatArrayOf(4f, 4f, 3f, 3f), Color.White, ShieldShape.GreenSign)
}

/** Shield or green sign for a traffic road label; null only when there's no label at all. */
fun roadSignFor(road: String, stateCode: String): RoadShield? {
    val clean = road.trim()
    if (clean.isBlank() || clean.equals("LOCAL ROADS", ignoreCase = true)) return null
    return parseRoadShield(clean, stateCode) ?: greenRoadSign(clean)
}

fun parseRoadShield(road: String, stateCode: String): RoadShield? {
    val text = road.uppercase(Locale.US).replace(Regex("\\s+"), " ").trim()
    Regex("^I[-\\s]?(\\d{1,3})\\b").find(text)?.let { m ->
        val n = m.groupValues[1]
        val three = n.length >= 3
        return RoadShield("interstate", n, if (three) R.drawable.shield_us_interstate_3 else R.drawable.shield_us_interstate_2,
            if (three) 25f else 20f, 20f, floatArrayOf(4f, 4f, 6f, 5f), Color.White)
    }
    Regex("^US[-\\s]?(\\d{1,3})\\b").find(text)?.let { m ->
        val n = m.groupValues[1]
        val three = n.length >= 3
        return RoadShield("us", n, if (three) R.drawable.shield_badge_3 else R.drawable.shield_badge_2,
            if (three) 25f else 20f, 20f, floatArrayOf(3f, 3f, 4f, 5f), Color.Black)
    }
    val m = Regex("^(SR|FL|GA|TX|SH|VA|PR|STATE ROAD|STATE ROUTE|HWY|CR)[-\\s]?(\\d{1,4})\\b").find(text) ?: return null
    val prefix = m.groupValues[1]
    val n = m.groupValues[2]
    val three = n.length >= 3
    val state = when (prefix) {
        "FL", "GA", "TX", "VA", "PR" -> prefix
        "SH" -> "TX"
        else -> stateCode
    }
    val w = if (three) 25f else 20f
    return when {
        prefix == "CR" -> greenRoadSign("CR $n")
        state == "FL" && n in FL_TOLL_ROUTES ->
            RoadShield("fl-toll", n, R.drawable.shield_us_fl_toll, 20f, 22f, floatArrayOf(2f, 5f, 7.5f, 4.5f), Color.Black)
        state == "FL" -> RoadShield("fl", n, if (three) R.drawable.shield_us_fl_3 else R.drawable.shield_us_fl_2,
            w, 20f, floatArrayOf(2f, 4.5f, 6f, 4f), Color.Black)
        state == "GA" -> RoadShield("ga", n, if (three) R.drawable.shield_us_ga_3 else R.drawable.shield_us_ga_2,
            if (three) 26f else 20f, 20f, floatArrayOf(3f, 4f, 5f, 4f), Color.Black)
        state == "VA" -> RoadShield("va", n, null, w, 20f, floatArrayOf(2f, 2f, 2f, 5f), Color.Black, ShieldShape.Escutcheon)
        else -> RoadShield("state", n, null, w, 20f, floatArrayOf(2f, 2f, 2f, 2f), Color.Black, ShieldShape.Rounded)
    }
}

private val EscutcheonShape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    moveTo(0f, 0f)
    lineTo(w, 0f)
    lineTo(w, h * 0.45f)
    cubicTo(w, h * 0.78f, w * 0.72f, h * 0.95f, w * 0.5f, h)
    cubicTo(w * 0.28f, h * 0.95f, 0f, h * 0.78f, 0f, h * 0.45f)
    close()
}

@Composable
fun RoadShieldBadge(shield: RoadShield, heightDp: Dp = 26.dp) {
    if (shield.shape == ShieldShape.GreenSign) {
        GreenRoadSign(shield.number, heightDp)
        return
    }
    val unit = heightDp / shield.heightUnits
    val width = unit * shield.widthUnits
    val (l, r, t, b) = shield.pad.toList()
    val boxW = unit * (shield.widthUnits - l - r)
    val boxH = unit * (shield.heightUnits - t - b)
    val density = LocalDensity.current
    // Fit the number to the sign's text box (narrow signs with 3+ digits get smaller type).
    val fontSp = with(density) {
        minOf(boxH.toPx() * 0.95f, boxW.toPx() / shield.number.length.coerceAtLeast(1) * 1.7f).toSp()
    }
    Box(Modifier.width(width).height(heightDp)) {
        if (shield.drawable != null) {
            Image(
                painter = painterResource(shield.drawable),
                contentDescription = null,
                contentScale = ContentScale.FillBounds,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val shape = when (shield.shape) {
                ShieldShape.Escutcheon -> EscutcheonShape
                ShieldShape.Rect -> RoundedCornerShape(1.dp)
                else -> RoundedCornerShape(4.dp)
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(shape)
                    .background(Color.White)
                    .border(1.5.dp, Color.Black, shape)
            )
        }
        Box(
            Modifier
                .padding(start = unit * l, end = unit * r, top = unit * t, bottom = unit * b)
                .fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            // No font padding and a line height equal to the type size: otherwise the text is taller
            // than the sign's number box and Android clips the digits (they showed up as ",").
            Text(
                text = shield.number,
                color = shield.textColor,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                softWrap = false,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    fontSize = fontSp,
                    lineHeight = fontSp,
                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
                ),
                modifier = Modifier.wrapContentSize(unbounded = true)
            )
        }
    }
}

@Composable
private fun GreenRoadSign(label: String, heightDp: Dp) {
    val shape = RoundedCornerShape(4.dp)
    Box(
        modifier = Modifier
            .height(heightDp)
            .clip(shape)
            .background(Color(0xFF006B3F))
            .padding(2.dp)
            .border(1.dp, Color.White, RoundedCornerShape(3.dp))
            .padding(horizontal = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                fontSize = 14.sp,
                lineHeight = 14.sp,
                letterSpacing = 0.6.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
            )
        )
    }
}

// ── Slides ────────────────────────────────────────────────────────────────────────────────────

private sealed interface TickerSlideContent {
    data object Intro : TickerSlideContent
    data class News(val headline: NewsHeadline) : TickerSlideContent
    data class WeatherCurrent(val weather: WeatherInfo) : TickerSlideContent
    data class WeatherForecast(val days: List<ForecastDay>) : TickerSlideContent
    data class Traffic(val incident: TrafficIncident, val shield: RoadShield?) : TickerSlideContent
    data class Game(val game: SportsGame, val section: String) : TickerSlideContent
    data class LeagueIntro(val title: String, val accent: Color, val liveCount: Int) : TickerSlideContent
}

private data class TickerSlide(
    val category: String,
    val sub: String,
    val accent: Color,
    val pos: Int,
    val count: Int,
    val durationMs: Long,
    val content: TickerSlideContent
)

/** Sports in broadcast order; anything not listed follows in the order the feed returns it. */
private val LEAGUE_DISPLAY_ORDER = listOf(
    "NFL", "NCAAF", "NBA", "NCAAB", "NHL", "MLB", "WNBA", "F1", "MLS", "EPL", "UCL", "LIGA MX"
)

private fun leagueFullTitle(league: String): String = when (league.uppercase(Locale.US)) {
    "NFL" -> "NFL FOOTBALL"
    "NCAAF" -> "COLLEGE FOOTBALL"
    "NBA" -> "NBA BASKETBALL"
    "NCAAB" -> "COLLEGE BASKETBALL"
    "NHL" -> "NHL HOCKEY"
    "MLB" -> "MLB BASEBALL"
    "WNBA" -> "WNBA BASKETBALL"
    "F1" -> "FORMULA 1"
    "MLS" -> "MLS SOCCER"
    "EPL" -> "PREMIER LEAGUE"
    "UCL" -> "UEFA CHAMPIONS LEAGUE"
    "LIGA MX" -> "LIGA MX"
    else -> league.uppercase(Locale.US)
}

private fun leagueLabel(league: String): String = when (league.uppercase(Locale.US)) {
    "EPL" -> "PREMIER LEAGUE"
    "UCL" -> "CHAMPIONS LEAGUE"
    "F1" -> "FORMULA 1"
    else -> league.uppercase(Locale.US)
}

private fun categoryAccentColor(category: String): Color = when (category.uppercase(Locale.US)) {
    "GLZ TV" -> DtvChrome.ElectricBlue
    "WEATHER" -> Color(0xFF38BDF8)
    "TRAFFIC" -> Color(0xFFF59E0B)
    "NEWS" -> Color(0xFFE11D48)
    "NFL" -> Color(0xFF16A34A)
    "NCAAF" -> Color(0xFF1F7A4C)
    "NBA" -> Color(0xFFE06D22)
    "NCAAB" -> Color(0xFFD97706)
    "NHL" -> Color(0xFF2E86DE)
    "MLB" -> Color(0xFFC82838)
    "WNBA" -> Color(0xFFF97316)
    "F1" -> Color(0xFFE10600)
    "MLS" -> Color(0xFF5B6CFF)
    "EPL" -> Color(0xFF7C3AED)
    "UCL" -> Color(0xFF1D4ED8)
    "LIGA MX" -> Color(0xFF0F9D58)
    else -> DtvChrome.ElectricBlue
}

private fun compactWeatherGlyph(code: Int): String = when (code) {
    0 -> "☀"
    1, 2 -> "⛅"
    3 -> "☁"
    45, 48 -> "🌫"
    51, 53, 55, 61, 63, 65, 80, 81, 82 -> "🌧"
    71, 73, 75, 77, 85, 86 -> "❄"
    95, 96, 99 -> "⛈"
    else -> "☁"
}

private fun weatherConditionLabel(code: Int): String = when (code) {
    0 -> "Clear"
    1 -> "Mostly Clear"
    2 -> "Partly Cloudy"
    3 -> "Overcast"
    45, 48 -> "Fog"
    51, 53, 55 -> "Drizzle"
    61, 63, 65 -> "Rain"
    71, 73, 75, 77 -> "Snow"
    80, 81, 82 -> "Showers"
    85, 86 -> "Snow Showers"
    95, 96, 99 -> "Thunderstorms"
    else -> "Cloudy"
}

private fun shortDayLabel(rawDate: String): String {
    val trimmed = rawDate.trim()
    if (trimmed.length <= 3) return trimmed.uppercase(Locale.US)
    return runCatching {
        val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(trimmed)
        SimpleDateFormat("EEE", Locale.US).format(parsed!!).uppercase(Locale.US)
    }.getOrDefault(trimmed.take(3).uppercase(Locale.US))
}

private fun isSameLocalDay(timeMillis: Long, nowMillis: Long): Boolean {
    if (timeMillis <= 0L) return false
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

private fun gameSection(game: SportsGame, nowMillis: Long): String = when {
    game.isLive -> "LIVE"
    game.isFinal -> "FINAL"
    game.startTimeMillis == 0L || isSameLocalDay(game.startTimeMillis, nowMillis) -> "TODAY"
    else -> "UPCOMING"
}

/**
 * One loop, in broadcast order: Intro → News (Local 4, National 4, Puerto Rico 3) → Weather (current 6s,
 * 5-day 7s) → Traffic (with road shields) → Sports (NFL, NCAAF, NBA, NCAAB, NHL, MLB, WNBA, F1, soccer).
 * Long sections rotate by [cycle], so each loop shows the next items.
 */
private fun buildTickerSlides(
    games: List<SportsGame>,
    weather: WeatherInfo?,
    trafficIncidents: List<TrafficIncident>,
    headlines: List<NewsHeadline>,
    options: TickerDisplayOptions,
    context: TickerContext,
    cycle: Int,
    nowMillis: Long
): List<TickerSlide> = buildList {
    // Intro has no category tag: the content is just "GLZ TV  LIVE".
    add(TickerSlide("", "", categoryAccentColor("GLZ TV"), 0, 0, 4_000L, TickerSlideContent.Intro))

    if (options.showNews) {
        val sections = buildList {
            add(Triple("local", "LOCAL", LOCAL_HEADLINES_PER_PASS))
            add(Triple("national", "NATIONAL", NATIONAL_HEADLINES_PER_PASS))
            if (context.includePuertoRico) add(Triple("pr", "PUERTO RICO", PR_HEADLINES_PER_PASS))
        }
        for ((scope, sub, perPass) in sections) {
            val items = headlines.filter { it.scope == scope }.rotatingWindow(cycle, perPass)
            items.forEachIndexed { i, h ->
                add(TickerSlide("NEWS", sub, categoryAccentColor("NEWS"), i + 1, items.size, 7_000L, TickerSlideContent.News(h)))
            }
        }
    }

    if (options.showWeather && weather != null) {
        add(TickerSlide("WEATHER", "CURRENT CONDITIONS", categoryAccentColor("WEATHER"), 0, 0, 6_000L, TickerSlideContent.WeatherCurrent(weather)))
        val days = if (weather.forecast.size >= 6) weather.forecast.drop(1).take(5) else weather.forecast.take(5)
        if (days.isNotEmpty()) {
            add(TickerSlide("WEATHER", "5-DAY OUTLOOK", categoryAccentColor("WEATHER"), 0, 0, 7_000L, TickerSlideContent.WeatherForecast(days)))
        }
    }

    if (options.showTraffic && trafficIncidents.isNotEmpty()) {
        val sub = if (options.showLocation) {
            weather?.location?.substringBefore(",")?.trim()?.takeIf { it.isNotBlank() }?.let { "NEAR ${it.uppercase(Locale.US)}" } ?: "LOCAL ROADS"
        } else "LOCAL ROADS"
        // Highway travel times first ([TRAFFIC | TRAVEL TIMES]), then incidents ([TRAFFIC | NEAR …])
        val (travel, incidents) = trafficIncidents.partition { it.isTravelTime }
        travel.forEachIndexed { i, item ->
            add(TickerSlide("TRAFFIC", "TRAVEL TIMES", categoryAccentColor("TRAFFIC"), i + 1, travel.size, 6_000L,
                TickerSlideContent.Traffic(item, roadSignFor(item.road, context.stateCode))))
        }
        incidents.forEachIndexed { i, incident ->
            add(TickerSlide("TRAFFIC", sub, categoryAccentColor("TRAFFIC"), i + 1, incidents.size, 6_000L,
                TickerSlideContent.Traffic(incident, roadSignFor(incident.road, context.stateCode))))
        }
    }

    if (options.showSports) {
        val upcomingHorizon = nowMillis + 16L * 3600_000L
        val eligible = games.filter { g ->
            g.isLive || g.endedWithinHours(6, nowMillis) ||
                (g.isUpcoming && (g.startTimeMillis == 0L || g.startTimeMillis <= upcomingHorizon))
        }
        val grouped = eligible.groupBy { it.subLeague.ifBlank { it.league }.uppercase(Locale.US) }
        val leagues = LEAGUE_DISPLAY_ORDER.filter { it in grouped } + grouped.keys.filter { it !in LEAGUE_DISPLAY_ORDER }
        for (league in leagues) {
            val leagueGames = grouped[league].orEmpty()
            // League intro card: [SPORTS | NBA] + "NBA BASKETBALL · SCORES & SCHEDULE"
            add(TickerSlide("SPORTS", leagueLabel(league), categoryAccentColor(league), 0, 0, 2_200L,
                TickerSlideContent.LeagueIntro(leagueFullTitle(league), categoryAccentColor(league), leagueGames.count { it.isLive })))
            for (section in listOf("LIVE", "FINAL", "TODAY", "UPCOMING")) {
                val items = leagueGames.filter { gameSection(it, nowMillis) == section }.rotatingWindow(cycle, MAX_GAMES_PER_SECTION)
                items.forEachIndexed { i, g ->
                    add(TickerSlide("SPORTS", leagueLabel(league), categoryAccentColor(league), i + 1, items.size, 4_500L,
                        TickerSlideContent.Game(g, section)))
                }
            }
        }
    }
}

// ── Ticker bar ────────────────────────────────────────────────────────────────────────────────

/** Category tag with a slanted right edge. */
private val TagShape = GenericShape { size, _ ->
    val slant = size.height * 0.32f
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - slant, size.height)
    lineTo(0f, size.height)
    close()
}

@Composable
fun DtvSportsTickerBar(
    games: List<SportsGame>,
    weather: WeatherInfo? = null,
    trafficIncidents: List<TrafficIncident> = emptyList(),
    options: TickerDisplayOptions = TickerDisplayOptions(),
    modifier: Modifier = Modifier,
    headlines: List<NewsHeadline> = emptyList()
) {
    val context = LocalTickerContext.current
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }
    val clockFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val clockText = remember(nowMillis) { clockFmt.format(Date(nowMillis)) }

    var cycle by remember { mutableIntStateOf(0) }
    val slides = remember(games, weather, trafficIncidents, headlines, options, context, nowMillis / 60_000L, cycle) {
        buildTickerSlides(games, weather, trafficIncidents, headlines, options, context, cycle, nowMillis)
    }

    // Not keyed on slides.size: scores refresh every minute and the count changes; the ticker keeps its place.
    var slideIndex by remember { mutableIntStateOf(0) }
    val safeIndex = slideIndex.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
    val currentSlide = slides.getOrNull(safeIndex) ?: return

    // Scroll distance for the current item (0 when it fits), measured after layout. A long item stays up
    // until it has scrolled completely off to the left, under the category tag.
    val scrollBySlide = remember { mutableStateMapOf<Int, Int>() }
    val density = LocalDensity.current
    val velocityPx = with(density) { MARQUEE_VELOCITY.toPx() }
    val scrollPx = scrollBySlide[safeIndex + cycle * 10_000] ?: 0
    val slideDurationMs = if (scrollPx > 0) {
        maxOf(currentSlide.durationMs, marqueeStartDelay(currentSlide) + (scrollPx / velocityPx * 1000f).toLong() + MARQUEE_AFTER_EXIT_MS)
    } else currentSlide.durationMs

    val progress = remember { Animatable(0f) }
    LaunchedEffect(safeIndex, cycle, slides.size, slideDurationMs) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(durationMillis = slideDurationMs.toInt(), easing = LinearEasing))
        if (slides.size <= 1) return@LaunchedEffect
        val next = safeIndex + 1
        if (next >= slides.size) {
            slideIndex = 0
            cycle++
        } else {
            slideIndex = next
        }
    }

    val holidayEnabled = LocalHolidayThemeEnabled.current

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(TICKER_HEIGHT)
            .background(Brush.verticalGradient(listOf(Color(0xF70E1521), Color(0xFA060A11))))
    ) {
        // Top hairline (festive gold when the Holiday Theme is on)
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(if (holidayEnabled) Color(0xFFD4AF37) else Color.White.copy(alpha = 0.08f))
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            // 1. Brand: logo │ clock · weather, with the item's time-left line underneath
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(Brush.verticalGradient(listOf(Color(0xFF111A29), Color(0xFF0A111C))))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.glztv_logo_horizontal),
                        contentDescription = "GLZ TV",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.height(17.dp)
                    )
                    Box(Modifier.width(1.dp).height(16.dp).background(Color.White.copy(alpha = 0.16f)))
                    if (options.showTime) {
                        Text(clockText, color = Color.White, fontSize = 14.sp, fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, maxLines = 1)
                    }
                    if (options.showWeather && weather != null) {
                        Text("${compactWeatherGlyph(weather.weatherCode)} ${weather.temperature}°", color = Color(0xFF8FD3FF),
                            fontSize = 14.sp, fontFamily = BarlowCondensedFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
                // matchParentSize: the line takes the brand block's width instead of stretching the block
                // across the whole bar (fillMaxWidth here pushed the tag and content off screen).
                Box(Modifier.matchParentSize()) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(Color.White.copy(alpha = 0.06f))
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress.value)
                                .fillMaxHeight()
                                .background(currentSlide.accent)
                        )
                    }
                }
            }

            // 2. Category │ Sub-category tag: wipes in on a new section, the sub-category flips on a change
            // Keyed on the category only: within SPORTS the color blends to the new league and just the
            // sub-category slides, instead of the whole tag wiping again.
            val tagAccent by animateColorAsState(currentSlide.accent, tween(450), label = "ticker_tag_accent")
            AnimatedContent(
                targetState = currentSlide.category,
                transitionSpec = {
                    (expandHorizontally(tween(420, easing = FastOutSlowInEasing), expandFrom = Alignment.Start) + fadeIn(tween(200))) togetherWith
                        (shrinkHorizontally(tween(260), shrinkTowards = Alignment.Start) + fadeOut(tween(160)))
                },
                label = "ticker_tag"
            ) { category ->
                if (category.isEmpty()) {
                    Spacer(Modifier.width(0.dp))
                    return@AnimatedContent
                }
                val accent = tagAccent
                Row(
                    modifier = Modifier
                        .fillMaxHeight()
                        .clip(TagShape)
                        .background(Brush.verticalGradient(listOf(accent.copy(alpha = 1f), accent.copy(red = accent.red * 0.82f, green = accent.green * 0.82f, blue = accent.blue * 0.82f))))
                        .padding(start = 12.dp, end = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(category, color = Color.White, fontSize = 15.sp, fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Black, letterSpacing = 1.1.sp, maxLines = 1)
                    val sub = if (currentSlide.category == category) currentSlide.sub else ""
                    if (sub.isNotBlank()) {
                        Box(Modifier.width(1.dp).height(14.dp).background(Color.White.copy(alpha = 0.5f)))
                        // Same category, new sub-category (e.g. LOCAL → NATIONAL): the label flips up.
                        AnimatedContent(
                            targetState = sub,
                            transitionSpec = {
                                (slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(320)) +
                                    expandHorizontally(tween(420), expandFrom = Alignment.Start)) togetherWith
                                    (slideOutVertically(tween(320)) { -it } + fadeOut(tween(240)))
                            },
                            label = "ticker_sub"
                        ) { s ->
                            Text(s, color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontFamily = BarlowCondensedFontFamily,
                                fontWeight = FontWeight.Bold, letterSpacing = 1.sp, maxLines = 1)
                        }
                    }
                }
            }

            // 3. Content: centered; long content pauses, scrolls to the end, then moves on
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                AnimatedContent(
                    targetState = Triple(safeIndex, cycle, currentSlide),
                    transitionSpec = {
                        val sectionChange = targetState.third.category != initialState.third.category
                        if (sectionChange) {
                            (slideInHorizontally(tween(460, easing = FastOutSlowInEasing)) { it / 4 } + fadeIn(tween(360))) togetherWith
                                (slideOutHorizontally(tween(280)) { -it / 6 } + fadeOut(tween(220)))
                        } else {
                            (slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(300))) togetherWith
                                (slideOutVertically(tween(300)) { -it } + fadeOut(tween(220)))
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    label = "ticker_content"
                ) { (index, slideCycle, slide) ->
                    val key = index + slideCycle * 10_000
                    val traffic = slide.content as? TickerSlideContent.Traffic
                    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                        if (traffic != null) TickerTrafficRoad(traffic.incident, traffic.shield)
                        TickerMarqueeArea(
                            key = key,
                            velocityPx = velocityPx,
                            startPadding = if (traffic != null) 0.dp else CONTENT_EDGE_PADDING,
                            alignStart = traffic != null,
                            startDelayMs = marqueeStartDelay(slide),
                            onScrollDistance = { scrollBySlide[key] = it },
                            modifier = Modifier.weight(1f).fillMaxHeight()
                        ) {
                            TickerSlideBody(slide = slide, showLocation = options.showLocation)
                        }
                    }
                }
            }

            // 4. Position within the section
            if (currentSlide.count > 1) {
                Text(
                    text = "${currentSlide.pos}/${currentSlide.count}",
                    color = Color.White.copy(alpha = 0.5f),
                    fontSize = 12.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            }
        }

    }
}

private fun marqueeStartDelay(slide: TickerSlide): Long =
    if (slide.content is TickerSlideContent.Traffic) TRAFFIC_MARQUEE_START_DELAY_MS else MARQUEE_START_DELAY_MS

/**
 * Centers content that fits. Content that doesn't pauses, then scrolls left until it has fully
 * left the area (under the category tag); [onScrollDistance] reports that distance (0 when it fits)
 * so the slide stays up for the whole scroll.
 */
@Composable
private fun TickerMarqueeArea(
    key: Int,
    velocityPx: Float,
    startPadding: Dp,
    alignStart: Boolean,
    startDelayMs: Long,
    onScrollDistance: (Int) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit
) {
    val density = LocalDensity.current
    BoxWithConstraints(modifier.clipToBounds()) {
        val containerPx = constraints.maxWidth
        val startPx = with(density) { startPadding.toPx() }
        val endPx = with(density) { CONTENT_EDGE_PADDING.toPx() }
        var contentPx by remember(key) { mutableIntStateOf(0) }
        val overflows = contentPx > 0 && contentPx + startPx + endPx > containerPx
        val offset = remember(key) { Animatable(0f) }
        LaunchedEffect(key, overflows, contentPx) {
            offset.snapTo(0f)
            if (!overflows) return@LaunchedEffect
            val distance = contentPx + startPx
            delay(startDelayMs)
            offset.animateTo(-distance, tween((distance / velocityPx * 1000f).toInt(), easing = LinearEasing))
        }
        Row(
            modifier = Modifier
                .align(if (overflows || alignStart) Alignment.CenterStart else Alignment.Center)
                .padding(start = startPadding, end = CONTENT_EDGE_PADDING)
                .wrapContentWidth(align = Alignment.Start, unbounded = true)
                .onSizeChanged { size ->
                    contentPx = size.width
                    onScrollDistance(if (size.width + startPx + endPx > containerPx) (size.width + startPx).toInt() else 0)
                }
                .graphicsLayer { translationX = offset.value },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

@Composable
private fun TickerSlideBody(slide: TickerSlide, showLocation: Boolean) {
    when (val content = slide.content) {
        is TickerSlideContent.Intro -> TickerIntro()
        is TickerSlideContent.News -> TickerNewsItem(content.headline)
        is TickerSlideContent.WeatherCurrent -> TickerWeatherCurrentItem(weather = content.weather, showLocation = showLocation)
        is TickerSlideContent.WeatherForecast -> TickerWeatherForecastItem(days = content.days)
        is TickerSlideContent.Traffic -> TickerTrafficData(content.incident, LocalTickerContext.current.stateCode)
        is TickerSlideContent.Game -> {
            TickerSectionPill(content.section)
            TickerGameItem(game = content.game)
        }
        is TickerSlideContent.LeagueIntro -> TickerLeagueIntro(content)
    }
}

@Composable
private fun TickerLeagueIntro(intro: TickerSlideContent.LeagueIntro) {
    Box(Modifier.width(4.dp).height(18.dp).clip(RoundedCornerShape(1.dp)).background(intro.accent))
    Text(intro.title, color = Color.White, fontSize = 17.sp, fontFamily = BarlowCondensedFontFamily,
        fontWeight = FontWeight.Black, letterSpacing = 1.4.sp, maxLines = 1)
    Text("SCORES & SCHEDULE", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, fontFamily = BarlowCondensedFontFamily,
        fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, maxLines = 1)
    if (intro.liveCount > 0) TickerSectionPill("${intro.liveCount} LIVE")
}

@Composable
private fun TickerIntro() {
    val transition = rememberInfiniteTransition(label = "ticker_intro")
    val pulse by transition.animateFloat(
        initialValue = 0.96f,
        targetValue = 1.04f,
        animationSpec = infiniteRepeatable(tween(1_100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "intro_pulse"
    )
    Row(
        modifier = Modifier.graphicsLayer { scaleX = pulse; scaleY = pulse },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.glztv_logo_horizontal),
            contentDescription = "GLZ TV",
            contentScale = ContentScale.Fit,
            modifier = Modifier.height(20.dp)
        )
        TickerSectionPill("LIVE")
    }
}

@Composable
private fun TickerSectionPill(section: String) {
    // LIVE is plain red text, no pill or dot.
    if (section == "LIVE" || section.endsWith(" LIVE")) {
        Text(section, color = Color(0xFFFF3B30), fontSize = 13.sp, fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Black, letterSpacing = 1.2.sp, maxLines = 1)
        return
    }
    val (bg, fg) = when (section) {
        "LIVE" -> Color(0xFFE11D2A) to Color.White
        "FINAL" -> Color.White.copy(alpha = 0.14f) to Color.White
        else -> Color(0xFF00A8E8).copy(alpha = 0.22f) to Color(0xFF8FD3FF)
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(bg)
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(section, color = fg, fontSize = 11.sp, fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Black, letterSpacing = 1.sp, maxLines = 1)
    }
}

@Composable
private fun TickerNewsItem(headline: NewsHeadline) {
    Text(
        text = headline.title,
        color = Color.White,
        fontSize = 15.sp,
        fontFamily = BarlowCondensedFontFamily,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.3.sp,
        maxLines = 1,
        softWrap = false
    )
    if (headline.source.isNotBlank()) {
        Text(
            text = headline.source,
            color = DtvChrome.MutedText,
            fontSize = 12.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** Spelled-out road name next to its shield: I-4 → INTERSTATE 4, SR-528 → STATE ROAD 528. Null for named roads. */
internal fun roadDisplayName(road: String): String? {
    val text = road.uppercase(Locale.US).replace(Regex("\\s+"), " ").trim()
    Regex("^I[-\\s]?(\\d{1,3})\\b").find(text)?.let { return "INTERSTATE ${it.groupValues[1]}" }
    Regex("^US[-\\s]?(\\d{1,3})\\b").find(text)?.let { return "US HIGHWAY ${it.groupValues[1]}" }
    Regex("^CR[-\\s]?(\\d{1,4})\\b").find(text)?.let { return "COUNTY ROAD ${it.groupValues[1]}" }
    Regex("^PR[-\\s]?(\\d{1,4})\\b").find(text)?.let { return "CARRETERA ${it.groupValues[1]}" }
    Regex("^(SR|FL|GA|TX|SH|VA|STATE ROAD|STATE ROUTE|HWY)[-\\s]?(\\d{1,4})\\b").find(text)?.let { return "STATE ROAD ${it.groupValues[2]}" }
    return null
}

private val TrafficIncident.isTravelTime: Boolean get() = kind == "travel" && minutes > 0

/** Fixed left part of a traffic item: [shield │ road name]. It doesn't scroll. */
@Composable
private fun TickerTrafficRoad(incident: TrafficIncident, shield: RoadShield?) {
    Row(
        modifier = Modifier.fillMaxHeight().padding(start = CONTENT_EDGE_PADDING, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (shield != null) RoadShieldBadge(shield)
        // Travel times show the shield alone; the route (A → B) is in the line next to it.
        val name = if (incident.isTravelTime && shield != null) null
            else incident.roadName.ifBlank { null } ?: roadDisplayName(incident.road) ?: if (shield == null) incident.road else null
        if (!name.isNullOrBlank()) {
            Text(name, color = LEAD_SCORE_YELLOW, fontSize = 14.sp, fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp, maxLines = 1, softWrap = false)
        }
        Box(Modifier.width(1.dp).height(16.dp).background(Color.White.copy(alpha = 0.18f)))
    }
}

/** "US-27 → Disney  25 min  +5 min delay", time colored green / amber / red by the delay. */
@Composable
private fun TickerTravelTime(item: TrafficIncident) {
    val color = when {
        item.delayMinutes >= 10 -> Color(0xFFFF3B30)
        item.delayMinutes >= 4 -> Color(0xFFFFB020)
        else -> Color(0xFF34D399)
    }
    Text(item.route.ifBlank { item.summary }, color = Color.White, fontSize = 15.sp, fontFamily = BarlowCondensedFontFamily,
        fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp, maxLines = 1, softWrap = false)
    Text("${item.minutes} MIN", color = color, fontSize = 17.sp, fontFamily = BarlowCondensedFontFamily,
        fontWeight = FontWeight.Black, letterSpacing = 0.8.sp, maxLines = 1)
    Text(if (item.delayMinutes > 0) "+${item.delayMinutes} min delay" else "No delay", color = DtvChrome.MutedText,
        fontSize = 13.sp, fontFamily = BarlowCondensedFontFamily, fontWeight = FontWeight.SemiBold, maxLines = 1)
}

/** Scrolling part of a traffic item: severity + what's happening, where, and the delay. */
@Composable
private fun TickerTrafficData(incident: TrafficIncident, stateCode: String) {
    if (incident.isTravelTime) {
        TickerTravelTime(incident)
        return
    }
    // "MAJOR: Traffic stopped on [I-4] W at [US-27] exit (+12 min) (~13 mph)"
    val (label, color) = when (incident.severity) {
        "MAJOR" -> "MAJOR" to Color(0xFFFF3B30)
        "CLEAR" -> "CLEAR" to Color(0xFF34D399)
        "MINOR" -> "MINOR" to Color(0xFFFCD34D)
        else -> "DELAY" to Color(0xFFFFB020)
    }
    Text("$label:", color = color, fontSize = 14.sp, fontFamily = BarlowCondensedFontFamily,
        fontWeight = FontWeight.Black, letterSpacing = 1.sp, maxLines = 1)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (part in splitRouteMentions(incident.summary)) {
            val shield = if (part.isRoute) parseRoadShield(part.text, stateCode) else null
            if (shield != null) {
                RoadShieldBadge(shield)
            } else if (part.text.isNotBlank()) {
                Text(part.text.trim(), color = Color.White, fontSize = 15.sp, fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp, maxLines = 1, softWrap = false)
            }
        }
    }
}

private data class SummaryPart(val text: String, val isRoute: Boolean)

private val ROUTE_MENTION = Regex("\\b(?:I|US|SR|CR)-\\d{1,4}\\b")

/** Splits "Traffic stopped on I-4 W at US-27 exit" into text and route numbers (drawn as shields). */
private fun splitRouteMentions(text: String): List<SummaryPart> {
    val parts = mutableListOf<SummaryPart>()
    var last = 0
    for (m in ROUTE_MENTION.findAll(text)) {
        if (m.range.first > last) parts += SummaryPart(text.substring(last, m.range.first), false)
        parts += SummaryPart(m.value, true)
        last = m.range.last + 1
    }
    if (last < text.length) parts += SummaryPart(text.substring(last), false)
    return parts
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
