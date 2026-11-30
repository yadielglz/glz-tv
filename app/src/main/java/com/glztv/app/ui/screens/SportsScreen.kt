package com.glztv.app.ui.screens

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
    val filteredGames = remember(games, selectedFilter) {
        when (selectedFilter) {
            SPORTS_ALL -> games
            SPORTS_LIVE -> games.filter { it.isLive }
            else -> games.filter { it.league == selectedFilter }
        }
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
                val liveCount = games.count { it.isLive }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (loading) "UPDATING…" else "$liveCount LIVE · ${games.size} TODAY",
                        color = DtvChrome.SecondaryText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp
                    )
                    SportsTickerToggleChip(enabled = tickerEnabled, onClick = onToggleTicker)
                    SportsRefreshChip(onClick = onRefresh)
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
                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 14.dp),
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
                        guide = guide,
                        modifier = if (index == 0) Modifier.focusRequester(firstFocus) else Modifier,
                        onClick = { directChannel?.let(onWatchChannel) }
                    )
                }
            }
        }

        if (sportsChannels.isNotEmpty()) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(DtvChrome.Divider))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0E121A))
                    .padding(top = 8.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "DIRECT SPORTS CHANNELS",
                    color = DtvChrome.MutedText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    modifier = Modifier.padding(horizontal = horizontalPad)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = horizontalPad),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(sportsChannels, key = { idx, ch -> "quick-sp-$idx-${ch.id}-${ch.number}" }) { _, ch ->
                        QuickSportsChannelChip(
                            channel = ch,
                            guide = guide,
                            onClick = { onWatchChannel(ch) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DtvSportsTabScoreboardCard(
    game: SportsGame,
    directChannel: Channel?,
    guide: EpgGuide,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val awayInt = game.awayTeam.score.toIntOrNull()
    val homeInt = game.homeTeam.score.toIntOrNull()
    val awayLeading = !game.isUpcoming && ((awayInt != null && homeInt != null && awayInt > homeInt) || game.awayTeam.winner)
    val homeLeading = !game.isUpcoming && ((awayInt != null && homeInt != null && homeInt > awayInt) || game.homeTeam.winner)
    val awayColor = when {
        game.isUpcoming || awayLeading || !homeLeading -> Color.White
        else -> DtvChrome.MutedText
    }
    val homeColor = when {
        game.isUpcoming || homeLeading || !awayLeading -> Color.White
        else -> DtvChrome.MutedText
    }

    val accentColor = when {
        isFocused -> DtvChrome.ElectricBlue
        game.isLive -> DtvChrome.LiveRed
        else -> DtvChrome.CardBorder
    }
    val focusScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isFocused) 1.02f else 1.0f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = 0.72f,
            stiffness = 450f
        ),
        label = "sports_card_scale"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(98.dp)
            .graphicsLayer {
                scaleX = focusScale
                scaleY = focusScale
            }
            .clip(RoundedCornerShape(4.dp))
            .background(if (isFocused) Color.Black else Color.Transparent)
            .then(if (!isFocused) Modifier.background(DtvChrome.CardGradient) else Modifier)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) DtvChrome.ElectricBlue else DtvChrome.CardBorder,
                shape = RoundedCornerShape(4.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> { onClick(); true }
                        else -> false
                    }
                } else false
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    ) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(accentColor))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (game.isLive) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(DtvChrome.LiveRed))
                    }
                    Text(
                        text = game.subLeague,
                        color = DtvChrome.ElectricBlueSoft,
                        fontSize = 10.sp,
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }
                Text(
                    text = game.clockPeriodLabel,
                    color = if (game.isLive) Color(0xFFFCA5A5) else DtvChrome.SecondaryText,
                    fontSize = 11.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }

            // Regular Scoreboard Line with Leader/Winner Highlight: [ TEAM XX - XX TEAM ]
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                if (game.awayTeam.logoUrl.isNotBlank()) {
                    AsyncImage(
                        model = game.awayTeam.logoUrl,
                        contentDescription = game.awayTeam.abbreviation,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    text = game.awayTeam.abbreviation,
                    color = awayColor,
                    fontSize = 17.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = if (awayLeading) FontWeight.Black else FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(Modifier.width(6.dp))
                if (game.isUpcoming) {
                    Text(
                        text = "@",
                        color = DtvChrome.MutedText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = game.awayTeam.score.ifBlank { "0" },
                        color = if (awayLeading) Color(0xFFFFD43B) else awayColor,
                        fontSize = 20.sp,
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = if (awayLeading) FontWeight.Black else FontWeight.SemiBold
                    )
                    Text(
                        text = " - ",
                        color = DtvChrome.MutedText,
                        fontSize = 16.sp,
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = game.homeTeam.score.ifBlank { "0" },
                        color = if (homeLeading) Color(0xFFFFD43B) else homeColor,
                        fontSize = 20.sp,
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = if (homeLeading) FontWeight.Black else FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = game.homeTeam.abbreviation,
                    color = homeColor,
                    fontSize = 17.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = if (homeLeading) FontWeight.Black else FontWeight.Bold,
                    maxLines = 1
                )
                if (game.homeTeam.logoUrl.isNotBlank()) {
                    Spacer(Modifier.width(6.dp))
                    AsyncImage(
                        model = game.homeTeam.logoUrl,
                        contentDescription = game.homeTeam.abbreviation,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Direct Channel Tuning Footer: crisp electric-blue ▶ CH pill vs muted TV: badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (directChannel != null) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (isFocused) DtvChrome.ElectricBlue else DtvChrome.ElectricBlue.copy(alpha = 0.20f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        GoogleTvChannelLogo(channel = directChannel, size = 15.dp, guide = guide, shape = RoundedCornerShape(2.dp))
                        Text(
                            text = buildString {
                                append("▶ ")
                                if (directChannel.number.isNotBlank()) append("CH ${directChannel.number} · ")
                                append(directChannel.callSign.ifBlank { directChannel.name })
                            },
                            color = if (isFocused) Color.White else DtvChrome.ElectricBlueSoft,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = if (isFocused) Color.White else DtvChrome.ElectricBlueSoft,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "WATCH",
                            color = if (isFocused) Color.White else DtvChrome.ElectricBlueSoft,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xFF1A202A))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = game.primaryBroadcast.takeIf { it.isNotBlank() }?.let { "TV: $it" } ?: "SCOREBOARD",
                            color = DtvChrome.MutedText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SportsTickerToggleChip(enabled: Boolean, onClick: () -> Unit) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(
                when {
                    isFocused -> DtvChrome.ElectricBlue
                    enabled -> DtvChrome.ElectricBlue.copy(alpha = 0.25f)
                    else -> Color(0xFF1A202B)
                }
            )
            .border(
                1.dp,
                when {
                    isFocused -> Color.White
                    enabled -> DtvChrome.ElectricBlue
                    else -> DtvChrome.Divider
                },
                RoundedCornerShape(3.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> { onClick(); true }
                        else -> false
                    }
                } else false
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (enabled) DtvChrome.ElectricBlueSoft else DtvChrome.MutedText)
        )
        Text(
            text = if (enabled) "TICKER ON" else "TICKER OFF",
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp
        )
    }
}

@Composable
private fun QuickSportsChannelChip(
    channel: Channel,
    guide: EpgGuide,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(if (isFocused) Color.Black else Color(0xFF151A22))
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) DtvChrome.ElectricBlue else DtvChrome.Divider,
                shape = RoundedCornerShape(4.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> { onClick(); true }
                        else -> false
                    }
                } else false
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        GoogleTvChannelLogo(channel = channel, size = 20.dp, guide = guide, shape = RoundedCornerShape(2.dp))
        if (channel.number.isNotBlank()) {
            Text(
                text = channel.number,
                color = DtvChrome.ElectricBlueSoft,
                fontSize = 11.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = channel.callSign.ifBlank { channel.name },
            color = if (isFocused) Color.White else DtvChrome.PrimaryText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SportsRefreshChip(onClick: () -> Unit) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (isFocused) DtvChrome.ElectricBlue else Color(0xFF1A202B))
            .border(1.dp, if (isFocused) Color.White else DtvChrome.Divider, RoundedCornerShape(3.dp))
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> { onClick(); true }
                        else -> false
                    }
                } else false
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(Icons.Default.Refresh, contentDescription = "Refresh Scores", tint = Color.White, modifier = Modifier.size(12.dp))
        Text("REFRESH", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
    }
}
