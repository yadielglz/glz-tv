package com.glztv.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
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
import com.glztv.app.model.WeatherInfo
import com.glztv.app.ui.theme.BarlowCondensedFontFamily
import com.glztv.app.ui.theme.DtvChrome
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class TickerSlide(
    val league: String,
    val pageIndex: Int,
    val pageCount: Int,
    val games: List<SportsGame>
)

private val LEAGUE_DISPLAY_ORDER = listOf(
    "NFL", "NBA", "MLB", "NHL", "NCAAF", "NCAAB", "WNBA", "MLS", "EPL", "UCL", "UFC", "BOXING"
)

private fun leagueAccentColor(league: String): Color = when (league.uppercase(Locale.US)) {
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

/**
 * ESPN BottomLine-style 32dp broadcast ticker for fullscreen Live TV:
 *
 * [ GLZ SPORTS ] [ ☀ 78° · 8:04 PM ] [ NBA ] [ ● LAL 104 - 99 BOS  3:42 4Q  │  NYK 88 - 91 MIA  6:12 3Q ]
 *
 * Groups scores by sport/league and cycles cleanly sport-by-sport (2 games per slide, 5.5s per slide)
 * with smooth vertical ESPN-style flip transitions.
 */
@Composable
fun DtvSportsTickerBar(
    games: List<SportsGame>,
    weather: WeatherInfo? = null,
    modifier: Modifier = Modifier
) {
    val slides = remember(games) {
        if (games.isEmpty()) return@remember emptyList<TickerSlide>()
        val grouped = games.groupBy { it.subLeague.ifBlank { it.league }.uppercase(Locale.US) }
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
                val pages = leagueGames.chunked(2)
                pages.forEachIndexed { idx, pageGames ->
                    add(
                        TickerSlide(
                            league = league,
                            pageIndex = idx,
                            pageCount = pages.size,
                            games = pageGames
                        )
                    )
                }
            }
        }
    }

    var slideIndex by remember(slides) { mutableIntStateOf(0) }
    LaunchedEffect(slides) {
        if (slides.size <= 1) return@LaunchedEffect
        while (true) {
            delay(5_500L)
            slideIndex = (slideIndex + 1) % slides.size
        }
    }

    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            nowMillis = System.currentTimeMillis()
        }
    }
    val clockFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val clockText = remember(nowMillis) { clockFmt.format(Date(nowMillis)) }

    val hasLive = remember(games) { games.any { it.isLive } }
    val currentSlide = slides.getOrNull(slideIndex.coerceIn(0, (slides.size - 1).coerceAtLeast(0)))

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

            // 3. Active Sport / League Pill (flips smoothly when sport changes)
            if (currentSlide != null) {
                AnimatedContent(
                    targetState = currentSlide.league,
                    transitionSpec = {
                        (slideInVertically(tween(260)) { it } + fadeIn(tween(220))) togetherWith
                            (slideOutVertically(tween(220)) { -it } + fadeOut(tween(180)))
                    },
                    label = "ticker_league"
                ) { league ->
                    val accent = leagueAccentColor(league)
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
                            text = league,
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

                // 4. ESPN BottomLine-style Sport-by-Sport Score Flipper
                AnimatedContent(
                    targetState = currentSlide,
                    transitionSpec = {
                        (slideInVertically(tween(300)) { it } + fadeIn(tween(240))) togetherWith
                            (slideOutVertically(tween(240)) { -it } + fadeOut(tween(180)))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 14.dp),
                    label = "ticker_scores"
                ) { slide ->
                    Row(
                        modifier = Modifier.fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        slide.games.forEachIndexed { idx, game ->
                            if (idx > 0) {
                                Box(
                                    Modifier
                                        .width(1.dp)
                                        .height(14.dp)
                                        .background(Color.White.copy(alpha = 0.22f))
                                )
                            }
                            TickerGameItem(
                                game = game,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        if (slide.pageCount > 1) {
                            Text(
                                text = "${slide.pageIndex + 1}/${slide.pageCount}",
                                color = DtvChrome.MutedText,
                                fontSize = 10.sp,
                                fontFamily = BarlowCondensedFontFamily,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = "NO LIVE GAMES SCHEDULED",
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
private fun TickerGameItem(
    game: SportsGame,
    modifier: Modifier = Modifier
) {
    val awayNum = game.awayTeam.score.toIntOrNull()
    val homeNum = game.homeTeam.score.toIntOrNull()
    val hasScores = (game.isLive || game.isFinal) && awayNum != null && homeNum != null
    val awayLeading = hasScores && (game.awayTeam.winner || awayNum!! > homeNum!!)
    val homeLeading = hasScores && (game.homeTeam.winner || homeNum!! > awayNum!!)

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
        horizontalArrangement = Arrangement.spacedBy(6.dp)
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
            text = if (hasScores) "${game.awayTeam.rankedAbbr} ${game.awayTeam.score}" else game.awayTeam.rankedAbbr,
            color = awayColor,
            fontSize = 13.sp,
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
            text = if (hasScores) "${game.homeTeam.score} ${game.homeTeam.rankedAbbr}" else game.homeTeam.rankedAbbr,
            color = homeColor,
            fontSize = 13.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = if (homeLeading || !hasScores) FontWeight.Bold else FontWeight.Medium,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (game.clockPeriodLabel.isNotBlank()) {
            Text(
                text = game.clockPeriodLabel,
                color = if (game.isLive) DtvChrome.ElectricBlueSoft else DtvChrome.MutedText,
                fontSize = 11.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.3.sp,
                maxLines = 1
            )
        }
    }
}
