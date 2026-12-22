package com.glztv.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.Layout
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.FlightLand
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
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
import androidx.compose.ui.graphics.SolidColor
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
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
private val CONTENT_EDGE_PADDING = 16.dp

private val TICKER_HEIGHT = 48.dp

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

/** A label (game state, town, flight time) or a road shield. */
private sealed interface TagThird {
    data class Label(val text: String, val color: Color = Color.White, val background: Color? = null) : TagThird
    data class Shield(val shield: RoadShield) : TagThird
}

private sealed interface TickerSlideContent {
    data object Intro : TickerSlideContent
    data class News(val headline: NewsHeadline) : TickerSlideContent
    data class WeatherNow(val weather: WeatherInfo) : TickerSlideContent
    data class WeatherWeek(val days: List<ForecastDay>) : TickerSlideContent
    data class Traffic(val incident: TrafficIncident) : TickerSlideContent
    data class Game(val game: SportsGame) : TickerSlideContent
    data class Flight(val flight: TickerFlight) : TickerSlideContent
    data class Notice(val kind: String, val primary: String, val secondary: String = "") : TickerSlideContent
}

/** What happened ("CRASH", "HEAVY", "ALERT"), as a badge in the data line. */
private data class TagFourth(val label: String, val color: Color)

/** One ticker item. [section] names the pinned ribbon; [label] is what the data line doesn't already say. */
private data class TickerSlide(
    val category: String,
    val sub: String,
    val third: TagThird?,
    val accent: Color,
    val content: TickerSlideContent,
    val fourth: TagFourth? = null
) {
    val section: String get() = if (content is TickerSlideContent.Game) sub else category

    /** Traffic is shown one item at a time beside a ribbon with its city and road. */
    val isHeld: Boolean get() = content is TickerSlideContent.Traffic

    /** The ribbon's two parts. Traffic was just announced by the bumper, so its ribbon goes straight to [city|road sign]. */
    val ribbon: Pair<String, TagThird?>
        get() = when {
            content !is TickerSlideContent.Traffic || content.incident.severity == "CLEAR" || sub.isBlank() -> section to subsection
            else -> sub to third
        }

    /** Second part of the ribbon: [NFL|LIVE], [NEWS|LOCAL], [WEATHER|ORLANDO]. */
    val subsection: TagThird.Label?
        get() {
            val alert = TagThird.Label("ALERT", Color.White, ALERT_RED)
            val subLabel = sub.takeIf { it.isNotBlank() }?.let { TagThird.Label(it) }
            return when (content) {
                is TickerSlideContent.Intro -> null
                is TickerSlideContent.Game -> third as? TagThird.Label
                is TickerSlideContent.News -> if (third != null) TagThird.Label("BREAKING", Color.White, ALERT_RED) else subLabel
                is TickerSlideContent.WeatherNow -> if (fourth != null) alert else third as? TagThird.Label ?: subLabel
                is TickerSlideContent.Flight -> if (fourth != null) alert else subLabel
                else -> subLabel
            }
        }

    fun label(previous: TickerSlide?): TagThird? {
        val subLabel = sub.takeIf { it.isNotBlank() }?.let { TagThird.Label(it) }
        val alert = TagThird.Label("ALERT", Color.White, ALERT_RED)
        // "LOCAL" or "TRAVEL TIMES" is said once per run, not on every item.
        val subOnce = subLabel.takeIf { previous?.section != section || previous.sub != sub }
        return when (content) {
            is TickerSlideContent.Intro -> null
            is TickerSlideContent.Game -> third.takeIf { content.game.isLive } // FINAL and start times are in the score line
            is TickerSlideContent.News -> if (third != null) TagThird.Label("BREAKING", Color.White, ALERT_RED) else subOnce
            is TickerSlideContent.WeatherNow -> if (fourth != null) alert else third
            is TickerSlideContent.Flight -> if (fourth != null) alert else subLabel
            is TickerSlideContent.Traffic -> null // the ribbon has it
            else -> subLabel
        }
    }
}

private val ALERT_RED = Color(0xFFDC2626)

/** Sports in broadcast order; anything not listed follows in the order the feed returns it. */
private val LEAGUE_DISPLAY_ORDER = listOf(
    "NFL", "NCAAF", "NBA", "NCAAB", "NHL", "MLB", "WNBA", "F1", "MLS", "EPL", "UCL", "LIGA MX"
)

private fun leagueLabel(league: String): String = when (league.uppercase(Locale.US)) {
    "EPL" -> "PREMIER LEAGUE"
    "UCL" -> "CHAMPIONS LEAGUE"
    "F1" -> "FORMULA 1"
    else -> league.uppercase(Locale.US)
}

private fun categoryAccentColor(category: String): Color = when (category.uppercase(Locale.US)) {
    "GLZ TV" -> DtvChrome.BrandBlue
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
    else -> DtvChrome.BrandBlue
}


internal fun weatherConditionLabel(code: Int): String = when (code) {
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
 * One loop: urgent alerts → live games → news → weather → traffic → flights (live games return between
 * them) → the remaining scores by league. Long sections rotate by [cycle], so each loop shows the next items.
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
): List<TickerSlide> {
    val city = weather?.location?.substringBefore(",")?.trim()?.uppercase(Locale.US)?.takeIf { options.showLocation && it.isNotBlank() }

    val news = buildList {
        val wifiName = context.wifiName.trim()
        val wifiPass = context.wifiPassword.trim()
        val siteMsg = context.siteMessage.trim()
        if (wifiName.isNotEmpty()) {
            add(TickerSlide("INFO", "WI-FI", null, Color(0xFF0EA5E9), 
                TickerSlideContent.Notice("wifi", wifiName, wifiPass)))
        }
        if (siteMsg.isNotEmpty() && siteMsg != "Live TV, Movies, Sports & Radio.") {
            add(TickerSlide("INFO", "NOTICE", null, Color(0xFF0EA5E9), 
                TickerSlideContent.Notice("message", siteMsg)))
        }
        if (options.showNews) {
            val sections = buildList {
                add(Triple("local", "LOCAL", LOCAL_HEADLINES_PER_PASS))
                add(Triple("national", "NATIONAL", NATIONAL_HEADLINES_PER_PASS))
                if (context.includePuertoRico) add(Triple("pr", "PUERTO RICO", PR_HEADLINES_PER_PASS))
            }
            for ((scope, sub, perPass) in sections) {
                headlines.filter { it.scope == scope }.rotatingWindow(cycle, perPass).forEach { h ->
                    val isBreaking = isBreakingHeadline(h.title)
                    add(TickerSlide("NEWS", sub, if (isBreaking) TagThird.Label("BREAKING", LIVE_RED) else null,
                        categoryAccentColor("NEWS"), TickerSlideContent.News(h)))
                }
            }
        }
    }
    val weatherSlides = buildList {
        if (options.showWeather && weather != null) {
            val accent = categoryAccentColor("WEATHER")
            val hasWxAlert = weather.alerts.isNotEmpty() || weather.weatherCode in listOf(95, 96, 99) || weather.windSpeedMph >= 35
            val wxFourth = if (hasWxAlert) TagFourth("ALERT", ALERT_RED) else null
            add(TickerSlide("WEATHER", "NOW", city?.let { TagThird.Label(it) }, accent,
                TickerSlideContent.WeatherNow(weather), fourth = wxFourth))
            val days = if (weather.forecast.size >= 6) weather.forecast.drop(1).take(5) else weather.forecast.take(5)
            if (days.isNotEmpty()) {
                add(TickerSlide("WEATHER", "5-DAY", null, accent, TickerSlideContent.WeatherWeek(days)))
            }
        }
    }
    val traffic = buildList {
        val trafficFresh = !(context.trafficUpdatedAtMs > 0L && nowMillis - context.trafficUpdatedAtMs > 30L * 60_000L)
        if (options.showTraffic && trafficFresh && trafficIncidents.isNotEmpty()) {
            val accent = categoryAccentColor("TRAFFIC")
            val (travel, incidents) = trafficIncidents.partition { it.isTravelTime }
            travel.forEach { item ->
                val tFourth = when {
                    item.delayMinutes >= 10 -> TagFourth("HEAVY", Color(0xFFDC2626))
                    item.delayMinutes >= 4 -> TagFourth("DELAY", Color(0xFFD97706))
                    else -> null
                }
                add(TickerSlide("TRAFFIC", "TRAVEL TIMES", trafficThird(item, context.stateCode), accent,
                    TickerSlideContent.Traffic(item), fourth = tFourth))
            }
            incidents.forEach { incident ->
                val area = incident.area.trim().uppercase(Locale.US).ifBlank { city ?: "LOCAL ROADS" }
                val hay = "${incident.event} ${incident.summary}"
                val iFourth = when {
                    incident.severity == "CLEAR" -> null
                    Regex("\\b(crash|accident|collision|wreck)\\b", RegexOption.IGNORE_CASE).containsMatchIn(hay) ->
                        TagFourth("CRASH", Color(0xFFDC2626))
                    Regex("\\b(closed|closure|roadwork|construction)\\b", RegexOption.IGNORE_CASE).containsMatchIn(hay) ->
                        TagFourth("CLOSED", Color(0xFFDC2626))
                    incident.severity == "MAJOR" -> TagFourth("MAJOR", Color(0xFFDC2626))
                    incident.severity == "MODERATE" -> TagFourth("HEAVY", Color(0xFFD97706))
                    else -> TagFourth("MINOR", Color(0xFF475569))
                }
                add(TickerSlide("TRAFFIC", if (incident.severity == "CLEAR") city ?: "LOCAL ROADS" else area,
                    if (incident.severity == "CLEAR") null else trafficThird(incident, context.stateCode, area),
                    accent, TickerSlideContent.Traffic(incident), fourth = iFourth))
            }
        }
    }
    val flightSlides = buildList {
        if (options.showFlights && flights.isNotEmpty()) {
            val accent = categoryAccentColor("FLIGHTS")
            fun isAlert(f: TickerFlight) = f.emergency || f.status == "GROUND STOP" || f.status == "CLOSED"
            // One aircraft overhead and one airport board item per loop; emergencies and ground stops come first.
            fun pick(list: List<TickerFlight>) = list.filter(::isAlert).ifEmpty { list }.rotatingWindow(cycle, 1)
            fun slide(f: TickerFlight, sub: String, detail: String) = TickerSlide(
                "FLIGHTS", sub, detail.takeIf { it.isNotBlank() }?.let { TagThird.Label(it) }, accent,
                TickerSlideContent.Flight(f),
                fourth = if (isAlert(f)) TagFourth("ALERT", ALERT_RED) else null
            )
            pick(flights.filter { it.kind == "overhead" }).forEach { f ->
                add(slide(f, "OVERHEAD", listOf(if (f.distanceMi > 0) "${f.distanceMi} MI" else "", f.bearing).filter { it.isNotBlank() }.joinToString(" ")))
            }
            pick(flights.filter { it.kind == "departure" || it.kind == "arrival" }).forEach { f ->
                add(slide(f, "${f.airport} ${if (f.kind == "departure") "DEPARTURES" else "ARRIVALS"}".trim(), f.time))
            }
        }
    }
    val live = mutableListOf<TickerSlide>()
    val sports = buildList {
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
                        val slide = TickerSlide("SPORTS", leagueLabel(league),
                            TagThird.Label(section, if (section == "LIVE") LIVE_RED else Color.White),
                            categoryAccentColor(league), TickerSlideContent.Game(g))
                        if (section == "LIVE") live += slide
                        add(slide)
                    }
                }
            }
        }
    }

    // Active alerts move to the front of the loop (moved, not copied: each shows once per loop).
    val urgent = (news + weatherSlides + flightSlides).filter { s ->
        when (s.content) {
            is TickerSlideContent.News -> s.third != null
            is TickerSlideContent.WeatherNow, is TickerSlideContent.Flight -> s.fourth != null
            else -> false
        }
    }.take(2)
    return planTickerOrder(
        urgent = urgent,
        live = live,
        sections = listOf(news - urgent.toSet(), weatherSlides - urgent.toSet(), traffic, flightSlides - urgent.toSet()),
        closing = sports,
        cycle = cycle
    ).ifEmpty {
        // Nothing to show (every section off, or no data yet): just the brand.
        listOf(TickerSlide("", "", null, categoryAccentColor("GLZ TV"), TickerSlideContent.Intro))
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

// ── Ticker bar ────────────────────────────────────────────────────────────────────────────────

/** How far the ribbon's right edge leans, as a share of its height. */
private const val RIBBON_SLANT = 0.32f

/** Category tag with a slanted right edge. */
private val TagShape = GenericShape { size, _ ->
    val slant = size.height * RIBBON_SLANT
    moveTo(0f, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - slant, size.height)
    lineTo(0f, size.height)
    close()
}

/** Crawl speed: 3 px per frame on a 1080p TV, a whole number so the text stays crisp. */
private val CRAWL_DP_PER_SECOND = 90.dp

/** Ease-out for the ribbon: quick start, soft landing. */
private val TickerEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun DtvSportsTickerBar(
    games: List<SportsGame>,
    weather: WeatherInfo? = null,
    trafficIncidents: List<TrafficIncident> = emptyList(),
    options: TickerDisplayOptions = TickerDisplayOptions(),
    modifier: Modifier = Modifier,
    headlines: List<NewsHeadline> = emptyList(),
    /** Logo, clock and weather. Off where the top bar already shows them (Home). */
    showBrand: Boolean = true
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

    val tape = remember { TickerTape<TickerSlide>(holds = { it.isHeld }) { it.section } }
    var slideIndex by remember { mutableIntStateOf(0) }
    // Scores and headlines refresh all the time; what's on screen stays, and new data rides in with the next items.
    val nextSlide = {
        if (slideIndex >= latestSlides.size) {
            slideIndex = 0
            cycle++
        }
        latestSlides.getOrNull(slideIndex++)
    }

    val holidayEnabled = LocalHolidayThemeEnabled.current
    val accent by animateColorAsState(tape.current?.value?.accent ?: slides.first().accent, tween(500, easing = TickerEase), label = "ticker_accent")

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(TICKER_HEIGHT)
            .background(SolidColor(GlzLooks.palette.bar))
    ) {
        val isCompactTv = maxWidth < 960.dp
        // Top hairline (festive gold when the Holiday Theme is on)
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(if (holidayEnabled) Color(0xFFD4AF37) else Color.White.copy(alpha = 0.08f))
        )
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            // 1. Brand: logo │ clock · weather
            if (showBrand) Row(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(SolidColor(GlzLooks.palette.bar))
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

            // 2. The crawl, passing under one pinned ribbon
            Box(Modifier.weight(1f).fillMaxHeight().clipToBounds()) {
                TickerCrawl(tape, nextSlide)
                Box(
                    Modifier.align(Alignment.CenterEnd).width(40.dp).fillMaxHeight()
                        .background(Brush.horizontalGradient(listOf(GlzLooks.palette.bar.copy(alpha = 0f), GlzLooks.palette.bar)))
                )
                val ribbon = tape.current?.value?.ribbon
                TickerRibbon(ribbon?.first.orEmpty(), ribbon?.second, accent, Modifier.onSizeChanged { tape.ribbonWidth = it.width })
                TickerBumper(tape)
            }
        }
    }
}

/** Lays the tape out end to end and moves it a little every frame; only layer offsets change, nothing recomposes. */
@Composable
private fun TickerCrawl(tape: TickerTape<TickerSlide>, nextSlide: () -> TickerSlide?) {
    val speed = with(LocalDensity.current) { CRAWL_DP_PER_SECOND.toPx() }
    val next by rememberUpdatedState(nextSlide)
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewport = constraints.maxWidth
        LaunchedEffect(tape, viewport, speed) {
            var last = 0L
            while (true) {
                withFrameNanos { now ->
                    val seconds = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                    last = now
                    tape.advance(speed * seconds, viewport, seconds * 1000f) { next() }
                }
            }
        }
        Layout(
            content = {
                tape.items.forEach { item ->
                    key(item.id) {
                        // With nothing else to show, the logo passes by once per screen.
                        val fill = item.value.content is TickerSlideContent.Intro
                        Box(Modifier.layoutId(item.id).then(if (fill) Modifier.width(this@BoxWithConstraints.maxWidth) else Modifier), contentAlignment = Alignment.Center) {
                            TickerTapeItem(item.value, item.previous)
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        ) { measurables, constraints ->
            val placeables = measurables.map { m ->
                m.measure(Constraints(maxHeight = constraints.maxHeight))
            }
            val items = tape.items.associateBy { it.id }
            val laidOut = measurables.mapIndexed { i, m ->
                val item = items[m.layoutId as Long]
                val content = placeables[i].width
                val width = if (item != null && tape.isHeld(item)) maxOf(content, constraints.maxWidth) else content
                tape.onMeasured(m.layoutId as Long, width, content)
                item to width
            }
            layout(constraints.maxWidth, constraints.maxHeight) {
                var x = 0
                placeables.forEachIndexed { i, p ->
                    val left = x
                    val (item, width) = laidOut[i]
                    p.placeWithLayer(0, (constraints.maxHeight - p.height) / 2) {
                        translationX = left - tape.scroll
                        alpha = if (item == null || tape.isVisible(item)) 1f else 0f
                    }
                    x += width
                }
            }
        }
    }
}

/** Leans like the ribbon's edge. */
private val SlantShape = GenericShape { size, _ ->
    val slant = size.height * 0.27f
    moveTo(slant, 0f)
    lineTo(size.width, 0f)
    lineTo(size.width - slant, size.height)
    lineTo(0f, size.height)
    close()
}

/** "[NEWS] LOCAL City approves plan" when the section changes, "/ Next headline" within one. */
@Composable
private fun TickerTapeItem(slide: TickerSlide, previous: TickerSlide?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (slide.section.isNotEmpty() && !slide.isHeld) {
            if (slide.section != previous?.section) {
                Box(
                    Modifier.padding(start = 6.dp).height(24.dp).clip(SlantShape).background(slide.accent).padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center
                ) { TagText(slide.section) }
            } else {
                Box(Modifier.width(8.dp).height(20.dp).clip(SlantShape).background(slide.accent))
            }
        }
        Row(
            Modifier.padding(start = 22.dp, end = if (slide.isHeld) 40.dp else 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (val label = slide.label(previous)) {
                is TagThird.Shield -> RoadShieldBadge(label.shield, heightDp = 28.dp)
                is TagThird.Label -> when {
                    label.background != null -> TickerBadge(label.text, label.background)
                    label.color == LIVE_RED -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFF5A4E)))
                        TagText(label.text)
                    }
                    else -> TagText(label.text, lerp(slide.accent, Color.White, 0.38f))
                }
                null -> Unit
            }
            TickerSlideBody(slide)
        }
    }
}

/**
 * The pinned ribbon: the section, then its sub-section (or the road sign) in a darker shade. The crawl passes under it.
 * The second part starts underneath the first, so there is never a gap between them.
 */
@Composable
private fun TickerRibbon(section: String, subsection: TagThird?, accent: Color, modifier: Modifier = Modifier) {
    if (section.isEmpty()) return
    val overlap = TICKER_HEIGHT * RIBBON_SLANT + 8.dp
    Row(
        modifier
            .fillMaxHeight()
            .drawBehind {
                // Soft shadow on the crawl.
                val start = size.width - size.height * RIBBON_SLANT
                val end = size.width + 10.dp.toPx()
                drawRect(
                    Brush.horizontalGradient(listOf(Color(0xB3000000), Color.Transparent), startX = start, endX = end),
                    topLeft = Offset(start, 0f),
                    size = Size(end - start, size.height)
                )
            },
        horizontalArrangement = Arrangement.spacedBy(-overlap)
    ) {
        RibbonPart(accent, Modifier.zIndex(1f), start = 14.dp, value = section) { Box(Modifier.widthIn(max = 220.dp)) { TagText(it, size = 18) } }
        if (subsection != null) {
            RibbonPart((subsection as? TagThird.Label)?.background ?: accent.shade(0.62f), start = overlap + 10.dp, value = subsection) { sub ->
                when (sub) {
                    is TagThird.Shield -> RoadShieldBadge(sub.shield, heightDp = 30.dp)
                    is TagThird.Label -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (sub.color == LIVE_RED) Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFFF5A4E)))
                        Box(Modifier.widthIn(max = 190.dp)) { TagText(sub.text, size = 16) }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> RibbonPart(color: Color, modifier: Modifier = Modifier, start: Dp, value: T, content: @Composable (T) -> Unit) {
    Box(
        modifier
            .fillMaxHeight()
            .clip(TagShape)
            .background(Brush.verticalGradient(listOf(color, color.shade(0.8f))))
            .padding(start = start, end = 26.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        AnimatedContent(
            targetState = value,
            transitionSpec = {
                // Not clipped to the size it is animating from: that cut the end off a longer name.
                (slideInHorizontally(tween(420, easing = TickerEase)) { it / 2 } + fadeIn(tween(300))) togetherWith fadeOut(tween(160)) using
                    SizeTransform(clip = false) { _, _ -> tween(420, easing = TickerEase) }
            },
            contentAlignment = Alignment.CenterStart,
            label = "ticker_ribbon"
        ) { content(it) }
    }
}

/** The name a bumper announces: leagues known by initials are spelled out. */
private fun bumperTitle(section: String): String = when (section) {
    "NCAAF" -> "COLLEGE FOOTBALL"
    "NCAAB" -> "COLLEGE BASKETBALL"
    else -> leagueLabel(section)
}

/**
 * Announces a new section: its color wipes across the bar behind two bright slanted bands, holds with the name
 * in big letters, then folds back into the ribbon. Only drawing changes per frame, nothing recomposes.
 */
@Composable
private fun TickerBumper(tape: TickerTape<TickerSlide>) {
    val slide = tape.bumper?.value ?: return
    val path = remember { Path() }
    fun phase(from: Float, to: Float) = TickerEase.transform(((tape.bumperMs - from) / (to - from)).coerceIn(0f, 1f))
    Box(
        Modifier
            .fillMaxSize()
            .drawWithContent {
                val slant = size.height * RIBBON_SLANT
                val band = 12.dp.toPx()
                val out = phase(TickerTape.BUMPER_OUT_AT_MS, TickerTape.BUMPER_TOTAL_MS)
                val full = size.width + slant
                val edge = full * phase(0f, TickerTape.BUMPER_IN_MS) - (full - tape.ribbonWidth) * out
                fun upTo(x: Float) = path.apply {
                    reset()
                    lineTo(x, 0f)
                    lineTo(x - slant, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(upTo(edge + band * 3 * (1f - out)), Color.White)
                drawPath(upTo(edge + band * 2 * (1f - out)), slide.accent.shade(0.5f))
                clipPath(upTo(edge)) {
                    drawRect(Brush.horizontalGradient(listOf(slide.accent, slide.accent.shade(0.45f))))
                    this@drawWithContent.drawContent()
                }
            },
        contentAlignment = Alignment.Center
    ) {
        // Shoots in with the wipe, then keeps drifting so the hold isn't a freeze.
        BasicText(
            text = bumperTitle(slide.section),
            style = TextStyle(
                fontSize = 26.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Black,
                letterSpacing = 5.sp
            ),
            maxLines = 1,
            // Faded through its color: a translucent layer would cut the moving text at its edges.
            color = { Color.White.copy(alpha = phase(120f, 520f) * (1f - phase(TickerTape.BUMPER_OUT_AT_MS, TickerTape.BUMPER_OUT_AT_MS + 220f))) },
            modifier = Modifier.graphicsLayer {
                translationX = (phase(120f, 520f) - 1f) * 160.dp.toPx() + tape.bumperMs / 1000f * 14.dp.toPx()
            }
        )
    }
}

private fun Color.shade(factor: Float): Color = copy(red = red * factor, green = green * factor, blue = blue * factor)

@Composable
private fun TagText(text: String, color: Color = Color.White, size: Int = 16) {
    Text(
        text = text,
        color = color,
        fontSize = size.sp,
        fontFamily = BarlowCondensedFontFamily,
        fontWeight = FontWeight.Black,
        letterSpacing = 0.6.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun TickerSlideBody(slide: TickerSlide) {
    when (val content = slide.content) {
        is TickerSlideContent.Intro -> TickerIntro()
        is TickerSlideContent.News -> TickerDataText(content.headline.title)
        is TickerSlideContent.WeatherNow -> TickerWeatherNow(content.weather)
        is TickerSlideContent.WeatherWeek -> TickerWeatherWeek(content.days)
        is TickerSlideContent.Traffic -> TickerTrafficData(content.incident, slide.fourth)
        is TickerSlideContent.Game -> TickerGameItem(game = content.game)
        is TickerSlideContent.Flight -> TickerFlightData(content.flight, (slide.third as? TagThird.Label)?.text.orEmpty())
        is TickerSlideContent.Notice -> TickerNoticeData(content)
    }
}

@Composable
private fun TickerNoticeData(notice: TickerSlideContent.Notice) {
    if (notice.kind == "wifi") {
        TickerDataText("Network", DtvChrome.SecondaryText)
        TickerDataText(notice.primary, weight = FontWeight.ExtraBold)
        if (notice.secondary.isNotBlank()) {
            TickerDataDivider()
            TickerDataText("Password", DtvChrome.SecondaryText)
            TickerDataText(notice.secondary, weight = FontWeight.ExtraBold)
        }
    } else {
        TickerDataText(notice.primary)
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

/** One type size for every data line: readable from the couch. */
private const val DATA_SP = 18

internal val TrafficIncident.isTravelTime: Boolean get() = kind == "travel" && minutes > 0

/** "US-27" → "US 27"; "I-4" stays. */
private fun tickerRouteText(text: String): String =
    text.replace(Regex("\\b(US|SR|CR)-(\\d{1,4})\\b"), "$1 $2")

@Composable
private fun TickerDataText(text: String, color: Color = Color.White, weight: FontWeight = FontWeight.SemiBold, size: Int = DATA_SP) {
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
private fun RouteText(text: String, stateCode: String, color: Color = Color.White, weight: FontWeight = FontWeight.SemiBold, size: Int = DATA_SP) {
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

/** "[CRASH] Eastbound Orange Ave → Mills Ave, Orlando [+9 MIN]", or "[US 27] → Disney | 25 MIN [+5 MIN]" for travel times. */
@Composable
private fun TickerTrafficData(incident: TrafficIncident, what: TagFourth?) {
    val stateCode = LocalTickerContext.current.stateCode
    if (incident.isTravelTime) {
        val color = when {
            incident.delayMinutes >= 10 -> LIVE_RED
            incident.delayMinutes >= 4 -> AMBER
            else -> GREEN_OK
        }
        RouteText(incident.route.ifBlank { incident.summary }, stateCode)
        TickerDataDivider()
        TickerDataText("${incident.minutes} MIN", color, FontWeight.Black)
        if (incident.delayMinutes > 0) {
            TickerBadge("+${incident.delayMinutes} MIN", if (incident.delayMinutes >= 10) ALERT_RED else AMBER)
        }
        return
    }
    if (incident.severity == "CLEAR") {
        TickerBadge("CLEAR", GREEN_OK)
        TickerDataText("No active incidents", DtvChrome.SecondaryText)
        return
    }
    val event = incident.event.trim()
    // What happened is one badge; it isn't repeated in the text.
    val badge = event.takeIf { it.isNotEmpty() && it.length <= 18 } ?: what?.label.orEmpty()
    val text = remember(incident, badge) {
        val place = when {
            incident.at.isNotBlank() && incident.toPlace.isNotBlank() -> "${incident.at} → ${incident.toPlace}"
            incident.at.isNotBlank() -> "at ${incident.at}"
            else -> ""
        }
        var detail = if (place.isNotEmpty()) listOf(incident.direction, place).filter { it.isNotBlank() }.joinToString(" ")
            else trafficSummaryWithoutRoad(incident)
        if (event.isNotEmpty() && event != badge) detail = if (place.isNotEmpty()) "$event: $detail" else event
        if (detail.equals(badge, ignoreCase = true)) detail = ""
        detail
    }
    if (badge.isNotEmpty()) TickerBadge(badge.uppercase(Locale.US), what?.color ?: Color(0xFF475569))
    if (text.isNotEmpty()) RouteText(text, stateCode)
    if (incident.delayMinutes > 0) TickerBadge("+${incident.delayMinutes} MIN", AMBER)
    if (incident.mph > 0) TickerDataText("${incident.mph} MPH", DtvChrome.SecondaryText, FontWeight.Black)
}

/** The ribbon already shows the road, so a leading "Major SR-408" is dropped from the summary. */
private fun trafficSummaryWithoutRoad(incident: TrafficIncident): String {
    val raw = incident.summary.trim()
    var s = raw.replace(Regex("^(?:Major|Moderate|Minor)\\s+", RegexOption.IGNORE_CASE), "")
    if (incident.road.isNotBlank() && incident.road != "LOCAL ROADS") {
        val road = incident.road.split("-", " ").filter { it.isNotBlank() }.joinToString("[ -]?") { Regex.escape(it) }
        s = s.replace(Regex("^$road\\b\\s*", RegexOption.IGNORE_CASE), "")
    }
    return s.trim().ifEmpty { raw }
}

/** "[icon] 78° Mostly Clear | Feels 81°". Wind replaces "feels like" only when it matters. */
@Composable
private fun TickerWeatherNow(weather: WeatherInfo) {
    if (weather.alerts.isNotEmpty()) {
        TickerBadge(weather.alerts.first().uppercase(Locale.US), ALERT_RED)
        TickerDataDivider()
    }
    DtvWeatherIcon(weatherCode = weather.weatherCode, size = 22.dp)
    TickerDataText("${weather.temperature}°", weight = FontWeight.Black, size = 21)
    TickerDataText(weatherConditionLabel(weather.weatherCode), weight = FontWeight.Bold)
    TickerDataDivider()
    TickerDataText(
        if (weather.windSpeedMph >= 20) "Wind ${weather.windSpeedMph} mph ${weather.windDirection}".trim() else "Feels ${weather.feelsLike}°",
        DtvChrome.SecondaryText
    )
}

/** The whole forecast on one line: "WED [icon] 80° 60° | THU …"; rain only from 40%. */
@Composable
private fun TickerWeatherWeek(days: List<ForecastDay>) {
    days.forEachIndexed { index, day ->
        if (index > 0) TickerDataDivider()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            TickerDataText(shortDayLabel(day.date).uppercase(Locale.US), Color(0xFF8FD3FF), FontWeight.ExtraBold)
            DtvWeatherIcon(weatherCode = day.weatherCode, size = 20.dp, isNight = false)
            TickerDataText("${day.high}°", weight = FontWeight.ExtraBold)
            TickerDataText("${day.low}°", DtvChrome.SecondaryText)
            if (day.precipitationChance >= 40) TickerDataText("${day.precipitationChance}%", Color(0xFF8FD3FF), FontWeight.Bold)
        }
    }
}

/**
 * Overhead: "[plane] [logo] DAL1452 | [ATL] → [MCO] Orlando | 12,400 ft | 6 MI NE".
 * Board: "[takeoff] [logo] B6 1123 | to San Juan | [ON TIME] | 3:45 PM".
 */
@Composable
private fun TickerFlightData(flight: TickerFlight, detail: String) {
    val icon = when (flight.kind) {
        "departure" -> Icons.Filled.FlightTakeoff
        "arrival" -> Icons.Filled.FlightLand
        else -> Icons.Filled.Flight
    }
    val isFaa = flight.airline == "FAA NAS"
    Icon(icon, contentDescription = null, tint = FLIGHT_TEAL, modifier = Modifier.size(20.dp))
    if (flight.airlineLogo.isNotBlank()) {
        AsyncImage(
            model = flight.airlineLogo,
            contentDescription = flight.airline.ifBlank { flight.airlineIata },
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(22.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(Color.White.copy(alpha = 0.94f))
                .padding(1.dp)
        )
    }
    TickerDataText(flight.flight, weight = FontWeight.ExtraBold)
    if (flight.emergency) TickerBadge("SQUAWK ${flight.squawk.ifBlank { "7700" }}", ALERT_RED)
    // The logo names the airline; spell it out only when there isn't one.
    if (flight.airline.isNotBlank() && flight.airlineLogo.isBlank() && !isFaa) {
        TickerDataDivider()
        TickerDataText(flight.airline, DtvChrome.SecondaryText)
    }
    if (flight.kind == "overhead") {
        if (flight.origin.isNotBlank() || flight.destination.isNotBlank()) {
            TickerDataDivider()
            if (flight.origin.isNotBlank()) TickerBadge(flight.origin, BADGE_OUTLINE, TickerBadgeStyle.Outline)
            if (flight.origin.isNotBlank() && flight.destination.isNotBlank()) TickerDataText("→", DtvChrome.MutedText)
            if (flight.destination.isNotBlank()) TickerBadge(flight.destination, BADGE_OUTLINE, TickerBadgeStyle.Outline)
            if (flight.destinationCity.isNotBlank()) TickerDataText(flight.destinationCity, weight = FontWeight.Bold)
        }
        if (flight.altitudeFt > 0) {
            TickerDataDivider()
            TickerDataText(String.format(Locale.US, "%,d ft", flight.altitudeFt), weight = FontWeight.ExtraBold)
        }
    } else {
        val departure = flight.kind == "departure"
        val place = if (departure) flight.destinationCity.ifBlank { flight.destination } else flight.originCity.ifBlank { flight.origin }
        if (place.isNotBlank()) {
            TickerDataDivider()
            if (!isFaa) TickerDataText(if (departure) "to" else "from", DtvChrome.SecondaryText)
            TickerDataText(place, weight = FontWeight.Bold)
        }
        if (flight.status.isNotBlank()) {
            TickerDataDivider()
            FlightStatusBadge(flight.status)
        }
    }
    if (detail.isNotBlank()) {
        TickerDataDivider()
        TickerDataText(detail, DtvChrome.SecondaryText)
    }
}

@Composable
private fun FlightStatusBadge(status: String) {
    when {
        status == "ON TIME" -> TickerBadge(status, GREEN_OK)
        status == "BOARDING" -> TickerBadge(status, DtvChrome.BrandBlue)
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
                game.isLive -> TickerBadge(game.clockPeriodLabel, DtvChrome.BrandBlue, TickerBadgeStyle.Tint, textColor = Color(0xFF4DA8FF))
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
            TickerBadge("CH $chNum", DtvChrome.BrandBlue, TickerBadgeStyle.Tint, textColor = Color(0xFF4DA8FF))
        } else if (game.primaryBroadcast.isNotBlank() && !game.isFinal) {
            TickerBadge(game.primaryBroadcast, BADGE_OUTLINE, TickerBadgeStyle.Outline)
        }
    }
}
