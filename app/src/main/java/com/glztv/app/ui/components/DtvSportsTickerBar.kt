package com.glztv.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.graphics.luminance
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CarCrash
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.Traffic
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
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
import com.glztv.app.model.TickerFlight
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
private const val OVERHEAD_FLIGHTS_PER_PASS = 3
private const val BOARD_FLIGHTS_PER_PASS = 3

/** Long content pauses, then scrolls left at this speed until it has fully passed under the category tag. */
private const val MARQUEE_START_DELAY_MS = 1_400L
/** Traffic waits longer before scrolling, so there's time to read the road first. */
private const val TRAFFIC_MARQUEE_START_DELAY_MS = 2_500L
private const val MARQUEE_AFTER_EXIT_MS = 250L
private val MARQUEE_VELOCITY = 45.dp
private val CONTENT_EDGE_PADDING = 16.dp

/** bluebird: 44 dp (was 40) so sports can use the same type scale as everything else. */
private val TICKER_HEIGHT = 48.dp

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
    val includePuertoRico: Boolean = false,
    val wifiName: String = "",
    val wifiPassword: String = "",
    val siteMessage: String = "",
    val channels: List<com.glztv.app.Channel> = emptyList(),
    val trafficUpdatedAtMs: Long = 0L
)

val LocalTickerContext = staticCompositionLocalOf { TickerContext() }

/** Flight items from GLZ Hub (bluebird); provided once near the top of the app next to [LocalTickerContext]. */
val LocalTickerFlights = compositionLocalOf { emptyList<TickerFlight>() }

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
    val twoLine = label.length >= 8 && label.contains(' ')
    Box(
        modifier = Modifier
            .heightIn(min = heightDp, max = 34.dp)
            .widthIn(max = 84.dp)
            .clip(shape)
            .background(Color(0xFF006B3F))
            .padding(1.5.dp)
            .border(1.dp, Color.White, RoundedCornerShape(3.dp))
            .padding(horizontal = 5.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = if (twoLine) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                fontSize = if (twoLine) 10.sp else 11.sp,
                lineHeight = if (twoLine) 10.5.sp else 11.5.sp,
                letterSpacing = 0.3.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
            )
        )
    }
}

// ── Slides ────────────────────────────────────────────────────────────────────────────────────

/** Third tag level: a label (news source, game state, day, town) or a road shield. */
private sealed interface TagThird {
    data class Label(val text: String, val color: Color = Color.White) : TagThird
    data class Shield(val shield: RoadShield) : TagThird
}

private sealed interface TickerSlideContent {
    data object Intro : TickerSlideContent
    data class News(val headline: NewsHeadline) : TickerSlideContent
    data class WeatherNow(val weather: WeatherInfo) : TickerSlideContent
    data class WeatherDay(val day: ForecastDay) : TickerSlideContent
    data class Traffic(val incident: TrafficIncident) : TickerSlideContent
    data class Game(val game: SportsGame) : TickerSlideContent
    data class Flight(val flight: TickerFlight) : TickerSlideContent
    data class Notice(val kind: String, val primary: String, val secondary: String = "") : TickerSlideContent
}

private data class TagFourth(val label: String, val icon: String, val color: Color)

/**
 * One ticker item: [CATEGORY | SUB | THIRD | FOURTH] data. When the category changes it gets a centered intro
 * ([categoryIntro] + [categoryIntroDetail]) that slides left into the tag; a new sub-category gets a
 * quick centered intro ([subIntro]) that slides in after it; then the third/fourth levels and the data appear.
 */
private data class TickerSlide(
    val category: String,
    val sub: String,
    val third: TagThird?,
    val accent: Color,
    val durationMs: Long,
    val content: TickerSlideContent,
    val categoryIntroDetail: String = "",
    val subIntro: String = sub,
    val fourth: TagFourth? = null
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
    "FLIGHTS" -> Color(0xFF14B8A6)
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
    val showNews: Boolean = true,
    val showFlights: Boolean = true
)

private fun gameSection(game: SportsGame, nowMillis: Long): String = when {
    game.isLive -> "LIVE"
    game.isFinal -> "FINAL"
    game.startTimeMillis == 0L || isSameLocalDay(game.startTimeMillis, nowMillis) -> "TODAY"
    else -> "UPCOMING"
}

/**
 * One loop, in broadcast order: Intro → News (Local 4, National 4, Puerto Rico 3) → Weather (now, then
 * a slide per forecast day) → Traffic (travel times, then incidents by area) → Sports (by league).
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
    nowMillis: Long,
    flights: List<TickerFlight> = emptyList()
): List<TickerSlide> = buildList {
    // Intro has no tag: the content is just "GLZ TV  LIVE".
    val rawSlides = buildList {
        add(TickerSlide("", "", null, categoryAccentColor("GLZ TV"), SLIDE_MS, TickerSlideContent.Intro))
        val wifiName = context.wifiName.trim()
        val wifiPass = context.wifiPassword.trim()
        val siteMsg = context.siteMessage.trim()
        if (wifiName.isNotEmpty()) {
            add(TickerSlide("INFO", "WI-FI", null, Color(0xFF0EA5E9), SLIDE_MS,
                TickerSlideContent.Notice("wifi", wifiName, wifiPass)))
        }
        if (siteMsg.isNotEmpty() && siteMsg != "Live TV, Movies, Sports & Radio.") {
            add(TickerSlide("INFO", "NOTICE", null, Color(0xFF0EA5E9), SLIDE_MS,
                TickerSlideContent.Notice("message", siteMsg)))
        }
        val city = weather?.location?.substringBefore(",")?.trim()?.uppercase(Locale.US)?.takeIf { options.showLocation && it.isNotBlank() }

        if (options.showNews) {
            val sections = buildList {
                add(Triple("local", "LOCAL", LOCAL_HEADLINES_PER_PASS))
                add(Triple("national", "NATIONAL", NATIONAL_HEADLINES_PER_PASS))
                if (context.includePuertoRico) add(Triple("pr", "PUERTO RICO", PR_HEADLINES_PER_PASS))
            }
            val breakingRegex = Regex("\\b(breaking|urgent|alert|warning|evacuat|tornado|hurricane|amber alert|silver alert|emergency)\\b", RegexOption.IGNORE_CASE)
            for ((scope, sub, perPass) in sections) {
                headlines.filter { it.scope == scope }.rotatingWindow(cycle, perPass).forEach { h ->
                    val isBreaking = breakingRegex.containsMatchIn(h.title)
                    add(TickerSlide("NEWS", sub, if (isBreaking) TagThird.Label("BREAKING", LIVE_RED) else null,
                        categoryAccentColor("NEWS"), if (isBreaking) 5_000L else SLIDE_MS, TickerSlideContent.News(h),
                        subIntro = if (sub == "PUERTO RICO") "PUERTO RICO" else "$sub NEWS"))
                }
            }
        }

        if (options.showWeather && weather != null) {
            val accent = categoryAccentColor("WEATHER")
            val hasWxAlert = weather.alerts.isNotEmpty() || weather.weatherCode in listOf(95, 96, 99) || weather.windSpeedMph >= 35
            val wxFourth = if (hasWxAlert) TagFourth("ALERT", "warning", Color(0xFFDC2626)) else null
            add(TickerSlide("WEATHER", "NOW", city?.let { TagThird.Label(it) }, accent,
                if (hasWxAlert) 5_000L else SLIDE_MS, TickerSlideContent.WeatherNow(weather),
                categoryIntroDetail = city.orEmpty(), subIntro = "CURRENT CONDITIONS", fourth = wxFourth))
            val days = if (weather.forecast.size >= 6) weather.forecast.drop(1).take(5) else weather.forecast.take(5)
            days.forEach { day ->
                add(TickerSlide("WEATHER", "5-DAY", TagThird.Label(fullDayLabel(day.date)), accent, 3_500L,
                    TickerSlideContent.WeatherDay(day), subIntro = "5-DAY FORECAST"))
            }
        }

        val trafficFresh = !(context.trafficUpdatedAtMs > 0L && nowMillis - context.trafficUpdatedAtMs > 30L * 60_000L)
        if (options.showTraffic && trafficFresh && trafficIncidents.isNotEmpty()) {
            val accent = categoryAccentColor("TRAFFIC")
            val near = city?.let { "NEAR $it" } ?: "LOCAL ROADS"
            val (travel, incidents) = trafficIncidents.partition { it.isTravelTime }
            travel.forEach { item ->
                val tFourth = when {
                    item.delayMinutes >= 10 -> TagFourth("HEAVY", "traffic", Color(0xFFDC2626))
                    item.delayMinutes >= 4 -> TagFourth("DELAY", "warning", Color(0xFFD97706))
                    else -> null
                }
                add(TickerSlide("TRAFFIC", "TRAVEL TIMES", trafficThird(item, context.stateCode), accent,
                    if (item.delayMinutes >= 10) 5_000L else SLIDE_MS,
                    TickerSlideContent.Traffic(item), categoryIntroDetail = near, fourth = tFourth))
            }
            incidents.forEach { incident ->
                val area = incident.area.trim().uppercase(Locale.US).ifBlank { city ?: "LOCAL ROADS" }
                val hay = "${incident.event} ${incident.summary}"
                val iFourth = when {
                    incident.severity == "CLEAR" -> null
                    Regex("\\b(crash|accident|collision|wreck)\\b", RegexOption.IGNORE_CASE).containsMatchIn(hay) ->
                        TagFourth("CRASH", "crash", Color(0xFFDC2626))
                    Regex("\\b(closed|closure|roadwork|construction)\\b", RegexOption.IGNORE_CASE).containsMatchIn(hay) ->
                        TagFourth("CLOSED", "closed", Color(0xFFDC2626))
                    incident.severity == "MAJOR" -> TagFourth("MAJOR", "warning", Color(0xFFDC2626))
                    incident.severity == "MODERATE" -> TagFourth("HEAVY", "traffic", Color(0xFFD97706))
                    else -> TagFourth("MINOR", "warning", Color(0xFF475569))
                }
                val dur = when {
                    incident.severity == "CLEAR" || incident.severity == "MINOR" -> 3_500L
                    iFourth?.color == Color(0xFFDC2626) -> 5_000L
                    else -> SLIDE_MS
                }
                add(TickerSlide("TRAFFIC", if (incident.severity == "CLEAR") city ?: "LOCAL ROADS" else area,
                    if (incident.severity == "CLEAR") null else trafficThird(incident, context.stateCode, area),
                    accent, dur, TickerSlideContent.Traffic(incident), categoryIntroDetail = near, fourth = iFourth))
            }
        }

        if (options.showFlights && flights.isNotEmpty()) {
            val accent = categoryAccentColor("FLIGHTS")
            val near = city?.let { "NEAR $it" }.orEmpty()
            flights.filter { it.kind == "overhead" }.rotatingWindow(cycle, OVERHEAD_FLIGHTS_PER_PASS).forEach { f ->
                val where = listOf(if (f.distanceMi > 0) "${f.distanceMi} MI" else "", f.bearing).filter { it.isNotBlank() }.joinToString(" ")
                val fFourth = if (f.emergency) TagFourth("ALERT", "warning", Color(0xFFDC2626)) else null
                add(TickerSlide("FLIGHTS", "OVERHEAD", where.takeIf { it.isNotBlank() }?.let { TagThird.Label(it) },
                    accent, if (f.emergency) 5_000L else SLIDE_MS, TickerSlideContent.Flight(f),
                    categoryIntroDetail = near, subIntro = "OVERHEAD NOW", fourth = fFourth))
            }
            for (kind in listOf("departure", "arrival")) {
                flights.filter { it.kind == kind }.rotatingWindow(cycle, BOARD_FLIGHTS_PER_PASS).forEach { f ->
                    val sub = "${f.airport} ${if (kind == "departure") "DEPARTURES" else "ARRIVALS"}".trim()
                    val isAlert = f.status == "GROUND STOP" || f.status == "CLOSED"
                    val fFourth = if (isAlert) TagFourth("ALERT", "warning", Color(0xFFDC2626)) else null
                    add(TickerSlide("FLIGHTS", sub, f.time.takeIf { it.isNotBlank() }?.let { TagThird.Label(it) },
                        accent, if (isAlert) 5_000L else SLIDE_MS, TickerSlideContent.Flight(f),
                        categoryIntroDetail = near, subIntro = sub, fourth = fFourth))
                }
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
                for (section in listOf("LIVE", "FINAL", "TODAY", "UPCOMING")) {
                    leagueGames.filter { gameSection(it, nowMillis) == section }.rotatingWindow(cycle, MAX_GAMES_PER_SECTION).forEach { g ->
                        add(TickerSlide("SPORTS", leagueLabel(league),
                            TagThird.Label(section, if (section == "LIVE") LIVE_RED else Color.White),
                            categoryAccentColor(league), if (section == "LIVE") 5_000L else SLIDE_MS, TickerSlideContent.Game(g),
                            categoryIntroDetail = "SCORES & SCHEDULE", subIntro = leagueFullTitle(league)))
                    }
                }
            }
        }
    }
    val urgent = rawSlides.filter { s ->
        s.content !is TickerSlideContent.Intro && s.content !is TickerSlideContent.Notice && (
            (s.content is TickerSlideContent.News && (s.third as? TagThird.Label)?.text == "BREAKING") ||
            (s.content is TickerSlideContent.WeatherNow && s.fourth?.label == "ALERT") ||
            (s.content is TickerSlideContent.Flight && (s.content.flight.emergency || s.content.flight.status == "GROUND STOP" || s.content.flight.status == "CLOSED"))
        )
    }.take(2)
    if (urgent.isEmpty()) {
        addAll(rawSlides)
    } else {
        val insertAt = rawSlides.indexOfFirst { it.content !is TickerSlideContent.Intro && it.content !is TickerSlideContent.Notice }.coerceAtLeast(1)
        addAll(rawSlides.subList(0, insertAt))
        addAll(urgent)
        addAll(rawSlides.subList(insertAt, rawSlides.size))
    }
}

private val LIVE_RED = Color(0xFFFF3B30)

private fun trafficThird(item: TrafficIncident, stateCode: String, subLabel: String = ""): TagThird? {
    val shield = roadSignFor(item.road, stateCode)
    if (shield != null) {
        if (shield.kind == "green" && subLabel.isNotBlank() && shield.number.equals(subLabel.trim(), ignoreCase = true)) {
            return null
        }
        return TagThird.Shield(shield)
    }
    val raw = item.road.takeIf { it.isNotBlank() && it != "LOCAL ROADS" } ?: return null
    if (subLabel.isNotBlank() && raw.trim().equals(subLabel.trim(), ignoreCase = true)) return null
    return TagThird.Label(raw)
}

private fun fullDayLabel(rawDate: String): String = runCatching {
    val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(rawDate) ?: return@runCatching rawDate.uppercase(Locale.US)
    SimpleDateFormat("EEEE", Locale.US).format(date).uppercase(Locale.US)
}.getOrDefault(rawDate.uppercase(Locale.US))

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

private enum class TickerStage { CategoryIntro, SubIntro, Data }

/** What the content area shows: an intro card or an item's data. */
private data class TickerContentState(val stage: TickerStage, val key: Int, val slide: TickerSlide)

private const val CATEGORY_INTRO_MS = 1_600L
/** Every ticker item stays up this long. */
private const val SLIDE_MS = 4_000L
private const val SUB_INTRO_MS = 1_000L

/** Ease-out used for every slide: quick start, soft landing. */
private val TickerEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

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
    val flights = LocalTickerFlights.current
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
    val slides = remember(games, weather, trafficIncidents, headlines, flights, options, context, nowMillis / 60_000L, cycle) {
        buildTickerSlides(games, weather, trafficIncidents, headlines, options, context, cycle, nowMillis, flights)
    }
    val latestSlides by rememberUpdatedState(slides)

    // Not keyed on slides.size: scores refresh every minute and the count changes; the ticker keeps its place.
    var slideIndex by remember { mutableIntStateOf(0) }
    val safeIndex = slideIndex.coerceIn(0, (slides.size - 1).coerceAtLeast(0))
    val currentSlide = slides.getOrNull(safeIndex) ?: return

    // How many 4 s pages each item needs (a long headline is split across 2–3 pages), set when it's laid out.
    val pagesByKey = remember { mutableStateMapOf<Int, Int>() }

    // What the tag shows right now. The choreography below fills it level by level.
    var tagCategory by remember { mutableStateOf("") }
    var tagSub by remember { mutableStateOf("") }
    var tagThird by remember { mutableStateOf<TagThird?>(null) }
    var tagFourth by remember { mutableStateOf<TagFourth?>(null) }
    var content by remember { mutableStateOf(TickerContentState(TickerStage.Data, -1, currentSlide)) }


    LaunchedEffect(safeIndex, cycle) {
        val slide = latestSlides.getOrNull(safeIndex) ?: return@LaunchedEffect
        val key = safeIndex + cycle * 10_000
        if (slide.category.isEmpty()) {
            tagCategory = ""; tagSub = ""; tagThird = null; tagFourth = null
        } else {
            val categoryChanged = slide.category != tagCategory
            val subChanged = categoryChanged || slide.sub != tagSub
            if (categoryChanged) {
                // 1. Category intro, centered; then it slides left into the tag.
                tagFourth = null; tagThird = null; tagSub = ""; tagCategory = ""
                content = TickerContentState(TickerStage.CategoryIntro, key, slide)
                delay(CATEGORY_INTRO_MS)
                tagCategory = slide.category
            }
            if (subChanged && slide.sub.isNotBlank()) {
                // 2. Sub-category intro, centered; then it slides left to join the category.
                tagFourth = null; tagThird = null; tagSub = ""
                content = TickerContentState(TickerStage.SubIntro, key, slide)
                delay(SUB_INTRO_MS)
                tagSub = slide.sub
            }
            // 3. Third & fourth levels (alert / day / road shield) with the data.
            tagThird = slide.third
            tagFourth = slide.fourth
        }
        content = TickerContentState(TickerStage.Data, key, slide)

        // Every item (and each page of a long headline) stays up 4 s; no scrolling.
        delay(250)
        val pages = (pagesByKey[key] ?: 1).coerceIn(1, MAX_NEWS_PAGES)
        delay(slide.durationMs * pages - 250)
        val count = latestSlides.size
        if (count <= 1) return@LaunchedEffect
        if (safeIndex + 1 >= count) {
            slideIndex = 0
            cycle++
        } else {
            slideIndex = safeIndex + 1
        }
    }

    val holidayEnabled = LocalHolidayThemeEnabled.current
    val accent by animateColorAsState(currentSlide.accent, tween(500, easing = TickerEase), label = "ticker_accent")

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(TICKER_HEIGHT)
            .background(Brush.verticalGradient(listOf(Color(0xF70E1521), Color(0xFA060A11))))
    ) {
        val thirdShield = (tagThird as? TagThird.Shield)?.shield
        val hasRoadShield = thirdShield != null && thirdShield.kind != "green"
        val isCompactTv = maxWidth < 960.dp
        val maxRibbonWidth = maxWidth * if (hasRoadShield) 0.48f else 0.42f
        // Top hairline (festive gold when the Holiday Theme is on)
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(if (holidayEnabled) Color(0xFFD4AF37) else Color.White.copy(alpha = 0.08f))
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            // 1. Brand: logo │ clock · weather
            Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(Brush.verticalGradient(listOf(Color(0xFF111A29), Color(0xFF0A111C))))
                    .padding(horizontal = if (isCompactTv) 9.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (isCompactTv) 7.dp else 9.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.glztv_logo_horizontal),
                    contentDescription = "GLZ TV",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(if (isCompactTv) 15.dp else 18.dp)
                )
                Box(Modifier.width(1.dp).height(16.dp).background(Color.White.copy(alpha = 0.16f)))
                if (options.showTime) {
                    Text(clockText, color = Color.White, fontSize = if (isCompactTv) 15.sp else 17.sp, fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp, maxLines = 1)
                }
                if (options.showWeather && weather != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DtvWeatherIcon(weatherCode = weather.weatherCode, size = if (isCompactTv) 16.dp else 18.dp)
                        Text("${weather.temperature}°", color = Color(0xFF8FD3FF),
                            fontSize = if (isCompactTv) 15.sp else 17.sp, fontFamily = BarlowCondensedFontFamily, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }

            // 2. Tag: [CATEGORY][SUB][THIRD][FOURTH] — capped at 42% (48% with Road Shield)
            TickerTag(
                category = tagCategory,
                sub = tagSub,
                third = tagThird,
                fourth = tagFourth,
                accent = accent,
                modifier = if (hasRoadShield) Modifier else Modifier.widthIn(max = maxRibbonWidth)
            )

            // 3. Content: intro cards, then the item's data
            Box(Modifier.weight(1f).fillMaxHeight()) {
                AnimatedContent(
                    targetState = content,
                    contentKey = { "${it.stage}:${it.key}" },
                    transitionSpec = {
                        val fromIntro = initialState.stage != TickerStage.Data
                        val toIntro = targetState.stage != TickerStage.Data
                        val inSpec = tween<IntOffset>(480, easing = TickerEase)
                        val outSpec = tween<IntOffset>(400, easing = TickerEase)
                        when {
                            // An intro slides out to the left, into the tag; the next thing slides up.
                            fromIntro -> (slideInVertically(inSpec) { it } + fadeIn(tween(360))) togetherWith
                                (slideOutHorizontally(outSpec) { -it / 2 } + fadeOut(tween(300)))
                            // A new intro comes in from the right.
                            toIntro -> (slideInHorizontally(inSpec) { it / 3 } + fadeIn(tween(360))) togetherWith
                                (slideOutVertically(outSpec) { -it } + fadeOut(tween(300)))
                            // Next item: slides up, the old one slides up and out.
                            else -> (slideInVertically(inSpec) { it } + fadeIn(tween(360))) togetherWith
                                (slideOutVertically(outSpec) { -it } + fadeOut(tween(300)))
                        }
                    },
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.fillMaxSize().clipToBounds(),
                    label = "ticker_content"
                ) { state ->
                    when (state.stage) {
                        TickerStage.CategoryIntro -> TickerCategoryIntro(state.slide)
                        TickerStage.SubIntro -> TickerSubIntro(state.slide)
                        TickerStage.Data -> Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = CONTENT_EDGE_PADDING).clipToBounds(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
                        ) {
                            TickerSlideBody(slide = state.slide, key = state.key, onPages = { pagesByKey[state.key] = it })
                        }
                    }
                }
            }
        }
    }
}

/**
 * Follow-on tag level: slanted on both sides so it tucks under the level before it (drawn with an
 * offset of [TAG_SLANT] to the left), like one continuous chevron strip.
 */
private val TagLevelShape = GenericShape { size, _ ->
    val slant = size.height * 0.32f
    moveTo(slant, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - slant, size.height)
    lineTo(0f, size.height)
    close()
}

private val TAG_SLANT = 13.dp

private fun Color.shade(factor: Float): Color = copy(red = red * factor, green = green * factor, blue = blue * factor)

/** The accent gradient every tag level uses, a step darker per level. */
private fun tagBrush(accent: Color, level: Int): Brush {
    val base = accent.shade(when (level) { 0 -> 1f; 1 -> 0.78f; else -> 0.6f })
    return Brush.verticalGradient(listOf(base, base.shade(0.82f)))
}

/** One tag level: same font, weight and spacing as the category, on its own shade of the accent. */
@Composable
private fun TagChip(level: Int, accent: Color, customColor: Color? = null, content: @Composable () -> Unit) {
    val bgBrush = if (customColor != null) {
        Brush.verticalGradient(listOf(customColor, customColor.shade(0.82f)))
    } else {
        tagBrush(accent, level)
    }
    Box(
        Modifier
            .fillMaxHeight()
            .clip(if (level == 0) TagShape else TagLevelShape)
            .background(bgBrush)
            .padding(start = if (level == 0) 9.dp else 15.dp, end = 10.dp),
        contentAlignment = Alignment.Center
    ) { content() }
}

@Composable
private fun TagText(text: String, color: Color = Color.White, allowTwoLines: Boolean = false, compact: Boolean = false) {
    val twoLine = allowTwoLines && text.length >= 8 && text.contains(' ')
    val baseSize = when {
        twoLine && compact -> 11.sp
        twoLine -> 12.sp
        compact && text.length >= 7 -> 11.5.sp
        else -> 14.sp
    }
    Text(
        text = text,
        color = color,
        fontSize = baseSize,
        lineHeight = if (twoLine) 11.5.sp else 15.sp,
        fontFamily = BarlowCondensedFontFamily,
        fontWeight = FontWeight.Black,
        letterSpacing = if (twoLine || compact) 0.4.sp else 0.8.sp,
        textAlign = TextAlign.Center,
        maxLines = if (twoLine) 2 else 1,
        overflow = TextOverflow.Ellipsis,
        modifier = if (twoLine) Modifier.widthIn(max = 98.dp) else Modifier
    )
}

/**
 * One level of the tag. It opens to the right when it gets a value and closes when it's cleared; a new
 * value while it's open slides up in place. Levels after the first sit [TAG_SLANT] further left per
 * visible level so their slanted edge meets the one before without overlapping earlier levels.
 */
@Composable
private fun <T : Any> TagLevelSlot(
    level: Int,
    value: T?,
    accent: Color,
    visualIndex: Int = level,
    customColor: ((T) -> Color?)? = null,
    content: @Composable (T) -> Unit
) {
    // Keeps the last value so the level can close smoothly after it's cleared.
    val last = remember { arrayOfNulls<Any>(1) }
    if (value != null) last[0] = value
    @Suppress("UNCHECKED_CAST") val shown = last[0] as T?
    AnimatedVisibility(
        visible = value != null,
        modifier = if (visualIndex > 0) Modifier.offset(x = -TAG_SLANT * visualIndex) else Modifier,
        enter = expandHorizontally(tween(480, easing = TickerEase), expandFrom = Alignment.Start) + fadeIn(tween(320)),
        exit = shrinkHorizontally(tween(360, easing = TickerEase), shrinkTowards = Alignment.Start) + fadeOut(tween(220))
    ) {
        val current = shown ?: return@AnimatedVisibility
        TagChip(level, accent, customColor?.invoke(current)) {
            AnimatedContent(
                targetState = current,
                transitionSpec = {
                    (slideInVertically(tween(420, easing = TickerEase)) { it } + fadeIn(tween(300))) togetherWith
                        (slideOutVertically(tween(340, easing = TickerEase)) { -it } + fadeOut(tween(220)))
                },
                contentAlignment = Alignment.Center,
                label = "ticker_tag_level_$level"
            ) { v -> content(v) }
        }
    }
}

/** [CATEGORY][SUB][THIRD][FOURTH]: one chevron strip in the accent color, darker per level. */
@Composable
private fun TickerTag(
    category: String,
    sub: String,
    third: TagThird?,
    fourth: TagFourth?,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val slot1 = if (category.isNotEmpty()) 1 else 0
    val slot2 = slot1 + (if (sub.isNotEmpty()) 1 else 0)
    val slot3 = slot2 + (if (third != null) 1 else 0)
    val hasMoreAfterSub = third != null || fourth != null
    Row(modifier.fillMaxHeight().clipToBounds(), verticalAlignment = Alignment.CenterVertically) {
        TagLevelSlot(0, category.ifEmpty { null }, accent, visualIndex = 0) { TagText(it) }
        TagLevelSlot(1, sub.ifEmpty { null }, accent, visualIndex = slot1) { TagText(it, allowTwoLines = true, compact = hasMoreAfterSub) }
        TagLevelSlot(2, third, accent, visualIndex = slot2) { t ->
            when (t) {
                is TagThird.Shield -> RoadShieldBadge(t.shield, heightDp = 21.dp)
                is TagThird.Label -> if (t.color == LIVE_RED) {
                    // bluebird: white "LIVE" with a red dot (red text on the green tag was hard to read).
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFF5A4E)))
                        TagText(t.text)
                    }
                } else {
                    TagText(t.text, t.color, allowTwoLines = true, compact = fourth != null)
                }
            }
        }
        TagLevelSlot(3, fourth, accent, visualIndex = slot3, customColor = { it.color }) { f ->
            val icon = when (f.icon) {
                "crash" -> Icons.Filled.CarCrash
                "traffic" -> Icons.Filled.Traffic
                "closed" -> Icons.Filled.Block
                else -> Icons.Filled.Warning
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                TagText(f.label, compact = true)
            }
        }
    }
}

/** Centered category intro: "TRAFFIC  NEAR HAINES CITY". */
@Composable
private fun TickerCategoryIntro(slide: TickerSlide) {
    Row(
        modifier = Modifier.fillMaxSize(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Box(Modifier.width(4.dp).height(20.dp).clip(RoundedCornerShape(1.dp)).background(slide.accent))
        Spacer(Modifier.width(10.dp))
        Text(slide.category, color = Color.White, fontSize = 20.sp, fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Black, letterSpacing = 2.sp, maxLines = 1)
        if (slide.categoryIntroDetail.isNotBlank()) {
            Spacer(Modifier.width(12.dp))
            Text(slide.categoryIntroDetail, color = Color.White.copy(alpha = 0.62f), fontSize = 15.sp, fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp, maxLines = 1)
        }
    }
}

/** Centered sub-category intro: "LOCAL NEWS", "NBA BASKETBALL", "CHAMPIONSGATE". */
@Composable
private fun TickerSubIntro(slide: TickerSlide) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(slide.subIntro.ifBlank { slide.sub }, color = slide.accent.copy(red = (slide.accent.red + 0.35f).coerceAtMost(1f),
            green = (slide.accent.green + 0.35f).coerceAtMost(1f), blue = (slide.accent.blue + 0.35f).coerceAtMost(1f)),
            fontSize = 18.sp, fontFamily = BarlowCondensedFontFamily, fontWeight = FontWeight.Black, letterSpacing = 1.6.sp, maxLines = 1)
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
private fun RowScope.TickerSlideBody(slide: TickerSlide, key: Int, onPages: (Int) -> Unit) {
    when (val content = slide.content) {
        is TickerSlideContent.Intro -> TickerIntro()
        is TickerSlideContent.News -> TickerNewsItem(content.headline, key, onPages)
        is TickerSlideContent.WeatherNow -> TickerWeatherNow(content.weather)
        is TickerSlideContent.WeatherDay -> TickerWeatherDay(content.day)
        is TickerSlideContent.Traffic -> TickerTrafficData(content.incident, key, onPages)
        is TickerSlideContent.Game -> TickerGameItem(game = content.game)
        is TickerSlideContent.Flight -> TickerFlightData(content.flight)
        is TickerSlideContent.Notice -> TickerNoticeData(content)
    }
}

@Composable
private fun TickerNoticeData(notice: TickerSlideContent.Notice) {
    if (notice.kind == "wifi") {
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TickerDataText("Network", DtvChrome.SecondaryText, size = 14)
                TickerDataText(notice.primary, Color.White, FontWeight.ExtraBold, size = 14)
            }
            if (notice.secondary.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TickerDataText("Password", DtvChrome.SecondaryText, size = 12)
                    TickerDataText(notice.secondary, Color.White, FontWeight.ExtraBold, size = 12)
                }
            }
        }
    } else {
        Text(
            text = notice.primary,
            color = Color.White,
            fontSize = 14.sp,
            lineHeight = 16.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.3.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TickerIntro() {
    val transition = rememberInfiniteTransition(label = "ticker_intro")
    val pulse by transition.animateFloat(
        initialValue = 0.97f,
        targetValue = 1.03f,
        animationSpec = infiniteRepeatable(tween(1_400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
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
        Text("LIVE", color = LIVE_RED, fontSize = 14.sp, fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Black, letterSpacing = 1.4.sp, maxLines = 1)
    }
}

private const val MAX_NEWS_PAGES = 3

/**
 * Splits a headline into pages that each fit on one line ("first part …", "… rest"), at most [maxPages];
 * whatever still doesn't fit on the last page ends with "…".
 */
internal fun splitIntoPages(text: String, maxWidth: Int, maxPages: Int, width: (String) -> Int): List<String> {
    if (maxWidth <= 0 || width(text) <= maxWidth) return listOf(text)
    val words = text.split(' ').filter { it.isNotBlank() }
    val pages = mutableListOf<String>()
    var i = 0
    while (i < words.size && pages.size < maxPages) {
        val prefix = if (pages.isEmpty()) "" else "… "
        if (pages.size == maxPages - 1) {
            pages += prefix + words.drop(i).joinToString(" ")
            break
        }
        var end = i + 1
        while (end < words.size && width(prefix + words.subList(i, end + 1).joinToString(" ") + " …") <= maxWidth) end++
        val last = end >= words.size
        pages += prefix + words.subList(i, end).joinToString(" ") + if (last) "" else " …"
        i = end
    }
    return pages
}

/** A headline that doesn't fit in 2 lines is split into 2–3 pages, each 4 s, sliding up like the items do. */
@Composable
private fun RowScope.TickerNewsItem(headline: NewsHeadline, key: Int, onPages: (Int) -> Unit) {
    val measurer = rememberTextMeasurer()
    val style = TextStyle(color = Color.White, fontSize = 14.sp, lineHeight = 16.sp, fontFamily = BarlowCondensedFontFamily,
        fontWeight = FontWeight.SemiBold, letterSpacing = 0.3.sp, textAlign = TextAlign.Center)
    BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
        val maxWidth = (constraints.maxWidth * 1.85f).toInt()
        val pages = remember(headline.title, maxWidth) {
            splitIntoPages(headline.title, maxWidth, MAX_NEWS_PAGES) { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }
        }
        LaunchedEffect(key, pages.size) { onPages(pages.size) }
        var page by remember(key) { mutableIntStateOf(0) }
        LaunchedEffect(key, pages) {
            page = 0
            repeat(pages.size - 1) {
                delay(SLIDE_MS)
                page++
            }
        }
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                (slideInVertically(tween(480, easing = TickerEase)) { it } + fadeIn(tween(360))) togetherWith
                    (slideOutVertically(tween(400, easing = TickerEase)) { -it } + fadeOut(tween(300)))
            },
            contentAlignment = Alignment.Center,
            label = "ticker_news_page"
        ) { p ->
            Text(pages.getOrElse(p) { "" }, style = style, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val TrafficIncident.isTravelTime: Boolean get() = kind == "travel" && minutes > 0

/** "US-27" → "US 27"; "I-4" stays. */
private fun tickerRouteText(text: String): String =
    text.replace(Regex("\\b(US|SR|CR)-(\\d{1,4})\\b"), "$1 $2")

@Composable
private fun TickerDataText(text: String, color: Color = Color.White, weight: FontWeight = FontWeight.SemiBold, size: Int = 17) {
    Text(text, color = color, fontSize = size.sp, fontFamily = BarlowCondensedFontFamily,
        fontWeight = weight, letterSpacing = 0.3.sp, maxLines = 1, softWrap = false)
}

@Composable
private fun TickerDataDivider() {
    Box(Modifier.width(1.dp).height(16.dp).background(Color.White.copy(alpha = 0.25f)))
}

private val ROUTE_IN_TEXT = Regex("\\b(?:I-\\d{1,3}|(?:US|SR|CR)[ -]\\d{1,4})\\b")

/** Text with route numbers (I-4, US 27, SR 482, CR 557) drawn as road shields in line. */
@Composable
private fun RouteText(text: String, stateCode: String, color: Color = Color.White, weight: FontWeight = FontWeight.SemiBold, size: Int = 17) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        var last = 0
        for (m in ROUTE_IN_TEXT.findAll(text)) {
            val before = text.substring(last, m.range.first).trim()
            if (before.isNotEmpty()) TickerDataText(before, color, weight, size)
            val shield = parseRoadShield(m.value.replace(' ', '-'), stateCode)
            if (shield != null) RoadShieldBadge(shield, heightDp = if (size <= 15) 16.dp else 22.dp) else TickerDataText(tickerRouteText(m.value), color, weight, size)
            last = m.range.last + 1
        }
        val rest = text.substring(last).trim()
        if (rest.isNotEmpty()) TickerDataText(rest, color, weight, size)
    }
}

// ── bluebird badges ───────────────────────────────────────────────────────────────────────────

/** Shared badge style promoted into [com.glztv.app.ui.theme.DtvBadgeStyle]. */
internal typealias TickerBadgeStyle = com.glztv.app.ui.theme.DtvBadgeStyle

/**
 * Delegates to the shared [com.glztv.app.ui.theme.DtvBadge] so the ticker, OSD, Home, Guide,
 * and Sports screens share identical badge geometry.
 */
@Composable
internal fun TickerBadge(
    text: String,
    color: Color,
    style: TickerBadgeStyle = TickerBadgeStyle.Filled,
    textColor: Color? = null,
    dot: Boolean = false
) {
    com.glztv.app.ui.theme.DtvBadge(
        text = text,
        color = color,
        style = style,
        textColor = textColor,
        dot = dot
    )
}

private val AMBER = Color(0xFFFFB020)
private val GREEN_OK = Color(0xFF34D399)
private val BADGE_OUTLINE = Color(0xFF4A525E)
private val FLIGHT_TEAL = Color(0xFF5EEAD4)

/**
 * "[MAJOR] Stop: [I-4] W @ [US 27] | [+9 MIN] | 20 MPH" (or "[I-4] W  [US 27] → [SR 429]" when it spans two
 * points), "[US 27] → Disney | 25 MIN | [+5 MIN]" for travel times, "Roads clear" when there's nothing.
 */
@Composable
private fun RowScope.TickerTrafficData(incident: TrafficIncident, key: Int, onPages: (Int) -> Unit) {
    val stateCode = LocalTickerContext.current.stateCode
    if (incident.isTravelTime) {
        val color = when {
            incident.delayMinutes >= 10 -> LIVE_RED
            incident.delayMinutes >= 4 -> AMBER
            else -> GREEN_OK
        }
        Column(
            modifier = Modifier.weight(1f, fill = false).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RouteText(incident.route.ifBlank { incident.summary }, stateCode, size = 14)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TickerDataText("${incident.minutes} MIN", color, FontWeight.Black, 13)
                TickerDataDivider()
                if (incident.delayMinutes > 0) {
                    TickerBadge("+${incident.delayMinutes} MIN", if (incident.delayMinutes >= 10) Color(0xFFDC2626) else AMBER)
                } else {
                    TickerBadge("NO DELAY", GREEN_OK, TickerBadgeStyle.Tint)
                }
            }
        }
        return
    }
    if (incident.severity == "CLEAR") {
        TickerBadge("CLEAR", GREEN_OK)
        TickerDataText("No active incidents", DtvChrome.SecondaryText)
        return
    }
    val road = incident.road.takeIf { it.isNotBlank() && it != "LOCAL ROADS" }
    fun cleanSummary(raw: String): String {
        var s = raw.trim().replace(Regex("^(?:Major|Moderate|Minor)\\s+", RegexOption.IGNORE_CASE), "")
        if (road != null) {
            val esc = Regex.escape(road).replace("-", "[ -]?")
            s = s.replace(Regex("^$esc\\b\\s*", RegexOption.IGNORE_CASE), "")
        }
        return s.trim().ifEmpty { raw.trim() }
    }
    val detailText = when {
        incident.event.isBlank() -> cleanSummary(incident.summary)
        incident.at.isNotBlank() && incident.toPlace.isNotBlank() -> "${incident.at} → ${incident.toPlace}"
        incident.at.isNotBlank() -> "@ ${incident.at}"
        else -> cleanSummary(incident.summary)
    }
    val detailWithDir = listOf(incident.direction, detailText).filter { it.isNotBlank() }.joinToString(" ")
    val hasMetaLine2 = incident.delayMinutes > 0 || incident.mph > 0
    val splitEventToLine1 = !hasMetaLine2 && incident.event.isNotBlank() && detailWithDir.isNotBlank()
    val pagingText = if (splitEventToLine1) {
        detailWithDir
    } else if (incident.event.isNotBlank()) {
        if (detailWithDir.isNotBlank()) "${incident.event}: $detailWithDir" else incident.event
    } else {
        detailWithDir
    }
    val pagingSize = if (splitEventToLine1) 13 else 14
    Column(
        modifier = Modifier.weight(1f, fill = false).fillMaxHeight(),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        if (splitEventToLine1) {
            TickerDataText(incident.event, Color.White, FontWeight.ExtraBold, 14)
        }
        if (pagingText.isNotBlank()) {
            val measurer = rememberTextMeasurer()
            val style = TextStyle(
                color = if (splitEventToLine1) DtvChrome.SecondaryText else Color.White,
                fontSize = pagingSize.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = if (splitEventToLine1) FontWeight.SemiBold else FontWeight.Bold,
                letterSpacing = 0.3.sp
            )
            BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                val maxWidth = constraints.maxWidth
                val pages = remember(pagingText, maxWidth, pagingSize) {
                    splitIntoPages(pagingText, maxWidth, MAX_NEWS_PAGES) { candidate ->
                        val shieldBonus = ROUTE_IN_TEXT.findAll(candidate).count() * 28
                        measurer.measure(candidate, style, maxLines = 1, softWrap = false).size.width + shieldBonus
                    }
                }
                LaunchedEffect(key, pages.size) { onPages(pages.size) }
                var page by remember(key) { mutableIntStateOf(0) }
                LaunchedEffect(key, pages) {
                    page = 0
                    repeat(pages.size - 1) {
                        delay(SLIDE_MS)
                        page++
                    }
                }
                AnimatedContent(
                    targetState = page,
                    transitionSpec = {
                        (slideInVertically(tween(480, easing = TickerEase)) { it } + fadeIn(tween(360))) togetherWith
                            (slideOutVertically(tween(400, easing = TickerEase)) { -it } + fadeOut(tween(300)))
                    },
                    contentAlignment = Alignment.CenterStart,
                    label = "ticker_traffic_page"
                ) { p ->
                    RouteText(
                        pages.getOrElse(p) { "" },
                        stateCode,
                        color = if (splitEventToLine1) DtvChrome.SecondaryText else Color.White,
                        weight = if (splitEventToLine1) FontWeight.SemiBold else FontWeight.Bold,
                        size = pagingSize
                    )
                }
            }
        }
        if (hasMetaLine2) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (incident.delayMinutes > 0) {
                    TickerBadge("+${incident.delayMinutes} MIN", AMBER)
                }
                if (incident.mph > 0) {
                    TickerDataText("${incident.mph} MPH", DtvChrome.SecondaryText, FontWeight.Black, 12)
                }
            }
        }
    }
}

/**
 * Line 1: "[ALERT] | [icon] 78° Mostly Clear"
 * Line 2: "Feels 81° | Humidity 60% | Wind 8 mph NE"
 */
@Composable
private fun TickerWeatherNow(weather: WeatherInfo) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (weather.alerts.isNotEmpty()) {
                TickerBadge(weather.alerts.first().uppercase(Locale.US), Color(0xFFDC2626))
                TickerDataDivider()
            }
            DtvWeatherIcon(weatherCode = weather.weatherCode, size = 18.dp)
            TickerDataText("${weather.temperature}°", Color.White, FontWeight.Black, 16)
            TickerDataText(weatherConditionLabel(weather.weatherCode), Color.White, FontWeight.Bold, 14)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TickerDataText("Feels ${weather.feelsLike}°", DtvChrome.SecondaryText, size = 12)
            if (weather.humidity > 0) {
                TickerDataDivider()
                TickerDataText("Humidity ${weather.humidity}%", DtvChrome.SecondaryText, size = 12)
            }
            if (weather.windSpeedMph > 0) {
                TickerDataDivider()
                TickerDataText("Wind ${weather.windSpeedMph} mph ${weather.windDirection}".trim(), DtvChrome.SecondaryText, size = 12)
            }
        }
    }
}

/**
 * Line 1: "[icon] 78° / 61°"
 * Line 2: "Sunny | [RAIN 30%]"
 */
@Composable
private fun TickerWeatherDay(day: ForecastDay) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            DtvWeatherIcon(weatherCode = day.weatherCode, size = 18.dp, isNight = false)
            TickerDataText("${day.high}°", Color.White, FontWeight.Black, 16)
            TickerDataText("/ ${day.low}°", DtvChrome.SecondaryText, FontWeight.Bold, 14)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TickerDataText(weatherConditionLabel(day.weatherCode), Color.White, FontWeight.Bold, 12)
            if (day.precipitationChance >= 20) {
                TickerDataDivider()
                TickerBadge("RAIN ${day.precipitationChance}%", Color(0xFF8FD3FF), TickerBadgeStyle.Tint)
            }
        }
    }
}

/**
 * Overhead:
 *   Line 1: "[plane] [logo] DAL1452 | [ATL] → [MCO] Orlando"
 *   Line 2: "Delta | A321 | 12,400 ft [DESCENDING]"
 * Board:
 *   Line 1: "[takeoff] [logo] B6 1123 → San Juan [SJU]"
 *   Line 2: "[ON TIME] | JetBlue | Gate 34"
 */
@Composable
private fun TickerFlightData(flight: TickerFlight) {
    val icon = when (flight.kind) {
        "departure" -> Icons.Filled.FlightTakeoff
        "arrival" -> Icons.Filled.FlightLand
        else -> Icons.Filled.Flight
    }
    val isFaa = flight.airline == "FAA NAS"
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.Start
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = null, tint = FLIGHT_TEAL, modifier = Modifier.size(16.dp))
            if (flight.airlineLogo.isNotBlank()) {
                AsyncImage(
                    model = flight.airlineLogo,
                    contentDescription = flight.airline.ifBlank { flight.airlineIata },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Color.White.copy(alpha = 0.94f))
                        .padding(1.dp)
                )
            }
            TickerDataText(flight.flight, Color.White, FontWeight.ExtraBold, 14)
            if (flight.isPrivate && flight.airline.isBlank()) {
                TickerBadge("GA", Color.White, TickerBadgeStyle.Tint, textColor = Color(0xFFD0D7E2))
            }
            if (flight.emergency) {
                TickerBadge("SQUAWK ${flight.squawk.ifBlank { "7700" }}", Color(0xFFDC2626))
            }
            if (flight.kind == "overhead") {
                if (flight.origin.isNotBlank() || flight.destination.isNotBlank()) {
                    TickerDataDivider()
                    if (flight.origin.isNotBlank()) TickerBadge(flight.origin, BADGE_OUTLINE, TickerBadgeStyle.Outline)
                    TickerDataText("→", DtvChrome.MutedText, size = 14)
                    if (flight.destination.isNotBlank()) TickerBadge(flight.destination, BADGE_OUTLINE, TickerBadgeStyle.Outline)
                    if (flight.destinationCity.isNotBlank()) TickerDataText(flight.destinationCity, Color.White, FontWeight.Bold, 14)
                }
            } else {
                val departure = flight.kind == "departure"
                val city = if (departure) flight.destinationCity else flight.originCity
                val code = if (departure) flight.destination else flight.origin
                if (isFaa) {
                    if (city.isNotBlank()) {
                        TickerDataDivider()
                        TickerDataText(city, Color.White, FontWeight.Bold, 14)
                    }
                } else if (city.isNotBlank() || code.isNotBlank()) {
                    TickerDataText(if (departure) "→" else "from", DtvChrome.MutedText, size = 14)
                    if (city.isNotBlank()) TickerDataText(city, Color.White, FontWeight.Bold, 14)
                    if (code.isNotBlank()) TickerBadge(code, BADGE_OUTLINE, TickerBadgeStyle.Outline)
                }
            }
        }
        val hasOverheadMeta = flight.kind == "overhead" && (flight.airline.isNotBlank() || flight.aircraft.isNotBlank() || flight.altitudeFt > 0)
        val hasBoardMeta = flight.kind != "overhead" && (flight.status.isNotBlank() || (flight.airline.isNotBlank() && !isFaa) || (flight.gate.isNotBlank() && !isFaa))
        if (hasOverheadMeta || hasBoardMeta) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                if (flight.kind == "overhead") {
                    var needDiv = false
                    if (flight.airline.isNotBlank()) {
                        TickerDataText(flight.airline, DtvChrome.SecondaryText, size = 12)
                        needDiv = true
                    }
                    if (flight.aircraft.isNotBlank()) {
                        if (needDiv) TickerDataDivider()
                        TickerDataText(flight.aircraft, DtvChrome.SecondaryText, size = 12)
                        needDiv = true
                    }
                    if (flight.altitudeFt > 0) {
                        if (needDiv) TickerDataDivider()
                        TickerDataText(String.format(Locale.US, "%,d ft", flight.altitudeFt), Color.White, FontWeight.ExtraBold, 12)
                        if (flight.trend.isNotBlank() && flight.trend != "LEVEL") {
                            TickerBadge(flight.trend, Color(0xFF14B8A6), TickerBadgeStyle.Tint, textColor = FLIGHT_TEAL)
                        }
                    }
                } else {
                    var needDiv = false
                    if (flight.status.isNotBlank()) {
                        FlightStatusBadge(flight.status)
                        needDiv = true
                    }
                    if (flight.airline.isNotBlank() && !isFaa) {
                        if (needDiv) TickerDataDivider()
                        TickerDataText(flight.airline, DtvChrome.SecondaryText, size = 12)
                        needDiv = true
                    }
                    if (flight.gate.isNotBlank() && !isFaa) {
                        if (needDiv) TickerDataDivider()
                        TickerDataText("Gate ${flight.gate}", DtvChrome.SecondaryText, size = 12)
                    }
                }
            }
        }
    }
}

@Composable
private fun FlightStatusBadge(status: String) {
    when {
        status == "ON TIME" -> TickerBadge(status, GREEN_OK)
        status == "BOARDING" -> TickerBadge(status, DtvChrome.ElectricBlue)
        status == "CANCELED" || status == "DIVERTED" || status == "GROUND STOP" || status == "CLOSED" -> TickerBadge(status, Color(0xFFDC2626))
        status.startsWith("DELAYED") -> TickerBadge(status, AMBER)
        status == "LANDED" || status == "DEPARTED" || status == "APPROACHING" -> TickerBadge(status, Color(0xFF14B8A6), TickerBadgeStyle.Tint, textColor = FLIGHT_TEAL)
        else -> TickerBadge(status, Color.White, TickerBadgeStyle.Tint, textColor = Color(0xFFD0D7E2))
    }
}

/**
 * "[logo] #4 BUF 24 – 17 MIA [logo] [Q3 · 8:42] [CBS]". bluebird sizes: logos 22 dp, names 18 sp,
 * scores 21 sp with tabular digits, the clock as a tinted badge and the network as an outlined badge.
 */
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

    fun nameColor(leading: Boolean, trailing: Boolean) = when {
        leading -> Color.White
        trailing -> DtvChrome.SecondaryText
        else -> DtvChrome.PrimaryText
    }
    fun scoreColor(leading: Boolean, trailing: Boolean) = when {
        leading -> LEAD_SCORE_YELLOW
        trailing -> DtvChrome.SecondaryText
        else -> Color.White
    }
    val tabular = TextStyle(fontFeatureSettings = "tnum")

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        if (game.awayTeam.logoUrl.isNotBlank()) {
            AsyncImage(model = game.awayTeam.logoUrl, contentDescription = game.awayTeam.abbreviation,
                contentScale = ContentScale.Fit, modifier = Modifier.size(22.dp))
        }
        Text(
            text = game.awayTeam.rankedShortName,
            color = nameColor(awayLeading, homeLeading),
            fontSize = 18.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = if (awayLeading || !hasScores) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (hasScores) {
            Text(
                text = game.awayTeam.score,
                color = scoreColor(awayLeading, homeLeading),
                fontSize = 21.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = if (awayLeading) FontWeight.Black else FontWeight.Bold,
                textAlign = TextAlign.End,
                style = tabular,
                maxLines = 1,
                modifier = Modifier.widthIn(min = 26.dp)
            )
        }
        Text(
            text = if (hasScores) "–" else "at",
            color = DtvChrome.MutedText,
            fontSize = 15.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        if (hasScores) {
            Text(
                text = game.homeTeam.score,
                color = scoreColor(homeLeading, awayLeading),
                fontSize = 21.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = if (homeLeading) FontWeight.Black else FontWeight.Bold,
                style = tabular,
                maxLines = 1,
                modifier = Modifier.widthIn(min = 26.dp)
            )
        }
        Text(
            text = game.homeTeam.rankedShortName,
            color = nameColor(homeLeading, awayLeading),
            fontSize = 18.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = if (homeLeading || !hasScores) FontWeight.Bold else FontWeight.SemiBold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (game.homeTeam.logoUrl.isNotBlank()) {
            AsyncImage(model = game.homeTeam.logoUrl, contentDescription = game.homeTeam.abbreviation,
                contentScale = ContentScale.Fit, modifier = Modifier.size(22.dp))
        }
        if (game.clockPeriodLabel.isNotBlank()) {
            Spacer(Modifier.width(2.dp))
            when {
                game.isLive -> TickerBadge(game.clockPeriodLabel, DtvChrome.ElectricBlue, TickerBadgeStyle.Tint, textColor = DtvChrome.ElectricBlueSoft)
                game.isFinal -> TickerBadge(game.clockPeriodLabel, Color.White, TickerBadgeStyle.Tint, textColor = Color(0xFFD0D7E2))
                else -> TickerDataText(game.clockPeriodLabel, DtvChrome.SecondaryText, FontWeight.Bold, 16)
            }
        }
        if (game.isLive && game.situationText.isNotBlank()) {
            TickerBadge(game.situationText, Color(0xFF8FD3FF), TickerBadgeStyle.Tint, textColor = Color(0xFF8FD3FF))
        }
        val channels = LocalTickerContext.current.channels
        val directCh = remember(game.id, channels.size) {
            if (!game.isFinal && channels.isNotEmpty()) {
                com.glztv.app.data.SportsChannelMatcher.findDirectChannel(
                    game,
                    channels,
                    com.glztv.app.EpgGuide(emptyMap(), emptyMap())
                )
            } else null
        }
        if (directCh != null) {
            val chNum = directCh.number.takeIf { it.isNotBlank() } ?: directCh.name
            TickerBadge("CH $chNum", DtvChrome.ElectricBlue, TickerBadgeStyle.Tint, textColor = DtvChrome.ElectricBlueSoft)
        } else if (game.primaryBroadcast.isNotBlank() && !game.isFinal) {
            TickerBadge(game.primaryBroadcast, BADGE_OUTLINE, TickerBadgeStyle.Outline)
        }
    }
}
