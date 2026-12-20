package com.glztv.app.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarOutline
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.glztv.app.model.EntertainmentApp
import com.glztv.app.model.NetworkInfo
import com.glztv.app.model.WeatherInfo
import com.glztv.app.player.RadioPlaybackState
import com.glztv.app.ui.components.GoogleTvChannelLogo
import com.glztv.app.ui.components.HomeRadioPlayerBar
import com.glztv.app.ui.theme.BarlowCondensedFontFamily
import com.glztv.app.ui.theme.DtvBadge
import com.glztv.app.ui.theme.DtvBadgeStyle
import com.glztv.app.ui.theme.DtvCellButton
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvNavTab
import com.glztv.app.ui.theme.DtvProgressBar
import com.glztv.app.ui.theme.DtvTopCommandBar
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.formatDtvCompactTime
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Locale

private val BLUEBIRD_LEAGUE_ORDER = listOf(
    "NFL", "NCAAF", "NBA", "NCAAB", "NHL", "MLB", "WNBA", "MLS", "EPL", "UCL", "LIGA MX"
)

private sealed interface HomeChannelTile {
    data class Tv(val channel: Channel) : HomeChannelTile
    data class Radio(val station: RadioStation, val onAir: Boolean) : HomeChannelTile
}

/**
 * Bluebird Non-Scrollable Home Dashboard (1.52.1.20).
 *
 * - Top Bar: Shared [DtvTopCommandBar] with squared active/focus tabs and LIVE channel tab.
 * - Hero Bar: Left `ON NOW · CH XXX` eyebrow, condensed show title, metadata/live score line,
 *   and squared blue-bar cell buttons (`Watch live` | `Guide` | `Multi-View`). Right framed 16:9
 *   `LIVE PREVIEW` window with red `LIVE` badge (no gradient obscuring scorebugs), or local Weather.
 * - Lower 2-Column Dashboard:
 *   - Left Column (44%): `LIVE SCORES` with red live-count badge, league dropdown, single-row
 *     tabular score cards (`DtvBadge` clock + `CH XXX ▸`), and `Next:` upcoming footer row.
 *   - Right Column (56%): 2×3 compact 2-line `MY CHANNELS` grid (slot 6 GLZ Radio when available)
 *     plus 3-column `CONTINUE WATCHING` progress cards.
 */
@Composable
fun GoogleTvHomeScreen(
    channels: List<Channel>,
    guide: EpgGuide,
    sportsGames: List<com.glztv.app.data.SportsGame> = emptyList(),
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
    entertainmentApps: List<EntertainmentApp>,
    guestName: String,
    experience: GuestExperience,
    weather: WeatherInfo?,
    networkInfo: NetworkInfo?,
    onWatchChannel: (Channel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpenGuide: () -> Unit,
    onOpenMultiView: () -> Unit = {},
    onOpenSports: () -> Unit = {},
    onOpenMovies: () -> Unit = {},
    onOpenRadio: () -> Unit,
    onOpenApps: () -> Unit = {},
    onOpenWeather: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWelcome: () -> Unit = {},
    onLaunchApp: (EntertainmentApp) -> Unit,
    sportsBarKioskEnabled: Boolean = false,
    onStartSportsBarKiosk: () -> Unit = {},
    previewContent: (@Composable () -> Unit)? = null,
    propertyVideoBackdrop: (@Composable () -> Unit)? = null,
    isFamilyChannel: Boolean = false,
    hasUpdate: Boolean = false,
    onOpenUpdate: () -> Unit = {},
    radioPlaying: Boolean = false,
    radioPlaybackState: RadioPlaybackState? = null,
    onToggleRadioPlayPause: () -> Unit = {},
    onStopRadio: () -> Unit = {},
    sportsTickerEnabled: Boolean = false,
    tickerOptions: com.glztv.app.ui.components.TickerDisplayOptions = com.glztv.app.ui.components.TickerDisplayOptions(),
    trafficIncidents: List<com.glztv.app.model.TrafficIncident> = emptyList(),
    headlines: List<com.glztv.app.model.NewsHeadline> = emptyList(),
    onOpenSpeedTest: () -> Unit = {},
    homeFocusRequester: FocusRequester? = null,
    livePipPillFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    val viewport = LocalTvViewport.current
    val horizontalPad = viewport.safeHorizontal.coerceAtLeast(24.dp)

    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            now = System.currentTimeMillis()
        }
    }

    val quickWatchChannel = remember(channels, previewChannel, resumeChannel) {
        previewChannel ?: resumeChannel ?: channels.firstOrNull()
    }
    val eventChannels = remember(channels, guide, sportsGames, now) {
        com.glztv.app.data.SportsChannelMatcher.filterValidLiveEvents(channels, guide, sportsGames, now)
    }
    var selectedLeague by remember { mutableStateOf("ALL") }
    val availableLeagues = remember(sportsGames) {
        val present = sportsGames.map { it.league.uppercase(Locale.US) }.filter { it.isNotBlank() }.distinct()
        val ordered = BLUEBIRD_LEAGUE_ORDER.filter { it in present } + present.filter { it !in BLUEBIRD_LEAGUE_ORDER }
        listOf("ALL") + ordered
    }
    val leagueScopedGames = remember(sportsGames, selectedLeague) {
        val base = if (selectedLeague == "ALL") sportsGames else sportsGames.filter { it.league.equals(selectedLeague, ignoreCase = true) }
        base.sortedWith(
            compareBy<com.glztv.app.data.SportsGame> {
                when {
                    it.isLive -> 0
                    it.isFinal -> 1
                    else -> 2
                }
            }.thenBy { it.startTimeMillis }
        )
    }
    val continueWatchingMovies = remember(movies, vodProgress) {
        movies.mapNotNull { movie ->
            val entry = vodProgress[movie.id]
            if (entry != null && !entry.completed && entry.positionSec >= 10) movie to entry else null
        }.sortedByDescending { it.second.updatedAt }.take(3)
    }
    val myChannelTiles = remember(channels, favorites, recentChannels, resumeChannel, radioStations, currentRadioStation, radioPlaying) {
        val featuredRadio = currentRadioStation ?: radioStations.firstOrNull()
        val tvLimit = if (featuredRadio != null) 5 else 6
        val tvTiles = buildList {
            resumeChannel?.let { add(it) }
            channels.filter { it.id in favorites }.forEach { add(it) }
            recentChannels.forEach { add(it) }
            channels.filterNot { it.isLiveEvent() }.take(12).forEach { add(it) }
        }.distinctBy { it.id }.take(tvLimit).map { HomeChannelTile.Tv(it) }
        if (featuredRadio != null) {
            tvTiles + HomeChannelTile.Radio(
                station = featuredRadio,
                onAir = currentRadioStation != null && radioPlaying
            )
        } else {
            tvTiles
        }
    }

    // The caller may own this requester so overlays (exit banner) can hand
    // focus back to Home's primary action when they dismiss.
    val watchLiveFocus = remember(homeFocusRequester) { homeFocusRequester ?: FocusRequester() }
    LaunchedEffect(Unit) {
        delay(100)
        runCatching { watchLiveFocus.requestFocus() }
    }

    val isRadioBannerMode = radioPlaying || currentRadioStation != null
    val showPreviewVideo = !isRadioBannerMode && previewChannel != null && previewContent != null
    val bothBottomBars = isRadioBannerMode && sportsTickerEnabled
    val anyBottomBar = isRadioBannerMode || sportsTickerEnabled
    val compactHero = bothBottomBars || viewport.isCompactHeight
    val heroHeight = when {
        bothBottomBars -> 148.dp
        anyBottomBar -> if (viewport.isCompactHeight) 156.dp else 166.dp
        viewport.isCompactHeight -> 174.dp
        else -> 188.dp
    }

    val holidayEnabled = com.glztv.app.ui.components.LocalHolidayThemeEnabled.current
    Box(modifier = modifier.fillMaxSize().background(DtvChrome.ScreenBg)) {
    Column(
        modifier = Modifier.fillMaxSize()
    ) {
        // ── 1. Shared DirecTV HD Top Bar ("GlzTV") ────────────────────────────────
        DtvTopCommandBar(
            activeTab = DtvNavTab.Home,
            nowMillis = now,
            weather = weather,
            guestLabel = guestName.trim()
                .takeIf { it.isNotEmpty() && !it.equals("Guest", ignoreCase = true) && !it.equals("Viewer", ignoreCase = true) }
                ?: experience.propertyName.ifBlank { "Viewer" },
            hasUpdate = hasUpdate,
            showMoviesTab = movies.isNotEmpty(),
            sportsBarKioskEnabled = sportsBarKioskEnabled,
            onSelectTab = { tab ->
                when (tab) {
                    DtvNavTab.Home -> runCatching { watchLiveFocus.requestFocus() }
                    DtvNavTab.Guide -> onOpenGuide()
                    DtvNavTab.Sports -> onOpenSports()
                    DtvNavTab.Apps -> onOpenApps()
                    DtvNavTab.Movies -> onOpenMovies()
                    DtvNavTab.Radio -> onOpenRadio()
                    DtvNavTab.Weather -> onOpenWeather()
                    DtvNavTab.SportsBar -> onStartSportsBarKiosk()
                }
            },
            onOpenUpdate = onOpenUpdate,
            onOpenWelcome = onOpenWelcome,
            onOpenSettings = onOpenSettings,
            livePipPillFocusRequester = livePipPillFocusRequester
        )

        // ── 2. DirecTV HD Hero Bar (GlzHub Preview Video OR Hero Image / GlzTV Wallpaper + Bled Weather)
        val propertyBgUrl = experience.heroImageUrl?.takeIf { it.isNotBlank() }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .clipToBounds()
                .background(DtvChrome.BannerGradient)
        ) {
            // Whenever Radio is active OR no GlzHub preview channel is set, show Hero Video/Image (or GlzTV orbital wallpaper fallback)
            if (!showPreviewVideo) {
                val isVideoBackdrop = propertyVideoBackdrop != null
                if (isVideoBackdrop) {
                    Image(
                        painter = painterResource(id = R.drawable.glztv_splash_bg),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    propertyVideoBackdrop?.invoke()
                } else if (propertyBgUrl != null) {
                    AsyncImage(
                        model = propertyBgUrl,
                        contentDescription = experience.propertyName.ifBlank { "GLZ TV" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.glztv_splash_bg),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0.00f to Color(0xD90A0D12),
                                    0.45f to Color(0x8C0A0D12),
                                    0.72f to Color(0xCC0C1017),
                                    1.00f to Color(0xF20B0F16)
                                )
                            )
                        )
                )
            }

            // Right Third: Framed 16:9 LIVE PREVIEW card (no gradient bleed covering scorebugs) OR borderless Weather
            val activePreview = previewContent
            val active = previewChannel
            if (showPreviewVideo && activePreview != null && active != null) {
                var previewFocused by remember { mutableStateOf(false) }
                val previewInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(
                            end = horizontalPad,
                            top = if (compactHero) 8.dp else 10.dp,
                            bottom = if (compactHero) 8.dp else 10.dp
                        )
                        .fillMaxHeight()
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFF0B1018))
                        .border(
                            width = if (previewFocused) 2.dp else 1.dp,
                            color = if (previewFocused) DtvChrome.ElectricBlue else DtvChrome.CardBorder,
                            shape = RoundedCornerShape(4.dp)
                        )
                        .onFocusChanged { previewFocused = it.isFocused }
                        .onKeyEvent { keyEvent ->
                            if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                when (keyEvent.nativeKeyEvent.keyCode) {
                                    KeyEvent.KEYCODE_DPAD_CENTER,
                                    KeyEvent.KEYCODE_ENTER,
                                    KeyEvent.KEYCODE_NUMPAD_ENTER -> { onWatchChannel(active); true }
                                    else -> false
                                }
                            } else false
                        }
                        .clickable(interactionSource = previewInteraction, indication = null) { onWatchChannel(active) }
                ) {
                    activePreview()
                    DtvBadge(
                        text = "LIVE",
                        color = Color(0xFFDC2626),
                        height = 20.dp,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    )
                }
            } else if (weather != null) {
                HeroRightWeatherPanel(
                    weather = weather,
                    compact = compactHero,
                    onClick = onOpenWeather,
                    modifier = Modifier
                        .fillMaxWidth(0.38f)
                        .fillMaxHeight()
                        .align(Alignment.CenterEnd)
                        .padding(
                            end = horizontalPad,
                            top = if (compactHero) 6.dp else 12.dp,
                            bottom = if (compactHero) 6.dp else 12.dp
                        )
                )
            }

            // Left Two-Thirds: Radio Playing OR ON NOW Preview Channel OR Property Welcome
            val currentProg = remember(active?.id, guide, now) {
                active?.let { guide.nowProgrammeForChannel(it, now) }
            }
            val matchedHeroGame = remember(active?.id, guide, sportsGames, now) {
                active?.let {
                    com.glztv.app.data.SportsChannelMatcher.findMatchingGameForChannel(it, guide, sportsGames, now)
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth(0.62f)
                    .fillMaxHeight()
                    .padding(
                        start = horizontalPad,
                        top = if (compactHero) 12.dp else 16.dp,
                        bottom = if (compactHero) 12.dp else 16.dp,
                        end = 20.dp
                    ),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                if (isRadioBannerMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (compactHero) 2.dp else 5.dp)) {
                        Text(
                            text = "RADIO ON AIR",
                            color = DtvChrome.ElectricBlueSoft,
                            fontSize = 12.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.0.sp
                        )
                        Text(
                            text = currentRadioStation?.name?.ifBlank { "Radio Playing" } ?: "Radio Playing",
                            color = Color.White,
                            fontSize = if (compactHero) 24.sp else 28.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        currentRadioStation?.let { st ->
                            val track = listOfNotNull(
                                radioPlaybackState?.icyArtist?.takeIf { it.isNotBlank() },
                                radioPlaybackState?.icyTitle?.takeIf { it.isNotBlank() }
                            ).joinToString(" — ").takeIf { it.isNotBlank() }
                            Text(
                                text = track ?: st.genre.ifBlank { "Live Radio" },
                                color = DtvChrome.SecondaryText,
                                fontSize = if (compactHero) 12.sp else 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DtvCellButton(
                            label = "Open Radio",
                            activeBar = true,
                            compact = compactHero,
                            modifier = Modifier.focusRequester(watchLiveFocus),
                            onClick = onOpenRadio
                        )
                        if (quickWatchChannel != null) {
                            DtvCellButton(
                                label = "Watch live",
                                compact = compactHero,
                                onClick = { onWatchChannel(quickWatchChannel) }
                            )
                        }
                        DtvCellButton(
                            label = "Guide",
                            compact = compactHero,
                            onClick = onOpenGuide
                        )
                    }
                } else if (showPreviewVideo && active != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(if (compactHero) 3.dp else 5.dp)) {
                        Text(
                            text = if (active.number.isNotBlank()) "ON NOW · CH ${active.number}" else "ON NOW",
                            color = DtvChrome.ElectricBlueSoft,
                            fontSize = if (compactHero) 12.sp else 13.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.0.sp,
                            maxLines = 1
                        )

                        val heroTitle = remember(active, currentProg, matchedHeroGame) {
                            val rawProg = currentProg?.title?.takeIf { it.isNotBlank() }
                                ?: active.eventTitle.takeIf { it.isNotBlank() }
                            when {
                                matchedHeroGame != null && (rawProg == null ||
                                    rawProg.length < 18 ||
                                    rawProg.startsWith("Live:", ignoreCase = true) ||
                                    rawProg.equals(active.name, ignoreCase = true)) ->
                                    "${matchedHeroGame.subLeague}: ${matchedHeroGame.awayTeam.shortName} at ${matchedHeroGame.homeTeam.shortName}"
                                rawProg != null -> rawProg
                                else -> active.name
                            }
                        }
                        Text(
                            text = heroTitle,
                            color = Color.White,
                            fontSize = if (compactHero) 24.sp else 28.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        val timeRange = currentProg?.let {
                            "${formatDtvCompactTime(it.startMillis)} – ${formatDtvCompactTime(it.endMillis)}"
                        } ?: "Live"
                        val metaLine = buildList {
                            add(active.name)
                            add(timeRange)
                            if (matchedHeroGame != null && (matchedHeroGame.isLive || matchedHeroGame.isFinal)) {
                                add("${matchedHeroGame.clockPeriodLabel}, ${matchedHeroGame.awayTeam.abbreviation} ${matchedHeroGame.awayTeam.score}–${matchedHeroGame.homeTeam.score}")
                            }
                        }.joinToString(" · ")
                        Text(
                            text = metaLine,
                            color = DtvChrome.SecondaryText,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DtvCellButton(
                            label = "Watch live",
                            activeBar = true,
                            compact = compactHero,
                            modifier = Modifier.focusRequester(watchLiveFocus),
                            onClick = { onWatchChannel(active) }
                        )
                        DtvCellButton(
                            label = "Guide",
                            compact = compactHero,
                            onClick = onOpenGuide
                        )
                        DtvCellButton(
                            label = "Multi-View",
                            compact = compactHero,
                            onClick = onOpenMultiView
                        )
                    }
                } else {
                    // No GLZ Hub preview channel set: Welcome over Hero Image / GLZ TV Wallpaper
                    val propertyEyebrow = experience.propertyName.ifBlank { "GLZ TV" }.uppercase()
                    val welcomeHeadline = if (guestName.isNotBlank() &&
                        !guestName.equals("Guest", ignoreCase = true) &&
                        !guestName.equals("Viewer", ignoreCase = true)
                    ) {
                        "Welcome, $guestName"
                    } else if (experience.propertyName.isNotBlank()) {
                        "Welcome to ${experience.propertyName}"
                    } else {
                        "Welcome to GLZ TV"
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = propertyEyebrow,
                            color = DtvChrome.ElectricBlueSoft,
                            fontSize = 12.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.0.sp,
                            maxLines = 1
                        )
                        Text(
                            text = welcomeHeadline,
                            color = Color.White,
                            fontSize = if (viewport.isCompactHeight) 24.sp else 28.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = experience.welcomeMessage.ifBlank { "Live TV, Movies, Sports & Radio." },
                            color = DtvChrome.SecondaryText,
                            fontSize = 13.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        DtvCellButton(
                            label = "Watch live",
                            activeBar = true,
                            compact = compactHero,
                            modifier = Modifier.focusRequester(watchLiveFocus),
                            onClick = { quickWatchChannel?.let(onWatchChannel) ?: onOpenGuide() }
                        )
                        DtvCellButton(
                            label = "Guide",
                            compact = compactHero,
                            onClick = onOpenGuide
                        )
                        DtvCellButton(
                            label = "Multi-View",
                            compact = compactHero,
                            onClick = onOpenMultiView
                        )
                    }
                }
            }
        }

        // ── Strong DirecTV Divider between Hero Bar and 2-Column Dashboard ────────
        Box(Modifier.fillMaxWidth().height(2.dp).background(DtvChrome.Divider))
        Box(Modifier.fillMaxWidth().height(1.dp).background(DtvChrome.ElectricBlue.copy(alpha = 0.35f)))

        // ── 3. Bluebird Non-Scrollable 2-Column Dashboard ─────────────────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = horizontalPad, vertical = if (anyBottomBar) 8.dp else 12.dp),
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // LEFT COLUMN (44%): LIVE SCORES + red count badge + league dropdown + Next: footer
            Column(
                modifier = Modifier
                    .weight(0.44f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val activeOrFinal = remember(leagueScopedGames) { leagueScopedGames.filter { !it.isUpcoming } }
                val upcomingGames = remember(leagueScopedGames) { leagueScopedGames.filter { it.isUpcoming } }
                val primaryGames = remember(activeOrFinal, upcomingGames) {
                    if (activeOrFinal.isNotEmpty()) activeOrFinal.take(3) else upcomingGames.take(3)
                }
                val nextFooterGame = remember(primaryGames, upcomingGames) {
                    upcomingGames.firstOrNull { up -> primaryGames.none { it.id == up.id } }
                }
                val visibleEvents = eventChannels.take(3)

                if (primaryGames.isNotEmpty()) {
                    val liveCount = leagueScopedGames.count { it.isLive }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "LIVE SCORES",
                                color = DtvChrome.SecondaryText,
                                fontSize = 12.sp,
                                fontFamily = BarlowCondensedFontFamily,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.0.sp
                            )
                            if (liveCount > 0) {
                                DtvBadge(
                                    text = "$liveCount LIVE",
                                    color = Color(0xFFDC2626),
                                    height = 20.dp
                                )
                            }
                        }
                        if (availableLeagues.size > 1) {
                            DtvLeagueFilterChip(
                                label = if (selectedLeague == "ALL") "All leagues ▾" else "$selectedLeague ▾",
                                onClick = {
                                    val idx = availableLeagues.indexOf(selectedLeague).coerceAtLeast(0)
                                    selectedLeague = availableLeagues[(idx + 1) % availableLeagues.size]
                                }
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val displayPrimary = if (nextFooterGame == null && !compactHero && activeOrFinal.size >= 4) {
                            activeOrFinal.take(4)
                        } else {
                            primaryGames
                        }
                        displayPrimary.forEach { game ->
                            val directChannel = remember(game.id, channels, guide, now) {
                                com.glztv.app.data.SportsChannelMatcher.findDirectChannel(game, channels, guide, now)
                            }
                            DtvScoreboardGameRow(
                                game = game,
                                directChannel = directChannel,
                                onClick = { directChannel?.let(onWatchChannel) ?: onOpenSports() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                        if (nextFooterGame != null) {
                            val nextDirectChannel = remember(nextFooterGame.id, channels, guide, now) {
                                com.glztv.app.data.SportsChannelMatcher.findDirectChannel(nextFooterGame, channels, guide, now)
                            }
                            DtvNextGameFooterRow(
                                game = nextFooterGame,
                                directChannel = nextDirectChannel,
                                onClick = { nextDirectChannel?.let(onWatchChannel) ?: onOpenSports() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (compactHero) 40.dp else 44.dp)
                            )
                        } else if (displayPrimary.size <= 2 && weather != null) {
                            DtvHomeWeatherWidget(
                                weather = weather,
                                compact = true,
                                onClick = onOpenWeather,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                            )
                        }
                    }
                } else {
                    if (visibleEvents.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "LIVE SPORTS & EVENTS",
                                    color = DtvChrome.SecondaryText,
                                    fontSize = 12.sp,
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.0.sp
                                )
                                DtvBadge(
                                    text = "${eventChannels.size} LIVE",
                                    color = Color(0xFFDC2626),
                                    height = 20.dp
                                )
                            }
                            if (eventChannels.size > 3) {
                                DtvMoreLinkChip(
                                    label = "+${eventChannels.size - 3} more ▸",
                                    onClick = onOpenGuide
                                )
                            }
                        }

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            visibleEvents.forEach { eventCh ->
                                val prog = remember(eventCh.id, guide, now) {
                                    guide.nowProgrammeForChannel(eventCh, now)
                                }
                                val pct = prog?.let {
                                    ((now - it.startMillis).toFloat() / (it.endMillis - it.startMillis).coerceAtLeast(1L))
                                        .coerceIn(0f, 1f)
                                } ?: 0.5f
                                DtvCompactEventRow(
                                    channel = eventCh,
                                    progress = pct,
                                    onClick = { onWatchChannel(eventCh) }
                                )
                            }
                        }
                    }

                    // Weather Widget in Left Column whenever there are 0, 1, or 2 live events
                    if (visibleEvents.size < 3 && weather != null) {
                        DtvHomeWeatherWidget(
                            weather = weather,
                            compact = visibleEvents.isNotEmpty(),
                            onClick = onOpenWeather,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                        )
                    }
                }
            }

            // Crisp Vertical Divider between Left and Right columns
            Box(
                Modifier
                    .width(1.dp)
                    .fillMaxHeight()
                    .background(DtvChrome.Divider)
            )

            // RIGHT COLUMN (56%): 2x3 2-line MY CHANNELS Grid + 3-column CONTINUE WATCHING
            Column(
                modifier = Modifier
                    .weight(0.56f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "MY CHANNELS",
                        color = DtvChrome.SecondaryText,
                        fontSize = 12.sp,
                        fontFamily = BarlowCondensedFontFamily,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.0.sp
                    )
                    DtvMoreLinkChip(
                        label = "All ${channels.size} in Guide ▸",
                        onClick = onOpenGuide
                    )
                }

                // 3 rows × 2 columns = 6 compact 2-line tiles (slot 6 = GLZ Radio when available)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val rows = myChannelTiles.chunked(2)
                    rows.forEach { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            pair.forEach { tile ->
                                when (tile) {
                                    is HomeChannelTile.Tv -> {
                                        val ch = tile.channel
                                        val prog = remember(ch.id, guide, now) {
                                            guide.nowProgrammeForChannel(ch, now)
                                        }
                                        val enrichedTitle = remember(ch, guide, sportsGames, now) {
                                            com.glztv.app.data.SportsChannelMatcher.resolveChannelShowTitle(
                                                ch, guide, sportsGames, now
                                            )
                                        }
                                        DtvCompactChannelCard(
                                            channel = ch,
                                            programmeTitle = enrichedTitle.ifBlank { prog?.title.orEmpty() },
                                            isFavorite = ch.id in favorites,
                                            guide = guide,
                                            compact = compactHero,
                                            onClick = { onWatchChannel(ch) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                    is HomeChannelTile.Radio -> {
                                        DtvRadioChannelCard(
                                            station = tile.station,
                                            onAir = tile.onAir,
                                            compact = compactHero,
                                            onClick = {
                                                if (tile.onAir && currentRadioStation?.code == tile.station.code) {
                                                    onOpenRadio()
                                                } else {
                                                    onPlayRadioStation(tile.station)
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                        )
                                    }
                                }
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }

                    if (continueWatchingMovies.isNotEmpty()) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "CONTINUE WATCHING",
                                    color = DtvChrome.SecondaryText,
                                    fontSize = 12.sp,
                                    fontFamily = BarlowCondensedFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.0.sp
                                )
                                DtvMoreLinkChip(
                                    label = "Movies ▸",
                                    onClick = onOpenMovies
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(if (compactHero) 48.dp else 54.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                continueWatchingMovies.forEach { (movie, entry) ->
                                    DtvHomeContinueWatchingCard(
                                        movie = movie,
                                        entry = entry,
                                        onClick = { onWatchMovie(movie) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight()
                                    )
                                }
                                repeat((3 - continueWatchingMovies.size).coerceAtLeast(0)) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── 4. Flush DirecTV Radio Player Bar (docked at bottom when Radio active)
        AnimatedVisibility(
            visible = currentRadioStation != null,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            HomeRadioPlayerBar(
                station = currentRadioStation,
                isPlaying = radioPlaying,
                playbackState = radioPlaybackState,
                onTogglePlayPause = onToggleRadioPlayPause,
                onStop = onStopRadio
            )
        }

        // ── 5. Persistent Broadcast Ticker (takes Radio slot when Radio is off, or docks below Radio)
        AnimatedVisibility(
            visible = sportsTickerEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            com.glztv.app.ui.components.DtvSportsTickerBar(
                games = sportsGames,
                weather = weather,
                trafficIncidents = trafficIncidents,
                headlines = headlines,
                options = tickerOptions
            )
        }
    }
    if (holidayEnabled) {
        com.glztv.app.ui.components.HolidaySnowfallOverlay(
            modifier = Modifier.fillMaxSize(),
            flakeCount = 30
        )
    }
    }
}

@Composable
private fun HeroRightWeatherPanel(
    weather: WeatherInfo,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val today = weather.forecast.firstOrNull()
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (focused) Color(0xCC000000) else Color.Transparent)
            .then(
                if (focused) Modifier.border(2.dp, DtvChrome.ElectricBlue, RoundedCornerShape(3.dp))
                else Modifier
            )
            .onFocusChanged { focused = it.isFocused }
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
            .padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 8.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = "LOCAL WEATHER",
                color = DtvChrome.ElectricBlueSoft,
                fontSize = if (compact) 10.sp else 11.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.0.sp
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                com.glztv.app.ui.components.DtvWeatherIcon(
                    weatherCode = weather.weatherCode,
                    size = if (compact) 32.dp else 38.dp,
                    contentDescription = "Weather"
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${weather.temperature}°",
                        color = Color.White,
                        fontSize = if (compact) 30.sp else 36.sp,
                        lineHeight = if (compact) 32.sp else 38.sp,
                        fontWeight = FontWeight.Light
                    )
                    Text(
                        text = weather.location.ifBlank { "Current Location" },
                        color = DtvChrome.PrimaryText.copy(alpha = 0.88f),
                        fontSize = if (compact) 11.sp else 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(
                text = buildList {
                    add("Feels ${weather.feelsLike}°")
                    if (today != null) add("H ${today.high}° / L ${today.low}°")
                    add("${weather.humidity}% hum")
                }.joinToString(" · "),
                color = DtvChrome.SecondaryText,
                fontSize = if (compact) 10.sp else 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DtvScoreboardGameRow(
    game: com.glztv.app.data.SportsGame,
    directChannel: Channel?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val awayNum = game.awayTeam.score.toIntOrNull()
    val homeNum = game.homeTeam.score.toIntOrNull()
    val hasScores = (game.isLive || game.isFinal) && awayNum != null && homeNum != null
    val awayLeading = hasScores && (game.awayTeam.winner || awayNum > homeNum)
    val homeLeading = hasScores && (game.homeTeam.winner || homeNum > awayNum)
    val tabular = TextStyle(fontFeatureSettings = "tnum")

    val awayColor = if (awayLeading || !hasScores || !homeLeading) Color.White else DtvChrome.SecondaryText
    val homeColor = if (homeLeading || !hasScores || !awayLeading) Color.White else DtvChrome.SecondaryText
    val awayScoreColor = if (awayLeading) Color(0xFFFFD43B) else if (!homeLeading) Color.White else DtvChrome.SecondaryText
    val homeScoreColor = if (homeLeading) Color(0xFFFFD43B) else if (!awayLeading) Color.White else DtvChrome.SecondaryText

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (isFocused) Color(0xFF0A0F18) else Color(0xFF0C1017))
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
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Left: [Logo] AWAY 24 - 17 HOME [Logo]
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (game.awayTeam.logoUrl.isNotBlank()) {
                AsyncImage(
                    model = game.awayTeam.logoUrl,
                    contentDescription = game.awayTeam.abbreviation,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(22.dp)
                )
            }
            Text(
                text = game.awayTeam.abbreviation,
                color = awayColor,
                fontSize = 16.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = if (awayLeading || !hasScores) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1
            )
            if (hasScores) {
                Text(
                    text = game.awayTeam.score.ifBlank { "0" },
                    color = awayScoreColor,
                    fontSize = 19.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = if (awayLeading) FontWeight.Black else FontWeight.Bold,
                    textAlign = TextAlign.End,
                    style = tabular,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = 22.dp)
                )
                Text(
                    text = "–",
                    color = DtvChrome.MutedText,
                    fontSize = 14.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = game.homeTeam.score.ifBlank { "0" },
                    color = homeScoreColor,
                    fontSize = 19.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = if (homeLeading) FontWeight.Black else FontWeight.Bold,
                    style = tabular,
                    maxLines = 1,
                    modifier = Modifier.widthIn(min = 22.dp)
                )
            } else {
                Text(
                    text = "at",
                    color = DtvChrome.MutedText,
                    fontSize = 13.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            Text(
                text = game.homeTeam.abbreviation,
                color = homeColor,
                fontSize = 16.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = if (homeLeading || !hasScores) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1
            )
            if (game.homeTeam.logoUrl.isNotBlank()) {
                AsyncImage(
                    model = game.homeTeam.logoUrl,
                    contentDescription = game.homeTeam.abbreviation,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Right: clock/status DtvBadge + channel link
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (game.clockPeriodLabel.isNotBlank()) {
                when {
                    game.isLive -> DtvBadge(
                        text = game.clockPeriodLabel,
                        color = DtvChrome.ElectricBlue,
                        style = DtvBadgeStyle.Tint,
                        textColor = DtvChrome.ElectricBlueSoft,
                        height = 20.dp
                    )
                    game.isFinal -> DtvBadge(
                        text = game.clockPeriodLabel,
                        color = Color.White,
                        style = DtvBadgeStyle.Tint,
                        textColor = Color(0xFFD0D7E2),
                        height = 20.dp
                    )
                    else -> DtvBadge(
                        text = game.clockPeriodLabel,
                        color = Color(0xFF4A525E),
                        style = DtvBadgeStyle.Outline,
                        height = 20.dp
                    )
                }
            }
            val rightLabel = when {
                directChannel != null && directChannel.number.isNotBlank() -> "CH ${directChannel.number} ▸"
                directChannel != null -> "${directChannel.callSign.ifBlank { directChannel.name }.take(8)} ▸"
                game.primaryBroadcast.isNotBlank() -> "${game.primaryBroadcast.take(8)} ▸"
                else -> ""
            }
            if (rightLabel.isNotBlank()) {
                Text(
                    text = rightLabel,
                    color = if (isFocused) Color.White else DtvChrome.SecondaryText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun DtvNextGameFooterRow(
    game: com.glztv.app.data.SportsGame,
    directChannel: Channel?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val rightText = buildString {
        if (game.clockPeriodLabel.isNotBlank()) append(game.clockPeriodLabel)
        val chPart = directChannel?.number?.takeIf { it.isNotBlank() }?.let { "CH $it" }
            ?: game.primaryBroadcast.takeIf { it.isNotBlank() }
        if (!chPart.isNullOrBlank()) {
            if (isNotEmpty()) append(" · ")
            append(chPart)
        }
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (isFocused) Color(0xFF0A0F18) else Color(0xFF0A0E14))
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) DtvChrome.ElectricBlue else DtvChrome.CardBorder.copy(alpha = 0.8f),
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
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Next:",
                color = DtvChrome.MutedText,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "${game.awayTeam.abbreviation} @ ${game.homeTeam.abbreviation}",
                color = if (isFocused) Color.White else DtvChrome.PrimaryText,
                fontSize = 13.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
        if (rightText.isNotBlank()) {
            Text(
                text = rightText,
                color = if (isFocused) DtvChrome.ElectricBlueSoft else DtvChrome.SecondaryText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DtvCompactEventRow(
    channel: Channel,
    progress: Float,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val league = channel.eventLeague?.takeIf { it.isNotBlank() } ?: "LIVE"
    val title = channel.eventTitle?.takeIf { it.isNotBlank() } ?: channel.name

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(62.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (isFocused) Color.Black else Color.Transparent)
            .then(if (!isFocused) Modifier.background(DtvChrome.CardGradient) else Modifier)
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) DtvChrome.ElectricBlue else DtvChrome.CardBorder,
                shape = RoundedCornerShape(3.dp)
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
        Box(
            Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(if (isFocused) DtvChrome.ElectricBlue else DtvChrome.LiveRed)
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = league.uppercase(Locale.getDefault()),
                    color = DtvChrome.ElectricBlueSoft,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                Text(
                    text = "● LIVE · ${channel.number.ifBlank { "PPV" }}",
                    color = Color(0xFFF87171),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = title,
                color = if (isFocused) Color.White else DtvChrome.PrimaryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            DtvProgressBar(progress = progress.coerceIn(0.06f, 1f), modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun DtvHomeWeatherWidget(
    weather: WeatherInfo,
    compact: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val today = weather.forecast.firstOrNull()
    val inputFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val dayFmt = remember { SimpleDateFormat("EEE", Locale.getDefault()) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (focused) Color.Black else Color.Transparent)
            .then(if (!focused) Modifier.background(DtvChrome.CardGradient) else Modifier)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) DtvChrome.ElectricBlue else DtvChrome.CardBorder,
                shape = RoundedCornerShape(3.dp)
            )
            .onFocusChanged { focused = it.isFocused }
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
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LOCAL WEATHER",
                    color = DtvChrome.ElectricBlue,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = "Full Forecast ▸",
                    color = if (focused) DtvChrome.ElectricBlueSoft else DtvChrome.MutedText,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    com.glztv.app.ui.components.DtvWeatherIcon(
                        weatherCode = weather.weatherCode,
                        size = if (compact) 28.dp else 38.dp,
                        contentDescription = "Weather"
                    )
                    Column {
                        Text(
                            text = "${weather.temperature}°",
                            color = Color.White,
                            fontSize = if (compact) 24.sp else 34.sp,
                            fontWeight = FontWeight.Light
                        )
                        Text(
                            text = weather.location.ifBlank { "Current Location" },
                            color = DtvChrome.SecondaryText,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    if (today != null) {
                        Text(
                            text = "H ${today.high}° / L ${today.low}°",
                            color = DtvChrome.PrimaryText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Text(
                        text = "${weather.humidity}% hum · ${weather.windSpeedMph} mph",
                        color = DtvChrome.SecondaryText,
                        fontSize = 10.sp
                    )
                }
            }

            if (!compact && weather.forecast.size >= 3) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    weather.forecast.take(4).forEachIndexed { idx, day ->
                        val label = remember(day.date, idx) {
                            if (idx == 0) "Today"
                            else runCatching { dayFmt.format(requireNotNull(inputFmt.parse(day.date))) }
                                .getOrDefault(day.date.takeLast(2))
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .background(Color(0xFF101319), RoundedCornerShape(2.dp))
                                .border(1.dp, DtvChrome.RowDivider, RoundedCornerShape(2.dp))
                                .padding(vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(label, color = DtvChrome.MutedText, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                            com.glztv.app.ui.components.DtvWeatherIcon(
                                weatherCode = day.weatherCode,
                                size = 16.dp,
                                isNight = false
                            )
                            Text("${day.high}°/${day.low}°", color = DtvChrome.PrimaryText, fontSize = 10.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DtvCompactChannelCard(
    channel: Channel,
    programmeTitle: String,
    isFavorite: Boolean,
    guide: EpgGuide,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val heading = buildString {
        if (channel.number.isNotBlank()) append(channel.number).append(" ")
        append(channel.callSign.ifBlank { channel.name })
    }.trim()

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (isFocused) Color(0xFF0A0F18) else Color(0xFF0C1017))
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
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GoogleTvChannelLogo(
            channel = channel,
            size = if (compact) 30.dp else 34.dp,
            guide = guide,
            shape = RoundedCornerShape(4.dp)
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = heading,
                    color = Color.White,
                    fontSize = if (compact) 13.sp else 14.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isFavorite) {
                    Icon(
                        Icons.Default.Star,
                        contentDescription = null,
                        tint = DtvChrome.Gold,
                        modifier = Modifier.size(11.dp)
                    )
                }
            }
            Text(
                text = programmeTitle.ifBlank { channel.group.ifBlank { "Live" } },
                color = if (isFocused) DtvChrome.PrimaryText else DtvChrome.SecondaryText,
                fontSize = if (compact) 11.sp else 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DtvRadioChannelCard(
    station: RadioStation,
    onAir: Boolean,
    compact: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val num = station.code.takeIf { it.isNotBlank() && it.all(Char::isDigit) } ?: "900"
    val heading = "$num ${station.name.ifBlank { "GLZ Radio" }}"
    val subtitle = buildString {
        append(station.genre.ifBlank { "Live Radio" })
        if (onAir) append(" · On air")
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (isFocused) Color(0xFF0A0F18) else Color(0xFF0C1017))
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
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        val logoSize = if (compact) 30.dp else 34.dp
        if (!station.logoUrl.isNullOrBlank()) {
            AsyncImage(
                model = station.logoUrl,
                contentDescription = station.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(logoSize)
                    .clip(RoundedCornerShape(4.dp))
            )
        } else {
            Box(
                modifier = Modifier
                    .size(logoSize)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF166534)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "GLZ",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Black,
                    maxLines = 1
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = heading,
                color = Color.White,
                fontSize = if (compact) 13.sp else 14.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                color = if (onAir) Color(0xFF4ADE80) else if (isFocused) DtvChrome.PrimaryText else DtvChrome.SecondaryText,
                fontSize = if (compact) 11.sp else 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun DtvLeagueFilterChip(
    label: String,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(3.dp))
            .background(if (focused) Color(0xFF0A0F18) else Color(0xFF10151E))
            .border(
                width = 1.dp,
                color = if (focused) DtvChrome.ElectricBlue else DtvChrome.Divider,
                shape = RoundedCornerShape(3.dp)
            )
            .onFocusChanged { focused = it.isFocused }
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
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (focused) Color.White else DtvChrome.PrimaryText,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun DtvMoreLinkChip(
    label: String,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Text(
        text = label,
        color = if (focused) Color.White else DtvChrome.ElectricBlueSoft,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(2.dp))
            .background(if (focused) DtvChrome.ElectricBlue else Color.Transparent)
            .onFocusChanged { focused = it.isFocused }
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
            .padding(horizontal = 6.dp, vertical = 2.dp)
    )
}

@Composable
private fun DtvHomeFavToggle(
    isFavorite: Boolean,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(3.dp))
            .background(if (isFocused) Color.Black else Color(0xFF171B22))
            .border(if (isFocused) 2.dp else 1.dp, if (isFocused) DtvChrome.ElectricBlue else DtvChrome.Divider, RoundedCornerShape(3.dp))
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
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isFavorite) Icons.Default.Star else Icons.Outlined.StarOutline,
            contentDescription = if (isFavorite) "Remove favorite" else "Add favorite",
            tint = if (isFavorite) DtvChrome.Gold else DtvChrome.PrimaryText,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun DtvHomeContinueWatchingCard(
    movie: Movie,
    entry: GlzHubManager.VodProgressEntry,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (isFocused) Color(0xFF0A0F18) else Color(0xFF0C1017))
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
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = movie.title,
            color = if (isFocused) Color.White else DtvChrome.PrimaryText,
            fontSize = 13.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        DtvProgressBar(
            progress = entry.fraction.coerceAtLeast(0.05f),
            modifier = Modifier.fillMaxWidth()
        )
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
    val interactionSource = remember { MutableInteractionSource() }
    val showProgress = progressFraction != null && progressFraction > 0f
    Box(
        modifier = modifier
            .width(122.dp)
            .height(178.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color(0xFF13171E))
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) DtvChrome.ElectricBlue else DtvChrome.CardBorder,
                shape = RoundedCornerShape(4.dp)
            )
            .onFocusChanged {
                val focused = it.isFocused
                if (focused && !isFocused) onFocused?.invoke()
                isFocused = focused
            }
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
        if (movie.posterUrl.isNotBlank()) {
            AsyncImage(
                model = movie.posterUrl,
                contentDescription = movie.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.55f to Color.Transparent,
                            1.0f to Color(0xEB05070A)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = if (showProgress) 10.dp else 8.dp)
        ) {
            Text(
                text = movie.title,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 14.sp
            )
            movie.releaseYear?.let { year ->
                Text(
                    text = year.toString(),
                    color = DtvChrome.SecondaryText,
                    fontSize = 10.sp
                )
            }
        }
        if (progressFraction != null && progressFraction > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.Black.copy(alpha = 0.65f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction.coerceIn(0.03f, 1f))
                        .fillMaxHeight()
                        .background(DtvChrome.ElectricBlue)
                )
            }
        }
    }
}
