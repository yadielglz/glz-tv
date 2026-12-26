package com.glztv.app.ui.screens

import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.SportsFootball
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.GlzHubManager
import com.glztv.app.GuestExperience
import com.glztv.app.Movie
import com.glztv.app.R
import com.glztv.app.RadioStation
import com.glztv.app.data.SportsChannelMatcher
import com.glztv.app.data.SportsGame
import com.glztv.app.model.TrafficIncident
import com.glztv.app.model.WeatherInfo
import com.glztv.app.player.RadioPlaybackState
import com.glztv.app.ui.components.HomeRadioPlayerBar
import com.glztv.app.ui.components.isTravelTime
import com.glztv.app.ui.components.LookChip
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.components.LookTag
import com.glztv.app.ui.components.ShowArt
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvOnVideo
import com.glztv.app.ui.theme.DtvHomeHeader
import com.glztv.app.ui.theme.DtvNavTab
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.formatDtvCompactTime
import kotlinx.coroutines.delay
import java.util.Calendar

/** The TV channel already playing when Home opens: Home shows it in the big card instead of a floating player. */
class HomeLiveState(
    val channel: Channel,
    val muted: Boolean,
    val onExpand: () -> Unit,
    val onToggleMute: () -> Unit,
    val onStop: () -> Unit,
    /** Where the picture belongs, in root pixels. Null while the card isn't on screen. */
    val onFrame: (Rect?) -> Unit
)

private val TILE_GUIDE = Color(0xFF1C5F8A)
private val TILE_SPORTS = Color(0xFFB8402A)
private val TILE_MOVIES = Color(0xFF5B3A86)
private val TILE_APPS = Color(0xFF2D6B4A)

internal fun homeGreeting(hour: Int, guestName: String): String {
    val part = when (hour) {
        in 5..11 -> "Good morning"
        in 12..17 -> "Good afternoon"
        else -> "Good evening"
    }
    val name = guestName.trim()
    return if (name.isBlank() || name.equals("Guest", true) || name.equals("Viewer", true)) part else "$part, $name"
}

/** "BUF leads" line for the big card: who's ahead and how long is left. Null when there's nothing to say. */
internal fun homeScoreLine(game: SportsGame?): String? {
    if (game == null || game.isUpcoming) return null
    val a = game.awayTeam.score.trim().toIntOrNull() ?: return null
    val h = game.homeTeam.score.trim().toIntOrNull() ?: return null
    val clock = game.clockPeriodLabel
    if (a == h) return "Tied $a to $h, $clock"
    val lead = if (a > h) game.awayTeam else game.homeTeam
    val verb = if (game.isFinal) "won" else if (lead.shortName.endsWith("s", true)) "lead" else "leads"
    val score = "${maxOf(a, h)} to ${minOf(a, h)}"
    return if (game.isFinal) "${lead.shortName} $verb $score" else "${lead.shortName} $verb $score, $clock"
}

/**
 * TV Home: what's playing in one big card, four large tiles for the sections, and local info at the
 * side. Below that, what's on across your channels, live games and movies to continue.
 */
@Composable
fun GoogleTvHomeScreen(
    channels: List<Channel>,
    guide: EpgGuide,
    sportsGames: List<SportsGame> = emptyList(),
    resumeChannel: Channel?,
    previewChannel: Channel?,
    favorites: Set<String>,
    recentChannels: List<Channel>,
    radioStations: List<RadioStation> = emptyList(),
    movies: List<Movie> = emptyList(),
    vodProgress: Map<String, GlzHubManager.VodProgressEntry> = emptyMap(),
    currentRadioStation: RadioStation? = null,
    onPlayRadioStation: (RadioStation) -> Unit = {},
    onWatchMovie: (Movie) -> Unit = {},
    guestName: String,
    experience: GuestExperience,
    weather: WeatherInfo?,
    onWatchChannel: (Channel) -> Unit,
    onOpenGuide: () -> Unit,
    onOpenMultiView: () -> Unit = {},
    onOpenSports: () -> Unit = {},
    onOpenMovies: () -> Unit = {},
    onOpenRadio: () -> Unit,
    onOpenApps: () -> Unit = {},
    onOpenWeather: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit = {},
    sportsBarKioskEnabled: Boolean = false,
    onStartSportsBarKiosk: () -> Unit = {},
    liveState: HomeLiveState? = null,
    previewContent: (@Composable () -> Unit)? = null,
    propertyVideoBackdrop: (@Composable () -> Unit)? = null,
    hasUpdate: Boolean = false,
    updateReady: Boolean = false,
    onOpenUpdate: () -> Unit = {},
    radioPlaying: Boolean = false,
    radioPlaybackState: RadioPlaybackState? = null,
    onToggleRadioPlayPause: () -> Unit = {},
    onStopRadio: () -> Unit = {},
    sportsTickerEnabled: Boolean = false,
    tickerOptions: com.glztv.app.ui.components.TickerDisplayOptions = com.glztv.app.ui.components.TickerDisplayOptions(),
    trafficIncidents: List<TrafficIncident> = emptyList(),
    headlines: List<com.glztv.app.model.NewsHeadline> = emptyList(),
    homeFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    val viewport = LocalTvViewport.current
    val pad = viewport.safeHorizontal.coerceAtLeast(24.dp)
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }

    // The caller may own this requester so overlays (exit banner) can hand focus back to Home.
    val firstFocus = remember(homeFocusRequester) { homeFocusRequester ?: FocusRequester() }
    com.glztv.app.ui.components.FocusWhenOpen(firstFocus)

    val radioMode = radioPlaying || currentRadioStation != null
    val heroChannel = liveState?.channel ?: previewChannel ?: resumeChannel ?: channels.firstOrNull()
    val yourChannels = remember(channels, favorites, recentChannels, resumeChannel, heroChannel) {
        buildList {
            resumeChannel?.let { add(it) }
            addAll(recentChannels)
            addAll(channels.filter { it.id in favorites })
            addAll(channels.filterNot { it.isLiveEvent() }.take(16))
        }.distinctBy { it.id }.filter { it.id != heroChannel?.id }.take(14)
    }
    val liveGames = remember(sportsGames) { sportsGames.filter { it.isLive } }
    val shelfGames = remember(sportsGames) {
        (sportsGames.filter { it.isLive } + sportsGames.filter { it.isUpcoming }.sortedBy { it.startTimeMillis } +
            sportsGames.filter { it.isFinal }).take(14)
    }
    val continueWatching = remember(movies, vodProgress) {
        movies.mapNotNull { m ->
            vodProgress[m.id]?.takeIf { !it.completed && it.positionSec >= 10 }?.let { m to it }
        }.sortedByDescending { it.second.updatedAt }.take(10)
    }

    // The playing channel's video sits behind this screen; the ground is painted around a hole for it.
    var hole by remember { mutableStateOf<Rect?>(null) }
    var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val showLive = liveState != null && !radioMode
    val latestLive by rememberUpdatedState(liveState)
    DisposableEffect(Unit) { onDispose { latestLive?.onFrame?.invoke(null) } }
    val ground = DtvChrome.ScreenBg
    val cardRadius = GlzLooks.palette.cardRadius

    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInRoot() }
            .drawBehind {
                val cut = hole
                if (!showLive || cut == null) drawRect(ground) else {
                    val r = CornerRadius(cardRadius.toPx())
                    drawPath(
                        Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(0f, 0f, size.width, size.height))
                            addRoundRect(RoundRect(cut.translate(-origin.x, -origin.y), r))
                        },
                        ground
                    )
                }
            }
    ) {
        Column(Modifier.fillMaxSize()) {
            DtvHomeHeader(
                title = homeGreeting(
                    Calendar.getInstance(com.glztv.app.ui.theme.GlzTimeZoneSync.activeTimeZone()).get(Calendar.HOUR_OF_DAY),
                    guestName
                ),
                nowMillis = now,
                hasUpdate = hasUpdate,
                updateReady = updateReady,
                sportsBarEnabled = sportsBarKioskEnabled,
                onOpenSportsBar = onStartSportsBarKiosk,
                onOpenUpdate = onOpenUpdate,
                onOpenSettings = onOpenSettings
            )

            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                // Card + tiles fill the first screen, leaving the top of the next row in view.
                val gap = 12.dp
                val peek = 58.dp
                val stage = (maxHeight - peek - 8.dp).coerceIn(290.dp, 460.dp)
                val tileHeight = (stage * 0.37f).coerceIn(106.dp, 150.dp)
                val heroHeight = stage - tileHeight - gap
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    Row(
                        Modifier.fillMaxWidth().height(stage + 8.dp).padding(start = pad, end = pad, top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(gap)
                    ) {
                        Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                            HomeHeroCard(
                                channel = heroChannel,
                                guide = guide,
                                games = sportsGames,
                                now = now,
                                radioStation = currentRadioStation.takeIf { radioMode },
                                radioPlaybackState = radioPlaybackState,
                                liveState = liveState.takeIf { showLive },
                                isPreview = previewChannel != null && liveState == null,
                                previewContent = previewContent.takeIf { !radioMode && liveState == null },
                                experience = experience,
                                propertyVideoBackdrop = propertyVideoBackdrop,
                                onHole = { hole = it; latestLive?.onFrame?.invoke(it) },
                                focusRequester = firstFocus,
                                onClick = {
                                    when {
                                        radioMode -> onOpenRadio()
                                        liveState != null -> liveState.onExpand()
                                        heroChannel != null -> onWatchChannel(heroChannel)
                                        else -> onOpenGuide()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().height(heroHeight)
                            )
                            Row(Modifier.fillMaxWidth().height(tileHeight), horizontalArrangement = Arrangement.spacedBy(gap)) {
                                val tile = Modifier.weight(1f).fillMaxHeight()
                                HomeTile("Guide", "${channels.size} channels", Icons.Outlined.ViewList, TILE_GUIDE, tile, onOpenGuide)
                                HomeTile(
                                    "Sports",
                                    if (liveGames.isEmpty()) "Scores and schedule" else if (liveGames.size == 1) "1 game live" else "${liveGames.size} games live",
                                    Icons.Outlined.SportsFootball, TILE_SPORTS, tile, onOpenSports
                                )
                                if (movies.isNotEmpty()) HomeTile("Movies", "${movies.size} to watch", Icons.Outlined.Movie, TILE_MOVIES, tile, onOpenMovies)
                                HomeTile("Apps", "Streaming, radio", Icons.Outlined.Apps, TILE_APPS, tile, onOpenApps)
                            }
                        }
                        Column(Modifier.width(225.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(gap)) {
                            HomeSideCards(
                                weather = weather,
                                traffic = trafficIncidents,
                                experience = experience,
                                radioStation = radioStations.firstOrNull().takeIf { !radioMode },
                                liveState = liveState.takeIf { showLive },
                                onOpenWeather = onOpenWeather,
                                onOpenProfile = onOpenProfile,
                                onOpenRadio = onOpenRadio,
                                onPlayRadio = onPlayRadioStation,
                                onOpenMultiView = onOpenMultiView
                            )
                        }
                    }

                    if (yourChannels.isNotEmpty()) HomeShelf("On now for you") {
                        items(yourChannels, key = { "now-${it.id}-${it.streamUrl}" }) { ch ->
                            val prog = remember(ch.id, guide, now) { guide.nowProgrammeForChannel(ch, now) }
                            val game = remember(ch.id, guide, sportsGames, now) {
                                SportsChannelMatcher.findMatchingGameForChannel(ch, guide, sportsGames, now)
                            }
                            val title = remember(ch.id, guide, sportsGames, now) {
                                SportsChannelMatcher.resolveChannelShowTitle(ch, guide, sportsGames, now)
                            }
                            HomeArtCard(
                                title = title.ifBlank { ch.name },
                                subtitle = prog?.let { "${ch.name}, until ${formatDtvCompactTime(it.endMillis)}" } ?: ch.name,
                                progress = prog?.let { (now - it.startMillis).toFloat() / (it.endMillis - it.startMillis).coerceAtLeast(1L) },
                                onClick = { onWatchChannel(ch) }
                            ) { ShowArt(ch, prog?.iconUrl, guide, Modifier.fillMaxSize(), game = game) }
                        }
                    }
                    if (shelfGames.isNotEmpty()) HomeShelf(if (liveGames.isNotEmpty()) "Live games" else "Games") {
                        items(shelfGames, key = { "game-${it.id}" }) { game ->
                            val ch = remember(game.id, channels, guide, now) { SportsChannelMatcher.findDirectChannel(game, channels, guide, now) }
                            HomeGameCard(game, ch) { ch?.let(onWatchChannel) ?: onOpenSports() }
                        }
                    }
                    if (continueWatching.isNotEmpty()) HomeShelf("Continue watching") {
                        items(continueWatching, key = { "vod-${it.first.id}" }) { (movie, entry) ->
                            HomeArtCard(
                                title = movie.title,
                                subtitle = "${((entry.durationSec - entry.positionSec) / 60).coerceAtLeast(1)} min left",
                                progress = entry.fraction,
                                onClick = { onWatchMovie(movie) }
                            ) {
                                AsyncImage(
                                    movie.backdropUrl.ifBlank { movie.posterUrl }, null,
                                    Modifier.fillMaxSize().background(TILE_MOVIES), contentScale = ContentScale.Crop
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }
            }

            if (currentRadioStation != null) HomeRadioPlayerBar(
                station = currentRadioStation,
                isPlaying = radioPlaying,
                playbackState = radioPlaybackState,
                onTogglePlayPause = onToggleRadioPlayPause,
                onStop = onStopRadio
            )
            if (sportsTickerEnabled) com.glztv.app.ui.components.DtvSportsTickerBar(
                games = sportsGames,
                weather = weather,
                trafficIncidents = trafficIncidents,
                headlines = headlines,
                options = tickerOptions,
                showBrand = false // the header already has the logo and clock
            )
        }
        if (com.glztv.app.ui.components.LocalHolidayThemeEnabled.current) {
            com.glztv.app.ui.components.HolidaySnowfallOverlay(modifier = Modifier.fillMaxSize(), flakeCount = 30)
        }
    }
}

@Composable
private fun HomeHeroCard(
    channel: Channel?,
    guide: EpgGuide,
    games: List<SportsGame>,
    now: Long,
    radioStation: RadioStation?,
    radioPlaybackState: RadioPlaybackState?,
    liveState: HomeLiveState?,
    isPreview: Boolean,
    previewContent: (@Composable () -> Unit)?,
    experience: GuestExperience,
    propertyVideoBackdrop: (@Composable () -> Unit)?,
    onHole: (Rect?) -> Unit,
    focusRequester: FocusRequester,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val radius = GlzLooks.palette.cardRadius
    var focused by remember { mutableStateOf(false) }
    val prog = remember(channel?.id, guide, now) { channel?.let { guide.nowProgrammeForChannel(it, now) } }
    val game = remember(channel?.id, guide, games, now) {
        channel?.let { SportsChannelMatcher.findMatchingGameForChannel(it, guide, games, now) }
    }
    val propertyImage = experience.heroImageUrl?.takeIf { it.isNotBlank() }
    LaunchedEffect(liveState == null) { if (liveState == null) onHole(null) }

    Box(
        modifier
            .focusRing(focused, radius)
            .clip(RoundedCornerShape(radius))
            .onGloballyPositioned { if (liveState != null) onHole(Rect(it.positionInRoot(), androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat()))) }
            .focusRequester(focusRequester)
            .tvPressable({ focused = it }, onClick)
    ) {
        when {
            liveState != null -> Unit // the player is behind this card
            radioStation == null && (isPreview || (propertyVideoBackdrop == null && propertyImage == null)) && channel != null -> {
                ShowArt(channel, prog?.iconUrl, guide, Modifier.fillMaxSize(), game, 0.34f, Alignment.CenterEnd)
                previewContent?.invoke()
            }
            else -> {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) { drawHorizon(horizonScene(hour = 17, weatherCode = 0)) }
                if (propertyVideoBackdrop != null) propertyVideoBackdrop()
                else if (propertyImage != null) AsyncImage(propertyImage, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        val shade = DtvOnVideo.Bar // white text over a picture, in every look
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(0f to shade.copy(alpha = 0.92f), 0.38f to shade.copy(alpha = 0.72f), 0.74f to shade.copy(alpha = 0f))
            )
        )
        Column(
            Modifier.fillMaxHeight().fillMaxWidth(0.62f).padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                when {
                    radioStation != null -> "Radio is playing"
                    liveState != null -> "Keep watching live TV"
                    isPreview -> "On now"
                    else -> "Watch live TV"
                },
                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val title: String
                val sub: String
                if (radioStation != null) {
                    title = radioStation.name.ifBlank { "GLZ Radio" }
                    sub = listOfNotNull(
                        radioPlaybackState?.icyArtist?.takeIf { it.isNotBlank() },
                        radioPlaybackState?.icyTitle?.takeIf { it.isNotBlank() }
                    ).joinToString(", ").ifBlank { radioStation.genre.ifBlank { "Live radio" } }
                } else if (channel != null) {
                    title = SportsChannelMatcher.resolveChannelShowTitle(channel, guide, games, now).ifBlank { channel.name }
                    val where = if (channel.number.isBlank()) channel.name else "${channel.name}, channel ${channel.number}"
                    sub = homeScoreLine(game) ?: prog?.let { "$where, until ${formatDtvCompactTime(it.endMillis)}" } ?: where
                } else {
                    title = experience.propertyName.ifBlank { "Welcome to GLZ TV" }
                    sub = experience.welcomeMessage
                }
                if (channel != null && radioStation == null && homeScoreLine(game) != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (game?.isLive == true) LookTag("Live", fontSize = 12.sp)
                        Text(
                            if (channel.number.isBlank()) channel.name else "${channel.name}, channel ${channel.number}",
                            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1
                        )
                    }
                }
                Text(
                    title, color = Color.White, fontSize = if (title.length > 24) 27.sp else 34.sp, fontWeight = FontWeight.Bold,
                    lineHeight = if (title.length > 24) 31.sp else 38.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                Text(sub, color = Color(0xFFE4EDEB), fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun HomeTile(label: String, sub: String, icon: ImageVector, color: Color, modifier: Modifier, onClick: () -> Unit) {
    val radius = GlzLooks.palette.cardRadius
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier
            .focusRing(focused, radius)
            .clip(RoundedCornerShape(radius))
            .background(color)
            .tvPressable({ focused = it }, onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(29.dp))
        Column {
            Text(label, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(sub, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Weather first, then whatever local info there is: drive time, guest Wi-Fi, radio. Always three cards. */
@Composable
private fun ColumnScope.HomeSideCards(
    weather: WeatherInfo?,
    traffic: List<TrafficIncident>,
    experience: GuestExperience,
    radioStation: RadioStation?,
    liveState: HomeLiveState?,
    onOpenWeather: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenRadio: () -> Unit,
    onPlayRadio: (RadioStation) -> Unit,
    onOpenMultiView: () -> Unit
) {
    val cell = Modifier.fillMaxWidth().weight(1f)
    if (liveState != null) {
        // The floating player's buttons, now that its picture is in the big card.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LookChip(
                if (liveState.muted) "Unmute" else "Mute", liveState.onToggleMute, Modifier.weight(1f), height = 38.dp,
                icon = if (liveState.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp
            )
            LookChip("Stop", liveState.onStop, Modifier.weight(1f), icon = Icons.Default.Close, height = 38.dp)
        }
    }
    val travel = traffic.filter { it.isTravelTime && it.minutes > 0 }.maxByOrNull { it.delayMinutes }
    var left = 3
    if (weather != null) {
        val today = weather.forecast.firstOrNull()
        val (icon, tint) = com.glztv.app.ui.components.resolveDtvWeatherVisual(weather.weatherCode, com.glztv.app.ui.components.isLocalNight())
        HomeSideCard(icon, com.glztv.app.ui.components.weatherTintForLook(tint), "${weather.temperature}°, ${com.glztv.app.ui.components.weatherConditionLabel(weather.weatherCode).lowercase()}",
            today?.let { "High ${it.high}°, low ${it.low}°" } ?: weather.location, cell, onOpenWeather)
        left--
    }
    if (travel != null) {
        HomeSideCard(Icons.Default.DirectionsCar, DtvChrome.Gold, "${travel.minutes} min",
            travel.route.ifBlank { travel.summary } + if (travel.delayMinutes >= 4) ", ${travel.delayMinutes} min slow" else "",
            cell, null) // information only: there is no traffic screen to open
        left--
    }
    if (!experience.wifiName.isNullOrBlank()) {
        HomeSideCard(Icons.Default.Wifi, DtvChrome.Gold, "Guest Wi-Fi", "Open for the password", cell, onOpenProfile)
        left--
    }
    if (left > 0 && radioStation != null) {
        HomeSideCard(Icons.Default.Radio, DtvChrome.Gold, "Radio", radioStation.name, cell, onOpenRadio)
        left--
    }
    if (left > 0) HomeSideCard(Icons.Default.GridView, DtvChrome.Gold, "Multi-View", "Watch two channels", cell, onOpenMultiView)
}

@Composable
private fun HomeSideCard(icon: ImageVector, tint: Color, title: String, sub: String, modifier: Modifier, onClick: (() -> Unit)?) {
    val radius = GlzLooks.palette.cardRadius
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier
            .focusRing(focused, radius)
            .clip(RoundedCornerShape(radius))
            .background(GlzLooks.palette.surface)
            .then(if (onClick != null) Modifier.tvPressable({ focused = it }, onClick) else Modifier)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(27.dp))
        Column {
            Text(title, color = DtvChrome.PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, color = DtvChrome.SecondaryText, fontSize = 14.sp, lineHeight = 17.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HomeShelf(title: String, content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    val pad = LocalTvViewport.current.safeHorizontal.coerceAtLeast(24.dp)
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Text(title, color = DtvChrome.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = pad))
        LazyRow(
            contentPadding = PaddingValues(start = pad, end = pad, top = 9.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            content = content
        )
    }
}

@Composable
internal fun HomeArtCard(title: String, subtitle: String, progress: Float?, onClick: () -> Unit, modifier: Modifier = Modifier, onFocused: () -> Unit = {}, art: @Composable BoxScope.() -> Unit) {
    val radius = GlzLooks.palette.cardRadius
    var focused by remember { mutableStateOf(false) }
    Column(modifier.width(190.dp).tvPressable({ focused = it; if (it) onFocused() }, onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).focusRing(focused, radius).clip(RoundedCornerShape(radius))) {
            art()
            if (progress != null) LookProgress(
                progress, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 9.dp, vertical = 8.dp)
            )
        }
        Text(title, color = DtvChrome.PrimaryText, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(subtitle, color = DtvChrome.SecondaryText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun HomeGameCard(game: SportsGame, channel: Channel?, onClick: () -> Unit) {
    val radius = GlzLooks.palette.cardRadius
    var focused by remember { mutableStateOf(false) }
    val away = game.awayTeam.score.toIntOrNull()
    val home = game.homeTeam.score.toIntOrNull()
    Column(
        Modifier
            .width(190.dp).height(107.dp)
            .focusRing(focused, radius)
            .clip(RoundedCornerShape(radius))
            .background(GlzLooks.palette.surface)
            .tvPressable({ focused = it }, onClick)
            .padding(horizontal = 13.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        listOf(game.awayTeam to (away != null && home != null && away < home), game.homeTeam to (away != null && home != null && home < away))
            .forEach { (team, behind) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AsyncImage(team.logoUrl, null, Modifier.size(24.dp), contentScale = ContentScale.Fit)
                    val color = if (behind && !game.isUpcoming) DtvChrome.SecondaryText else DtvChrome.PrimaryText
                    Text(team.shortName, color = color, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    if (!game.isUpcoming) Text(team.score, color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                }
            }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (game.isLive) LookTag("Live")
            Text(
                listOfNotNull(game.clockPeriodLabel, channel?.let { it.callSign.ifBlank { it.name } } ?: game.broadcasts.firstOrNull()).joinToString(", "),
                color = DtvChrome.SecondaryText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun DtvMoviePosterCard(
    movie: Movie,
    modifier: Modifier = Modifier,
    progressFraction: Float? = null,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val showProgress = progressFraction != null && progressFraction > 0f
    val radius = GlzLooks.palette.radius
    Box(
        modifier = modifier
            .width(122.dp)
            .height(178.dp)
            .focusRing(isFocused, radius)
            .clip(RoundedCornerShape(radius))
            .background(DtvChrome.CellFill)
            .tvPressable({ focused ->
                if (focused && !isFocused) onFocused?.invoke()
                isFocused = focused
            }, onClick)
    ) {
        if (movie.posterUrl.isNotBlank()) {
            AsyncImage(movie.posterUrl, movie.title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.5f to Color.Transparent, 1f to DtvOnVideo.ScreenBg.copy(alpha = 0.95f))))
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = if (showProgress) 13.dp else 9.dp)) {
            Text(
                movie.title, color = Color.White, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            movie.releaseYear?.let { Text(it.toString(), color = DtvOnVideo.SecondaryText, fontSize = 12.sp, maxLines = 1) }
        }
        if (showProgress && progressFraction != null) {
            LookProgress(progressFraction.coerceIn(0.03f, 1f), Modifier.align(Alignment.BottomCenter).fillMaxWidth())
        }
    }
}
