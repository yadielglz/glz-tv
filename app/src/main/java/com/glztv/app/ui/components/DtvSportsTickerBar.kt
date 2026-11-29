package com.glztv.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.data.SportsGame
import com.glztv.app.ui.theme.BarlowCondensedFontFamily
import com.glztv.app.ui.theme.DtvChrome

/**
 * Ultra-compact 28dp DirecTV-style bottom Live Sports Score Ticker for fullscreen Live TV.
 * Scrolls live & today's games formatted as [ LEAGUE · TEAM XX - XX TEAM  MM:SS Period ]
 * without obstructing gameplay or lower-third broadcasts.
 */
@Composable
fun DtvSportsTickerBar(
    games: List<SportsGame>,
    modifier: Modifier = Modifier
) {
    val tickerText = remember(games) {
        if (games.isEmpty()) return@remember ""
        games.take(20).joinToString("     ◆     ") { game ->
            val livePrefix = if (game.isLive) "● " else ""
            "$livePrefix${game.subLeague}  ${game.regularScoreLine}  ${game.clockPeriodLabel}"
        }
    }
    if (tickerText.isEmpty()) return

    val hasLive = remember(games) { games.any { it.isLive } }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .background(
                Brush.horizontalGradient(
                    listOf(Color(0xEB0A0D13), Color(0xF00E131C), Color(0xEB0A0D13))
                )
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Left GLZ SPORTS pill
        Row(
            modifier = Modifier
                .background(DtvChrome.ElectricBlue)
                .height(28.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (hasLive) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }
            Text(
                text = "GLZ SPORTS",
                color = Color.White,
                fontSize = 11.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.9.sp
            )
        }

        // Smooth scrolling marquee of scores
        Text(
            text = "    $tickerText    ",
            color = DtvChrome.PrimaryText,
            fontSize = 13.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            maxLines = 1,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
                .basicMarquee(
                    iterations = Int.MAX_VALUE,
                    initialDelayMillis = 400,
                    velocity = 54.dp
                )
        )
    }
}
