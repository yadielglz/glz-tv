package com.glztv.app.ui.mobile

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.GlzHubManager.VodProgressEntry
import com.glztv.app.Movie
import com.glztv.app.R
import com.glztv.app.RadioStation
import com.glztv.app.data.SportsChannelMatcher
import com.glztv.app.data.SportsGame
import com.glztv.app.data.SportsTeam
import com.glztv.app.model.WeatherInfo
import com.glztv.app.player.HomeBackExitAction
import com.glztv.app.player.PlaybackControlState
import com.glztv.app.player.PlaybackLifecyclePolicy
import com.glztv.app.player.RadioPlaybackState
import com.glztv.app.ui.components.ExitAppConfirmationDialog
import com.glztv.app.ui.components.LookTag
import com.glztv.app.ui.components.ShowArt
import com.glztv.app.ui.components.YouTubePlayerScreen
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.formatDtvCompactTime
import kotlinx.coroutines.delay

enum class MobileTab(val en: String, val es: String) {
    Home("Home", "Inicio"),
    Guide("Guide", "Guía"),
    Movies("Movies", "Películas"),
    Radio("Radio", "Radio")
}

/** A page opened on top of the current tab. */
internal sealed interface MobilePage {
    data object Search : MobilePage
    data object Weather : MobilePage
    data class Film(val movie: Movie) : MobilePage
    data class Series(val key: String) : MobilePage
}

private val TabBarHeight = 58.dp
private val MiniHeight = 68.dp
private val MiniMargin = 10.dp

/**
 * The phone app: four tabs, the pages above them, and the players.
 *
 * Live TV has one [videoPlayerSlot] for as long as a channel is on. [playerExpanded] only changes where it is drawn
 * (top of the player page, full screen, or the mini player above the tabs), so shrinking it never restarts the stream.
 */
@Composable
fun GlzMobileRoot(
    channels: List<Channel>,
    guide: EpgGuide,
    sportsGames: List<SportsGame>,
    movies: List<Movie>,
    vodProgress: Map<String, VodProgressEntry>,
    radioStations: List<RadioStation>,
    radio: RadioPlaybackState,
    favorites: Set<String>,
    recentChannels: List<Channel>,
    weather: WeatherInfo?,
    loading: Boolean,
    hasUpdate: Boolean,
    captionsEnabled: Boolean,
    sleepTimerRemainingMinutes: Int?,
    /** The channel that is on, or null. */
    liveChannel: Channel?,
    playerExpanded: Boolean,
    selectedMovie: Movie?,
    onWatchChannel: (Channel) -> Unit,
    onPreviousChannel: () -> Unit,
    onExpandPlayer: () -> Unit,
    onMinimizePlayer: () -> Unit,
    onCloseLive: () -> Unit,
    onPlayMovie: (movie: Movie, fromStart: Boolean) -> Unit,
    onExitMoviePlayer: () -> Unit,
    onPlayRadio: (RadioStation) -> Unit,
    onToggleRadioPlayPause: () -> Unit,
    onStopRadio: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onToggleCaptions: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onOpenSettings: () -> Unit,
    videoPlayerSlot: @Composable (channel: Channel, control: PlaybackControlState, mini: Boolean, modifier: Modifier) -> Unit,
    moviePlayerSlot: @Composable (Movie, PlaybackControlState, Modifier) -> Unit,
    youtubeResumeSec: (movieId: String) -> Int = { 0 },
    onYouTubeProgress: (movieId: String, positionSec: Int, durationSec: Int, title: String, posterUrl: String) -> Unit = { _, _, _, _, _ -> }
) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(MobileTab.Home) }
    var page by remember { mutableStateOf<MobilePage?>(null) }
    var category by remember { mutableStateOf(FILTER_ALL) }
    var query by remember { mutableStateOf("") }
    var exitDialog by remember { mutableStateOf<HomeBackExitAction?>(null) }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val tabStates = rememberSaveableStateHolder()
    val catalog = remember(movies) { mobileCatalog(movies) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            now = System.currentTimeMillis()
        }
    }

    if (selectedMovie != null) {
        // YouTube titles use YouTube's own player.
        if (selectedMovie.isYouTube) Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black).statusBarsPadding().navigationBarsPadding()) {
            YouTubePlayerScreen(
                movie = selectedMovie,
                initialResumePositionSec = youtubeResumeSec(selectedMovie.id),
                onVodProgressUpdate = onYouTubeProgress,
                onExit = onExitMoviePlayer
            )
        } else MobileMoviePlayerScreen(
            movie = selectedMovie,
            captionsEnabled = captionsEnabled,
            sleepTimerRemainingMinutes = sleepTimerRemainingMinutes,
            onToggleCaptions = onToggleCaptions,
            onCycleSleepTimer = onCycleSleepTimer,
            onExit = onExitMoviePlayer,
            moviePlayerSlot = moviePlayerSlot
        )
        return
    }

    // The Movies tab only exists while there is a library.
    val tabs = if (movies.isEmpty()) MobileTab.entries - MobileTab.Movies else MobileTab.entries
    val current = if (tab in tabs) tab else MobileTab.Home

    BackHandler(enabled = exitDialog == null) {
        when {
            page != null -> page = null
            current != MobileTab.Home -> tab = MobileTab.Home
            else -> when (
                val action = PlaybackLifecyclePolicy.resolveHomeBackExitAction(
                    hasActiveVideo = liveChannel != null,
                    radioBackgroundEligible = PlaybackLifecyclePolicy.isRadioBackgroundEligible(radio)
                )
            ) {
                HomeBackExitAction.ExitImmediately -> (context as? Activity)?.finishAndRemoveTask()
                else -> exitDialog = action
            }
        }
    }

    val control = remember { PlaybackControlState() }
    var fullscreen by remember { mutableStateOf(false) }
    var tracksOpen by remember { mutableStateOf(false) }
    LaunchedEffect(liveChannel == null) { if (liveChannel == null) { fullscreen = false; tracksOpen = false } }
    val expanded = liveChannel != null && playerExpanded
    val mini = liveChannel != null && !playerExpanded
    val radioMini = radio.isActive && !(current == MobileTab.Radio && page == null)

    Box(Modifier.fillMaxSize().background(DtvChrome.ScreenBg)) {
        if (!expanded) {
            Column(Modifier.fillMaxSize().statusBarsPadding()) {
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    // Lists end above whatever is floating over them.
                    val bottom = if (mini || radioMini) MiniHeight + MiniMargin * 2 else MobGutter
                    val openSearch = { query = ""; page = MobilePage.Search }
                    tabStates.SaveableStateProvider(current.name) {
                        when (current) {
                            MobileTab.Home -> MobileHomeTab(
                                channels, guide, sportsGames, favorites, recentChannels, weather, now, loading, hasUpdate,
                                playing = liveChannel, bottom = bottom,
                                onWatchChannel = onWatchChannel,
                                onToggleFavorite = onToggleFavorite,
                                onOpenGuide = { category = it; tab = MobileTab.Guide },
                                onOpenWeather = { page = MobilePage.Weather },
                                onSearch = openSearch,
                                onOpenSettings = onOpenSettings
                            )
                            MobileTab.Guide -> MobileGuideTab(
                                channels, guide, sportsGames, favorites, now, category, bottom,
                                playing = liveChannel,
                                onCategory = { category = it },
                                onToggleFavorite = onToggleFavorite,
                                onWatchChannel = onWatchChannel,
                                onSearch = openSearch
                            )
                            MobileTab.Movies -> MobileMoviesTab(
                                catalog, movies, vodProgress, bottom,
                                onPlay = onPlayMovie,
                                onOpen = { page = it },
                                onSearch = openSearch
                            )
                            MobileTab.Radio -> MobileRadioTab(
                                radioStations, radio, bottom,
                                onPlayStation = onPlayRadio,
                                onTogglePlayPause = onToggleRadioPlayPause,
                                onStop = onStopRadio,
                                onSearch = openSearch
                            )
                        }
                    }
                    page?.let { open ->
                        Box(
                            Modifier
                                .fillMaxSize()
                                .background(DtvChrome.ScreenBg)
                                // Taps on empty space must not reach the tab underneath.
                                .clickable(interactionSource = null, indication = null) {}
                                // Results stay above the keyboard, which already covers the tabs.
                                .consumeWindowInsets(WindowInsets.navigationBars)
                                .consumeWindowInsets(PaddingValues(bottom = TabBarHeight))
                                .imePadding()
                        ) {
                            val back = { page = null }
                            when (open) {
                                MobilePage.Search -> MobileSearchPage(
                                    channels, guide, sportsGames, favorites, catalog, radioStations, now, bottom,
                                    query = query,
                                    onQuery = { query = it },
                                    onBack = back,
                                    onWatchChannel = onWatchChannel,
                                    onToggleFavorite = onToggleFavorite,
                                    onOpen = { page = it },
                                    onPlayStation = { onPlayRadio(it); tab = MobileTab.Radio; page = null }
                                )
                                MobilePage.Weather -> MobileWeatherPage(weather, bottom, back)
                                is MobilePage.Film -> MobileFilmPage(open.movie, vodProgress[open.movie.id], bottom, back, onPlayMovie)
                                is MobilePage.Series -> {
                                    val group = catalog.firstNotNullOfOrNull { item ->
                                        (item as? CatalogItem.Series)?.group?.takeIf { item.key == open.key }
                                    }
                                    if (group == null) LaunchedEffect(open) { page = null }
                                    else MobileSeriesPage(group, vodProgress, bottom, back, onPlayMovie)
                                }
                            }
                        }
                    }
                    when {
                        liveChannel != null -> LiveMiniBar(
                            channel = liveChannel, guide = guide, games = sportsGames, now = now, playing = control.isPlaying,
                            onOpen = onExpandPlayer,
                            onPlayPause = control::togglePlayPause,
                            onClose = onCloseLive
                        )
                        radioMini -> radio.station?.let { station ->
                            RadioMiniBar(
                                station, radio,
                                onOpen = { page = null; tab = MobileTab.Radio },
                                onPlayPause = onToggleRadioPlayPause,
                                onStop = onStopRadio
                            )
                        }
                    }
                }
                MobileTabBar(tabs, current) { page = null; tab = it }
            }
        } else if (liveChannel != null) {
            MobileLivePage(
                channel = liveChannel,
                channels = channels,
                guide = guide,
                sportsGames = sportsGames,
                favorites = favorites,
                control = control,
                captionsEnabled = captionsEnabled,
                sleepTimerRemainingMinutes = sleepTimerRemainingMinutes,
                now = now,
                fullscreen = fullscreen,
                onToggleFavorite = onToggleFavorite,
                onToggleCaptions = onToggleCaptions,
                onCycleSleepTimer = onCycleSleepTimer,
                onOpenTracks = { tracksOpen = true },
                onTune = onWatchChannel
            )
        }

        if (liveChannel != null) {
            // The one video view. Keep it a single call: a second one would open the stream again.
            videoPlayerSlot(
                liveChannel, control, mini,
                when {
                    mini -> Modifier
                        .align(Alignment.BottomStart)
                        .navigationBarsPadding()
                        .padding(start = MiniMargin + 8.dp, bottom = TabBarHeight + MiniMargin + (MiniHeight - MiniVideoHeight) / 2)
                        .size(MiniVideoHeight * 16 / 9, MiniVideoHeight)
                    fullscreen -> Modifier.fillMaxSize()
                    else -> Modifier.statusBarsPadding().fillMaxWidth().aspectRatio(16f / 9f)
                }
            )
            // The video view keeps touches to itself, so the mini player's own tap target goes on top.
            if (mini) Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = MiniMargin, bottom = TabBarHeight + MiniMargin)
                    .size(MiniVideoHeight * 16 / 9 + 8.dp, MiniHeight)
                    .clickable(interactionSource = null, indication = null, onClick = onExpandPlayer)
            )
        }
        if (expanded && liveChannel != null) {
            MobileLiveControls(
                channel = liveChannel,
                channels = channels,
                guide = guide,
                sportsGames = sportsGames,
                favorites = favorites,
                control = control,
                captionsEnabled = captionsEnabled,
                sleepTimerRemainingMinutes = sleepTimerRemainingMinutes,
                now = now,
                fullscreen = fullscreen,
                tracksOpen = tracksOpen,
                onTracksOpen = { tracksOpen = it },
                onFullscreen = { fullscreen = it },
                onToggleFavorite = onToggleFavorite,
                onToggleCaptions = onToggleCaptions,
                onCycleSleepTimer = onCycleSleepTimer,
                onPreviousChannel = onPreviousChannel,
                onTune = onWatchChannel,
                onMinimize = { fullscreen = false; onMinimizePlayer() }
            )
        }

        exitDialog?.let { action ->
            ExitAppConfirmationDialog(
                action = action,
                activeMediaLabel = if (action == HomeBackExitAction.ConfirmKeepRadioOrClose) radio.station?.name else liveChannel?.name,
                isMobile = true,
                onDismiss = { exitDialog = null },
                onKeepRadio = {
                    exitDialog = null
                    (context as? Activity)?.moveTaskToBack(true)
                },
                onCloseApp = {
                    exitDialog = null
                    onStopRadio()
                    if (liveChannel != null) onCloseLive()
                    (context as? Activity)?.finishAndRemoveTask()
                }
            )
        }
    }
}

private val MiniVideoHeight = 52.dp

@Composable
private fun MobileTabBar(tabs: List<MobileTab>, current: MobileTab, onSelect: (MobileTab) -> Unit) {
    Row(
        // The color runs on under the phone's own navigation bar; the tabs stay above it.
        Modifier.fillMaxWidth().background(GlzLooks.palette.bar).navigationBarsPadding().height(TabBarHeight).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        tabs.forEach { tab ->
            val selected = tab == current
            Box(
                Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(MobControl)
                    .background(if (selected) DtvChrome.FocusFill else GlzLooks.palette.bar)
                    .clickable { onSelect(tab) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    tr(tab.en, tab.es),
                    color = if (selected) DtvChrome.PrimaryText else DtvChrome.SecondaryText,
                    fontSize = 15.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun BoxScope.MiniBar(title: String, detail: String, lead: @Composable () -> Unit, playing: Boolean, onOpen: () -> Unit, onPlayPause: () -> Unit, onClose: () -> Unit) {
    Row(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .padding(MiniMargin)
            .height(MiniHeight)
            .clip(MobCard)
            .background(DtvChrome.FocusFill)
            .clickable(onClickLabel = tr("Open player", "Abrir reproductor"), onClick = onOpen)
            .padding(start = 8.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        lead()
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(title, color = DtvChrome.PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detail.isNotBlank()) Text(detail, color = DtvChrome.SecondaryText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onPlayPause) {
            Icon(
                if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                if (playing) tr("Pause", "Pausar") else tr("Play", "Reproducir"), tint = DtvChrome.PrimaryText
            )
        }
        IconButton(onClick = onClose) { Icon(Icons.Default.Close, tr("Stop", "Detener"), tint = DtvChrome.PrimaryText) }
    }
}

/** The space at the start is where the video itself is drawn. */
@Composable
private fun BoxScope.LiveMiniBar(channel: Channel, guide: EpgGuide, games: List<SportsGame>, now: Long, playing: Boolean, onOpen: () -> Unit, onPlayPause: () -> Unit, onClose: () -> Unit) {
    val on = rememberChannelNow(channel, guide, games, now)
    MiniBar(on.title, channelLine(channel), { Spacer(Modifier.width(MiniVideoHeight * 16 / 9)) }, playing, onOpen, onPlayPause, onClose)
}

@Composable
private fun BoxScope.RadioMiniBar(station: RadioStation, radio: RadioPlaybackState, onOpen: () -> Unit, onPlayPause: () -> Unit, onStop: () -> Unit) {
    val (title, detail) = radioLines(station, radio)
    MiniBar(title, detail, { StationBox(station, MiniVideoHeight) }, radio.isPlaying || radio.isBuffering, onOpen, onPlayPause, onStop)
}

@Composable
private fun MobileHomeTab(
    channels: List<Channel>,
    guide: EpgGuide,
    sportsGames: List<SportsGame>,
    favorites: Set<String>,
    recentChannels: List<Channel>,
    weather: WeatherInfo?,
    now: Long,
    loading: Boolean,
    hasUpdate: Boolean,
    playing: Channel?,
    bottom: androidx.compose.ui.unit.Dp,
    onWatchChannel: (Channel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenGuide: (String) -> Unit,
    onOpenWeather: () -> Unit,
    onSearch: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val liveEvents = remember(channels, guide, sportsGames, now) {
        SportsChannelMatcher.filterValidLiveEvents(channels, guide, sportsGames, now)
    }
    // What's already in the mini player isn't offered again.
    val hero = remember(liveEvents, recentChannels, channels, playing?.id) {
        (recentChannels.asSequence() + liveEvents.asSequence() + channels.asSequence()).firstOrNull { it.id != playing?.id }
    }
    val yours = remember(channels, favorites, recentChannels, hero?.id) { yourChannels(channels, favorites, recentChannels, hero?.id) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = MobGutter, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(painterResource(com.glztv.app.ui.theme.GlzLogo.horizontal), "GlzTV", contentScale = ContentScale.Fit, modifier = Modifier.height(26.dp))
            Spacer(Modifier.weight(1f))
            if (weather != null) MobSquareButton(onOpenWeather, label = "${weather.temperature}°", description = tr("Weather", "Clima"))
            MobSquareButton(onSearch, icon = Icons.Default.Search, description = tr("Search", "Buscar"))
            Box {
                MobSquareButton(onOpenSettings, icon = Icons.Default.Settings, description = tr("Settings", "Ajustes"))
                if (hasUpdate) Box(Modifier.align(Alignment.TopEnd).padding(7.dp).size(9.dp).clip(androidx.compose.foundation.shape.CircleShape).background(DtvChrome.ElectricBlue))
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (hero != null) item("hero") {
                HeroCard(hero, guide, sportsGames, now) { onWatchChannel(hero) }
            } else item("empty") {
                MobNote(
                    if (loading) tr("Getting your channels and guide…", "Buscando tus canales y la guía…")
                    else tr("No channels yet. Connect this phone to GLZ Hub in Settings.", "Todavía no hay canales. Conecta este teléfono a GLZ Hub en Ajustes."),
                    Modifier.padding(horizontal = MobGutter)
                )
            }
            if (sportsGames.isNotEmpty()) item("scores") {
                Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MobSectionTitle(tr("Scores", "Resultados"), Modifier.padding(horizontal = MobGutter))
                    val games = remember(sportsGames) { sportsGames.sortedBy { if (it.isLive) 0 else if (it.isUpcoming) 1 else 2 }.take(18) }
                    LazyRow(contentPadding = PaddingValues(horizontal = MobGutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(games, key = { i, g -> "$i-${g.id}" }) { _, game ->
                            val channel = remember(game, channels, guide, now) { SportsChannelMatcher.findDirectChannel(game, channels, guide, now) }
                            ScoreCard(game, channel) { if (channel != null) onWatchChannel(channel) else onOpenGuide(FILTER_ALL) }
                        }
                    }
                }
            }
            if (yours.isNotEmpty()) {
                item("yours") { MobSectionTitle(tr("Your channels", "Tus canales"), Modifier.padding(horizontal = MobGutter).padding(top = 10.dp)) }
                itemsIndexed(yours, key = { _, ch -> "yours-${ch.id}" }) { _, ch ->
                    val until = guide.nowProgrammeForChannel(ch, now)?.let { tr(", until ", ", hasta ") + formatDtvCompactTime(it.endMillis) }.orEmpty()
                    Box(Modifier.padding(horizontal = MobGutter)) {
                        ChannelRow(
                            ch, guide, sportsGames, now, detail = channelLine(ch) + until,
                            favorite = ch.id in favorites, selected = ch.id == playing?.id,
                            onToggleFavorite = { onToggleFavorite(ch.id) }, onClick = { onWatchChannel(ch) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(channel: Channel, guide: EpgGuide, games: List<SportsGame>, now: Long, onClick: () -> Unit) {
    val on = rememberChannelNow(channel, guide, games, now)
    val game = remember(channel, guide, games, now) { SportsChannelMatcher.findMatchingGameForChannel(channel, guide, games, now) }
    MobCardBox(Modifier.padding(horizontal = MobGutter), onClick = onClick) {
        ShowArt(channel, on.programme?.iconUrl, guide, Modifier.fillMaxWidth().aspectRatio(2f), game = game)
        Column(Modifier.padding(15.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (on.programme?.isLive == true || game?.isLive == true) LookTag(tr("Live", "En vivo"), fontSize = 13.sp)
                Text(
                    channelLine(channel) + on.programme?.let { tr(", until ", ", hasta ") + formatDtvCompactTime(it.endMillis) }.orEmpty(),
                    color = DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                on.title, color = DtvChrome.PrimaryText, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp, bottom = 13.dp)
            )
            MobButton(tr("Watch", "Ver"), onClick, Modifier.fillMaxWidth(), icon = Icons.Default.PlayArrow, primary = true)
        }
    }
}

@Composable
private fun ScoreCard(game: SportsGame, channel: Channel?, onClick: () -> Unit) {
    val status = when {
        game.isLive -> game.statusDetail.ifBlank { tr("Live", "En vivo") }
        game.isFinal -> tr("Final", "Final")
        game.startTimeMillis > 0 -> formatDtvCompactTime(game.startTimeMillis)
        else -> game.statusDetail
    }
    Column(
        Modifier.width(206.dp).clip(MobCard).background(DtvChrome.CellFill).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(
            listOf(game.subLeague.ifBlank { game.league }, status).filter { it.isNotBlank() }.joinToString(", "),
            color = if (game.isLive) DtvChrome.ElectricBlueSoft else DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        val away = game.awayTeam.score.toIntOrNull()
        val home = game.homeTeam.score.toIntOrNull()
        val scored = !game.isUpcoming && away != null && home != null
        ScoreRow(game.awayTeam, !game.isUpcoming, trailing = scored && away!! < home!!)
        ScoreRow(game.homeTeam, !game.isUpcoming, trailing = scored && home!! < away!!)
        Text(
            channel?.let { tr("Watch on ", "Ver en ") + channelLine(it) } ?: game.primaryBroadcast,
            color = DtvChrome.SecondaryText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ScoreRow(team: SportsTeam, showScore: Boolean, trailing: Boolean) {
    val color = if (trailing) DtvChrome.SecondaryText else DtvChrome.PrimaryText
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(team.rankedShortName, color = color, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (showScore) Text(team.score.ifBlank { "0" }, color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}
