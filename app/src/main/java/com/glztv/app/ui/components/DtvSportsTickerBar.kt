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
    val gameIndex: Int,
    val gameCount: Int,
    val game: SportsGame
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
 * [ GLZ SPORTS ] [ ☀ 78° | 8:04 PM ] [ NBA ] [ ● Lakers 104 - 99 Celtics   3:42 4Q   ESPN       1/5 ]
 *
 * Groups live, upcoming, and recently ended games (within the last 6 hours) by sport/league
 * and transitions cleanly one game at a time (6s per game) with vertical ESPN-style flips.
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

    // Keep live games, upcoming games, and ended games within the last 6 hours across all sports
    val slides = remember(games, nowMillis / 60_000L) {
        val eligible = games.filter { game ->
            game.isLive || game.isUpcoming || game.endedWithinHours(6, nowMillis)
        }
        if (eligible.isEmpty()) return@remember emptyList<TickerSlide>()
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
                // Within each sport: Live -> Recent Finals (last 6h) -> Upcoming
                val orderedInLeague = leagueGames.sortedBy {
                    when {
                        it.isLive -> 0
                        it.isFinal -> 1
                        else -> 2
                    }
                }
                orderedInLeague.forEachIndexed { idx, game ->
                    add(
                        TickerSlide(
                            league = league,
                            gameIndex = idx,
                            gameCount = orderedInLeague.size,
                            game = game
                        )
                    )
                }
            }
        }
    }

    var slideIndex by remember(slides.size) { mutableIntStateOf(0) }
    LaunchedEffect(slides.size) {
        if (slides.size <= 1) return@LaunchedEffect
        while (true) {
            delay(6_000L)
            slideIndex = (slideIndex + 1) % slides.size
        }
    }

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

                // 4. ESPN BottomLine-style Single-Game Score Flipper (1 game per transition, 6s pacing)
                AnimatedContent(
                    targetState = currentSlide,
                    transitionSpec = {
                        (slideInVertically(tween(320)) { it } + fadeIn(tween(260))) togetherWith
                            (slideOutVertically(tween(260)) { -it } + fadeOut(tween(200)))
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 16.dp),
                    label = "ticker_scores"
                ) { slide ->
                    Row(
                        modifier = Modifier.fillMaxHeight(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TickerGameItem(
                            game = slide.game,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(Modifier.weight(1f))
                        if (slide.gameCount > 1) {
                            Text(
                                text = "${slide.gameIndex + 1}/${slide.gameCount}",
                                color = DtvChrome.MutedText,
                                fontSize = 11.sp,
                                fontFamily = BarlowCondensedFontFamily,
                                fontWeight = FontWeight.SemiBold
                            )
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
