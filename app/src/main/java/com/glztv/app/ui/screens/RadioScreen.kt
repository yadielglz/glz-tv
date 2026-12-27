package com.glztv.app.ui.screens

import androidx.compose.ui.unit.Dp
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.GlzModule
import com.glztv.app.ui.theme.GlzModuleTheme
import com.glztv.app.ui.theme.GlzModuleThemes
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.components.LookChip
import android.view.KeyEvent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.PI
import kotlin.math.sin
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glztv.app.RadioStation
import com.glztv.app.player.RadioPlaybackState
import com.glztv.app.player.RadioPlaybackStatus
import com.glztv.app.player.RadioPlayerController
import com.glztv.app.ui.i18n.LocalGlzStrings
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvSegmentedStripBar
import com.glztv.app.ui.theme.LocalTvViewport
import java.util.Locale

private const val GENRE_ALL = "ALL"
private const val GENRE_FAVORITES = "★ FAVORITES"

/**
 * DirecTV HD Full-Screen Radio Experience (v1.48.4.10).
 *
 * - Shared DirecTV HD Top Command Bar (`Radio` active, no legacy left rail).
 * - DirecTV Segmented Genre Filter Strip + Refresh.
 * - Glossy Dark Now Playing Broadcast Deck with Transport Controls & Sleep Timer.
 * - Dense Hairline-Bordered Broadcast Station Grid with Pure-Black + #1990FF Focus Bar.
 */
@Composable
fun RadioScreen(
    stations: List<RadioStation>,
    playbackState: RadioPlaybackState,
    loading: Boolean,
    fromCache: Boolean,
    favoriteStationKeys: Set<String> = emptySet(),
    onPlayStation: (RadioStation) -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onNextStation: () -> Unit,
    onPreviousStation: () -> Unit,
    onToggleFavorite: (RadioStation) -> Unit = {},
    onCycleSleepTimer: () -> Unit = {},
    onRefreshStations: () -> Unit,
    topBar: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // Settings → Advanced theme.
    val theme = GlzModuleThemes[GlzModule.Radio]
    if (theme != GlzModuleTheme.Standard) {
        ThemedRadio(
            theme, stations, favoriteStationKeys, playbackState, loading,
            RadioActions(onPlayStation, onTogglePlayPause, onStop, onRetry, onNextStation, onPreviousStation, onToggleFavorite, onCycleSleepTimer, onRefreshStations),
            topBar, modifier
        )
        return
    }

    val strings = LocalGlzStrings.current
    val viewport = LocalTvViewport.current
    val horizontalPad = viewport.safeHorizontal.coerceAtLeast(28.dp)

    var selectedGenre by remember { mutableStateOf(GENRE_ALL) }
    val genres = remember(stations, favoriteStationKeys) {
        val raw = stations.mapNotNull { it.genre.trim().takeIf { g -> g.isNotBlank() } }
            .distinctBy { it.lowercase(Locale.ROOT) }
        val hasFavs = stations.any { RadioPlayerController.stationKey(it) in favoriteStationKeys }
        buildList {
            add(GENRE_ALL)
            if (hasFavs) add(GENRE_FAVORITES)
            addAll(raw)
        }
    }

    val filteredStations = remember(stations, selectedGenre, favoriteStationKeys) {
        val base = when (selectedGenre) {
            GENRE_ALL -> stations
            GENRE_FAVORITES -> stations.filter { RadioPlayerController.stationKey(it) in favoriteStationKeys }
            else -> stations.filter { it.genre.equals(selectedGenre, ignoreCase = true) }
        }
        base.sortedByDescending { RadioPlayerController.stationKey(it) in favoriteStationKeys }
    }

    val activeStation = playbackState.station
    val firstStationFocus = remember { FocusRequester() }
    val activeStationFocus = remember { FocusRequester() }

    LaunchedEffect(stations.isNotEmpty(), activeStation?.code) {
        if (stations.isNotEmpty()) {
            val target = if (activeStation != null && filteredStations.any { it.streamUrl == activeStation.streamUrl }) {
                activeStationFocus
            } else {
                firstStationFocus
            }
            runCatching { target.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DtvChrome.ScreenBg)
            .onPreviewKeyEvent { keyEvent ->
                val native = keyEvent.nativeKeyEvent
                if (native.action == KeyEvent.ACTION_DOWN) {
                    when (native.keyCode) {
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { onTogglePlayPause(); true }
                        KeyEvent.KEYCODE_MEDIA_STOP -> { onStop(); true }
                        KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_CHANNEL_UP -> { onNextStation(); true }
                        KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_CHANNEL_DOWN -> { onPreviousStation(); true }
                        else -> false
                    }
                } else false
            }
    ) {
        // 1. Shared DirecTV HD Top Command Bar
        topBar?.invoke()

        // 2. DirecTV Segmented Genre Filter Strip + Refresh
        DtvSegmentedStripBar(
            items = genres,
            selectedItem = selectedGenre,
            onSelect = { selectedGenre = it },
            trailing = {
                DtvRadioTransportButton(
                    icon = Icons.Default.Refresh,
                    label = strings.refresh,
                    active = false,
                    compact = true,
                    onClick = onRefreshStations
                )
            }
        )

        // 3. Glossy Dark Now Playing Broadcast Deck
        val deckHeight = if (viewport.isCompactHeight) 118.dp else 132.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(deckHeight)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPad, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Left: Station Artwork + Broadcast Metadata
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    RadioArt(activeStation?.logoUrl, activeStation?.name, if (viewport.isCompactHeight) 78.dp else 88.dp)

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val statusLabel = when (playbackState.status) {
                            RadioPlaybackStatus.Playing -> "Playing now"
                            RadioPlaybackStatus.Buffering, RadioPlaybackStatus.Reconnecting -> "Connecting"
                            RadioPlaybackStatus.Paused -> "Paused"
                            RadioPlaybackStatus.Error -> "Can't play this station"
                            RadioPlaybackStatus.Idle -> if (loading) "Loading stations" else "${filteredStations.size} stations"
                        }
                        val sleepSecs = playbackState.sleepTimerRemainingSec ?: 0
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = statusLabel,
                                color = if (playbackState.status == RadioPlaybackStatus.Error) DtvChrome.LiveRed else DtvChrome.ElectricBlueSoft,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (activeStation != null && activeStation.bitrateKbps > 0) {
                                Text(
                                    text = "${activeStation.bitrateKbps} kbps",
                                    color = DtvChrome.MutedText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (sleepSecs > 0) {
                                val mins = (sleepSecs + 59) / 60
                                Text(
                                    text = "Sleep in ${mins}m",
                                    color = DtvChrome.Gold,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Text(
                            text = activeStation?.name ?: "Pick a station",
                            color = DtvChrome.PrimaryText,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        val icyLine = listOfNotNull(
                            playbackState.icyArtist?.takeIf { it.isNotBlank() },
                            playbackState.icyTitle?.takeIf { it.isNotBlank() }
                        ).joinToString(" — ").takeIf { it.isNotBlank() }
                        val sub = icyLine
                            ?: activeStation?.genre?.takeIf { it.isNotBlank() }
                            ?: if (fromCache) strings.radioSavedCache else strings.radioSubtitle
                        Text(
                            text = sub,
                            color = DtvChrome.SecondaryText,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Right: DirecTV Transport Controls
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DtvRadioTransportButton(
                        icon = Icons.Default.SkipPrevious,
                        label = null, description = "Previous station",
                        onClick = onPreviousStation
                    )
                    DtvRadioTransportButton(
                        icon = if (playbackState.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        label = if (playbackState.isPlaying) "Pause" else "Play",
                        active = playbackState.isPlaying,
                        onClick = {
                            if (playbackState.status == RadioPlaybackStatus.Error) onRetry()
                            else if (activeStation == null && filteredStations.isNotEmpty()) onPlayStation(filteredStations.first())
                            else onTogglePlayPause()
                        }
                    )
                    DtvRadioTransportButton(
                        icon = Icons.Default.SkipNext,
                        label = null, description = "Next station",
                        onClick = onNextStation
                    )
                    DtvRadioTransportButton(
                        icon = Icons.Default.Stop,
                        label = null, description = "Stop",
                        onClick = onStop
                    )
                    if (activeStation != null) {
                        val isFav = RadioPlayerController.stationKey(activeStation) in favoriteStationKeys
                        DtvRadioTransportButton(
                            icon = if (isFav) Icons.Default.Star else Icons.Outlined.StarOutline,
                            label = null, description = "Favorite",
                            active = isFav,
                            onClick = { onToggleFavorite(activeStation) }
                        )
                    }
                    val sleepRem = playbackState.sleepTimerRemainingSec ?: 0
                    DtvRadioTransportButton(
                        icon = Icons.Default.Timer,
                        label = if (sleepRem > 0) "${(sleepRem + 59) / 60}m" else "Sleep",
                        active = sleepRem > 0,
                        onClick = onCycleSleepTimer
                    )
                }
            }
        }

        // 4. Broadcast Station Grid
        if (loading && filteredStations.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = DtvChrome.ElectricBlue, strokeWidth = 2.5.dp)
            }
        } else if (filteredStations.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No radio stations available.",
                    color = DtvChrome.SecondaryText,
                    fontSize = 14.sp
                )
            }
        } else {
            val columns = if (viewport.widthDp >= 1000.dp) 3 else 2
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    filteredStations,
                    key = { idx, s -> "dtv-rad-$idx-${s.code}-${s.streamUrl}" }
                ) { index, station ->
                    val isCurrent = activeStation?.streamUrl == station.streamUrl
                    val isFav = RadioPlayerController.stationKey(station) in favoriteStationKeys
                    val focusReq = when {
                        isCurrent -> activeStationFocus
                        index == 0 -> firstStationFocus
                        else -> null
                    }
                    DtvRadioStationTile(
                        station = station,
                        isActive = isCurrent && playbackState.isPlaying,
                        isSelected = isCurrent,
                        isFavorite = isFav,
                        modifier = if (focusReq != null) Modifier.focusRequester(focusReq) else Modifier,
                        onClick = { onPlayStation(station) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DtvRadioStationTile(
    station: RadioStation,
    isActive: Boolean,
    isSelected: Boolean,
    isFavorite: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val radius = GlzLooks.palette.cardRadius
    Row(
        modifier
            .fillMaxWidth()
            .height(72.dp)
            .focusRing(focused, radius)
            .clip(RoundedCornerShape(radius))
            .background(if (focused) DtvChrome.FocusFill else if (isSelected) DtvChrome.CellFill else DtvChrome.CardFill)
            .tvPressable({ focused = it }, onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RadioArt(station.logoUrl, station.name, 48.dp)
        Column(Modifier.weight(1f)) {
            Text(
                station.name, color = if (isSelected) DtvChrome.ElectricBlueSoft else DtvChrome.PrimaryText,
                fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            val sub = if (isActive) "Playing now" else station.genre
            if (sub.isNotBlank()) Text(sub, color = DtvChrome.SecondaryText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (isActive) {
            com.glztv.app.ui.components.AnimatedEqualizerBars(active = true, color = DtvChrome.ElectricBlueSoft, height = 16.dp)
        } else if (isFavorite) {
            Icon(Icons.Default.Star, "Favorite", tint = DtvChrome.Gold, modifier = Modifier.size(18.dp))
        }
    }
}

/** Station logo, or a radio icon on the look's color. */
@Composable
internal fun RadioArt(logoUrl: String?, name: String?, size: Dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(GlzLooks.palette.radius)).background(DtvChrome.FocusFill),
        contentAlignment = Alignment.Center
    ) {
        if (!logoUrl.isNullOrBlank()) AsyncImage(logoUrl, name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else Icon(Icons.Default.Radio, null, tint = DtvChrome.ElectricBlueSoft, modifier = Modifier.size(size * 0.45f))
    }
}

@Composable
private fun DtvRadioTransportButton(
    icon: ImageVector,
    label: String?,
    description: String? = label,
    active: Boolean = false,
    compact: Boolean = false,
    onClick: () -> Unit
) = LookChip(
    label = label, onClick = onClick, icon = icon, selected = active,
    height = if (compact) 34.dp else 42.dp, fontSize = 15.sp, contentDescription = description
)

@Composable
fun AudioSpectrumVisualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    isBuffering: Boolean = false,
    barCount: Int = 12,
    barColor: Color = MaterialTheme.colorScheme.primary,
    secondaryColor: Color = MaterialTheme.colorScheme.secondary,
) {
    val active = isPlaying || isBuffering
    val phase = if (active) {
        val transition = rememberInfiniteTransition(label = "AudioSpectrumPhase")
        val p by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2.0 * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (isBuffering) 1600 else 1100,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Restart
            ),
            label = "phase"
        )
        p
    } else {
        0f
    }

    val energy by animateFloatAsState(
        targetValue = when {
            isPlaying -> 1f
            isBuffering -> 0.42f
            else -> 0.14f
        },
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "spectrum-energy"
    )

    Canvas(modifier = modifier) {
        val count = barCount.coerceAtLeast(3)
        val gap = (size.width / (count * 3.2f)).coerceIn(2.dp.toPx(), 5.dp.toPx())
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)

        for (i in 0 until count) {
            val freq = 1.0f + (i % 3) * 0.45f
            val offset = i * 0.65f
            val wave = if (active) {
                0.5f + 0.5f * sin(phase * freq + offset)
            } else {
                0.2f + 0.15f * sin(i * 0.9f)
            }
            val heightFrac = (0.14f + wave * 0.86f * energy).coerceIn(0.12f, 1.0f)
            val barH = size.height * heightFrac
            val x = i * (barWidth + gap)
            val y = size.height - barH
            val blend = i.toFloat() / (count - 1).coerceAtLeast(1)
            val color = Color(
                red = barColor.red + (secondaryColor.red - barColor.red) * blend * 0.45f,
                green = barColor.green + (secondaryColor.green - barColor.green) * blend * 0.45f,
                blue = barColor.blue + (secondaryColor.blue - barColor.blue) * blend * 0.45f,
                alpha = if (isPlaying) 0.92f else 0.50f
            )
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = radius
            )
        }
    }
}
