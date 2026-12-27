package com.glztv.app.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glztv.app.RadioStation
import com.glztv.app.player.RadioPlaybackState
import com.glztv.app.player.RadioPlaybackStatus
import com.glztv.app.player.RadioPlayerController
import com.glztv.app.ui.components.AnimatedEqualizerBars
import com.glztv.app.ui.components.DialNeedle
import com.glztv.app.ui.components.DialTicks
import com.glztv.app.ui.components.FocusWhenOpen
import com.glztv.app.ui.components.IndexMenu
import com.glztv.app.ui.components.LookChip
import com.glztv.app.ui.components.ModuleEmpty
import com.glztv.app.ui.components.OkHints
import com.glztv.app.ui.components.artColor
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.components.numberKey
import com.glztv.app.ui.components.stepWithDpad
import com.glztv.app.ui.components.tvHoldable
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.GlzModuleTheme
import com.glztv.app.ui.theme.LocalTvViewport
import kotlinx.coroutines.delay
import java.util.Locale

/** A station's place on the dial. The Hub sends it inside the name: "FM 92.5 | RADIO ORO". */
internal data class StationDial(val band: String?, val frequency: Float?, val name: String) {
    val number: String? get() = frequency?.let { if (band == "AM") it.toInt().toString() else String.format(Locale.US, "%.1f", it) }
}

private val DIAL_NAME = Regex("""^\s*(AM|FM)\s*(\d{2,4}(?:\.\d+)?)(?![\d.])[\s|:–-]*(.*)$""", RegexOption.IGNORE_CASE)

internal fun stationDial(rawName: String): StationDial {
    val none = StationDial(null, null, rawName.trim())
    val (band, digits, rest) = DIAL_NAME.find(rawName)?.destructured ?: return none
    val frequency = digits.toFloatOrNull() ?: return none
    val fm = band.equals("FM", ignoreCase = true)
    if (if (fm) frequency !in 76f..108f else frequency !in 520f..1710f) return none
    return StationDial(band.uppercase(Locale.ROOT), frequency, rest.trim().ifBlank { rawName.trim() })
}

internal data class TunedStation(val station: RadioStation, val key: String, val dial: StationDial, val favorite: Boolean)
internal data class RadioBand(val id: String, val label: String, val stations: List<TunedStation>)

private val PLAIN_GENRE = Regex("""^((am|fm)\s+)?radio$""", RegexOption.IGNORE_CASE)

/** All, favorites, FM, AM, online, then the genres that say more than "FM Radio". By frequency; empty ones are left out. */
internal fun radioBands(stations: List<RadioStation>, favorites: Set<String>): List<RadioBand> {
    val tuned = stations.map { s -> RadioPlayerController.stationKey(s).let { TunedStation(s, it, stationDial(s.name), it in favorites) } }
        .sortedWith(compareBy<TunedStation>({ listOf("FM", "AM").indexOf(it.dial.band).let { b -> if (b < 0) 2 else b } }, { it.dial.frequency ?: 0f }))
    return buildList {
        add(RadioBand("all", "All", tuned))
        add(RadioBand("favorites", "Favorites", tuned.filter { it.favorite }))
        add(RadioBand("FM", "FM", tuned.filter { it.dial.band == "FM" }))
        add(RadioBand("AM", "AM", tuned.filter { it.dial.band == "AM" }))
        add(RadioBand("online", "Online", tuned.filter { it.dial.band == null }))
        tuned.map { it.station.genre.trim() }.filter { it.isNotBlank() && !PLAIN_GENRE.matches(it) }.distinctBy { it.lowercase(Locale.ROOT) }.forEach { genre ->
            add(RadioBand("g:$genre", genre, tuned.filter { it.station.genre.trim().equals(genre, ignoreCase = true) }))
        }
    }.filter { it.stations.isNotEmpty() }
}

/** The keys under the dial: favorites, or the first stations until there are some. */
internal fun radioPresets(all: List<TunedStation>, max: Int = 6): List<TunedStation> = all.filter { it.favorite }.ifEmpty { all }.take(max)

internal class RadioActions(
    val play: (RadioStation) -> Unit, val toggle: () -> Unit, val stop: () -> Unit, val retry: () -> Unit,
    val next: () -> Unit, val previous: () -> Unit, val favorite: (RadioStation) -> Unit, val sleep: () -> Unit, val refresh: () -> Unit
)

@Composable
internal fun ThemedRadio(
    theme: GlzModuleTheme, stations: List<RadioStation>, favorites: Set<String>, state: RadioPlaybackState, loading: Boolean,
    actions: RadioActions, topBar: (@Composable () -> Unit)?, modifier: Modifier = Modifier
) {
    val bands = remember(stations, favorites) { radioBands(stations, favorites) }
    val pad = LocalTvViewport.current.safeHorizontal.coerceAtLeast(28.dp)
    Column(
        modifier.fillMaxSize().background(DtvChrome.ScreenBg).onPreviewKeyEvent { event ->
            val native = event.nativeKeyEvent
            if (native.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
            when (native.keyCode) {
                KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { actions.toggle(); true }
                KeyEvent.KEYCODE_MEDIA_STOP -> { actions.stop(); true }
                KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_CHANNEL_UP -> { actions.next(); true }
                KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_CHANNEL_DOWN -> { actions.previous(); true }
                else -> false
            }
        }
    ) {
        topBar?.invoke()
        if (bands.isEmpty()) {
            ModuleEmpty(if (loading) "Loading stations" else "No radio stations available.")
            return@Column
        }
        when (theme) {
            GlzModuleTheme.Index -> IndexRadio(bands, state, actions, pad)
            GlzModuleTheme.Dial -> DialRadio(bands, state, actions, pad)
            else -> StageRadio(bands, state, actions, pad)
        }
    }
}

private fun RadioPlaybackState.plays(item: TunedStation) = isActive && station?.streamUrl == item.station.streamUrl

private fun statusLine(state: RadioPlaybackState): String = when (state.status) {
    RadioPlaybackStatus.Playing -> "Playing now"
    RadioPlaybackStatus.Buffering, RadioPlaybackStatus.Reconnecting -> "Connecting"
    RadioPlaybackStatus.Paused -> "Paused"
    RadioPlaybackStatus.Error -> "Can't play this station"
    RadioPlaybackStatus.Idle -> ""
}

private fun songLine(state: RadioPlaybackState): String =
    listOfNotNull(state.icyArtist?.takeIf { it.isNotBlank() }, state.icyTitle?.takeIf { it.isNotBlank() }).joinToString(", ")

private fun okHint(item: TunedStation, state: RadioPlaybackState) =
    if (!state.plays(item)) "OK plays" else if (state.isPlaying) "OK pauses" else "OK plays"

private fun favoriteHint(item: TunedStation) = if (item.favorite) "Hold OK to remove from favorites" else "Hold OK to add to favorites"

private fun RadioActions.ok(item: TunedStation, state: RadioPlaybackState) = when {
    !state.plays(item) -> play(item.station)
    state.status == RadioPlaybackStatus.Error -> retry()
    else -> toggle()
}

/** Which station takes the focus when [key] leaves the favorites that are on screen, or null if it stays. */
internal fun focusAfterRemoval(band: RadioBand, key: String): String? {
    val i = band.stations.indexOfFirst { it.key == key }
    if (band.id != "favorites" || i < 0) return null
    // The last favorite closes the band, and "All" opens on that station.
    return (band.stations.getOrNull(i + 1) ?: band.stations.getOrNull(i - 1) ?: band.stations[i]).key
}

/** Brings the focus to [key] once it is on screen, then forgets it. */
@Composable
private fun FocusMoved(key: String?, stations: List<TunedStation>, target: FocusRequester, done: () -> Unit) = LaunchedEffect(key, stations) {
    if (key != null) {
        delay(80L)
        runCatching { target.requestFocus() }
        done()
    }
}

/** Buttons for the station that plays. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Transport(bands: List<RadioBand>, state: RadioPlaybackState, actions: RadioActions, modifier: Modifier = Modifier, alignment: Alignment.Horizontal = Alignment.Start) {
    val station = state.station
    val favorite = station != null && bands.first().stations.any { it.favorite && it.station.streamUrl == station.streamUrl }
    val sleep = state.sleepTimerRemainingSec ?: 0
    val refreshFocus = remember { FocusRequester() }
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp, alignment), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.isActive && station != null) {
            LookChip(
                null, { if (state.status == RadioPlaybackStatus.Error) actions.retry() else actions.toggle() }, height = 38.dp,
                icon = if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (state.isPlaying) "Pause" else "Play"
            )
            LookChip(null, actions.previous, icon = Icons.Default.SkipPrevious, height = 38.dp, contentDescription = "Previous station")
            LookChip(null, actions.next, icon = Icons.Default.SkipNext, height = 38.dp, contentDescription = "Next station")
            LookChip(null, {
                // These buttons go away with the station, so the focus goes to the one that stays.
                runCatching { refreshFocus.requestFocus() }
                actions.stop()
            }, icon = Icons.Default.Stop, height = 38.dp, contentDescription = "Stop")
            LookChip(
                null, { actions.favorite(station) }, icon = if (favorite) Icons.Default.Star else Icons.Outlined.StarOutline, selected = favorite,
                height = 38.dp, contentDescription = "Favorite"
            )
            LookChip(if (sleep > 0) "${(sleep + 59) / 60}m" else "Sleep", actions.sleep, icon = Icons.Default.Timer, selected = sleep > 0, height = 38.dp, fontSize = 15.sp)
        }
        LookChip(null, actions.refresh, Modifier.focusRequester(refreshFocus), icon = Icons.Default.Refresh, height = 38.dp, contentDescription = "Refresh stations")
    }
}

/** Logo on a dark box, since most are made for dark backgrounds. Nothing for a station without one. */
@Composable
private fun StationLogo(item: TunedStation, size: Dp) {
    val url = item.station.logoUrl
    if (!url.isNullOrBlank()) Box(Modifier.size(size).clip(RoundedCornerShape(GlzLooks.palette.cardRadius)).background(Color.Black.copy(alpha = 0.28f))) {
        AsyncImage(url, item.dial.name, Modifier.fillMaxSize().padding(size * 0.08f), contentScale = ContentScale.Fit)
    }
}

// Stage

@Composable
private fun StageRadio(bands: List<RadioBand>, state: RadioPlaybackState, actions: RadioActions, pad: Dp) {
    val all = bands.first().stations
    var bandId by remember { mutableStateOf((bands.firstOrNull { b -> b.id == "favorites" && (!state.isActive || b.stations.any(state::plays)) } ?: bands.first()).id) }
    val band = bands.firstOrNull { it.id == bandId } ?: bands.first()
    var shownKey by remember { mutableStateOf((band.stations.firstOrNull(state::plays) ?: band.stations.first()).key) }
    val shown = all.firstOrNull { it.key == shownKey } ?: band.stations.first()
    val firstFocus = remember { FocusRequester() }
    var moveTo by remember { mutableStateOf<String?>(null) }
    FocusWhenOpen(firstFocus)
    FocusMoved(moveTo, band.stations, firstFocus) { moveTo = null }
    val color by animateColorAsState(artColor(shown.dial.name), label = "stage-color")
    val compact = LocalTvViewport.current.isCompactHeight
    val plays = state.plays(shown)
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp).weight(1f).background(color).padding(horizontal = pad),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(Modifier.weight(1f)) {
                BigDial(shown.dial, if (compact) 72 else 116, Color.White)
                if (shown.dial.number != null) Text(
                    shown.dial.name, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                val line = if (plays) listOf(statusLine(state), songLine(state)).filter { it.isNotBlank() }.joinToString("  ·  ") else "${okHint(shown, state)}  ·  ${favoriteHint(shown)}"
                Text(line, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                Transport(bands, state, actions, Modifier.padding(top = 14.dp))
            }
            StationLogo(shown, if (compact) 120.dp else 190.dp)
        }
        LazyRow(
            Modifier.fillMaxWidth().padding(top = 12.dp), contentPadding = PaddingValues(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(bands, key = { _, b -> b.id }) { _, b -> LookChip(b.label, { bandId = b.id }, selected = b.id == band.id, height = 32.dp, fontSize = 15.sp) }
        }
        key(band.id) {
            val start = remember { band.stations.indexOfFirst { it.key == shownKey }.coerceAtLeast(0) }
            val startKey = remember { band.stations[start].key }
            LazyRow(
                Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 22.dp), state = rememberLazyListState(start),
                contentPadding = PaddingValues(horizontal = pad, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(band.stations, key = { s -> s.key + s.station.streamUrl }) { s ->
                    StationKey(
                        s, state, actions, Modifier.width(150.dp).then(if (s.key == (moveTo ?: startKey)) Modifier.focusRequester(firstFocus) else Modifier),
                        onHold = { moveTo = focusAfterRemoval(band, s.key); actions.favorite(s.station) }
                    ) { shownKey = s.key }
                }
            }
        }
    }
}

@Composable
private fun BigDial(dial: StationDial, size: Int, color: Color) = Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    val number = dial.number
    val fontSize = if (number == null) size * 0.48f else size.toFloat()
    Text(
        number ?: dial.name, color = color, fontSize = fontSize.sp, lineHeight = (fontSize * 1.05f).sp, fontWeight = FontWeight.Bold,
        letterSpacing = if (number == null) 0.sp else (-2).sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
    )
    if (number != null) Text(dial.band.orEmpty(), color = color, fontSize = (size * 0.24f).sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = (size * 0.16f).dp))
}

/** A station as a key: its number, its name, and the key's own number on the Dial. */
@Composable
private fun StationKey(item: TunedStation, state: RadioPlaybackState, actions: RadioActions, modifier: Modifier, preset: Int? = null, onHold: () -> Unit, onFocused: () -> Unit = {}) {
    var focused by remember { mutableStateOf(false) }
    val radius = GlzLooks.palette.cardRadius
    Column(
        modifier
            .height(84.dp)
            .focusRing(focused, radius)
            .clip(RoundedCornerShape(radius))
            .background(if (focused) DtvChrome.FocusFill else DtvChrome.CardFill)
            .tvHoldable({ now ->
                if (now && !focused) onFocused()
                focused = now
            }, { actions.ok(item, state) }, onHold)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                item.dial.number ?: "Online", color = DtvChrome.PrimaryText, fontSize = if (item.dial.number == null) 18.sp else 24.sp,
                fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.weight(1f)
            )
            when {
                state.plays(item) && state.isPlaying -> AnimatedEqualizerBars(active = true, color = DtvChrome.ElectricBlueSoft, height = 15.dp)
                preset != null -> Text("$preset", color = DtvChrome.ElectricBlueSoft, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                item.favorite -> Icon(Icons.Default.Star, "Favorite", tint = DtvChrome.Gold, modifier = Modifier.size(16.dp))
            }
        }
        Text(
            item.dial.name, color = if (focused) DtvChrome.PrimaryText else DtvChrome.SecondaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

// Index

@Composable
private fun IndexRadio(bands: List<RadioBand>, state: RadioPlaybackState, actions: RadioActions, pad: Dp) {
    var bandId by remember { mutableStateOf(bands.first().id) }
    val band = bands.firstOrNull { it.id == bandId } ?: bands.first()
    var shownKey by remember { mutableStateOf<String?>(null) }
    val shown = band.stations.firstOrNull { it.key == shownKey } ?: band.stations.first()
    // The panel is for what plays: its buttons act on that. Until then it tells about the station that has the focus.
    val panel = bands.first().stations.firstOrNull(state::plays) ?: shown
    val menuFocus = remember { FocusRequester() }
    val firstFocus = remember { FocusRequester() }
    var moveTo by remember { mutableStateOf<String?>(null) }
    FocusWhenOpen(firstFocus)
    FocusMoved(moveTo, band.stations, firstFocus) { moveTo = null }
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = pad, end = pad, top = 10.dp)) {
        val narrow = maxWidth < 800.dp
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            IndexMenu(bands, band, { it.label }, { bandId = it.id }, menuFocus, Modifier.width(if (narrow) 120.dp else 150.dp).fillMaxHeight())
            key(band.id) {
                val start = remember { band.stations.indexOfFirst(state::plays).coerceAtLeast(0) }
                val startKey = remember { band.stations[start].key }
                LazyColumn(
                    Modifier.weight(1f).fillMaxHeight(), state = rememberLazyListState((start - 3).coerceAtLeast(0)),
                    contentPadding = PaddingValues(top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(band.stations, key = { s -> s.key + s.station.streamUrl }) { s ->
                        StationRow(
                            s, state, actions, if (s.key == (moveTo ?: startKey)) Modifier.focusRequester(firstFocus) else Modifier,
                            { moveTo = focusAfterRemoval(band, s.key); actions.favorite(s.station) }
                        ) { shownKey = s.key }
                    }
                }
            }
            Column(
                Modifier.width(if (narrow) 226.dp else 268.dp).fillMaxHeight().padding(top = 6.dp, bottom = 20.dp)
                    .clip(RoundedCornerShape(GlzLooks.palette.cardRadius)).background(DtvChrome.CardFill)
            ) {
                Box(Modifier.fillMaxWidth().height(150.dp).background(artColor(panel.dial.name)), contentAlignment = Alignment.Center) {
                    if (!panel.station.logoUrl.isNullOrBlank()) StationLogo(panel, 118.dp) else BigDial(panel.dial, 60, Color.White)
                }
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(listOfNotNull(panel.dial.band, panel.dial.number).joinToString(" ").ifBlank { "Online" }, color = DtvChrome.ElectricBlueSoft, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(panel.dial.name, color = DtvChrome.PrimaryText, fontSize = 23.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (state.plays(panel)) Text(
                        listOf(statusLine(state), songLine(state)).filter { it.isNotBlank() }.joinToString("\n"),
                        color = DtvChrome.SecondaryText, fontSize = 15.sp, lineHeight = 20.sp, maxLines = 3, overflow = TextOverflow.Ellipsis
                    ) else {
                        OkHints(okHint(panel, state), null)
                        OkHints(favoriteHint(panel), null)
                    }
                    Transport(bands, state, actions, Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun StationRow(item: TunedStation, state: RadioPlaybackState, actions: RadioActions, modifier: Modifier, onHold: () -> Unit, onFocused: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val soft = if (focused) DtvChrome.OnAccent else DtvChrome.ElectricBlueSoft
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(GlzLooks.palette.radius))
            .background(if (focused) DtvChrome.ElectricBlue else DtvChrome.CardFill)
            .tvHoldable({ now ->
                if (now && !focused) onFocused()
                focused = now
            }, { actions.ok(item, state) }, onHold)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item.dial.number?.let {
            Text(it, color = if (focused) DtvChrome.OnAccent else DtvChrome.PrimaryText, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.width(74.dp))
        }
        Text(
            item.dial.name, color = if (focused) DtvChrome.OnAccent else DtvChrome.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        if (state.plays(item)) Text(statusLine(state).removeSuffix(" now"), color = soft, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = 10.dp))
        if (item.favorite) Icon(Icons.Default.Star, "Favorite", tint = if (focused) DtvChrome.OnAccent else DtvChrome.Gold, modifier = Modifier.padding(start = 10.dp).size(16.dp))
    }
}

// Dial

@Composable
private fun DialRadio(bands: List<RadioBand>, state: RadioPlaybackState, actions: RadioActions, pad: Dp) {
    val all = bands.first().stations
    // One tape per band: FM and AM don't share a scale, and online stations have none.
    val tapes = remember(bands) { bands.filter { it.id == "FM" || it.id == "AM" || it.id == "online" } }
    var shownKey by remember { mutableStateOf((all.firstOrNull(state::plays) ?: tapes.first().stations.first()).key) }
    val tape = tapes.firstOrNull { b -> b.stations.any { it.key == shownKey } } ?: tapes.first()
    val index = tape.stations.indexOfFirst { it.key == shownKey }.coerceAtLeast(0)
    val shown = tape.stations[index]
    val presets = remember(bands) { radioPresets(all) }
    val dialFocus = remember { FocusRequester() }
    FocusWhenOpen(dialFocus)
    // Next, previous and the keys below move the dial too.
    val playing = state.station?.takeIf { state.isActive }?.let { RadioPlayerController.stationKey(it) }
    LaunchedEffect(playing) { if (playing != null && all.any { it.key == playing }) shownKey = playing }
    val compact = LocalTvViewport.current.isCompactHeight
    Column(
        Modifier.fillMaxSize().onPreviewKeyEvent { event ->
            val preset = numberKey(event.nativeKeyEvent.keyCode)?.let { presets.getOrNull(it - 1) } ?: return@onPreviewKeyEvent false
            if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && event.nativeKeyEvent.repeatCount == 0) actions.play(preset.station)
            true
        }
    ) {
        Row(Modifier.fillMaxWidth().weight(1f).padding(horizontal = pad), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.width(196.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (shown.dial.number != null) Text(shown.dial.name, color = DtvChrome.PrimaryText, fontSize = 25.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (state.plays(shown)) Text(statusLine(state), color = DtvChrome.SecondaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                if (tapes.size > 1) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tapes.forEach { b -> LookChip(b.label, { if (b != tape) shownKey = b.stations.first().key }, selected = b == tape, height = 34.dp, fontSize = 14.sp) }
                }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                BigDial(shown.dial, if (compact) 76 else 112, DtvChrome.PrimaryText)
                val song = if (state.plays(shown)) songLine(state) else ""
                if (song.isNotBlank()) Text(song, color = DtvChrome.PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                else OkHints(okHint(shown, state), favoriteHint(shown), align = TextAlign.Center)
            }
            Transport(bands, state, actions, Modifier.width(196.dp), Alignment.End)
        }
        key(tape.id) {
            RadioTape(tape, index, { shownKey = tape.stations[it].key }, { actions.ok(shown, state) }, { actions.favorite(shown.station) }, Modifier.focusRequester(dialFocus))
        }
        Row(Modifier.fillMaxWidth().padding(start = pad, end = pad, top = 18.dp, bottom = 26.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            presets.forEachIndexed { i, s ->
                StationKey(s, state, actions, Modifier.weight(1f), preset = i + 1, onHold = {
                    // The key under the focus is about to go away.
                    if (i == presets.lastIndex || !s.favorite) runCatching { dialFocus.requestFocus() }
                    actions.favorite(s.station)
                })
            }
        }
    }
}

/** Where a band's stations stand on its tape, in ticks: 0.2 MHz on FM, 10 kHz on AM, ten ticks apart online. */
internal fun tapeTicks(band: RadioBand): List<Float> = band.stations.mapIndexed { i, s ->
    val f = s.dial.frequency
    if (f == null) i * 10f else if (s.dial.band == "AM") f / 10f else f * 5f
}

@Composable
private fun RadioTape(
    band: RadioBand, index: Int, onIndex: (Int) -> Unit, onOk: () -> Unit, onHold: () -> Unit, modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val ticks = remember(band) { tapeTicks(band) }
    val at = animateFloatAsState(ticks[index], spring(stiffness = 420f), label = "radio-tape")
    val fm = band.id == "FM"
    val online = band.id == "online"
    val tick = 18.dp
    val tickPx = with(LocalDensity.current) { tick.toPx() }
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(124.dp)
            .background(if (focused) DtvChrome.CellFill else DtvChrome.CardFill)
            .stepWithDpad(index, ticks.size, onIndex)
            .tvHoldable({ focused = it }, onOk, onHold)
            .clipToBounds()
    ) {
        val reach = (maxWidth / tick / 2).toInt() + 5
        val long = if (fm) 5 else 10
        // Names above, each no wider than the way to its neighbors.
        band.stations.forEachIndexed { i, s ->
            if (kotlin.math.abs(ticks[i] - ticks[index]) > reach + 40) return@forEachIndexed
            val room = listOfNotNull(ticks.getOrNull(i - 1)?.let { ticks[i] - it }, ticks.getOrNull(i + 1)?.let { it - ticks[i] }).minOrNull() ?: 10f
            Column(
                Modifier.align(Alignment.TopCenter).padding(top = 12.dp).width((tick * room - 6.dp).coerceIn(20.dp, 170.dp)).graphicsLayer { translationX = (ticks[i] - at.value) * tickPx },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    if (i == index) "" else s.dial.name, color = DtvChrome.PrimaryText, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Box(Modifier.size(9.dp).clip(CircleShape).background(DtvChrome.ElectricBlueSoft))
            }
        }
        if (!online) {
            val from = Math.floorDiv(ticks[index].toInt() - reach, long)
            for (n in from..from + 2 * reach / long + 2) {
                val mark = n * long
                Text(
                    "${if (fm) mark / 5 else mark * 10}", color = DtvChrome.SecondaryText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).width(60.dp).graphicsLayer { translationX = (mark - at.value) * tickPx }
                )
            }
        }
        DialTicks(Modifier.fillMaxWidth().align(Alignment.BottomCenter).padding(bottom = 32.dp).height(32.dp), tick, long) { at.value }
        DialNeedle(Modifier.align(Alignment.TopCenter).padding(top = 8.dp).height(88.dp))
        if (focused) Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            repeat(2) { Spacer(Modifier.fillMaxWidth().height(3.dp).background(DtvChrome.ElectricBlue)) }
        }
    }
}
