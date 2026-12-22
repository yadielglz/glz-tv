package com.glztv.app.ui.screens

import com.glztv.app.data.SportsTeam
import com.glztv.app.ui.theme.DtvSectionHeader
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.components.LookTag
import com.glztv.app.ui.components.LookChip
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.data.SportsChannelMatcher
import com.glztv.app.data.SportsGame
import com.glztv.app.ui.components.GoogleTvChannelLogo
import com.glztv.app.ui.theme.BarlowCondensedFontFamily
import com.glztv.app.ui.theme.DtvBadge
import com.glztv.app.ui.theme.DtvBadgeStyle
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvSegmentedStripBar
import com.glztv.app.ui.theme.LocalTvViewport
import kotlinx.coroutines.delay

private const val SPORTS_ALL = "ALL GAMES"
private const val SPORTS_LIVE = "● LIVE NOW"

/**
 * Dedicated DirecTV HD Sports Tab (v1.48.7.30).
 * Regular scoreboard cards [ TEAM XX - XX TEAM  MM:SS Period ] with direct-to-channel tuning.
 */
@Composable
fun SportsScreen(
    games: List<SportsGame>,
    channels: List<Channel>,
    guide: EpgGuide,
    loading: Boolean,
    tickerEnabled: Boolean = false,
    onToggleTicker: () -> Unit = {},
    onWatchChannel: (Channel) -> Unit,
    onRefresh: () -> Unit,
    topBar: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val viewport = LocalTvViewport.current
    val horizontalPad = viewport.safeHorizontal.coerceAtLeast(28.dp)
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }

    var selectedFilter by remember { mutableStateOf(SPORTS_ALL) }
    val firstFocus = remember { FocusRequester() }

    val hasLive = remember(games) { games.any { it.isLive } }
    val leagues = remember(games) { games.map { it.league }.distinct() }
    val filters = remember(leagues, hasLive) {
        buildList {
            add(SPORTS_ALL)
            if (hasLive) add(SPORTS_LIVE)
            addAll(leagues)
        }
    }
    // Live games you can watch on a channel here come first.
    val filteredGames = remember(games, selectedFilter, channels, guide, now) {
        when (selectedFilter) {
            SPORTS_ALL -> games
            SPORTS_LIVE -> games.filter { it.isLive }
            else -> games.filter { it.league == selectedFilter }
        }.sortedBy { g -> if (g.isLive && SportsChannelMatcher.findDirectChannel(g, channels, guide, now) != null) 0 else 1 }
    }

    val sportsChannels = remember(channels, guide, now) {
        val keywords = listOf("espn", "fox sports", "fs1", "fs2", "tnt", "tbs", "nba", "nfl", "mlb", "nhl", "cbs sports", "tudn", "bein", "golf", "tennis")
        channels.filter { ch ->
            (ch.isLiveEvent() && (ch.eventTitle.isNotBlank() || guide.nowProgrammeForChannel(ch, now) != null)) ||
                ch.group.contains("sport", ignoreCase = true) ||
                keywords.any { ch.name.contains(it, ignoreCase = true) }
        }.take(18)
    }

    LaunchedEffect(filteredGames.size) {
        if (filteredGames.isNotEmpty()) {
            delay(80)
            runCatching { firstFocus.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DtvChrome.ScreenBg)
    ) {
        topBar?.invoke()

        DtvSegmentedStripBar(
            items = filters,
            selectedItem = selectedFilter,
            onSelect = { selectedFilter = it },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LookChip(if (tickerEnabled) "Ticker on" else "Ticker off", onToggleTicker, selected = tickerEnabled, height = 34.dp, fontSize = 14.sp)
                    LookChip(if (loading) "Updating" else "Refresh", onRefresh, icon = Icons.Default.Refresh, height = 34.dp, fontSize = 14.sp)
                }
            }
        )

        if (filteredGames.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (loading) "Loading live sports scoreboards…"
                    else "No scheduled games found for this filter right now.",
                    color = DtvChrome.SecondaryText,
                    fontSize = 15.sp
                )
            }
        } else {
            val cols = if (viewport.widthDp >= 1080.dp) 3 else 2
            LazyVerticalGrid(
                columns = GridCells.Fixed(cols),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                itemsIndexed(filteredGames, key = { idx, g -> "sports-tab-$idx-${g.id}" }) { index, game ->
                    val directChannel = remember(game.id, channels, guide, now) {
                        SportsChannelMatcher.findDirectChannel(game, channels, guide, now)
                    }
                    DtvSportsTabScoreboardCard(
                        game = game,
                        directChannel = directChannel,
                        modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                        onClick = { directChannel?.let(onWatchChannel) }
                    )
                }
            }
        }

        if (sportsChannels.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DtvSectionHeader("Sports channels", horizontalPad = horizontalPad)
                LazyRow(contentPadding = PaddingValues(horizontal = horizontalPad), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(sportsChannels, key = { idx, ch -> "quick-sp-$idx-${ch.id}-${ch.number}" }) { _, ch ->
                        LookChip(
                            listOf(ch.number, ch.callSign.ifBlank { ch.name }).filter { it.isNotBlank() }.joinToString("  "),
                            { onWatchChannel(ch) }, height = 38.dp, fontSize = 15.sp
                        )
                    }
                }
            }
        }
    }
}

/** One game: status and channel on top, the two teams with their scores below. */
@Composable
private fun DtvSportsTabScoreboardCard(
    game: SportsGame,
    directChannel: Channel?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val away = game.awayTeam.score.toIntOrNull()
    val home = game.homeTeam.score.toIntOrNull()
    val awayLeads = !game.isUpcoming && ((away != null && home != null && away > home) || game.awayTeam.winner)
    val homeLeads = !game.isUpcoming && ((away != null && home != null && home > away) || game.homeTeam.winner)
    val radius = GlzLooks.palette.cardRadius
    Column(
        modifier
            .fillMaxWidth()
            .height(126.dp)
            .focusRing(focused, radius)
            .clip(RoundedCornerShape(radius))
            .background(if (focused) DtvChrome.FocusFill else if (game.isLive) DtvChrome.CellFill else DtvChrome.CardFill)
            .tvPressable({ focused = it }, onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (game.isLive) LookTag("Live", fontSize = 12.sp)
            Text(
                listOf(game.subLeague, game.clockPeriodLabel).filter { it.isNotBlank() }.joinToString(", "),
                color = DtvChrome.PrimaryText, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            Text(
                if (directChannel != null) {
                    listOf(directChannel.number, directChannel.callSign.ifBlank { directChannel.name }).filter { it.isNotBlank() }.joinToString(" ")
                } else if (game.primaryBroadcast.isNotBlank()) "on ${game.primaryBroadcast}" else "",
                color = if (directChannel != null) DtvChrome.ElectricBlueSoft else DtvChrome.SecondaryText,
                fontSize = 14.sp, fontWeight = if (directChannel != null) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1
            )
        }
        SportsTeamRow(game.awayTeam, game.isUpcoming, awayLeads, dim = homeLeads)
        SportsTeamRow(game.homeTeam, game.isUpcoming, homeLeads, dim = awayLeads)
    }
}

@Composable
private fun SportsTeamRow(team: SportsTeam, upcoming: Boolean, leads: Boolean, dim: Boolean) {
    val color = if (dim) DtvChrome.SecondaryText else DtvChrome.PrimaryText
    val weight = if (leads || upcoming) FontWeight.Bold else FontWeight.Medium
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (team.logoUrl.isNotBlank()) {
            AsyncImage(team.logoUrl, team.abbreviation, Modifier.size(30.dp), contentScale = ContentScale.Fit)
        }
        Text(
            team.rankedShortName, color = color, fontSize = 18.sp, fontWeight = weight,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        if (!upcoming) {
            Text(
                team.score.ifBlank { "0" }, color = if (leads) DtvChrome.Gold else color, fontSize = 23.sp, fontWeight = weight,
                style = TextStyle(fontFeatureSettings = "tnum"), maxLines = 1
            )
        }
    }
}
