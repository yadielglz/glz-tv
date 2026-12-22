@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.glztv.app

import android.util.Log
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import android.os.Build
import android.os.Bundle
import java.util.concurrent.atomic.AtomicLong
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsBasketball
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import android.view.SurfaceView
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.session.MediaSession
import com.glztv.app.data.EpgRepository
import com.glztv.app.data.PlaylistRepository
import com.glztv.app.data.PreferencesRepository
import com.glztv.app.data.WeatherRepository
import com.glztv.app.data.OpenSubtitlesRepository
import com.glztv.app.data.SportsGame
import com.glztv.app.data.SportsScoreboardRepository
import com.glztv.app.data.createPermissiveOkHttpClient
import com.glztv.app.player.RecentChannelManager
import com.glztv.app.player.PlaybackControlState
import com.glztv.app.player.PlaybackDiagnostics
import com.glztv.app.player.PlaybackErrorCategorizer
import com.glztv.app.player.PlaybackErrorCategory
import com.glztv.app.player.TrackOption
import com.glztv.app.player.TrackPreferenceManager
import com.glztv.app.player.PlaybackPerformance
import com.glztv.app.player.PlaybackDiagnosticsPanel
import com.glztv.app.player.SpeedTestResult
import com.glztv.app.ui.components.MovieSubtitleDialog
import com.glztv.app.ui.components.StreamSpeedTestDialog
import com.glztv.app.ui.screens.AmbientScreensaverScreen
import com.glztv.app.ui.components.tvFocusableWithPhysics
import com.glztv.app.ui.screens.GoogleTvGuideScreen
import com.glztv.app.ui.screens.GoogleTvHomeScreen
import com.glztv.app.ui.screens.GoogleTvPlayerOsd
import com.glztv.app.ui.screens.AppsScreen
import com.glztv.app.ui.screens.MoviesScreen
import com.glztv.app.ui.screens.SportsScreen
import com.glztv.app.ui.screens.MultiViewScreen
import com.glztv.app.ui.components.DtvSportsTickerBar
import com.glztv.app.ui.components.TickerDisplayOptions
import com.glztv.app.player.StreamHealthManager
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import com.glztv.app.player.HomeBackExitAction
import com.glztv.app.player.PlaybackLifecyclePolicy
import com.glztv.app.ui.components.ExitAppConfirmationDialog
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvNavTab
import com.glztv.app.ui.theme.DtvTopCommandBar
import com.glztv.app.ui.theme.LivePipNavState
import com.glztv.app.ui.theme.LocalLivePipNav
import com.glztv.app.ui.components.GoogleTvMiniGuide
import com.glztv.app.ui.components.GoogleTvChannelLogo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import com.glztv.app.ui.components.DtvChannelNumberHud
import com.glztv.app.ui.mobile.GlzMobileRoot
import android.content.pm.ActivityInfo
import com.glztv.app.ui.theme.GoogleTvTokens
import com.glztv.app.ui.theme.googleTvFocusable
import com.glztv.app.launcher.LauncherAppsManager
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.ui.zIndex
import com.glztv.app.ui.navigation.AppSection
import com.glztv.app.ui.navigation.ExpressiveNavigationRail
import com.glztv.app.ui.components.SlimHeader
import com.glztv.app.ui.components.UpdateModalDialog
import com.glztv.app.model.NetworkInfo
import com.glztv.app.model.WeatherInfo
import com.glztv.app.model.TrafficIncident
import com.glztv.app.model.EntertainmentApp
import com.glztv.app.player.RadioPlayerController
import com.glztv.app.ui.GlzTvApp
import com.glztv.app.ui.i18n.GlzStrings
import com.glztv.app.ui.i18n.LocalGlzStrings
import com.glztv.app.ui.screens.GlzSplashScreen
import com.glztv.app.ui.screens.GuestProfileScreen
import com.glztv.app.ui.screens.RadioScreen
import com.glztv.app.ui.screens.WeatherScreen
import com.glztv.app.ui.theme.LocalTvViewport
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream

private const val PREFS = "glz_tv"
private const val PLAYLIST_URL = "playlist_url"
private const val EPG_URL = "epg_url"
private const val REQUEST_HEADERS = "request_headers"
private const val CHANNEL_FALLBACKS = "channel_fallbacks"
private const val FAVORITES = "favorites"
private const val THEME_MODE = "theme_mode"
private const val CAPTIONS_ENABLED = "captions_enabled"
private const val CAPTION_LANGUAGE = "captions_language"
private const val LEGACY_CAPTION_LANGUAGE = "caption_language"
private const val KEEP_AWAKE_HOME = "keep_awake_home"
private const val HOME_PREVIEW_CHANNEL_ID = "home_preview_channel_id"
private const val SPORTS_BAR_KIOSK_CHANNEL_ID = "sports_bar_kiosk_channel_id"
private const val SPORTS_BAR_KIOSK_RADIO_CODE = "sports_bar_kiosk_radio_code"
private const val AUTO_UPDATE_CHECK = "auto_update_check"
private const val WIFI_ONLY_UPDATES = "wifi_only_updates"
private const val UPDATE_CHANNEL = "update_channel"
private const val AUTO_START = "auto_start"
private const val RESUME_LAST_CHANNEL = "resume_last_channel"
private const val START_DESTINATION = "start_destination"
private const val LAST_CHANNEL_ID = "last_channel_id"
private const val WEATHER_LOCATION = "weather_location"
private const val GUEST_NAME = "guest_name"
private const val OSD_TIMEOUT_SECONDS = "osd_timeout_seconds"
private const val SCREENSAVER_TIMEOUT_MINUTES = "screensaver_timeout_minutes"
private const val DEFAULT_PLAYLIST_URL = "http://play.glztech.com/list.m3u"
private const val DEFAULT_EPG_URL = "https://play.glztech.com/epg.xml.gz"
private const val DEFAULT_WEATHER_LOCATION = "San Juan"

// Shared slide+fade motion for Home section switches and every edge panel.
private const val PANEL_ANIM_IN = 240
private const val PANEL_ANIM_OUT = 170

/** Enter transition for an edge panel: slide in from its own screen edge + fade. */
private fun panelEnter(fromLeft: Boolean) =
    fadeIn(tween(PANEL_ANIM_IN)) +
        slideInHorizontally(tween(PANEL_ANIM_IN)) { width -> if (fromLeft) -width else width }

/** Exit transition mirroring [panelEnter]. */
private fun panelExit(fromLeft: Boolean) =
    fadeOut(tween(PANEL_ANIM_OUT)) +
        slideOutHorizontally(tween(PANEL_ANIM_OUT)) { width -> if (fromLeft) -width else width }

/**
 * Modal flyout focus behavior: D-pad focus is contained inside the drawer so
 * it can never escape geometrically into the UI behind it, any focus entry
 * lands on [enterTarget], and [closeKeyCode] (the direction back toward the
 * screen edge the flyout came from) closes it, mirroring Back.
 */
@OptIn(ExperimentalComposeUiApi::class)
private fun Modifier.drawerFocusContainment(
    enterTarget: FocusRequester?,
    closeKeyCode: Int,
    onClose: () -> Unit
): Modifier = this
    .onPreviewKeyEvent { event ->
        if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN &&
            event.nativeKeyEvent.keyCode == closeKeyCode &&
            event.nativeKeyEvent.repeatCount == 0
        ) {
            onClose()
            true
        } else {
            false
        }
    }
    .focusProperties {
        if (enterTarget != null) {
            enter = { enterTarget }
        }
        exit = { FocusRequester.Cancel }
    }
    .focusGroup()

private enum class PlayerDrawer { None, Channels, Services, Apps, Recent, MiniGuide }

private val EntertainmentApps = listOf(
    EntertainmentApp("YouTube", "com.google.android.youtube.tv", Color(0xFFFF2020)),
    EntertainmentApp("Netflix", "com.netflix.ninja", Color(0xFFE50914)),
    EntertainmentApp("MLB", "com.bamnetworks.mobile.android.gameday.atbat", Color(0xFF17408B)),
    EntertainmentApp("OleadaTV", "com.android.mgsandroid", Color(0xFF6E55FF)),
    EntertainmentApp("GLZ Radio", "com.glztech.radiostream", Color(0xFFFF6B2C)),
    EntertainmentApp("GeeSports", "com.live.geesports", Color(0xFF00A86B)),
    EntertainmentApp("Paramount+", "com.cbs.ott", Color(0xFF0064FF)),
    EntertainmentApp("Disney+", "com.disney.disneyplus", Color(0xFF1234B8)),
    EntertainmentApp("Peacock", "com.peacocktv.peacockandroid", Color(0xFF5D2B86)),
    EntertainmentApp("Spectrum TV", "com.TWCableTV", Color(0xFF0073CF))
)

class MainActivity : ComponentActivity() {
    private val deepLinkChannelId = mutableStateOf<String?>(null)
    private val networkPermissionRevision = mutableStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (DeviceFormFactor.isMobileExperience(this)) {
            runCatching { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        } else {
            applyImmersiveFullscreen()
        }
        GlzBackgroundSync.schedule(applicationContext)
        deepLinkChannelId.value = intent?.data?.takeIf { it.host == "channel" }?.lastPathSegment
        // App font (Settings → Font) is loaded before the first frame so nothing flashes in Barlow.
        com.glztv.app.ui.theme.GlzFonts.load(getSharedPreferences(PreferencesRepository.FILE_NAME, MODE_PRIVATE))
        setContent {
            GlzTvApp(deepLinkChannelId.value, networkPermissionRevision.value)
        }
        requestWifiIdentityPermission()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !DeviceFormFactor.isMobileExperience(this)) {
            applyImmersiveFullscreen()
        }
    }

    private fun applyImmersiveFullscreen() {
        runCatching {
            androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
            val controller = androidx.core.view.WindowInsetsControllerCompat(window, window.decorView)
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        deepLinkChannelId.value = intent.data?.takeIf { it.host == "channel" }?.lastPathSegment
    }

    override fun onResume() {
        super.onResume()
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (GlzHubManager.restoreActivityAfterApp(prefs)) {
            lifecycleScope.launch(Dispatchers.IO) {
                GlzHubManager.heartbeat(prefs, createPermissiveOkHttpClient())
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1989) networkPermissionRevision.value++
    }

    private fun requestWifiIdentityPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        // A TV does not need an SSID badly enough to interrupt first launch with a
        // location permission dialog (and Fire TV may not provide one at all).
        if (resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK ==
            Configuration.UI_MODE_TYPE_TELEVISION) return
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            arrayOf(
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.ACCESS_FINE_LOCATION
            )
        }
        if (permissions.any { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }) {
            requestPermissions(permissions, 1989)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TvScreen(
    themeMode: String,
    deepLinkChannelId: String?,
    networkPermissionRevision: Int,
    onThemeMode: (String) -> Unit,
    onLanguageChanged: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val viewport = LocalTvViewport.current
    val safeHorizontalPadding = viewport.safeHorizontal
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var appLanguage by remember {
        mutableStateOf(prefs.getString(GlzHubManager.APP_LANGUAGE, "en") ?: "en")
    }
    val strings = LocalGlzStrings.current
    val client = remember { createPermissiveOkHttpClient() }
    val sourcePreferences = remember { PreferencesRepository(context) }
    val playlistRepository = remember { PlaylistRepository(context, sourcePreferences, client) }
    val epgRepository = remember { EpgRepository(context, sourcePreferences, client) }
    val weatherRepository = remember { WeatherRepository(client) }
    val scoreboardRepository = remember { SportsScoreboardRepository(client) }
    val openSubtitlesRepository = remember { OpenSubtitlesRepository(client, prefs) }
    val scope = rememberCoroutineScope()
    val channels = remember { mutableStateListOf<Channel>() }
    var guide by remember { mutableStateOf(EpgGuide.Empty) }
    var sportsGames by remember { mutableStateOf<List<SportsGame>>(emptyList()) }
    var selected by remember { mutableStateOf<Channel?>(null) }
    var liveStreamChannel by remember { mutableStateOf<Channel?>(null) }
    var livePipMuted by remember { mutableStateOf(false) }
    var livePipFocused by remember { mutableStateOf(false) }
    var liveReadyEvent by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var liveUnavailableChannelId by remember { mutableStateOf<String?>(null) }
    val livePlaybackControls = remember { PlaybackControlState() }
    val liveTrackPreferences = remember { TrackPreferenceManager(prefs) }
    var selectedMovie by remember { mutableStateOf<Movie?>(null) }
    var movieRestartOverride by remember { mutableStateOf(false) }
    var managedMovies by remember { mutableStateOf(Movie.fromPreferences(prefs)) }
    var multiViewSecondary by remember { mutableStateOf<Channel?>(null) }
    // Multi-view opens a second live stream; tell GLZ Hub so it can share the provider's stream limit.
    LaunchedEffect(multiViewSecondary != null) {
        GlzHubManager.reportLiveStreamCount(prefs, if (multiViewSecondary != null) 2 else 1)
    }
    var playerActive by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Add an M3U playlist to start watching.") }
    var loading by remember { mutableStateOf(false) }
    var weather by remember { mutableStateOf<WeatherInfo?>(null) }
    var trafficIncidents by remember { mutableStateOf<List<TrafficIncident>>(emptyList()) }
    var newsHeadlines by remember { mutableStateOf<List<com.glztv.app.model.NewsHeadline>>(emptyList()) }
    var tickerFlights by remember { mutableStateOf<List<com.glztv.app.model.TickerFlight>>(emptyList()) }
    var weatherLoading by remember { mutableStateOf(false) }
    var weatherError by remember { mutableStateOf<String?>(null) }
    var networkInfo by remember { mutableStateOf<NetworkInfo?>(null) }
    var networkOverrideRevision by remember { mutableStateOf(0) }
    var weatherLocation by remember {
        mutableStateOf(prefs.getString(WEATHER_LOCATION, DEFAULT_WEATHER_LOCATION)
            ?: DEFAULT_WEATHER_LOCATION)
    }
    var guestName by remember {
        mutableStateOf(normalizeViewerName(prefs.getString(GUEST_NAME, null)))
    }
    var guestExperience by remember { mutableStateOf(GuestExperience.from(prefs)) }
    var visibleAppPackages by remember {
        mutableStateOf(GlzHubManager.visibleApps(prefs))
    }
    var appVisibilityManaged by remember {
        mutableStateOf(prefs.getBoolean(GlzHubManager.VISIBLE_APPS_MANAGED, false))
    }
    var hubStatus by remember {
        mutableStateOf(
            GlzHubManager.pairingCode(prefs)?.let { "Pairing code: $it" }
                ?: if (GlzHubManager.isEnrolled(prefs)) "Connected to GLZ Hub"
                else "Not connected"
        )
    }
    var availableUpdate by remember { mutableStateOf<GithubUpdateManager.UpdateInfo?>(null) }
    // "Restart to update": the APK is downloaded in the background; installing it restarts the app.
    var readyUpdateApk by remember { mutableStateOf<java.io.File?>(null) }
    var readyUpdateVersion by remember { mutableStateOf<String?>(null) }
    val updateReady = readyUpdateApk != null && readyUpdateVersion != null &&
        readyUpdateVersion == availableUpdate?.version
    var updateDownloadStatus by remember { mutableStateOf<String?>(null) }
    var updateDownloading by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var captionsEnabled by remember {
        mutableStateOf(prefs.getBoolean(CAPTIONS_ENABLED, false))
    }
    var captionLanguage by remember {
        mutableStateOf(
            prefs.getString(CAPTION_LANGUAGE, null)
                ?: prefs.getString(LEGACY_CAPTION_LANGUAGE, "en")
                ?: "en"
        )
    }
    var keepAwakeAtHome by remember { mutableStateOf(prefs.getBoolean(KEEP_AWAKE_HOME, false)) }
    var homePreviewChannelId by remember {
        mutableStateOf(prefs.getString(HOME_PREVIEW_CHANNEL_ID, null))
    }
    var sportsBarKioskEnabled by remember {
        mutableStateOf(prefs.getBoolean(GlzHubManager.SPORTS_BAR_KIOSK_ENABLED, false))
    }
    val radioController = remember { RadioPlayerController(context, prefs, scope) }
    DisposableEffect(radioController) {
        onDispose { radioController.release() }
    }
    val radioState = radioController.state
    val radioPlaying = radioState.isPlaying
    val currentRadioStation = radioState.station
    var radioStations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var radioLoading by remember { mutableStateOf(true) }
    var radioFromCache by remember { mutableStateOf(false) }
    var showWeatherModal by remember { mutableStateOf(false) }
    var showYouModal by remember { mutableStateOf(false) }
    var showFirstRunSetup by remember {
        mutableStateOf(!prefs.getBoolean("first_run_completed", false) && !GlzHubManager.isEnrolled(prefs))
    }
    var showSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        val startMs = System.currentTimeMillis()
        delay(1400L)
        while (System.currentTimeMillis() - startMs < 3000L && channels.isEmpty()) {
            delay(100L)
        }
        showSplash = false
    }

    fun refreshRadioStations() {
        scope.launch {
            radioLoading = true
            runCatching {
                withContext(Dispatchers.IO) { RadioCatalogManager.load(prefs, client) }
            }.onSuccess { result ->
                radioStations = result.stations
                radioFromCache = result.fromCache
            }
            radioLoading = false
        }
    }

    LaunchedEffect(Unit) {
        refreshRadioStations()
    }

    var currentUpdateChannel by remember {
        mutableStateOf(
            prefs.getString(UPDATE_CHANNEL, null)
                ?: if (BuildConfig.DEBUG) GithubUpdateManager.UpdateChannel.TESTING.id else GithubUpdateManager.UpdateChannel.PRODUCTION.id
        )
    }
    val isFamilyChannel = remember(currentUpdateChannel) {
        BuildConfig.DEBUG || GithubUpdateManager.UpdateChannel.from(currentUpdateChannel) in setOf(
            GithubUpdateManager.UpdateChannel.WEEKLY,
            GithubUpdateManager.UpdateChannel.TESTING
        )
    }
    var showUpdateModal by remember { mutableStateOf(false) }

    val milestoneStatus = remember(currentUpdateChannel) {
        if (GithubUpdateManager.UpdateChannel.from(currentUpdateChannel) == GithubUpdateManager.UpdateChannel.MONTHLY) {
            GithubUpdateManager.checkMilestoneStatus()
        } else null
    }
    val isForceUpdate = (milestoneStatus?.isForceRequired == true) && (availableUpdate != null)

    LaunchedEffect(isForceUpdate) {
        if (isForceUpdate) {
            showUpdateModal = true
        }
    }

    fun stopLiveStream(reportIdle: Boolean = false) {
        liveStreamChannel = null
        livePipMuted = false
        liveUnavailableChannelId = null
        playerActive = false
        if (reportIdle) GlzHubManager.reportActivity(prefs, "idle")
    }

    fun playRadioStation(station: RadioStation) {
        stopLiveStream()
        radioController.playStation(station)
    }
    fun toggleRadioPlayPause() = radioController.togglePlayPause()
    fun stopRadio() = radioController.stop()

    LaunchedEffect(radioPlaying) {
        if (radioPlaying) stopLiveStream()
    }
    var osdTimeoutSeconds by remember {
        mutableStateOf(prefs.getInt(OSD_TIMEOUT_SECONDS, 8))
    }
    var section by remember {
        mutableStateOf(
            runCatching {
                AppSection.valueOf(
                    prefs.getString(START_DESTINATION, AppSection.Home.name) ?: AppSection.Home.name
                )
            }.getOrDefault(AppSection.Home)
        )
    }
    var favorites by remember {
        mutableStateOf(prefs.getStringSet(FAVORITES, emptySet()).orEmpty().toSet())
    }
    var cloudFavoriteKeys by remember { mutableStateOf<List<String>>(emptyList()) }
    var vodProgress by remember { mutableStateOf(GlzHubManager.loadLocalVodProgress(prefs)) }
    var reminders by remember { mutableStateOf(GlzHubManager.loadLocalReminders(prefs)) }
    var activeReminderAlert by remember { mutableStateOf<GlzHubManager.ProgramReminder?>(null) }
    val firedReminderIds = remember { mutableSetOf<String>() }

    fun handleToggleFavorite(favId: String) {
        val updated = if (favId in favorites) favorites - favId else favorites + favId
        favorites = updated
        prefs.edit().putStringSet(FAVORITES, updated).apply()
        scope.launch(Dispatchers.IO) {
            GlzHubManager.pushSyncState(
                prefs = prefs,
                client = client,
                favorites = updated,
                favoritesMode = "replace"
            )
        }
    }

    fun handleVodProgressUpdate(
        movieId: String,
        positionSec: Int,
        durationSec: Int,
        title: String,
        posterUrl: String
    ) {
        val cleanId = movieId.trim().removePrefix("movie:").removePrefix("MOVIE:")
        if (cleanId.isBlank()) return
        val nowMs = System.currentTimeMillis()
        val completed = GlzHubManager.isVodCompleted(positionSec, durationSec)
        if (completed) {
            val nextMap = vodProgress - cleanId
            vodProgress = nextMap
            GlzHubManager.saveLocalVodProgress(prefs, nextMap)
            val completedEntry = GlzHubManager.VodProgressEntry(
                positionSec = 0,
                durationSec = durationSec,
                title = title,
                posterUrl = posterUrl,
                updatedAt = nowMs,
                completed = true
            )
            scope.launch(Dispatchers.IO) {
                GlzHubManager.pushSyncState(
                    prefs = prefs,
                    client = client,
                    vodProgress = mapOf(cleanId to completedEntry)
                )
            }
        } else if (positionSec >= 10) {
            val entry = GlzHubManager.VodProgressEntry(
                positionSec = positionSec,
                durationSec = durationSec,
                title = title,
                posterUrl = posterUrl,
                updatedAt = nowMs,
                completed = false
            )
            val nextMap = vodProgress + (cleanId to entry)
            vodProgress = nextMap
            GlzHubManager.saveLocalVodProgress(prefs, nextMap)
            scope.launch(Dispatchers.IO) {
                GlzHubManager.pushSyncState(
                    prefs = prefs,
                    client = client,
                    vodProgress = mapOf(cleanId to entry)
                )
            }
        }
    }

    fun handleToggleReminder(channel: Channel, programme: Programme) {
        val chKey = GlzHubManager.canonicalChannelKey(channel.id.ifBlank { channel.name })
        val remId = GlzHubManager.reminderId(chKey, programme.startMillis)
        val exists = reminders.any { it.id == remId }
        val updated = if (exists) {
            reminders.filterNot { it.id == remId }
        } else {
            (reminders + GlzHubManager.ProgramReminder(
                id = remId,
                channelKey = chKey,
                channelTitle = channel.name,
                channelNum = channel.number,
                programTitle = programme.title,
                startMs = programme.startMillis,
                stopMs = programme.endMillis
            )).distinctBy { it.id }.sortedBy { it.startMs }
        }
        reminders = updated
        GlzHubManager.saveLocalReminders(prefs, updated)
        val toastText = if (exists) {
            "Reminder removed: ${programme.title}"
        } else {
            "Reminder set: ${programme.title}"
        }
        Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
        scope.launch(Dispatchers.IO) {
            GlzHubManager.pushSyncState(
                prefs = prefs,
                client = client,
                reminders = updated,
                remindersMode = "replace"
            )
        }
    }

    suspend fun syncCloudUserState() {
        val cloud = withContext(Dispatchers.IO) {
            GlzHubManager.fetchSyncState(prefs, client)
        } ?: return
        if (cloud.favorites.isNotEmpty()) {
            cloudFavoriteKeys = cloud.favorites
            if (channels.isNotEmpty()) {
                val mergedFavs = GlzHubManager.mergeCloudFavorites(favorites, cloud.favorites, channels)
                if (mergedFavs != favorites) {
                    favorites = mergedFavs
                    prefs.edit().putStringSet(FAVORITES, mergedFavs).apply()
                }
            }
        }
        val mergedVod = GlzHubManager.mergeVodProgress(vodProgress, cloud.vodProgress)
        if (mergedVod != vodProgress) {
            vodProgress = mergedVod
            GlzHubManager.saveLocalVodProgress(prefs, mergedVod)
        }
        val mergedReminders = GlzHubManager.mergeReminders(reminders, cloud.reminders)
        if (mergedReminders != reminders) {
            reminders = mergedReminders
            GlzHubManager.saveLocalReminders(prefs, mergedReminders)
        }
    }

    LaunchedEffect(channels.size, cloudFavoriteKeys) {
        if (channels.isNotEmpty() && cloudFavoriteKeys.isNotEmpty()) {
            val mergedFavs = GlzHubManager.mergeCloudFavorites(favorites, cloudFavoriteKeys, channels)
            if (mergedFavs != favorites) {
                favorites = mergedFavs
                prefs.edit().putStringSet(FAVORITES, mergedFavs).apply()
            }
        }
    }

    val latestReminders by rememberUpdatedState(reminders)
    LaunchedEffect(Unit) {
        while (true) {
            val nowMs = System.currentTimeMillis()
            val currentList = latestReminders
            val activeList = currentList.filter { it.stopMs >= nowMs - 5 * 60_000L }
            if (activeList.size != currentList.size) {
                reminders = activeList
                GlzHubManager.saveLocalReminders(prefs, activeList, nowMs)
            }
            val due = activeList.firstOrNull { rem ->
                nowMs in (rem.startMs - 60_000L)..(rem.startMs + 120_000L) && rem.id !in firedReminderIds
            }
            if (due != null) {
                firedReminderIds.add(due.id)
                activeReminderAlert = due
                val chDisplay = due.channelTitle.ifBlank { due.channelNum.ifBlank { "Live TV" } }
                Toast.makeText(
                    context,
                    "Starting Now: ${due.programTitle} on $chDisplay",
                    Toast.LENGTH_LONG
                ).show()
            }
            delay(20_000L)
        }
    }

    LaunchedEffect(activeReminderAlert?.id) {
        if (activeReminderAlert != null) {
            delay(15_000L)
            activeReminderAlert = null
        }
    }

    val recentChannelManager = remember { RecentChannelManager(prefs) }
    var recentRevision by remember { mutableStateOf(0) }
    var showScreensaver by remember { mutableStateOf(false) }
    var showSpeedTestDialog by remember { mutableStateOf(false) }
    var speedTestTargetUrl by remember { mutableStateOf<String?>(null) }
    var screensaverTimeoutMinutes by remember {
        mutableStateOf(prefs.getInt(SCREENSAVER_TIMEOUT_MINUTES, 5))
    }
    var lastUserInteractionTime by remember { mutableStateOf(System.currentTimeMillis()) }
    var lastSpeedTestResult by remember { mutableStateOf<SpeedTestResult?>(null) }
    val streamHealth = remember { StreamHealthManager() }
    LaunchedEffect(streamHealth.hiddenKeys.isNotEmpty()) {
        if (streamHealth.hiddenKeys.isEmpty()) return@LaunchedEffect
        while (streamHealth.hiddenKeys.isNotEmpty()) {
            delay(15_000L)
            withContext(Dispatchers.IO) {
                streamHealth.probeDueChannels(client)
            }
        }
    }
    var sportsTickerEnabled by remember {
        mutableStateOf(prefs.getBoolean("sports_ticker_enabled", false))
    }
    fun toggleSportsTicker() {
        val next = !sportsTickerEnabled
        sportsTickerEnabled = next
        prefs.edit().putBoolean("sports_ticker_enabled", next).apply()
    }
    var tickerOptions by remember {
        mutableStateOf(
            TickerDisplayOptions(
                showSports = prefs.getBoolean("ticker_show_sports", true),
                showTime = prefs.getBoolean("ticker_show_time", true),
                showLocation = prefs.getBoolean("ticker_show_location", true),
                showWeather = prefs.getBoolean("ticker_show_weather", true),
                showTraffic = prefs.getBoolean("ticker_show_traffic", true),
                showNews = prefs.getBoolean("ticker_show_news", true),
                showFlights = prefs.getBoolean("ticker_show_flights", true)
            )
        )
    }
    fun updateTickerOptions(next: TickerDisplayOptions) {
        tickerOptions = next
        prefs.edit()
            .putBoolean("ticker_show_sports", next.showSports)
            .putBoolean("ticker_show_time", next.showTime)
            .putBoolean("ticker_show_location", next.showLocation)
            .putBoolean("ticker_show_weather", next.showWeather)
            .putBoolean("ticker_show_traffic", next.showTraffic)
            .putBoolean("ticker_show_news", next.showNews)
            .putBoolean("ticker_show_flights", next.showFlights)
            .apply()
    }
    var liveCaptionBottomPadding by remember { mutableStateOf(0.dp) }
    var homeMultiViewTrigger by remember { mutableStateOf(0) }
    var holidayThemeEnabled by remember {
        mutableStateOf(prefs.getBoolean("holiday_theme_enabled", false))
    }
    fun toggleHolidayTheme() {
        val next = !holidayThemeEnabled
        holidayThemeEnabled = next
        prefs.edit().putBoolean("holiday_theme_enabled", next).apply()
    }

    // Sleep Timer (Off -> 15m -> 30m -> 60m -> 90m -> Off): stops playback & enters Ambient Screensaver
    var sleepTimerEndMillis by remember { mutableStateOf<Long?>(null) }
    var sleepTimerRemainingMin by remember { mutableStateOf<Int?>(null) }
    val sleepPresetsMinutes = remember { listOf(15, 30, 60, 90) }
    fun cycleSleepTimer() {
        val current = sleepTimerRemainingMin
        val nextPreset = when {
            current == null -> sleepPresetsMinutes.first()
            else -> sleepPresetsMinutes.firstOrNull { it > current }
        }
        if (nextPreset == null) {
            sleepTimerEndMillis = null
            sleepTimerRemainingMin = null
        } else {
            sleepTimerEndMillis = System.currentTimeMillis() + nextPreset * 60_000L
            sleepTimerRemainingMin = nextPreset
        }
    }
    LaunchedEffect(sleepTimerEndMillis) {
        val endAt = sleepTimerEndMillis
        if (endAt == null) {
            sleepTimerRemainingMin = null
            return@LaunchedEffect
        }
        while (true) {
            val remainingMs = endAt - System.currentTimeMillis()
            if (remainingMs <= 0L) {
                sleepTimerEndMillis = null
                sleepTimerRemainingMin = null
                stopLiveStream()
                selectedMovie = null
                movieRestartOverride = false
                multiViewSecondary = null
                stopRadio()
                GlzHubManager.reportActivity(prefs, "idle")
                showScreensaver = true
                break
            }
            sleepTimerRemainingMin = ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            delay(15_000L)
        }
    }

    val keepScreenAwake = radioPlaying || section == AppSection.SportsBarKiosk ||
        (section == AppSection.Home && keepAwakeAtHome)
    DisposableEffect(keepScreenAwake) {
        val window = (context as? Activity)?.window
        if (keepScreenAwake) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            if (keepScreenAwake) window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    fun reportHubSync(percent: Int, message: String, syncStatus: String = "syncing") {
        scope.launch(Dispatchers.IO) {
            runCatching {
                GlzHubManager.heartbeat(
                    prefs, client, GlzHubManager.SyncProgress(percent, message, syncStatus)
                )
            }
        }
    }

    suspend fun loadSources(
        forceRefresh: Boolean = false,
        onProgress: suspend (Int, String) -> Unit = { _, _ -> }
    ) {
        val playlistUrl = sourcePreferences.playlistUrl
        if (playlistUrl.isBlank()) {
            showSettings = true
            return
        }
        if (forceRefresh) {
            streamHealth.clearAll()
        }
        loading = true
        status = "Loading your lineup…"
        onProgress(45, "Restoring saved channel data")
        val cached = if (!forceRefresh || channels.isEmpty()) {
            withContext(Dispatchers.IO) {
                playlistRepository.cached() to epgRepository.cached()
            }
        } else {
            null to null
        }
        cached.first?.let { cachedChannels ->
            channels.clear()
            channels.addAll(cachedChannels)
            cached.second?.let {
                it.prewarm(cachedChannels)
                guide = it
            }
            status = if (BuildConfig.DEBUG) {
                "${cachedChannels.size} channels · restored instantly" +
                    cached.second?.let { " · ${it.programmeCount} guide entries" }.orEmpty()
            } else "Your channels are ready"
            if (selected == null && prefs.getBoolean(RESUME_LAST_CHANNEL, true)) {
                val lastId = prefs.getString(LAST_CHANNEL_ID, null)
                selected = cachedChannels.firstOrNull { it.id == lastId }
            }
        }
        val refreshResult = runCatching {
            onProgress(55, "Downloading TV lineup & programme guide")
            coroutineScope {
                val parsedDeferred = async(Dispatchers.IO) { playlistRepository.load(forceRefresh) }
                val guideDeferred = async(Dispatchers.IO) {
                    runCatching { epgRepository.load(forceRefresh) }
                        .getOrElse { cached.second ?: guide }
                }
                val radioDeferred = async(Dispatchers.IO) {
                    runCatching { RadioCatalogManager.load(prefs, client).stations }.getOrNull()
                }
                val parsed = parsedDeferred.await()
                val parsedGuide = guideDeferred.await()
                radioDeferred.await()?.let { radioStations = it }
                val matchedChannels = parsed.count { parsedGuide.forChannel(it).isNotEmpty() }
                Triple(parsed, parsedGuide, Pair(cached.first != null && cached.second != null, matchedChannels))
            }
        }
        refreshResult.onSuccess { (parsed, parsedGuide, refreshInfo) ->
            val (fromCache, matchedChannels) = refreshInfo
            withContext(Dispatchers.Default) {
                parsedGuide.prewarm(parsed)
            }
            channels.clear()
            channels.addAll(parsed)
            guide = parsedGuide
            status = if (BuildConfig.DEBUG) {
                "${parsed.size} channels${if (fromCache) " · restored from storage" else ""} · " +
                    "${parsedGuide.programmeCount} guide entries · $matchedChannels EPG matches"
            } else "${parsed.size} channels ready"
            if (selected == null && prefs.getBoolean(RESUME_LAST_CHANNEL, true)) {
                val lastId = prefs.getString(LAST_CHANNEL_ID, null)
                selected = parsed.firstOrNull { it.id == lastId }
            }
            onProgress(90, "Publishing Android TV home channels")
            scope.launch(Dispatchers.IO) {
                runCatching { TvHomePublisher.publish(context.applicationContext, parsed, parsedGuide) }
            }
        }.onFailure { error ->
            if (forceRefresh) guide = EpgGuide.Empty
            status = if (channels.isNotEmpty()) {
                if (BuildConfig.DEBUG) "${channels.size} saved channels · refresh failed: ${error.message}"
                else "Showing your saved channels — couldn't refresh right now"
            } else {
                if (BuildConfig.DEBUG) "Could not load sources: ${error.message}"
                else "Couldn't load channels — check your connection or Settings"
            }
        }
        loading = false
        if (forceRefresh) refreshResult.exceptionOrNull()?.let { throw it }
    }

    suspend fun checkForAppUpdate(): String {
        val channel = GithubUpdateManager.UpdateChannel.from(prefs.getString(UPDATE_CHANNEL, null))
        val isMobileRuntime = DeviceFormFactor.isMobileExperience(context)
        return runCatching {
            withContext(Dispatchers.IO) { GithubUpdateManager.check(client, channel, isMobileBuild = isMobileRuntime) }
        }.fold(
            onSuccess = { update ->
                availableUpdate = update
                if (update == null) "Version ${BuildConfig.VERSION_NAME} is current"
                else "Version ${update.version} is ready to install"
            },
            onFailure = { "Update check failed: ${it.message}" }
        )
    }

    /**
     * Downloads the available update in the background so the top bar can offer "Restart to update".
     * With [installNow] it also installs it (Android 12+: no prompt) and the app restarts on the new version.
     */
    suspend fun prepareAppUpdate(installNow: Boolean): String {
        val update = availableUpdate ?: return "Version ${BuildConfig.VERSION_NAME} is current"
        if (!GithubUpdateManager.canInstall(context)) {
            showUpdateModal = true
            return "Version ${update.version} available · allow installs from GLZ TV on this TV"
        }
        val cached = readyUpdateApk?.takeIf { it.exists() && readyUpdateVersion == update.version }
        val apk = cached ?: run {
            if (!installNow && prefs.getBoolean(WIFI_ONLY_UPDATES, true) && isMeteredConnection(context)) {
                return "Version ${update.version} available · waiting for Wi-Fi to download"
            }
            runCatching {
                withContext(Dispatchers.IO) { GithubUpdateManager.download(context, client, update) }
            }.getOrElse { return "Update download failed: ${it.message}" }
        }
        readyUpdateApk = apk
        readyUpdateVersion = update.version
        if (!installNow) return "Version ${update.version} downloaded · Restart to update"
        return runCatching {
            withContext(Dispatchers.IO) { GithubUpdateManager.installUpdate(context, apk) }
            "Installing ${update.version} · GLZ TV will restart"
        }.getOrElse { "Update install failed: ${it.message}" }
    }

    suspend fun syncEverythingNow(onProgress: (Int, String) -> Unit): String {
        fun report(percent: Int, message: String, syncStatus: String = "syncing") {
            status = message
            onProgress(percent, message)
            if (percent == 5 || syncStatus != "syncing") {
                reportHubSync(percent, message, syncStatus)
            }
        }
        return try {
        report(5, "Contacting GLZ Hub")
        val syncResult = withContext(Dispatchers.IO) { GlzHubManager.sync(prefs, client) }
        report(25, "Configuration received")
        var alreadyRefreshedSources = false
        for (command in syncResult.commands) {
            handleManagedHubCommand(
                context = context,
                prefs = prefs,
                client = client,
                command = command,
                onCheckUpdate = {
                    val msg = checkForAppUpdate()
                    if (availableUpdate == null) msg
                    else if (command is GlzHubManager.CheckUpdateCommand && command.install) prepareAppUpdate(installNow = true)
                    else { showUpdateModal = true; prepareAppUpdate(installNow = false) }
                }
            ) {
                if (!alreadyRefreshedSources) {
                    alreadyRefreshedSources = true
                    loadSources(forceRefresh = true)
                }
            }
        }
        guestName = normalizeViewerName(prefs.getString(GUEST_NAME, null))
        guestExperience = GuestExperience.from(prefs)
        weatherLocation = prefs.getString(WEATHER_LOCATION, DEFAULT_WEATHER_LOCATION)
            ?: DEFAULT_WEATHER_LOCATION
        visibleAppPackages = GlzHubManager.visibleApps(prefs)
        appVisibilityManaged = prefs.getBoolean(GlzHubManager.VISIBLE_APPS_MANAGED, false)
        networkOverrideRevision++
        onThemeMode(prefs.getString(THEME_MODE, themeMode) ?: themeMode)
        val syncedLang = prefs.getString(GlzHubManager.APP_LANGUAGE, appLanguage) ?: appLanguage
        if (syncedLang != appLanguage) {
            appLanguage = syncedLang
            onLanguageChanged(syncedLang)
        }
        val syncedUpdateChannel = prefs.getString(UPDATE_CHANNEL, currentUpdateChannel) ?: currentUpdateChannel
        if (syncedUpdateChannel != currentUpdateChannel) {
            currentUpdateChannel = syncedUpdateChannel
        }
        captionsEnabled = prefs.getBoolean(CAPTIONS_ENABLED, captionsEnabled)
        captionLanguage = prefs.getString(CAPTION_LANGUAGE, captionLanguage) ?: captionLanguage
        keepAwakeAtHome = prefs.getBoolean(KEEP_AWAKE_HOME, keepAwakeAtHome)
        homePreviewChannelId = prefs.getString(HOME_PREVIEW_CHANNEL_ID, null)
        sportsBarKioskEnabled = prefs.getBoolean(GlzHubManager.SPORTS_BAR_KIOSK_ENABLED, false)
        managedMovies = Movie.fromPreferences(prefs)
        osdTimeoutSeconds = prefs.getInt(OSD_TIMEOUT_SECONDS, osdTimeoutSeconds)
        if (!alreadyRefreshedSources) {
            loadSources(forceRefresh = true) { percent, message -> report(percent, message) }
        }
        syncCloudUserState()
        val radioCount = radioStations.size
        val matchedChannels = channels.count { guide.forChannel(it).isNotEmpty() }
        val result = if (BuildConfig.DEBUG) {
            "Synced now · ${channels.size} TV channels · $radioCount radio stations · " +
                "${guide.programmeCount} guide entries · $matchedChannels EPG matches"
        } else {
            "Synced · ${channels.size} channels · $radioCount radio stations"
        }
        report(100, result, "complete")
        result
        } catch (error: Throwable) {
            runCatching {
                report(
                    100,
                    if (BuildConfig.DEBUG) "Sync failed · ${error.message}" else "Sync didn't finish — try again",
                    "failed"
                )
            }
            throw error
        }
    }

    LaunchedEffect(Unit) {
        if (com.glztv.app.data.DataMigrationManager.isMigrationNeeded(prefs, context)) {
            val result = withContext(Dispatchers.IO) {
                com.glztv.app.data.DataMigrationManager.performMigration(context, prefs)
            }
            if (result.migrated) {
                hubStatus = "Migrated from previous installation"
                currentUpdateChannel = prefs.getString(UPDATE_CHANNEL, null)
                    ?: if (BuildConfig.DEBUG) GithubUpdateManager.UpdateChannel.TESTING.id else GithubUpdateManager.UpdateChannel.PRODUCTION.id
            }
        }
        val initialSync = runCatching {
            withContext(Dispatchers.IO) { GlzHubManager.sync(prefs, client) }
        }.getOrNull()
        initialSync?.commands?.let { commands ->
            for (command in commands) {
                handleManagedHubCommand(
                    context = context,
                    prefs = prefs,
                    client = client,
                    command = command,
                    onCheckUpdate = {
                        val msg = checkForAppUpdate()
                        if (availableUpdate == null) msg
                        else if (command is GlzHubManager.CheckUpdateCommand && command.install) prepareAppUpdate(installNow = true)
                        else { showUpdateModal = true; prepareAppUpdate(installNow = false) }
                    }
                ) {
                    loadSources(forceRefresh = true)
                }
            }
        }
        if (initialSync?.changed == true) {
            guestName = normalizeViewerName(prefs.getString(GUEST_NAME, null))
            guestExperience = GuestExperience.from(prefs)
            weatherLocation = prefs.getString(WEATHER_LOCATION, DEFAULT_WEATHER_LOCATION)
                ?: DEFAULT_WEATHER_LOCATION
            visibleAppPackages = GlzHubManager.visibleApps(prefs)
            appVisibilityManaged = prefs.getBoolean(GlzHubManager.VISIBLE_APPS_MANAGED, false)
            networkOverrideRevision++
            onThemeMode(prefs.getString(THEME_MODE, themeMode) ?: themeMode)
            val initialSyncedLang = prefs.getString(GlzHubManager.APP_LANGUAGE, appLanguage) ?: appLanguage
            if (initialSyncedLang != appLanguage) {
                appLanguage = initialSyncedLang
                onLanguageChanged(initialSyncedLang)
            }
            val initialSyncedUpdateChannel = prefs.getString(UPDATE_CHANNEL, currentUpdateChannel) ?: currentUpdateChannel
            if (initialSyncedUpdateChannel != currentUpdateChannel) {
                currentUpdateChannel = initialSyncedUpdateChannel
            }
            hubStatus = GlzHubManager.pairingCode(prefs)?.let { "Pairing code: $it" }
                ?: if (GlzHubManager.isEnrolled(prefs)) "Connected to GLZ Hub"
                else "Not connected"
        }
        if (initialSync?.changed == true || initialSync?.forceRefreshTriggered == true) {
            reportHubSync(35, "Configuration received")
            loadSources(forceRefresh = true) { percent, message ->
                reportHubSync(percent, message)
            }
            reportHubSync(100, "Sync complete", "complete")
        } else {
            loadSources()
        }
        syncCloudUserState()
        // Lightweight heartbeat every 25s checks remote configVersion & pendingCommandsCount
        // so changes pushed from GlzHub reach TVs within ~25s instead of waiting 5 minutes.
        var nextConfigSyncAt = System.currentTimeMillis() + 5 * 60_000L
        var nextHeartbeatAt = System.currentTimeMillis() + 25_000L
        var nextEpgRefreshAt = System.currentTimeMillis() + 2 * 3600_000L
        while (true) {
            delay(15_000L)
            val pendingEnrollment = GlzHubManager.pairingCode(prefs) != null
            val now = System.currentTimeMillis()
            val cachedGuide = withContext(Dispatchers.IO) { epgRepository.cached() }
            if (cachedGuide != null && cachedGuide !== guide && cachedGuide.programmeCount > 0) {
                withContext(Dispatchers.Default) {
                    cachedGuide.prewarm(channels)
                }
                guide = cachedGuide
            }
            if (!pendingEnrollment && now >= nextEpgRefreshAt) {
                nextEpgRefreshAt = now + 2 * 3600_000L
                runCatching {
                    val refreshedGuide = withContext(Dispatchers.IO) {
                        epgRepository.load(forceRefresh = true)
                    }
                    if (refreshedGuide.programmeCount > 0) {
                        withContext(Dispatchers.Default) {
                            refreshedGuide.prewarm(channels)
                        }
                        guide = refreshedGuide
                    }
                }
            }
            var heartbeatTriggeredSync = false
            if (!pendingEnrollment && now >= nextHeartbeatAt) {
                val hb = runCatching {
                    withContext(Dispatchers.IO) { GlzHubManager.heartbeat(prefs, client) }
                }.getOrNull()
                nextHeartbeatAt = now + 25_000L
                if (hb?.needsSync == true) {
                    heartbeatTriggeredSync = true
                }
            }
            if (!pendingEnrollment && !heartbeatTriggeredSync && now < nextConfigSyncAt) continue
            runCatching {
                withContext(Dispatchers.IO) { GlzHubManager.sync(prefs, client) }
            }.onSuccess { result ->
                nextConfigSyncAt = now + 5 * 60_000L
                nextHeartbeatAt = now + 25_000L
                for (command in result.commands) {
                    handleManagedHubCommand(
                        context = context,
                        prefs = prefs,
                        client = client,
                        command = command,
                        onCheckUpdate = {
                            val msg = checkForAppUpdate()
                            if (availableUpdate == null) msg
                            else if (command is GlzHubManager.CheckUpdateCommand && command.install) prepareAppUpdate(installNow = true)
                            else { showUpdateModal = true; prepareAppUpdate(installNow = false) }
                        }
                    ) {
                        loadSources(forceRefresh = true)
                    }
                }
                if (result.changed || result.forceRefreshTriggered) {
                    guestName = normalizeViewerName(prefs.getString(GUEST_NAME, null))
                    guestExperience = GuestExperience.from(prefs)
                    weatherLocation = prefs.getString(WEATHER_LOCATION, DEFAULT_WEATHER_LOCATION)
                        ?: DEFAULT_WEATHER_LOCATION
                    visibleAppPackages = GlzHubManager.visibleApps(prefs)
                    appVisibilityManaged =
                        prefs.getBoolean(GlzHubManager.VISIBLE_APPS_MANAGED, false)
                    networkOverrideRevision++
                    onThemeMode(prefs.getString(THEME_MODE, themeMode) ?: themeMode)
                    val loopSyncedLang = prefs.getString(GlzHubManager.APP_LANGUAGE, appLanguage) ?: appLanguage
                    if (loopSyncedLang != appLanguage) {
                        appLanguage = loopSyncedLang
                        onLanguageChanged(loopSyncedLang)
                    }
                    val loopSyncedUpdateChannel = prefs.getString(UPDATE_CHANNEL, currentUpdateChannel) ?: currentUpdateChannel
                    if (loopSyncedUpdateChannel != currentUpdateChannel) {
                        currentUpdateChannel = loopSyncedUpdateChannel
                    }
                    captionsEnabled = prefs.getBoolean(CAPTIONS_ENABLED, captionsEnabled)
                    captionLanguage = prefs.getString(CAPTION_LANGUAGE, captionLanguage) ?: captionLanguage
                    keepAwakeAtHome = prefs.getBoolean(KEEP_AWAKE_HOME, keepAwakeAtHome)
                    homePreviewChannelId = prefs.getString(HOME_PREVIEW_CHANNEL_ID, null)
                    sportsBarKioskEnabled = prefs.getBoolean(GlzHubManager.SPORTS_BAR_KIOSK_ENABLED, false)
                    managedMovies = Movie.fromPreferences(prefs)
                    reportHubSync(35, "Configuration received")
                    loadSources(forceRefresh = true) { percent, message ->
                        reportHubSync(percent, message)
                    }
                    reportHubSync(100, "Sync complete", "complete")
                }
                syncCloudUserState()
                hubStatus = GlzHubManager.pairingCode(prefs)?.let { "Pairing code: $it" }
                    ?: if (GlzHubManager.isEnrolled(prefs)) "Connected to GLZ Hub"
                    else "Not connected"
            }.onFailure {
                // Claiming a new pairing needs a quicker retry. Established devices retain
                // their cached configuration and retry on the normal cadence.
                nextConfigSyncAt = now + if (pendingEnrollment) 15_000L else 5 * 60_000L
                hubStatus = "GLZ Hub sync unavailable · using saved settings"
            }
        }
    }
    LaunchedEffect(prefs.getBoolean(AUTO_UPDATE_CHECK, true), currentUpdateChannel) {
        if (!prefs.getBoolean(AUTO_UPDATE_CHECK, true)) return@LaunchedEffect
        delay(6_000L)
        while (true) {
            checkForAppUpdate()
            if (availableUpdate != null) prepareAppUpdate(installNow = isForceUpdate)
            delay(6 * 60 * 60 * 1000L)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            runCatching { scoreboardRepository.loadAllScores() }
                .onSuccess { fetched -> if (fetched.isNotEmpty()) sportsGames = fetched }
            delay(60_000L)
        }
    }
    LaunchedEffect(weatherLocation) {
        while (true) {
            weatherLoading = true
            runCatching { withContext(Dispatchers.IO) { weatherRepository.load(weatherLocation) } }
                .onSuccess {
                    weather = it
                    weatherError = null
                }
                .onFailure { weatherError = it.message ?: "Weather service unavailable" }
            weatherLoading = false
            delay(30 * 60 * 1000L)
        }
    }
    // Ticker traffic (TomTom) and news come from GLZ Hub, which keeps the API key and caches results
    // so every TV in one place shares a single lookup. Unpaired TVs show no traffic or news.
    LaunchedEffect(weather?.latitude, weather?.longitude, weather?.location) {
        val w = weather ?: return@LaunchedEffect
        while (true) {
            val feeds = runCatching {
                withContext(Dispatchers.IO) {
                    GlzHubManager.tickerFeeds(prefs, client, w.latitude, w.longitude, w.location)
                }
            }.onFailure { Log.w("GlzTicker", "Ticker feeds failed: ${it.message}") }.getOrNull()
            // Keep what's on screen when a refresh comes back empty or fails, and try again in a minute
            // instead of waiting five with no news or traffic.
            if (feeds != null) {
                if (feeds.incidents.isNotEmpty()) trafficIncidents = feeds.incidents
                if (feeds.headlines.isNotEmpty()) newsHeadlines = feeds.headlines
                // Flights can legitimately be empty (quiet sky, or turned off for this location).
                tickerFlights = feeds.flights
            }
            val complete = feeds != null && feeds.headlines.isNotEmpty() && feeds.incidents.isNotEmpty()
            delay(if (complete) 5 * 60 * 1000L else 60 * 1000L)
        }
    }
    LaunchedEffect(networkPermissionRevision, networkOverrideRevision) {
        while (true) {
            networkInfo = withContext(Dispatchers.IO) {
                fetchNetworkInfo(context, prefs, client)
            }
            delay(30 * 60 * 1000L)
        }
    }
    LaunchedEffect(deepLinkChannelId, channels.size) {
        if (!deepLinkChannelId.isNullOrBlank() && channels.isNotEmpty()) {
            channels.firstOrNull { it.id == deepLinkChannelId }?.let {
                stopRadio()
                selected = it
                liveStreamChannel = it
                livePipMuted = false
                liveUnavailableChannelId = null
                playerActive = true
                GlzHubManager.reportActivity(prefs, "channel", it.name)
                section = AppSection.Live
            }
        }
    }

    val hiddenStreamKeys = streamHealth.hiddenKeys
    val ordered = remember(channels.toList(), hiddenStreamKeys) {
        val visible = if (hiddenStreamKeys.isEmpty()) channels
        else channels.filterNot { streamHealth.isHidden(it) }.ifEmpty { channels }
        visible.sortedWith(
            compareBy<Channel> { channelNumberValue(it.number) }
                .thenBy { it.number }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )
    }
    val tuneChannel: (Channel) -> Unit = {
        stopRadio()
        if (selected?.id != it.id) {
            PlaybackPerformance.channelSelected(it.id)
            recentChannelManager.record(it.id)
            recentRevision++
        }
        selected = it
        liveStreamChannel = it
        livePipMuted = false
        liveUnavailableChannelId = null
        playerActive = true
        GlzHubManager.reportActivity(prefs, "channel", it.name)
        prefs.edit().putString(LAST_CHANNEL_ID, it.id).apply()
    }
    val immersive = selectedMovie != null || (section == AppSection.Live && selected != null && playerActive) ||
        section == AppSection.SportsBarKiosk

    LaunchedEffect(sportsBarKioskEnabled) {
        if (!sportsBarKioskEnabled && section == AppSection.SportsBarKiosk) {
            section = AppSection.Home
        }
    }

    val isVideoPlaybackActive = immersive || playerActive || liveStreamChannel != null ||
        selectedMovie != null || multiViewSecondary != null || section == AppSection.SportsBarKiosk
    LaunchedEffect(isVideoPlaybackActive) {
        if (isVideoPlaybackActive) {
            showScreensaver = false
            lastUserInteractionTime = System.currentTimeMillis()
        } else {
            // Reset idle timer when returning from video playback so screensaver doesn't fire immediately
            lastUserInteractionTime = System.currentTimeMillis()
        }
    }

    LaunchedEffect(screensaverTimeoutMinutes, showScreensaver, isVideoPlaybackActive, showSettings, showSpeedTestDialog, showFirstRunSetup) {
        if (screensaverTimeoutMinutes <= 0 || isVideoPlaybackActive || showFirstRunSetup) return@LaunchedEffect
        while (true) {
            delay(5_000L)
            if (isVideoPlaybackActive || showFirstRunSetup) {
                lastUserInteractionTime = System.currentTimeMillis()
                continue
            }
            val idleTime = System.currentTimeMillis() - lastUserInteractionTime
            val timeoutMillis = screensaverTimeoutMinutes * 60 * 1000L
            if (idleTime >= timeoutMillis && !showScreensaver && !showSettings && !showSpeedTestDialog) {
                showScreensaver = true
            }
        }
    }
    val resumeChannel = remember(ordered, recentRevision) {
        prefs.getString(LAST_CHANNEL_ID, null)?.let { id -> ordered.firstOrNull { it.id == id } }
    }
    val managedEntertainmentApps = remember(visibleAppPackages, appVisibilityManaged) {
        if (!appVisibilityManaged) EntertainmentApps
        else EntertainmentApps.filter { it.packageName in visibleAppPackages }
    }

    val isMobileExperience = remember(context) { DeviceFormFactor.isMobileExperience(context) }
    val radioBackgroundEligible = PlaybackLifecyclePolicy.isRadioBackgroundEligible(radioState)
    val lifecycleOwner = context as? LifecycleOwner
    val focusManager = LocalFocusManager.current
    val livePipFocusRequester = remember { FocusRequester() }
    // Deterministic focus anchors: the LIVE pill in the top bar (PiP focus
    // returns here) and Home's primary action (exit banner restores here).
    val livePipPillFocusRequester = remember { FocusRequester() }
    val homeActionFocusRequester = remember { FocusRequester() }

    val latestLiveStreamChannel by rememberUpdatedState(liveStreamChannel)
    val latestSelectedMovie by rememberUpdatedState(selectedMovie)
    val latestMultiViewSecondary by rememberUpdatedState(multiViewSecondary)
    val latestSection by rememberUpdatedState(section)
    val latestPlayerActive by rememberUpdatedState(playerActive)
    val latestRadioBackgroundEligible by rememberUpdatedState(radioBackgroundEligible)

    // When leaving/backgrounding the Android app (Home button, app switch, screen off),
    // immediately stop any active TV channel, VOD movie, Multi-View, or Kiosk stream.
    // Radio playback is intentionally preserved so stations keep playing in the background.
    DisposableEffect(lifecycleOwner) {
        val owner = lifecycleOwner
        if (owner == null) {
            onDispose {}
        } else {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_STOP) {
                    val stopVideo = PlaybackLifecyclePolicy.shouldStopVideoOnBackground(
                        hasLiveChannel = latestLiveStreamChannel != null,
                        hasMovie = latestSelectedMovie != null,
                        hasMultiView = latestMultiViewSecondary != null,
                        isSportsBarKiosk = latestSection == AppSection.SportsBarKiosk,
                        isPlayerActive = latestPlayerActive
                    )
                    if (stopVideo) {
                        val reportIdle = PlaybackLifecyclePolicy.shouldReportIdleOnBackgroundStop(
                            latestRadioBackgroundEligible
                        )
                        stopLiveStream(reportIdle = reportIdle)
                        if (latestSelectedMovie != null) {
                            selectedMovie = null
                        }
                        if (latestMultiViewSecondary != null) {
                            multiViewSecondary = null
                        }
                        if (latestSection == AppSection.SportsBarKiosk) {
                            section = AppSection.Home
                        }
                    }
                }
            }
            owner.lifecycle.addObserver(observer)
            onDispose { owner.lifecycle.removeObserver(observer) }
        }
    }

    val persistentLiveChannel = if (isMobileExperience) null else liveStreamChannel?.takeIf {
        selectedMovie == null &&
            !radioPlaying &&
            multiViewSecondary == null &&
            section != AppSection.SportsBarKiosk &&
            !showScreensaver &&
            !showFirstRunSetup
    }
    val isLiveFullscreen = persistentLiveChannel != null &&
        immersive && selectedMovie == null && multiViewSecondary == null && section == AppSection.Live
    val isLiveGuideBackdrop = persistentLiveChannel != null &&
        !immersive && section == AppSection.Live
    val isLivePip = persistentLiveChannel != null && !isLiveFullscreen && !isLiveGuideBackdrop

    LaunchedEffect(isLivePip) {
        if (!isLivePip && livePipFocused) {
            livePipFocused = false
            // The PiP left composition while it held focus (radio/movie took
            // over). Recover focus instead of leaving it dropped; immersive
            // playback claims focus itself, so don't fight it there.
            if (!immersive) {
                val moved = focusManager.moveFocus(FocusDirection.Up) ||
                    focusManager.moveFocus(FocusDirection.Left)
                if (!moved) {
                    focusManager.clearFocus()
                }
            }
        }
    }

    fun exitLivePipFocus() {
        // Deterministic hand-off: back to the LIVE pill in the top bar, which
        // is also the way in (Down from the pill focuses the PiP). Geometric
        // movement is only a fallback for sections without the top bar, and
        // focus is cleared only when nothing can take it.
        val restored = runCatching { livePipPillFocusRequester.requestFocus() }
            .getOrDefault(false)
        if (!restored) {
            val moved = focusManager.moveFocus(FocusDirection.Up) ||
                focusManager.moveFocus(FocusDirection.Left) ||
                focusManager.moveFocus(FocusDirection.Right)
            if (!moved) {
                focusManager.clearFocus()
            }
        }
        livePipFocused = false
    }

    fun closeLivePip() {
        // Move focus out before the PiP (and its header pill) leave
        // composition, otherwise focus is dropped entirely.
        if (livePipFocused) {
            val moved = focusManager.moveFocus(FocusDirection.Up) ||
                focusManager.moveFocus(FocusDirection.Left) ||
                focusManager.moveFocus(FocusDirection.Right)
            if (!moved) {
                focusManager.clearFocus()
            }
            livePipFocused = false
        }
        stopLiveStream(reportIdle = true)
    }

    val livePipNav = persistentLiveChannel?.takeIf { isLivePip }?.let { pipChannel ->
        LivePipNavState(
            channelNumber = pipChannel.number,
            channelName = pipChannel.name,
            muted = livePipMuted,
            onExpand = {
                livePipMuted = false
                selected = pipChannel
                section = AppSection.Live
                playerActive = true
            },
            onFocusPip = {
                runCatching { livePipFocusRequester.requestFocus() }
            },
            onToggleMute = { livePipMuted = !livePipMuted },
            onClose = { closeLivePip() }
        )
    }

    var pendingExitDialog by remember { mutableStateOf<HomeBackExitAction?>(null) }
    val isHomeLauncherActive = isFamilyChannel && LauncherAppsManager.isHomeLauncherAliasEnabled(context)
    BackHandler(enabled = !showSettings && !showWeatherModal && !showYouModal && !immersive && pendingExitDialog == null) {
        if (isLivePip && livePipFocused) {
            exitLivePipFocus()
        } else if (section != AppSection.Home) {
            section = AppSection.Home
        } else if (!isHomeLauncherActive) {
            val hasActiveVideo = liveStreamChannel != null || selectedMovie != null || multiViewSecondary != null
            when (val action = PlaybackLifecyclePolicy.resolveHomeBackExitAction(hasActiveVideo, radioBackgroundEligible)) {
                HomeBackExitAction.ExitImmediately -> {
                    stopLiveStream(reportIdle = true)
                    (context as? Activity)?.finishAndRemoveTask()
                }
                HomeBackExitAction.ConfirmCloseWhileVideoPlaying,
                HomeBackExitAction.ConfirmKeepRadioOrClose -> {
                    pendingExitDialog = action
                }
            }
        }
    }

    // Ticker: state for road shields (from the configured location) and whether the lineup has PR channels.
    val tickerContext = remember(weatherLocation, channels.size, guestExperience) {
        com.glztv.app.ui.components.TickerContext(
            stateCode = com.glztv.app.ui.components.tickerStateCode(weatherLocation),
            includePuertoRico = com.glztv.app.ui.components.lineupHasPuertoRico(
                channels.asSequence().map { "${it.group} ${it.name}" }
            ),
            wifiName = guestExperience.wifiName.orEmpty(),
            wifiPassword = guestExperience.wifiInstructions.orEmpty(),
            siteMessage = guestExperience.welcomeMessage,
            channels = channels
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(
        com.glztv.app.ui.components.LocalHolidayThemeEnabled provides holidayThemeEnabled,
        LocalLivePipNav provides livePipNav,
        com.glztv.app.ui.components.LocalTickerContext provides tickerContext,
        com.glztv.app.ui.components.LocalTickerFlights provides tickerFlights
    ) {
    Box(
        Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    lastUserInteractionTime = System.currentTimeMillis()
                    val keyCode = event.nativeKeyEvent.keyCode
                    if (isLivePip && !livePipFocused && pendingExitDialog == null &&
                        (keyCode == KeyEvent.KEYCODE_MENU || keyCode == KeyEvent.KEYCODE_INFO)
                    ) {
                        runCatching { livePipFocusRequester.requestFocus() }
                        return@onPreviewKeyEvent true
                    }
                    if (isLivePip && livePipFocused &&
                        (keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_BACK)
                    ) {
                        exitLivePipFocus()
                        return@onPreviewKeyEvent true
                    }
                }
                false
            }
    ) {
        if (isMobileExperience) {
            GlzMobileRoot(
                channels = ordered,
                guide = guide,
                sportsGames = sportsGames,
                movies = managedMovies,
                radioStations = radioStations,
                activeRadioStation = radioState.station,
                radioPlaying = radioPlaying,
                favorites = favorites,
                recentChannels = remember(recentRevision, channels.size) {
                    recentChannelManager.recentIds().mapNotNull { id ->
                        channels.firstOrNull { it.id == id }
                    }
                },
                weather = weather,
                loading = loading,
                hasUpdate = availableUpdate != null,
                updateReady = updateReady,
                captionsEnabled = captionsEnabled,
                sleepTimerRemainingMinutes = sleepTimerRemainingMin,
                activeChannel = selected,
                playerActive = playerActive,
                selectedMovie = selectedMovie,
                onWatchChannel = { ch ->
                    stopRadio()
                    tuneChannel(ch)
                    playerActive = true
                },
                onPreviousChannel = {
                    val currentId = selected?.id
                    if (currentId != null) {
                        recentChannelManager.previousId(currentId)
                            ?.let { id -> channels.firstOrNull { it.id == id } }
                            ?.let { prev ->
                                tuneChannel(prev)
                                playerActive = true
                            }
                    }
                },
                onExitLivePlayer = {
                    playerActive = false
                    GlzHubManager.reportActivity(prefs, "idle")
                },
                onSelectMovie = { movie ->
                    stopRadio()
                    playerActive = false
                    selectedMovie = movie
                },
                onExitMoviePlayer = {
                    selectedMovie = null
                    GlzHubManager.reportActivity(prefs, "idle")
                },
                onPlayRadio = ::playRadioStation,
                onToggleRadioPlayPause = ::toggleRadioPlayPause,
                onStopRadio = ::stopRadio,
                onToggleFavorite = ::handleToggleFavorite,
                onToggleCaptions = {
                    val next = !captionsEnabled
                    captionsEnabled = next
                    prefs.edit().putBoolean(CAPTIONS_ENABLED, next).apply()
                },
                onCycleSleepTimer = { cycleSleepTimer() },
                onRefreshSources = { scope.launch { loadSources(forceRefresh = true) } },
                onOpenSettings = { showSettings = true },
                onOpenUpdate = { showUpdateModal = true },
                videoPlayerSlot = { ch, controlState, mod ->
                    VideoPlayer(
                        channel = ch,
                        captionsEnabled = captionsEnabled,
                        captionLanguage = captionLanguage,
                        modifier = mod,
                        controlState = controlState
                    )
                },
                youtubeResumeSec = { id -> vodProgress[id]?.takeIf { !it.completed && it.positionSec >= 10 }?.positionSec ?: 0 },
                onYouTubeProgress = ::handleVodProgressUpdate,
                moviePlayerSlot = { movie, controlState, mod ->
                    val savedSec = vodProgress[movie.id]?.takeIf { !it.completed && it.positionSec >= 10 }?.positionSec ?: 0
                    VideoPlayer(
                        channel = movie.asChannel(),
                        captionsEnabled = captionsEnabled,
                        captionLanguage = captionLanguage,
                        modifier = mod,
                        controlState = controlState,
                        extraSubtitles = movie.subtitles,
                        initialResumePositionSec = savedSec,
                        onVodProgressUpdate = ::handleVodProgressUpdate
                    )
                }
            )
        } else {
        if (persistentLiveChannel != null) {
            val pipShape = RoundedCornerShape(12.dp)
            val pipAlign = if (showSettings) Alignment.BottomStart else Alignment.BottomEnd
            Box(
                modifier = if (isLivePip) {
                    Modifier
                        .align(pipAlign)
                        .zIndex(5f)
                        .padding(
                            start = if (showSettings) 24.dp else 0.dp,
                            end = if (showSettings) 0.dp else 24.dp,
                            bottom = 22.dp
                        )
                        .size(width = 276.dp, height = 156.dp)
                        .clip(pipShape)
                        .background(Color(0xFF060910))
                        .border(
                            width = if (livePipFocused) 2.5.dp else 1.25.dp,
                            color = if (livePipFocused) DtvChrome.ElectricBlue else DtvChrome.ElectricBlueSoft.copy(alpha = 0.60f),
                            shape = pipShape
                        )
                } else {
                    Modifier
                        .fillMaxSize()
                        .zIndex(0f)
                        .background(Color.Black)
                }
            ) {
                VideoPlayer(
                    channel = persistentLiveChannel,
                    captionsEnabled = if (isLiveFullscreen) captionsEnabled else false,
                    captionLanguage = captionLanguage,
                    modifier = Modifier.fillMaxSize(),
                    muted = isLivePip && livePipMuted,
                    createMediaSession = true,
                    keepScreenOn = isLiveFullscreen || isLiveGuideBackdrop,
                    cropVideo = isLivePip,
                    useTextureView = true,
                    captionBottomPadding = if (isLiveFullscreen) liveCaptionBottomPadding else 0.dp,
                    controlState = livePlaybackControls,
                    preferredAudioLanguage = liveTrackPreferences.audioLanguage,
                    onAudioLanguageChanged = { liveTrackPreferences.audioLanguage = it },
                    onSubtitleChanged = { enabled, language ->
                        liveTrackPreferences.subtitlesEnabled = enabled
                        liveTrackPreferences.subtitleLanguage = language
                        captionsEnabled = enabled
                        captionLanguage = language ?: captionLanguage
                        prefs.edit()
                            .putBoolean(CAPTIONS_ENABLED, enabled)
                            .putString(CAPTION_LANGUAGE, captionLanguage)
                            .apply()
                    },
                    onPlaybackError = { category ->
                        val report = PlaybackErrorCategorizer.sanitizedReport(
                            category, persistentLiveChannel.name, System.currentTimeMillis()
                        )
                        scope.launch(Dispatchers.IO) {
                            runCatching { GlzHubManager.heartbeat(prefs, client, lastError = report) }
                        }
                    },
                    onPlaybackReady = { readyChannelId ->
                        if (readyChannelId == persistentLiveChannel.id) {
                            liveUnavailableChannelId = null
                            liveReadyEvent = readyChannelId to System.currentTimeMillis()
                            streamHealth.markHealthy(persistentLiveChannel)
                        }
                    },
                    onStreamUnavailable = { failedChannel ->
                        if (failedChannel.id == persistentLiveChannel.id) {
                            liveUnavailableChannelId = failedChannel.id
                        }
                        streamHealth.markUnavailable(failedChannel)
                    }
                )
                if (isLivePip) {
                    LiveMiniPlayerOverlay(
                        channel = persistentLiveChannel,
                        muted = livePipMuted,
                        expandFocusRequester = livePipFocusRequester,
                        onFocusChanged = { livePipFocused = it },
                        onExpand = {
                            livePipMuted = false
                            selected = persistentLiveChannel
                            section = AppSection.Live
                            playerActive = true
                        },
                        onToggleMute = { livePipMuted = !livePipMuted },
                        onClose = { closeLivePip() }
                    )
                }
            }
        }

        Scaffold(
            modifier = Modifier.zIndex(1f),
            containerColor = Color.Transparent,
        topBar = {
            val isDtvFullScreenSection = section == AppSection.Home ||
                section == AppSection.Live ||
                section == AppSection.Sports ||
                section == AppSection.Movies ||
                section == AppSection.Radio ||
                section == AppSection.Apps ||
                section == AppSection.Weather
            if (!immersive && !isDtvFullScreenSection) {
                SlimHeader(
                    loading = loading,
                    contentLoaded = channels.isNotEmpty(),
                    weather = weather,
                    networkInfo = networkInfo,
                    onWeatherClick = { section = AppSection.Weather },
                    onRefresh = { scope.launch { loadSources(forceRefresh = true) } },
                    onSettings = { showSettings = true },
                    onScreensaver = {
                        stopLiveStream()
                        showScreensaver = true
                    },
                    hasUpdate = availableUpdate != null,
                    updateReady = updateReady,
                    onOpenUpdate = { showUpdateModal = true },
                    minimal = false
                )
            }
        }
    ) { padding ->
        val isDtvFullScreenSection = section == AppSection.Home ||
            section == AppSection.Live ||
            section == AppSection.Sports ||
            section == AppSection.Movies ||
            section == AppSection.Radio ||
            section == AppSection.Apps ||
            section == AppSection.Weather
        var topBarNow by remember { mutableStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(30_000L)
                topBarNow = System.currentTimeMillis()
            }
        }
        val sharedDtvTopBar: @Composable (DtvNavTab) -> Unit = { activeTab ->
            DtvTopCommandBar(
                activeTab = activeTab,
                nowMillis = topBarNow,
                weather = weather,
                hasUpdate = availableUpdate != null,
                updateReady = updateReady,
                showMoviesTab = managedMovies.isNotEmpty(),
                sportsBarKioskEnabled = sportsBarKioskEnabled,
                onSelectTab = { tab ->
                    when (tab) {
                        DtvNavTab.Home -> {
                            playerActive = false
                            section = AppSection.Home
                        }
                        DtvNavTab.Guide -> {
                            stopRadio()
                            playerActive = false
                            section = AppSection.Live
                        }
                        DtvNavTab.Sports -> {
                            playerActive = false
                            section = AppSection.Sports
                        }
                        DtvNavTab.Apps -> {
                            playerActive = false
                            section = AppSection.Apps
                        }
                        DtvNavTab.Movies -> {
                            playerActive = false
                            section = AppSection.Movies
                        }
                        DtvNavTab.Radio -> {
                            playerActive = false
                            section = AppSection.Radio
                        }
                        DtvNavTab.Weather -> {
                            playerActive = false
                            section = AppSection.Weather
                        }
                        DtvNavTab.SportsBar -> {
                            stopLiveStream()
                            section = AppSection.SportsBarKiosk
                        }
                    }
                },
                onOpenUpdate = { showUpdateModal = true },
                onOpenSettings = { showSettings = true },
                livePipPillFocusRequester = livePipPillFocusRequester
            )
        }
        Box(Modifier.fillMaxSize().padding(if (immersive || isDtvFullScreenSection) PaddingValues(0.dp) else padding)) {
            if (immersive) {
                val activeMovie = selectedMovie
                val activeChannel = selected
                val activeMultiSecondary = multiViewSecondary
                if (activeMovie != null) {
                    val savedSec = remember(activeMovie.id, movieRestartOverride) {
                        if (movieRestartOverride) 0
                        else vodProgress[activeMovie.id]?.takeIf { !it.completed && it.positionSec >= 10 }?.positionSec ?: 0
                    }
                    if (activeMovie.isYouTube) {
                        com.glztv.app.ui.components.YouTubePlayerScreen(
                            movie = activeMovie,
                            initialResumePositionSec = savedSec,
                            onVodProgressUpdate = ::handleVodProgressUpdate,
                            onExit = {
                                selectedMovie = null
                                movieRestartOverride = false
                                GlzHubManager.reportActivity(prefs, "idle")
                            }
                        )
                    } else MoviePlaybackScreen(
                        movie = activeMovie,
                        captionsEnabled = captionsEnabled,
                        captionLanguage = captionLanguage,
                        prefs = prefs,
                        openSubtitlesRepository = openSubtitlesRepository,
                        initialResumePositionSec = savedSec,
                        onVodProgressUpdate = ::handleVodProgressUpdate,
                        onCaptionsChanged = { enabled, lang ->
                            captionsEnabled = enabled
                            captionLanguage = lang
                            prefs.edit()
                                .putBoolean(CAPTIONS_ENABLED, enabled)
                                .putString(CAPTION_LANGUAGE, lang)
                                .apply()
                        },
                        onExit = {
                            selectedMovie = null
                            movieRestartOverride = false
                            GlzHubManager.reportActivity(prefs, "idle")
                        }
                    )
                } else if (section == AppSection.SportsBarKiosk) {
                    SportsBarKioskScreen(
                        channels = ordered,
                        prefs = prefs,
                        client = client,
                        captionLanguage = captionLanguage,
                        onExit = { section = AppSection.Home }
                    )
                } else if (activeMultiSecondary != null && activeChannel != null) MultiViewScreen(
                    primary = activeChannel,
                    secondary = activeMultiSecondary,
                    guide = guide,
                    channels = ordered,
                    onChangePrimary = { tuneChannel(it) },
                    onChangeSecondary = { multiViewSecondary = it },
                    onExpand = {
                        multiViewSecondary = null
                        tuneChannel(it)
                    },
                    onExit = { multiViewSecondary = null },
                    tickerBar = if (sportsTickerEnabled) {
                        {
                            DtvSportsTickerBar(
                                games = sportsGames,
                                weather = weather,
                                trafficIncidents = trafficIncidents,
                                headlines = newsHeadlines,
                                options = tickerOptions
                            )
                        }
                    } else null,
                    videoPaneSlot = { paneChannel, isFocused, mod ->
                        VideoPlayer(
                            channel = paneChannel,
                            captionsEnabled = captionsEnabled,
                            captionLanguage = captionLanguage,
                            modifier = mod,
                            muted = !isFocused,
                            createMediaSession = false
                        )
                    }
                ) else if (activeChannel != null) ImmersivePlayerScreen(
                    channel = activeChannel,
                    channels = ordered,
                    guide = guide,
                    captionsEnabled = captionsEnabled,
                    captionLanguage = captionLanguage,
                    playbackControls = livePlaybackControls,
                    trackPreferences = liveTrackPreferences,
                    liveReadyEvent = liveReadyEvent,
                    isStreamUnavailable = liveUnavailableChannelId == activeChannel.id,
                    onClearStreamUnavailable = { liveUnavailableChannelId = null },
                    speedTestResult = lastSpeedTestResult,
                    onRunSpeedTest = { url ->
                        speedTestTargetUrl = url
                        showSpeedTestDialog = true
                    },
                    onCaptionsChanged = { enabled, language ->
                        captionsEnabled = enabled
                        captionLanguage = language
                        prefs.edit()
                            .putBoolean(CAPTIONS_ENABLED, enabled)
                            .putString(CAPTION_LANGUAGE, language)
                            .apply()
                    },
                    osdTimeoutSeconds = osdTimeoutSeconds,
                    entertainmentApps = managedEntertainmentApps,
                    recentChannels = remember(recentRevision, channels.size) {
                        recentChannelManager.recentIds().mapNotNull { id ->
                            channels.firstOrNull { it.id == id }
                        }
                    },
                    favorites = favorites,
                    onToggleFavorite = ::handleToggleFavorite,
                    onPreviousChannel = {
                        val currentId = selected?.id ?: activeChannel.id
                        recentChannelManager.previousId(currentId)
                            ?.let { id -> channels.firstOrNull { it.id == id } }
                            ?.let(tuneChannel)
                    },
                    onAddToMultiView = { multiViewSecondary = it },
                    sleepTimerRemainingMinutes = sleepTimerRemainingMin,
                    onCycleSleepTimer = { cycleSleepTimer() },
                    sportsGames = sportsGames,
                    weather = weather,
                    trafficIncidents = trafficIncidents,
                    headlines = newsHeadlines,
                    sportsTickerEnabled = sportsTickerEnabled,
                    tickerOptions = tickerOptions,
                    onToggleSportsTicker = { toggleSportsTicker() },
                    onStreamUnavailable = { streamHealth.markUnavailable(it) },
                    onStreamHealthy = { streamHealth.markHealthy(it) },
                    openMultiViewTrigger = homeMultiViewTrigger,
                    onCaptionBottomPaddingChanged = { liveCaptionBottomPadding = it },
                    onTune = tuneChannel,
                    onExit = {
                        // Keep liveStreamChannel running seamlessly underneath the translucent EPG overlay!
                        playerActive = false
                        section = AppSection.Live
                    }
                )
            } else if (section == AppSection.Live) {
                GoogleTvGuideScreen(
                    channels = ordered,
                    guide = guide,
                    sportsGames = sportsGames,
                    activeTunedChannel = liveStreamChannel ?: selected ?: ordered.firstOrNull(),
                    favorites = favorites,
                    onToggleFavorite = ::handleToggleFavorite,
                    onWatchChannel = { ch ->
                        val activeLive = liveStreamChannel
                        if (activeLive != null && activeLive.id == ch.id && activeLive.streamUrl == ch.streamUrl) {
                            livePipMuted = false
                            selected = ch
                            playerActive = true
                        } else {
                            tuneChannel(ch)
                        }
                    },
                    reminders = reminders,
                    onToggleReminder = ::handleToggleReminder,
                    previewContent = null,
                    liveBackdropActive = isLiveGuideBackdrop,
                    topBar = { sharedDtvTopBar(DtvNavTab.Guide) },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (section == AppSection.Sports) {
                SportsScreen(
                    games = sportsGames,
                    channels = ordered,
                    guide = guide,
                    loading = false,
                    tickerEnabled = sportsTickerEnabled,
                    onToggleTicker = { toggleSportsTicker() },
                    onWatchChannel = { ch ->
                        stopRadio()
                        section = AppSection.Live
                        tuneChannel(ch)
                    },
                    onRefresh = {
                        scope.launch {
                            runCatching { scoreboardRepository.loadAllScores() }
                                .onSuccess { fetched -> if (fetched.isNotEmpty()) sportsGames = fetched }
                        }
                    },
                    topBar = { sharedDtvTopBar(DtvNavTab.Sports) },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (section == AppSection.Movies) {
                MoviesScreen(
                    movies = managedMovies,
                    vodProgress = vodProgress,
                    onWatchMovie = { movie ->
                        stopRadio()
                        stopLiveStream()
                        movieRestartOverride = false
                        selectedMovie = movie
                        GlzHubManager.reportActivity(prefs, "movie", movie.title)
                    },
                    onRestartMovie = { movie ->
                        stopRadio()
                        stopLiveStream()
                        movieRestartOverride = true
                        selectedMovie = movie
                        GlzHubManager.reportActivity(prefs, "movie", movie.title)
                    },
                    topBar = { sharedDtvTopBar(DtvNavTab.Movies) },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (section == AppSection.Radio) {
                RadioScreen(
                    stations = radioStations,
                    playbackState = radioState,
                    loading = radioLoading,
                    fromCache = radioFromCache,
                    favoriteStationKeys = radioController.favoriteStationKeys,
                    onPlayStation = ::playRadioStation,
                    onTogglePlayPause = ::toggleRadioPlayPause,
                    onStop = ::stopRadio,
                    onRetry = { radioController.retry() },
                    onNextStation = { radioController.playNext(radioStations) },
                    onPreviousStation = { radioController.playPrevious(radioStations) },
                    onToggleFavorite = { radioController.toggleFavorite(it) },
                    onCycleSleepTimer = { radioController.cycleSleepTimer() },
                    onRefreshStations = ::refreshRadioStations,
                    topBar = { sharedDtvTopBar(DtvNavTab.Radio) },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (section == AppSection.Apps) {
                AppsScreen(
                    entertainmentApps = managedEntertainmentApps,
                    isFamilyChannel = isFamilyChannel,
                    onOpenRadio = {
                        playerActive = false
                        section = AppSection.Radio
                    },
                    onLaunchApp = { app ->
                        stopLiveStream()
                        if (radioPlaying) toggleRadioPlayPause()
                        val launched = LauncherAppsManager.launchApp(context, app.packageName)
                        if (!launched) {
                            launchEntertainmentApp(context, app.packageName, null)
                        }
                    },
                    topBar = { sharedDtvTopBar(DtvNavTab.Apps) },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (section == AppSection.Weather) {
                WeatherScreen(
                    weather = weather,
                    location = weatherLocation,
                    loading = weatherLoading,
                    error = weatherError,
                    onRefresh = {
                        scope.launch {
                            weatherLoading = true
                            runCatching {
                                withContext(Dispatchers.IO) {
                                    weatherRepository.load(weatherLocation)
                                }
                            }.onSuccess {
                                weather = it
                                weatherError = null
                            }.onFailure {
                                weatherError = it.message ?: "Weather service unavailable"
                            }
                            weatherLoading = false
                        }
                    },
                    topBar = { sharedDtvTopBar(DtvNavTab.Weather) },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (section == AppSection.Home) {
                val glzHubPreviewChannel = if (homePreviewChannelId.isNullOrBlank()) {
                    null
                } else {
                    ordered.firstOrNull {
                        it.id == homePreviewChannelId ||
                            it.number == homePreviewChannelId ||
                            it.name.equals(homePreviewChannelId, ignoreCase = true)
                    }
                }

                GoogleTvHomeScreen(
                    channels = ordered,
                    guide = guide,
                    sportsGames = sportsGames,
                    resumeChannel = resumeChannel,
                    previewChannel = glzHubPreviewChannel,
                    favorites = favorites,
                    recentChannels = remember(recentRevision, channels.size) {
                        recentChannelManager.recentIds().mapNotNull { id ->
                            channels.firstOrNull { it.id == id }
                        }
                    },
                    radioStations = remember(radioStations, radioController.favoriteStationKeys) {
                        radioStations.sortedByDescending {
                            RadioPlayerController.stationKey(it) in radioController.favoriteStationKeys
                        }
                    },
                    movies = managedMovies,
                    vodProgress = vodProgress,
                    currentRadioStation = currentRadioStation,
                    onPlayRadioStation = { station ->
                        playRadioStation(station)
                    },
                    onWatchMovie = { movie ->
                        stopRadio()
                        stopLiveStream()
                        movieRestartOverride = false
                        selectedMovie = movie
                        GlzHubManager.reportActivity(prefs, "movie", movie.title)
                    },
                    entertainmentApps = managedEntertainmentApps,
                    guestName = guestName,
                    experience = guestExperience,
                    weather = weather,
                    networkInfo = networkInfo,
                    onWatchChannel = { channel ->
                        stopRadio()
                        section = AppSection.Live
                        tuneChannel(channel)
                    },
                    onToggleFavorite = ::handleToggleFavorite,
                    onOpenGuide = { stopRadio(); playerActive = false; section = AppSection.Live },
                    onOpenMultiView = {
                        val primary = glzHubPreviewChannel ?: resumeChannel ?: ordered.firstOrNull()
                        if (primary != null) {
                            stopRadio()
                            section = AppSection.Live
                            tuneChannel(primary)
                            homeMultiViewTrigger++
                        }
                    },
                    onOpenSports = { playerActive = false; section = AppSection.Sports },
                    onOpenMovies = { playerActive = false; section = AppSection.Movies },
                    onOpenRadio = { playerActive = false; section = AppSection.Radio },
                    onOpenApps = { playerActive = false; section = AppSection.Apps },
                    onOpenWeather = { playerActive = false; section = AppSection.Weather },
                    onOpenSettings = { showSettings = true },
                    onLaunchApp = { app ->
                        stopLiveStream()
                        if (radioPlaying) toggleRadioPlayPause()
                        val launched = LauncherAppsManager.launchApp(context, app.packageName)
                        if (!launched) {
                            launchEntertainmentApp(context, app.packageName, null)
                        }
                    },
                    sportsBarKioskEnabled = sportsBarKioskEnabled,
                    onStartSportsBarKiosk = {
                        stopLiveStream()
                        section = AppSection.SportsBarKiosk
                    },
                    previewContent = if (glzHubPreviewChannel != null) {
                        {
                            val overlayActive = showScreensaver || showSettings || showWeatherModal || showYouModal || showFirstRunSetup
                            if (!radioPlaying && !overlayActive && persistentLiveChannel == null) {
                                VideoPlayer(
                                    channel = glzHubPreviewChannel,
                                    captionsEnabled = false,
                                    captionLanguage = captionLanguage,
                                    modifier = Modifier.fillMaxSize(),
                                    muted = true,
                                    createMediaSession = false,
                                    keepScreenOn = false,
                                    cropVideo = true,
                                    useTextureView = true
                                )
                            }
                        }
                    } else null,
                    propertyVideoBackdrop = guestExperience.heroImageUrl
                        ?.trim()
                        ?.takeIf { url ->
                            url.isNotBlank() && Regex("\\.(mp4|webm|m3u8|mov)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(url)
                        }
                        ?.let { videoUrl ->
                            {
                                val overlayActive = showScreensaver || showSettings || showWeatherModal || showYouModal || showFirstRunSetup
                                if (!overlayActive) {
                                    val backdropChannel = remember(videoUrl) {
                                        Channel(
                                            "property-backdrop-video",
                                            guestExperience.propertyName.ifBlank { "GlzTV" },
                                            "Ambient",
                                            "",
                                            "",
                                            videoUrl,
                                            emptyMap()
                                        )
                                    }
                                    VideoPlayer(
                                        channel = backdropChannel,
                                        captionsEnabled = false,
                                        captionLanguage = captionLanguage,
                                        modifier = Modifier.fillMaxSize(),
                                        muted = true,
                                        createMediaSession = false,
                                        keepScreenOn = false,
                                        cropVideo = true,
                                        useTextureView = true,
                                        loop = true
                                    )
                                }
                            }
                        },
                    isFamilyChannel = isFamilyChannel,
                    hasUpdate = availableUpdate != null,
                    updateReady = updateReady,
                    onOpenUpdate = { showUpdateModal = true },
                    radioPlaying = radioPlaying,
                    radioPlaybackState = radioState,
                    onToggleRadioPlayPause = { toggleRadioPlayPause() },
                    onStopRadio = { stopRadio() },
                    sportsTickerEnabled = sportsTickerEnabled,
                    tickerOptions = tickerOptions,
                    trafficIncidents = trafficIncidents,
                    headlines = newsHeadlines,
                    onOpenSpeedTest = {
                        speedTestTargetUrl = null
                        showSpeedTestDialog = true
                    },
                    homeFocusRequester = homeActionFocusRequester,
                    livePipPillFocusRequester = livePipPillFocusRequester,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Row(
                    Modifier.fillMaxSize()
                        .padding(horizontal = safeHorizontalPadding, vertical = viewport.safeVertical / 2),
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    ExpressiveNavigationRail(
                        section = section,
                        onSection = {
                            if (it == AppSection.Live) {
                                stopRadio()
                                playerActive = false
                            }
                            section = it
                        }
                    )
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        AnimatedContent(
                            targetState = section,
                            transitionSpec = {
                                (fadeIn(tween(PANEL_ANIM_IN)) +
                                    slideInHorizontally(tween(PANEL_ANIM_IN)) { it / 14 })
                                    .togetherWith(
                                        fadeOut(tween(PANEL_ANIM_OUT)) +
                                            slideOutHorizontally(tween(PANEL_ANIM_OUT)) { -it / 14 }
                                    )
                            },
                            label = "section"
                        ) { visibleSection ->
                        when (visibleSection) {
                            AppSection.Home,
                            AppSection.Live,
                            AppSection.Sports,
                            AppSection.Movies,
                            AppSection.Radio,
                            AppSection.Apps,
                            AppSection.Weather,
                            AppSection.SportsBarKiosk -> Unit
                            AppSection.You -> GuestYouSection(
                                guestName = guestName,
                                experience = guestExperience,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        }
                    }
                }
            }
        }
        }
    }

    val exitDialogAction = pendingExitDialog
    if (exitDialogAction != null) {
        val activeMediaLabel = when (exitDialogAction) {
            HomeBackExitAction.ConfirmKeepRadioOrClose -> currentRadioStation?.name
            HomeBackExitAction.ConfirmCloseWhileVideoPlaying -> liveStreamChannel?.let { ch ->
                if (ch.number.isNotBlank()) "CH ${ch.number} · ${ch.name}" else ch.name
            } ?: selectedMovie?.title
            HomeBackExitAction.ExitImmediately -> null
        }
        ExitAppConfirmationDialog(
            action = exitDialogAction,
            activeMediaLabel = activeMediaLabel,
            isMobile = isMobileExperience,
            restoreFocusRequester = homeActionFocusRequester,
            onDismiss = { pendingExitDialog = null },
            onKeepRadio = {
                pendingExitDialog = null
                stopLiveStream(reportIdle = false)
                (context as? Activity)?.moveTaskToBack(true)
            },
            onCloseApp = {
                pendingExitDialog = null
                stopRadio()
                stopLiveStream(reportIdle = true)
                selectedMovie = null
                multiViewSecondary = null
                (context as? Activity)?.finishAndRemoveTask()
            }
        )
    }

    if (showWeatherModal) {
        val weatherModalFocus = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { weatherModalFocus.requestFocus() } }
        BackHandler(onBack = { showWeatherModal = false })
        Box(
            Modifier
                .fillMaxSize()
                .zIndex(3f)
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = viewport.safeHorizontal, vertical = viewport.safeVertical)
                .focusRequester(weatherModalFocus)
        ) {
            WeatherScreen(
                weather = weather,
                location = weatherLocation,
                loading = weatherLoading,
                error = weatherError,
                onRefresh = {
                    scope.launch {
                        weatherLoading = true
                        runCatching {
                            withContext(Dispatchers.IO) {
                                weatherRepository.load(weatherLocation)
                            }
                        }.onSuccess {
                            weather = it
                            weatherError = null
                        }.onFailure {
                            weatherError = it.message ?: "Weather service unavailable"
                        }
                        weatherLoading = false
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showYouModal) {
        BackHandler(onBack = { showYouModal = false })
        GuestProfileScreen(
            guestName = guestName,
            experience = guestExperience,
            onClose = { showYouModal = false },
            modifier = Modifier
                .fillMaxSize()
                .zIndex(3f)
        )
    }

    if (showSettings) {
        Box(Modifier.fillMaxSize().zIndex(3f)) {
        SettingsDialog(
            playlist = prefs.getString(PLAYLIST_URL, DEFAULT_PLAYLIST_URL)
                .orEmpty().ifBlank { DEFAULT_PLAYLIST_URL },
            epg = prefs.getString(EPG_URL, DEFAULT_EPG_URL)
                .orEmpty().ifBlank { DEFAULT_EPG_URL },
            headers = prefs.getString(REQUEST_HEADERS, "").orEmpty(),
            weatherLocation = weatherLocation,
            guestName = guestName,
            customConnectionLabel = prefs.getString("custom_connection_label", "").orEmpty(),
            customIspName = prefs.getString("custom_isp_name", "").orEmpty(),
            themeMode = themeMode,
            captionsEnabled = captionsEnabled,
            captionLanguage = captionLanguage,
            osdTimeoutSeconds = osdTimeoutSeconds,
            autoUpdate = prefs.getBoolean(AUTO_UPDATE_CHECK, true),
            wifiOnly = prefs.getBoolean(WIFI_ONLY_UPDATES, true),
            autoStart = prefs.getBoolean(AUTO_START, false),
            resumeLast = prefs.getBoolean(RESUME_LAST_CHANNEL, true),
            startDestination = prefs.getString(START_DESTINATION, AppSection.Home.name)
                ?: AppSection.Home.name,
            updateChannel = currentUpdateChannel,
            sourceStatus = status,
            hubStatus = hubStatus,
            screensaverTimeoutMinutes = screensaverTimeoutMinutes,
            appLanguage = appLanguage,
            holidayThemeEnabled = holidayThemeEnabled,
            onToggleHolidayTheme = { toggleHolidayTheme() },
            sportsTickerEnabled = sportsTickerEnabled,
            onToggleSportsTicker = { toggleSportsTicker() },
            tickerOptions = tickerOptions,
            onUpdateTickerOptions = { updateTickerOptions(it) },
            hubManagedWeatherLocation = GlzHubManager.activeHubWeatherLocation(prefs),
            onOpenSpeedTest = {
                speedTestTargetUrl = null
                showSpeedTestDialog = true
            },
            onOpenSetupWizard = {
                showSettings = false
                showFirstRunSetup = true
            },
            profileLabel = guestName.trim()
                .takeIf { it.isNotEmpty() && !it.equals("Guest", ignoreCase = true) && !it.equals("Viewer", ignoreCase = true) }
                ?: guestExperience.propertyName.ifBlank { "Viewer" },
            onOpenProfile = {
                showSettings = false
                showYouModal = true
            },
            onSyncNow = { progress -> syncEverythingNow(progress) },
            onCheckForUpdate = { checkForAppUpdate() },
            onBeginHubEnrollment = {
                withContext(Dispatchers.IO) {
                    GlzHubManager.beginEnrollment(prefs, client)
                }.also { code ->
                    hubStatus = "Pairing code: $code"
                }
            },
            onDismiss = { showSettings = false },
            onSave = { playlist, epg, headers, location, name, connectionLabel, ispName, theme,
                       captions, language, osdTimeout, screensaverTimeout, autoUpdate, wifiOnly, autoStart, resumeLast,
                       startDestination, updateChannel, chosenLang ->
                // GlzHub always overrides local location when Hub provides weatherLocation
                val effectiveLocation = GlzHubManager.activeHubWeatherLocation(prefs) ?: location
                prefs.edit().putString(PLAYLIST_URL, playlist).putString(EPG_URL, epg)
                    .putString(REQUEST_HEADERS, headers)
                    .putString(WEATHER_LOCATION, effectiveLocation)
                    .putString(GUEST_NAME, name)
                    .putString("custom_connection_label", connectionLabel)
                    .putString("custom_isp_name", ispName)
                    .putBoolean(CAPTIONS_ENABLED, captions)
                    .putString(CAPTION_LANGUAGE, language)
                    .putInt(OSD_TIMEOUT_SECONDS, osdTimeout)
                    .putInt(SCREENSAVER_TIMEOUT_MINUTES, screensaverTimeout)
                    .putBoolean(AUTO_UPDATE_CHECK, autoUpdate)
                    .putBoolean(WIFI_ONLY_UPDATES, wifiOnly)
                    .putBoolean(AUTO_START, autoStart)
                    .putBoolean(RESUME_LAST_CHANNEL, resumeLast)
                    .putString(START_DESTINATION, startDestination)
                    .putString(UPDATE_CHANNEL, updateChannel)
                    .putString(GlzHubManager.APP_LANGUAGE, chosenLang)
                    .apply()
                currentUpdateChannel = updateChannel
                onThemeMode(theme)
                if (chosenLang != appLanguage) {
                    appLanguage = chosenLang
                    onLanguageChanged(chosenLang)
                }
                captionsEnabled = captions
                captionLanguage = language
                osdTimeoutSeconds = osdTimeout
                screensaverTimeoutMinutes = screensaverTimeout
                weatherLocation = effectiveLocation
                guestName = name
                networkOverrideRevision++
                showSettings = false
                scope.launch { loadSources() }
            }
        )
        }
    }

    if (showSpeedTestDialog) {
        Box(Modifier.fillMaxSize().zIndex(10f)) {
        StreamSpeedTestDialog(
            client = client,
            targetUrl = speedTestTargetUrl,
            onResult = { lastSpeedTestResult = it },
            onDismiss = { showSpeedTestDialog = false }
        )
        }
    }

    if (showFirstRunSetup) {
        Box(Modifier.fillMaxSize().zIndex(10f)) {
        com.glztv.app.ui.screens.FirstRunSetupScreen(
            appLanguage = appLanguage,
            isAlreadyEnrolled = GlzHubManager.isEnrolled(prefs),
            onLanguageSelected = { lang ->
                appLanguage = lang
                onLanguageChanged(lang)
            },
            onBeginEnrollment = {
                withContext(Dispatchers.IO) {
                    GlzHubManager.beginEnrollment(prefs, client)
                }.also { code ->
                    hubStatus = "Pairing code: $code"
                }
            },
            onPollEnrollment = {
                withContext(Dispatchers.IO) {
                    runCatching { GlzHubManager.sync(prefs, client) }
                    GlzHubManager.isEnrolled(prefs)
                }.also { enrolled ->
                    if (enrolled) hubStatus = "Connected to GLZ Hub"
                }
            },
            onInitialSync = { progress -> syncEverythingNow(progress) },
            onComplete = {
                prefs.edit().putBoolean("first_run_completed", true).apply()
                showFirstRunSetup = false
            }
        )
        }
    }

    AnimatedVisibility(
        visible = showScreensaver,
        modifier = Modifier.zIndex(10f),
        enter = fadeIn(tween(400)),
        exit = fadeOut(tween(300))
    ) {
        val saverBackdropUrl = guestExperience.heroImageUrl?.trim()?.takeIf { it.isNotBlank() }
        val saverIsVideo = saverBackdropUrl != null &&
            Regex("\\.(mp4|webm|m3u8|mov)(\\?|$)", RegexOption.IGNORE_CASE).containsMatchIn(saverBackdropUrl)
        AmbientScreensaverScreen(
            weather = weather,
            guestName = guestName,
            radioPlaying = radioPlaying,
            radioStationName = currentRadioStation?.name,
            radioGenre = currentRadioStation?.genre,
            radioLogoUrl = currentRadioStation?.logoUrl,
            propertyImageUrl = if (!saverIsVideo) saverBackdropUrl else null,
            videoBackdrop = if (saverIsVideo && saverBackdropUrl != null) {
                {
                    val saverChannel = remember(saverBackdropUrl) {
                        Channel(
                            "screensaver-backdrop-video",
                            guestExperience.propertyName.ifBlank { "GlzTV" },
                            "Ambient",
                            "",
                            "",
                            saverBackdropUrl,
                            emptyMap()
                        )
                    }
                    VideoPlayer(
                        channel = saverChannel,
                        captionsEnabled = false,
                        captionLanguage = captionLanguage,
                        modifier = Modifier.fillMaxSize(),
                        muted = true,
                        createMediaSession = false,
                        keepScreenOn = true,
                        cropVideo = true,
                        useTextureView = true,
                        loop = true
                    )
                }
            } else null,
            onDismiss = {
                lastUserInteractionTime = System.currentTimeMillis()
                showScreensaver = false
            }
        )
    }

    AnimatedVisibility(
        visible = showSplash,
        modifier = Modifier.zIndex(10f),
        enter = fadeIn(tween(120)),
        exit = fadeOut(tween(380))
    ) {
        GlzSplashScreen(
            statusText = status.ifBlank { "Loading live channels & guide…" }
        )
    }

    if ((showUpdateModal || isForceUpdate) && availableUpdate != null) {
        val update = availableUpdate!!
        val channel = GithubUpdateManager.UpdateChannel.from(currentUpdateChannel)
        Box(Modifier.fillMaxSize().zIndex(10f)) {
        UpdateModalDialog(
            update = update,
            channel = channel,
            isForceUpdate = isForceUpdate,
            downloading = updateDownloading,
            downloadStatus = updateDownloadStatus,
            onUpdateNow = {
                if (!GithubUpdateManager.canInstall(context)) {
                    updateDownloadStatus =
                        "Allow GLZ TV to install unknown apps, then choose Update Now again."
                    GithubUpdateManager.requestInstallPermission(context)
                } else {
                    updateDownloading = true
                    updateDownloadStatus = if (updateReady) "Restarting to update…" else "Downloading update…"
                    scope.launch {
                        runCatching {
                            val apk = readyUpdateApk?.takeIf { updateReady && it.exists() }
                                ?: withContext(Dispatchers.IO) { GithubUpdateManager.download(context, client, update) }
                            readyUpdateApk = apk
                            readyUpdateVersion = update.version
                            updateDownloadStatus = "Installing · GLZ TV will restart…"
                            // Android 12+: no confirmation, the app restarts on the new version.
                            // Older Android shows the system install prompt.
                            withContext(Dispatchers.IO) { GithubUpdateManager.installUpdate(context, apk) }
                        }.onFailure {
                            updateDownloadStatus = "Update failed: ${it.message}"
                        }
                        updateDownloading = false
                    }
                }
            },
            onDismiss = {
                if (!isForceUpdate) {
                    showUpdateModal = false
                }
            },
            primaryLabel = if (updateReady) "Restart to update" else "Update Now"
        )
        }
    }

    AnimatedVisibility(
        visible = activeReminderAlert != null,
        enter = fadeIn(tween(220)) + slideInVertically(tween(220)) { -it / 2 },
        exit = fadeOut(tween(220)) + slideOutVertically(tween(220)) { -it / 2 },
        modifier = Modifier
            .align(Alignment.TopEnd)
            .zIndex(10f)
            .padding(top = 56.dp, end = 24.dp)
    ) {
        val alert = activeReminderAlert
        if (alert != null) {
            val matchedChannel = remember(alert.id, ordered) {
                ordered.firstOrNull { ch ->
                    GlzHubManager.canonicalChannelKey(ch.id) == alert.channelKey ||
                        GlzHubManager.canonicalChannelKey(ch.name) == alert.channelKey ||
                        (alert.channelNum.isNotBlank() && ch.number.equals(alert.channelNum, ignoreCase = true))
                }
            }
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = Color(0xF00D121B),
                border = BorderStroke(1.5.dp, DtvChrome.ElectricBlue),
                shadowElevation = 10.dp,
                modifier = Modifier.widthIn(min = 280.dp, max = 440.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = DtvChrome.Gold,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "STARTING NOW",
                            color = DtvChrome.ElectricBlueSoft,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.9.sp
                        )
                        Text(
                            text = "${alert.programTitle} on ${alert.channelTitle.ifBlank { alert.channelNum.ifBlank { "Live TV" } }}",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (matchedChannel != null) {
                        Surface(
                            onClick = {
                                activeReminderAlert = null
                                stopRadio()
                                selectedMovie = null
                                section = AppSection.Live
                                tuneChannel(matchedChannel)
                                playerActive = true
                            },
                            shape = RoundedCornerShape(4.dp),
                            color = DtvChrome.ElectricBlue
                        ) {
                            Text(
                                text = "Tune",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Surface(
                        onClick = { activeReminderAlert = null },
                        shape = RoundedCornerShape(4.dp),
                        color = Color.White.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "Dismiss",
                            color = DtvChrome.PrimaryText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
    }
    }
}


@Composable
private fun GuestYouSection(
    guestName: String,
    experience: GuestExperience,
    modifier: Modifier = Modifier
) {
    val services = buildList {
        experience.noticeTitle?.let {
            add(GuestService(it, experience.noticeBody, null))
        }
        experience.frontDesk?.let {
            add(GuestService("Support", it, null))
        }
        addAll(experience.services)
    }
    val listState = rememberLazyListState()

    BoxWithConstraints(
        modifier
            .background(
                Brush.radialGradient(
                    listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.08f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        val compact = maxWidth < 700.dp

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .focusGroup(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            // Header Row
            item {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            "You",
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Welcome back, ${normalizeViewerName(guestName)}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Subscriber Summary & Wi-Fi Access Cards
            item {
                if (compact) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        StaySummaryCard(guestName, experience, Modifier.fillMaxWidth())
                        WifiInformationCard(experience, Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        StaySummaryCard(guestName, experience, Modifier.weight(1f))
                        WifiInformationCard(experience, Modifier.weight(1f))
                    }
                }
            }

            // Info & Support
            if (services.isNotEmpty()) {
                item {
                    HubSectionTitle("INFO & SUPPORT", "Network details & helpful contacts")
                }
                items(services, key = { "${it.title}-${it.actionUrl}" }) { service ->
                    GuestServiceCard(service)
                }
            }
        }
    }
}

@Composable
private fun StaySummaryCard(
    guestName: String,
    experience: GuestExperience,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(26.dp)
    val primaryColor = MaterialTheme.colorScheme.primary

    Card(
        modifier = modifier
            .heightIn(min = 210.dp)
            .tvFocusableWithPhysics(
                shape = shape,
                focusedScale = 1.03f,
                glowColor = primaryColor,
                onFocusChange = { focused = it }
            ),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            primaryColor.copy(alpha = 0.18f),
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                        )
                    )
                )
        ) {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(22.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Home,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "SUBSCRIBER INFO",
                            color = primaryColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )
                    }
                    experience.roomNumber?.let { room ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = primaryColor.copy(alpha = 0.20f),
                        ) {
                            Text(
                                "UNIT $room",
                                color = primaryColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        experience.propertyName.ifBlank { "Main Screen" },
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        normalizeViewerName(guestName),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val stayPills = buildList {
                    experience.arrivalDate?.let { add("Start: $it") }
                    experience.departureDate?.let { add("End: $it") }
                    experience.checkoutTime?.let { add("Hours: $it") }
                }
                if (stayPills.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        stayPills.take(2).forEach { info ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color.White.copy(alpha = 0.08f),
                            ) {
                                Text(
                                    info,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color.White.copy(alpha = 0.90f),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WifiInformationCard(
    experience: GuestExperience,
    modifier: Modifier = Modifier
) {
    val wifiName = experience.wifiName.orEmpty()
    val wifiPass = experience.wifiInstructions.orEmpty()
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(26.dp)
    val secondaryColor = MaterialTheme.colorScheme.secondary

    Card(
        modifier = modifier
            .heightIn(min = 210.dp)
            .tvFocusableWithPhysics(
                shape = shape,
                focusedScale = 1.03f,
                glowColor = secondaryColor,
                onFocusChange = { focused = it }
            ),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        )
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(
                            secondaryColor.copy(alpha = 0.20f),
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                        )
                    )
                )
        ) {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                if (wifiName.isNotBlank()) {
                    WifiQrCode(wifiName, wifiPass, 130.dp)
                } else {
                    Box(
                        Modifier
                            .size(130.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.White.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Wifi,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.40f),
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
                Column(
                    Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Wifi,
                            contentDescription = null,
                            tint = secondaryColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "WI-FI ACCESS",
                            color = secondaryColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.sp
                        )
                    }
                    Text(
                        wifiName.ifBlank { "Wi-Fi Details Unavailable" },
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Black,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (wifiPass.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = secondaryColor.copy(alpha = 0.20f),
                        ) {
                            Row(
                                Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Pass: ",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = secondaryColor
                                )
                                Text(
                                    wifiPass,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    Text(
                        "Scan QR with phone camera to connect",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
private fun WifiQrCode(ssid: String, password: String?, size: androidx.compose.ui.unit.Dp) {
    val bitmap = remember(ssid, password) {
        val escape: (String) -> String = {
            it.replace("\\", "\\\\")
                .replace(";", "\\;")
                .replace(",", "\\,")
                .replace(":", "\\:")
        }
        val payload = "WIFI:T:WPA;S:${escape(ssid)};P:${escape(password.orEmpty())};;"
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 384, 384)
        val pixels = IntArray(matrix.width * matrix.height) { index ->
            val x = index % matrix.width
            val y = index / matrix.width
            if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        Bitmap.createBitmap(matrix.width, matrix.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, matrix.width, 0, 0, matrix.width, matrix.height)
        }
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color.White,
        shadowElevation = 8.dp,
        modifier = Modifier.size(size)
    ) {
        Image(
            bitmap.asImageBitmap(),
            contentDescription = "Wi-Fi QR code for $ssid",
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp)
        )
    }
}

@Composable
private fun GuestServiceCard(service: GuestService) {
    val context = LocalContext.current
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    val serviceIcon = when {
        service.title.contains("Support", ignoreCase = true) || service.title.contains("Front Desk", ignoreCase = true) -> Icons.Default.Person
        service.title.contains("Notice", ignoreCase = true) || service.title.contains("Thank", ignoreCase = true) -> Icons.Default.Home
        else -> Icons.Default.LiveTv
    }

    Card(
        onClick = {
            service.actionUrl?.let { url ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 74.dp)
            .tvFocusableWithPhysics(
                shape = shape,
                focusedScale = 1.04f,
                glowColor = MaterialTheme.colorScheme.primary,
                onFocusChange = { focused = it }
            ),
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = if (focused) MaterialTheme.colorScheme.surfaceVariant
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        ),
        elevation = CardDefaults.cardElevation(if (focused) 12.dp else 2.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (focused) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                    else Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            serviceIcon,
                            contentDescription = null,
                            tint = if (focused) MaterialTheme.colorScheme.primary else Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        service.title,
                        fontWeight = FontWeight.Black,
                        fontSize = 16.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    service.subtitle?.let {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            it,
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            if (service.actionUrl != null) {
                Icon(
                    Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = if (focused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun HubSectionTitle(title: String, subtitle: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary, letterSpacing = 0.5.sp)
        Spacer(Modifier.width(12.dp))
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
    }
}

private fun launchEntertainmentApp(context: Context, packageName: String, launchIntent: Intent?) {
    try {
        val resolvedIntent = launchIntent ?: LauncherAppsManager.findAppLaunchIntent(context, packageName)
        if (resolvedIntent != null) {
            context.startActivity(resolvedIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } else {
            context.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$packageName"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    } catch (_: ActivityNotFoundException) {
        runCatching {
            context.startActivity(
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=$packageName")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

private suspend fun handleManagedHubCommand(
    context: Context,
    prefs: SharedPreferences,
    client: OkHttpClient,
    command: GlzHubManager.HubCommand,
    onCheckUpdate: suspend () -> String = { "Update check completed" },
    onForceRefresh: suspend () -> Unit
) {
    when (command) {
        is GlzHubManager.ForceRefreshCommand -> {
            onForceRefresh()
            withContext(Dispatchers.IO) {
                runCatching {
                    GlzHubManager.completeCommand(
                        prefs, client, command.id, true, "EPG and M3U force refresh completed on TV"
                    )
                }
            }
        }
        is GlzHubManager.CheckUpdateCommand -> {
            val message = runCatching { onCheckUpdate() }
                .getOrElse { "Update check failed: ${it.message}" }
            withContext(Dispatchers.IO) {
                runCatching {
                    GlzHubManager.completeCommand(
                        prefs, client, command.id, !message.startsWith("Update check failed"), message
                    )
                }
            }
        }
        is GlzHubManager.AppCommand -> {
            val result = runCatching {
                if (command.sourceType == "repository") {
                    val url = requireNotNull(command.sourceUrl) { "Repository URL is missing" }
                    context.startActivity(
                        ManagedInstallActivity.intent(
                            context = context,
                            sourceUrl = url,
                            packageName = command.packageName,
                            commandId = command.id
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                } else {
                    val uri = Uri.parse("market://details?id=${command.packageName}")
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
            withContext(Dispatchers.IO) {
                runCatching {
                    GlzHubManager.completeCommand(
                        prefs, client, command.id, result.isSuccess,
                        if (result.isSuccess) "In-app installer opened on TV" else (result.exceptionOrNull()?.message ?: "Could not open installer")
                    )
                }
            }
        }
    }
}

private fun findAppLaunchIntent(context: Context, packageName: String): Intent? {
    val packageManager = context.packageManager
    return packageManager.getLeanbackLaunchIntentForPackage(packageName)
        ?: packageManager.getLaunchIntentForPackage(packageName)
        ?: Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            .setPackage(packageName)
            .takeIf { it.resolveActivity(packageManager) != null }
}

private fun ppvChannelPrefix(channel: Channel): String? {
    // Only collapse true Live Event / PPV channels — never regular linear networks (e.g., NBATV, NFL Network)
    if (!channel.isLiveEvent()) return null
    val group = channel.group.trim()
    val groupUpper = group.uppercase(Locale.ROOT)
    val leagueUpper = channel.eventLeague.trim().uppercase(Locale.ROOT)
    val nameUpper = channel.name.uppercase(Locale.ROOT)
    return when {
        groupUpper.contains("PPV") || groupUpper.contains("COMBAT") ||
            leagueUpper in setOf("UFC", "BOXING", "MMA", "WWE") ||
            nameUpper.contains("PPV") || nameUpper.contains("UFC") -> "PPV & COMBAT EVENTS"
        groupUpper.contains("MLB") || leagueUpper == "MLB" || nameUpper.contains("MLB") -> "MLB EVENTS"
        group.isNotBlank() && (groupUpper.contains("EVENT") || groupUpper.contains("LIVE")) -> groupUpper
        else -> "MAJOR SPORTS EVENTS"
    }
}

private fun ppvDrawerRows(
    channels: List<Channel>,
    collapsedPrefixes: Set<String>
): List<Pair<String?, Channel?>> = buildList {
    val emittedPrefixes = mutableSetOf<String>()
    channels.forEach { item ->
        val prefix = ppvChannelPrefix(item)
        if (prefix == null) {
            add(null to item)
        } else if (emittedPrefixes.add(prefix)) {
            add(prefix to null)
            if (prefix !in collapsedPrefixes) {
                channels.filter { ppvChannelPrefix(it) == prefix }.forEach { grouped ->
                    add(null to grouped)
                }
            }
        }
    }
}

private val DtvPanelBgGradient = Brush.verticalGradient(
    colorStops = arrayOf(
        0.00f to Color(0xF71C2026),
        0.30f to Color(0xF80F1216),
        1.00f to Color(0xFA060709)
    )
)
private val DtvPanelHeaderGradient = Brush.verticalGradient(
    colorStops = arrayOf(
        0.00f to Color(0xFA22262D),
        0.55f to Color(0xFA14171D),
        1.00f to Color(0xFA0E1014)
    )
)
private val DtvPanelBlue = Color(0xFF1990FF)
private val DtvPanelDivider = Color(0xFF2B3038)
private val DtvPanelRowDivider = Color(0xFF1F242B)
private val DtvPanelPrimaryText = Color(0xFFE0E4EA)
private val DtvPanelSecondaryText = Color(0xFF88909B)

@Composable
private fun DrawerSectionLabel(text: String) {
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DtvPanelDivider)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF15181E))
                .padding(horizontal = 20.dp, vertical = 7.dp)
        ) {
            Text(
                text,
                color = DtvPanelSecondaryText,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DtvPanelDivider)
        )
    }
}

@Composable
private fun GoogleTvDrawerActionRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .background(
                    when {
                        isFocused -> Color.Black
                        active -> DtvPanelBlue.copy(alpha = 0.14f)
                        else -> Color.Transparent
                    }
                )
                .onFocusChanged { isFocused = it.isFocused }
                .onKeyEvent { keyEvent ->
                    if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                        when (keyEvent.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                onClick()
                                return@onKeyEvent true
                            }
                        }
                    }
                    false
                }
                .clickable(
                    interactionSource = interactionSource,
                    indication = null,
                    onClick = onClick
                )
        ) {
            if (isFocused) {
                Box(
                    Modifier
                        .width(4.dp)
                        .matchParentSize()
                )
                Box(
                    Modifier
                        .width(4.dp)
                        .height(54.dp)
                        .align(Alignment.CenterStart)
                        .background(DtvPanelBlue)
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    icon,
                    contentDescription = title,
                    modifier = Modifier.size(20.dp),
                    tint = when {
                        isFocused -> DtvPanelBlue
                        active -> DtvPanelBlue
                        else -> DtvPanelSecondaryText
                    }
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        color = if (isFocused) Color.White else DtvPanelPrimaryText,
                        fontSize = 14.sp,
                        fontWeight = if (isFocused) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            fontSize = 12.sp,
                            color = if (isFocused) DtvPanelPrimaryText.copy(alpha = 0.72f) else DtvPanelSecondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (active) {
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Default.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = DtvPanelBlue
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(DtvPanelRowDivider)
        )
    }
}

@Composable
private fun TvOptionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .padding(vertical = 2.dp),
        shape = RoundedCornerShape(14.dp),
        color = when {
            isFocused -> Color(0xFFC4FF4D)
            selected -> Color(0xFF23405F)
            else -> Color.White.copy(alpha = 0.12f)
        },
        contentColor = when {
            isFocused -> Color.Black
            selected -> Color(0xFFC4FF4D)
            else -> Color.White
        },
        shadowElevation = if (isFocused) 8.dp else 0.dp
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            fontWeight = if (isFocused || selected) FontWeight.Black else FontWeight.SemiBold,
            fontSize = 14.sp
        )
    }
}

@Composable
private fun LiveMiniPlayerOverlay(
    channel: Channel,
    muted: Boolean,
    expandFocusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onClose: () -> Unit
) {
    val muteFocusRequester = remember { FocusRequester() }
    val closeFocusRequester = remember { FocusRequester() }
    var expandFocused by remember { mutableStateOf(false) }
    var muteFocused by remember { mutableStateOf(false) }
    var closeFocused by remember { mutableStateOf(false) }
    val anyFocused = expandFocused || muteFocused || closeFocused
    LaunchedEffect(anyFocused) { onFocusChanged(anyFocused) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(onExpand) {
                detectTapGestures(onTap = { onExpand() })
            }
    ) {
        // Subtle top gradient + LIVE badge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xB8050810), Color.Transparent)
                    )
                )
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xD9090D16))
                    .border(0.75.dp, DtvChrome.ElectricBlueSoft.copy(alpha = 0.50f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(DtvChrome.LiveRed)
                )
                Text(
                    text = "LIVE",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.7.sp
                )
            }
            if (channel.number.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xCC090D16))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = channel.number,
                        color = DtvChrome.ElectricBlueSoft,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Bottom overlay bar: Channel title + clear Expand / Mute / Close controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color(0xEE050810))
                    )
                )
                .padding(start = 8.dp, end = 6.dp, top = 14.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = channel.name,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        expandFocused -> "OK: Fullscreen · ▶ Mute / Close"
                        muteFocused -> if (muted) "OK: Unmute · ◀▶" else "OK: Mute · ◀▶"
                        closeFocused -> "OK: Stop Live · ▲ Back"
                        muted -> "Muted · ▲ LIVE pill / MENU"
                        else -> "▲ LIVE pill · MENU to control"
                    },
                    color = if (anyFocused) Color.White.copy(alpha = 0.92f) else DtvChrome.ElectricBlueSoft.copy(alpha = 0.90f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            PipActionIconButton(
                icon = Icons.Default.Fullscreen,
                contentDescription = "Expand to fullscreen",
                focused = expandFocused,
                modifier = Modifier
                    .focusRequester(expandFocusRequester)
                    .focusProperties {
                        right = muteFocusRequester
                        // Contained: focus leaves the PiP only via Up/Back
                        // (root key handler), never by geometric escape.
                        left = FocusRequester.Cancel
                        up = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                    },
                onFocusChanged = { expandFocused = it },
                onClick = onExpand
            )
            PipActionIconButton(
                icon = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = if (muted) "Unmute" else "Mute",
                focused = muteFocused,
                active = muted,
                modifier = Modifier
                    .focusRequester(muteFocusRequester)
                    .focusProperties {
                        left = expandFocusRequester
                        right = closeFocusRequester
                        up = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                    },
                onFocusChanged = { muteFocused = it },
                onClick = onToggleMute
            )
            PipActionIconButton(
                icon = Icons.Default.Close,
                contentDescription = "Close live mini-player",
                focused = closeFocused,
                modifier = Modifier
                    .focusRequester(closeFocusRequester)
                    .focusProperties {
                        left = muteFocusRequester
                        right = FocusRequester.Cancel
                        up = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                    },
                onFocusChanged = { closeFocused = it },
                onClick = onClose
            )
        }
    }
}

@Composable
private fun PipActionIconButton(
    icon: ImageVector,
    contentDescription: String,
    focused: Boolean,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    onFocusChanged: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(
                when {
                    focused -> DtvChrome.ElectricBlue
                    active -> Color(0xCC3B1D26)
                    else -> Color(0xCC111724)
                }
            )
            .border(
                width = if (focused) 2.dp else 0.75.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.28f),
                shape = CircleShape
            )
            .onFocusChanged { onFocusChanged(it.isFocused) }
            .onKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            onClick()
                            return@onKeyEvent true
                        }
                    }
                }
                false
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
private fun ImmersivePlayerScreen(
    channel: Channel,
    channels: List<Channel>,
    guide: EpgGuide,
    captionsEnabled: Boolean,
    captionLanguage: String,
    playbackControls: PlaybackControlState,
    trackPreferences: TrackPreferenceManager,
    liveReadyEvent: Pair<String, Long>? = null,
    isStreamUnavailable: Boolean = false,
    onClearStreamUnavailable: () -> Unit = {},
    onCaptionsChanged: (Boolean, String) -> Unit,
    osdTimeoutSeconds: Int = 8,
    entertainmentApps: List<EntertainmentApp>,
    recentChannels: List<Channel>,
    favorites: Set<String> = emptySet(),
    onToggleFavorite: ((String) -> Unit)? = null,
    speedTestResult: SpeedTestResult? = null,
    onRunSpeedTest: ((String) -> Unit)? = null,
    onPreviousChannel: () -> Unit,
    onAddToMultiView: (Channel) -> Unit,
    sleepTimerRemainingMinutes: Int? = null,
    onCycleSleepTimer: () -> Unit = {},
    sportsGames: List<SportsGame> = emptyList(),
    weather: WeatherInfo? = null,
    trafficIncidents: List<TrafficIncident> = emptyList(),
    headlines: List<com.glztv.app.model.NewsHeadline> = emptyList(),
    sportsTickerEnabled: Boolean = false,
    tickerOptions: TickerDisplayOptions = TickerDisplayOptions(),
    onToggleSportsTicker: () -> Unit = {},
    onStreamUnavailable: ((Channel) -> Unit)? = null,
    onStreamHealthy: ((Channel) -> Unit)? = null,
    openMultiViewTrigger: Int = 0,
    onCaptionBottomPaddingChanged: (Dp) -> Unit = {},
    onTune: (Channel) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }
    val client = remember { createPermissiveOkHttpClient() }
    val scope = rememberCoroutineScope()
    var drawer by remember { mutableStateOf(PlayerDrawer.None) }
    var showOsd by remember { mutableStateOf(false) }
    var selectingMultiViewChannel by remember { mutableStateOf(false) }
    var showDiagnostics by remember { mutableStateOf(false) }
    var collapsedPpvPrefixes by remember(channels.size) {
        mutableStateOf(
            channels.mapNotNull { ppvChannelPrefix(it) }.toSet() - setOfNotNull(ppvChannelPrefix(channel))
        )
    }
    val playerFocus = remember { FocusRequester() }
    val selectedChannelFocus = remember { FocusRequester() }
    val firstServiceFocus = remember { FocusRequester() }
    val firstAppDrawerFocus = remember { FocusRequester() }
    val firstRecentFocus = remember { FocusRequester() }
    val osdActionFocus = remember { FocusRequester() }
    val drawerRows = remember(channels, collapsedPpvPrefixes) {
        ppvDrawerRows(channels, collapsedPpvPrefixes)
    }
    val selectedDrawerIndex = drawerRows.indexOfFirst { it.second?.id == channel.id }.coerceAtLeast(0)
    val channelListState = rememberLazyListState(
        initialFirstVisibleItemIndex = (selectedDrawerIndex - 2).coerceAtLeast(0)
    )
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val currentProgramme = remember(channel.id, guide, now) {
        guide.nowProgrammeForChannel(channel, now)
    }
    val nextProgramme = remember(channel.id, guide, currentProgramme, now) {
        guide.nextProgrammeForChannel(channel, currentProgramme?.endMillis ?: now)
    }

    LaunchedEffect(showOsd, drawer) {
        if (showOsd || drawer != PlayerDrawer.None) {
            now = System.currentTimeMillis()
            while (true) {
                delay(1_000L)
                now = System.currentTimeMillis()
            }
        } else {
            while (true) {
                delay(10_000L)
                now = System.currentTimeMillis()
            }
        }
    }
    var osdRevision by remember { mutableStateOf(0) }
    // 1.52.1.60: the OSD opens as the banner only; OK reveals the option cells.
    var osdOptionsVisible by remember { mutableStateOf(false) }
    LaunchedEffect(showOsd, osdRevision, channel.id, osdTimeoutSeconds) {
        if (showOsd) {
            delay(osdTimeoutSeconds * 1_000L)
            showOsd = false
        }
    }
    LaunchedEffect(showOsd) {
        if (!showOsd) {
            osdOptionsVisible = false
            runCatching { playerFocus.requestFocus() }
        }
    }
    LaunchedEffect(osdOptionsVisible) {
        if (osdOptionsVisible) {
            delay(80)
            runCatching { osdActionFocus.requestFocus() }
        }
    }
    // Mini EPG (UP/DOWN or CH+/CH-): a channel surfer showing previous / selected / next with the next 2 hours.
    var miniEpgIndex by remember { mutableStateOf<Int?>(null) }
    var miniEpgRevision by remember { mutableStateOf(0) }
    val surfCountdown = remember { androidx.compose.animation.core.Animatable(1f) }
    val computedCaptionBottomPadding = when {
        drawer != PlayerDrawer.None -> 0.dp
        showOsd && sportsTickerEnabled -> 184.dp
        showOsd -> 140.dp
        miniEpgIndex != null -> 210.dp
        sportsTickerEnabled -> 52.dp
        else -> 0.dp
    }
    LaunchedEffect(computedCaptionBottomPadding) {
        onCaptionBottomPaddingChanged(computedCaptionBottomPadding)
    }
    DisposableEffect(Unit) {
        onDispose { onCaptionBottomPaddingChanged(0.dp) }
    }
    LaunchedEffect(openMultiViewTrigger) {
        if (openMultiViewTrigger > 0) {
            showOsd = false
            now = System.currentTimeMillis()
            selectingMultiViewChannel = true
            drawer = PlayerDrawer.Channels
        }
    }
    var streamUnavailableBanner by remember(channel.id, isStreamUnavailable) {
        mutableStateOf(isStreamUnavailable)
    }
    LaunchedEffect(liveReadyEvent) {
        val ready = liveReadyEvent ?: return@LaunchedEffect
        if (ready.first == channel.id) {
            now = System.currentTimeMillis()
            streamUnavailableBanner = false
            showOsd = true
        }
    }
    var nyePreviewSec by remember { mutableStateOf<Int?>(null) }
    var nyeNowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000L)
            nyeNowMillis = System.currentTimeMillis()
        }
    }
    LaunchedEffect(nyePreviewSec) {
        val current = nyePreviewSec ?: return@LaunchedEffect
        delay(1_000L)
        nyePreviewSec = if (current >= 15) null else current + 1
    }
    val nyeCountdown = remember(nyeNowMillis, nyePreviewSec) {
        com.glztv.app.ui.components.computeNewYearCountdown(
            nowMillis = nyeNowMillis,
            previewElapsedSec = nyePreviewSec
        )
    }
    var digitBuffer by remember { mutableStateOf("") }
    var digitRevision by remember { mutableStateOf(0) }
    val matchedDigitChannel = remember(digitBuffer, channels) {
        if (digitBuffer.isEmpty()) null
        else {
            val targetNum = digitBuffer.toIntOrNull()
            channels.firstOrNull { ch ->
                val raw = ch.number.trim()
                raw == digitBuffer || (targetNum != null && raw.toIntOrNull() == targetNum)
            }
        }
    }

    fun isSameChannel(a: Channel, b: Channel): Boolean =
        a === b || (a.id == b.id && a.number == b.number && a.streamUrl == b.streamUrl)

    fun currentChannelIndex(): Int {
        if (channels.isEmpty()) return 0
        val exactRef = channels.indexOfFirst { it === channel }
        if (exactRef >= 0) return exactRef
        val exactMatch = channels.indexOfFirst {
            it.id == channel.id && it.number == channel.number && it.streamUrl == channel.streamUrl
        }
        if (exactMatch >= 0) return exactMatch
        return channels.indexOfFirst { it.id == channel.id }.coerceAtLeast(0)
    }

    LaunchedEffect(channel.id, channel.number, channel.streamUrl) {
        // The ready callback below turns this on at the exact point playback starts.
        showOsd = false
        miniEpgIndex = null
        digitBuffer = ""
        streamUnavailableBanner = false
    }
    LaunchedEffect(showOsd, drawer) {
        if (showOsd || drawer != PlayerDrawer.None) {
            miniEpgIndex = null
            digitBuffer = ""
        }
    }
    // Mini EPG surfs like the Channel Surfer: dwelling 9.0s on a channel tunes to it automatically.
    LaunchedEffect(miniEpgIndex, miniEpgRevision) {
        val idx = miniEpgIndex ?: return@LaunchedEffect
        val target = channels.getOrNull(idx) ?: return@LaunchedEffect
        surfCountdown.snapTo(1f)
        surfCountdown.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 9_000, easing = androidx.compose.animation.core.LinearEasing)
        )
        miniEpgIndex = null
        if (!isSameChannel(target, channel)) {
            onTune(target)
        }
    }
    // Direct 0-9 channel number entry auto-tune after 1.6s
    LaunchedEffect(digitBuffer, digitRevision) {
        if (digitBuffer.isEmpty()) return@LaunchedEffect
        delay(1_600L)
        val target = matchedDigitChannel
        digitBuffer = ""
        if (target != null && !isSameChannel(target, channel)) {
            onTune(target)
        }
    }

    fun openMiniEpg() {
        if (channels.isEmpty()) return
        digitBuffer = ""
        now = System.currentTimeMillis()
        miniEpgIndex = currentChannelIndex()
        miniEpgRevision++
    }

    fun stepMiniEpg(direction: Int) {
        val current = miniEpgIndex ?: return
        if (channels.isEmpty()) return
        miniEpgIndex = ((current + direction) % channels.size + channels.size) % channels.size
        now = System.currentTimeMillis()
        miniEpgRevision++
    }

    fun digitFromKeyCode(keyCode: Int): Int? = when (keyCode) {
        in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> keyCode - KeyEvent.KEYCODE_0
        in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> keyCode - KeyEvent.KEYCODE_NUMPAD_0
        else -> null
    }

    BackHandler {
        if (digitBuffer.isNotEmpty()) {
            digitBuffer = ""
        } else if (miniEpgIndex != null) {
            miniEpgIndex = null
        } else if (drawer != PlayerDrawer.None) {
            drawer = PlayerDrawer.None
        } else if (showOsd) {
            showOsd = false
            playerFocus.requestFocus()
        } else {
            onExit()
        }
    }
    // Focus moves into a drawer as soon as it opens — no animation delay.
    // Waiting out the slide-in left focus on the player, so quick D-pad
    // presses leaked through to channel surf / OSD behind the flyout.
    LaunchedEffect(channel.id, drawer) {
        when (drawer) {
            PlayerDrawer.None -> playerFocus.requestFocus()
            PlayerDrawer.Channels -> {
                val expandedPrefixes = ppvChannelPrefix(channel)?.let { prefix ->
                    collapsedPpvPrefixes - prefix
                } ?: collapsedPpvPrefixes
                collapsedPpvPrefixes = expandedPrefixes
                val focusIndex = ppvDrawerRows(channels, expandedPrefixes)
                    .indexOfFirst { it.second?.id == channel.id }
                    .coerceAtLeast(0)
                runCatching { channelListState.scrollToItem((focusIndex - 2).coerceAtLeast(0)) }
                runCatching { selectedChannelFocus.requestFocus() }
            }
            PlayerDrawer.Services -> {
                // One frame for the drawer content to attach, then focus.
                withFrameNanos { }
                runCatching { firstServiceFocus.requestFocus() }
            }
            PlayerDrawer.Apps -> {
                withFrameNanos { }
                runCatching { firstAppDrawerFocus.requestFocus() }
            }
            PlayerDrawer.Recent -> {
                withFrameNanos { }
                runCatching { firstRecentFocus.requestFocus() }
            }
            // MiniGuide focuses its active channel itself.
            PlayerDrawer.MiniGuide -> Unit
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .focusRequester(playerFocus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                val keyCode = event.nativeKeyEvent.keyCode

                if (keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_BUTTON_B) {
                    if (digitBuffer.isNotEmpty()) {
                        digitBuffer = ""
                        return@onPreviewKeyEvent true
                    } else if (miniEpgIndex != null) {
                        miniEpgIndex = null
                        return@onPreviewKeyEvent true
                    } else if (drawer != PlayerDrawer.None) {
                        drawer = PlayerDrawer.None
                        playerFocus.requestFocus()
                        return@onPreviewKeyEvent true
                    } else if (showOsd) {
                        showOsd = false
                        playerFocus.requestFocus()
                        return@onPreviewKeyEvent true
                    } else if (keyCode == KeyEvent.KEYCODE_BUTTON_B) {
                        onExit()
                        return@onPreviewKeyEvent true
                    }
                }

                // Mini EPG open: UP/DOWN browse, OK tunes; anything else closes it and works as usual.
                val miniIdx = miniEpgIndex
                if (miniIdx != null && drawer == PlayerDrawer.None && !showOsd) {
                    when (keyCode) {
                        // D-pad follows the on-screen stack (previous above, next below);
                        // CH+/CH- keep their usual meaning (higher / lower channel).
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_CHANNEL_DOWN,
                        KeyEvent.KEYCODE_BUTTON_L1 -> { stepMiniEpg(-1); return@onPreviewKeyEvent true }
                        KeyEvent.KEYCODE_DPAD_DOWN,
                        KeyEvent.KEYCODE_CHANNEL_UP,
                        KeyEvent.KEYCODE_BUTTON_R1 -> { stepMiniEpg(1); return@onPreviewKeyEvent true }
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER,
                        KeyEvent.KEYCODE_BUTTON_A -> {
                            val target = channels.getOrNull(miniIdx)
                            miniEpgIndex = null
                            if (target != null && !isSameChannel(target, channel)) onTune(target)
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT -> {
                            miniEpgIndex = null
                            return@onPreviewKeyEvent true
                        }
                        else -> miniEpgIndex = null
                    }
                }

                // Direct 0-9 channel number entry & instant Last Channel flip when no drawer is open
                if (drawer == PlayerDrawer.None) {
                    if (keyCode == KeyEvent.KEYCODE_LAST_CHANNEL) {
                        digitBuffer = ""
                        showOsd = false
                        onPreviousChannel()
                        return@onPreviewKeyEvent true
                    }
                    val digit = digitFromKeyCode(keyCode)
                    if (digit != null) {
                        if (digit == 0 && digitBuffer.isEmpty()) {
                            // Pressing 0 alone instantly flips to the previous channel
                            showOsd = false
                            onPreviousChannel()
                        } else if (digitBuffer.length < 4) {
                            showOsd = false
                            digitBuffer += digit.toString()
                            digitRevision++
                        }
                        return@onPreviewKeyEvent true
                    }
                }

                // When OSD is shown and no drawer is active, allow D-pad to navigate OSD buttons!
                if (showOsd && drawer == PlayerDrawer.None) {
                    osdRevision++
                    when (keyCode) {
                        // Banner only: OK reveals the option cells; other D-pad keys just keep it up.
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER,
                        KeyEvent.KEYCODE_BUTTON_A -> if (!osdOptionsVisible) {
                            osdOptionsVisible = true
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_DPAD_DOWN -> if (!osdOptionsVisible) {
                            return@onPreviewKeyEvent true
                        }
                        // Back hides the cells first, then the OSD.
                        KeyEvent.KEYCODE_BACK,
                        KeyEvent.KEYCODE_BUTTON_B -> {
                            if (osdOptionsVisible) {
                                osdOptionsVisible = false
                                playerFocus.requestFocus()
                            } else {
                                showOsd = false
                                playerFocus.requestFocus()
                            }
                            return@onPreviewKeyEvent true
                        }
                        // With the cells up, Up belongs to them (it moves into the More row).
                        KeyEvent.KEYCODE_DPAD_UP -> {
                            if (osdOptionsVisible) return@onPreviewKeyEvent false
                            showOsd = false
                            playerFocus.requestFocus()
                            return@onPreviewKeyEvent true
                        }
                    }
                    when (keyCode) {
                        KeyEvent.KEYCODE_CHANNEL_UP,
                        KeyEvent.KEYCODE_BUTTON_R1 -> {
                            showOsd = false
                            playerFocus.requestFocus()
                            openMiniEpg()
                            stepMiniEpg(1)
                            return@onPreviewKeyEvent true
                        }
                        KeyEvent.KEYCODE_CHANNEL_DOWN,
                        KeyEvent.KEYCODE_BUTTON_L1 -> {
                            showOsd = false
                            playerFocus.requestFocus()
                            openMiniEpg()
                            stepMiniEpg(-1)
                            return@onPreviewKeyEvent true
                        }
                        // Allow D-Pad navigation and click into OSD action buttons:
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER,
                        KeyEvent.KEYCODE_BUTTON_A,
                        KeyEvent.KEYCODE_DPAD_DOWN -> {
                            return@onPreviewKeyEvent false
                        }
                        else -> {
                            return@onPreviewKeyEvent false
                        }
                    }
                }

                when (keyCode) {
                    // repeatCount guard: holding the key that closed a drawer
                    // must not immediately reopen one on key repeat.
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        if (drawer == PlayerDrawer.None && event.nativeKeyEvent.repeatCount == 0) {
                            now = System.currentTimeMillis()
                            digitBuffer = ""
                            showOsd = false
                            drawer = PlayerDrawer.Channels
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        if (drawer == PlayerDrawer.None && event.nativeKeyEvent.repeatCount == 0) {
                            now = System.currentTimeMillis()
                            digitBuffer = ""
                            showOsd = false
                            drawer = PlayerDrawer.Services
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER,
                    KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_BUTTON_A -> {
                        if (drawer == PlayerDrawer.None) {
                            if (digitBuffer.isNotEmpty()) {
                                val target = matchedDigitChannel
                                digitBuffer = ""
                                if (target != null && !isSameChannel(target, channel)) onTune(target)
                            } else {
                                now = System.currentTimeMillis()
                                showOsd = true
                            }
                            true
                        } else false
                    }
                    // UP / DOWN open the Mini EPG on the current channel (it replaces the old surfer bar).
                    KeyEvent.KEYCODE_DPAD_UP,
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        if (drawer == PlayerDrawer.None && event.nativeKeyEvent.repeatCount == 0) {
                            openMiniEpg()
                            true
                        } else drawer == PlayerDrawer.None
                    }
                    // CH+ / CH- open it already one channel up / down.
                    KeyEvent.KEYCODE_CHANNEL_UP,
                    KeyEvent.KEYCODE_BUTTON_R1 -> {
                        if (drawer == PlayerDrawer.None) {
                            openMiniEpg()
                            stepMiniEpg(1)
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_CHANNEL_DOWN,
                    KeyEvent.KEYCODE_BUTTON_L1 -> {
                        if (drawer == PlayerDrawer.None) {
                            openMiniEpg()
                            stepMiniEpg(-1)
                            true
                        } else false
                    }
                    // Some full remotes / gamepads have MENU / START / Y — send it to Stream Options.
                    KeyEvent.KEYCODE_MENU,
                    KeyEvent.KEYCODE_BUTTON_START,
                    KeyEvent.KEYCODE_BUTTON_Y -> {
                        if (drawer == PlayerDrawer.None && event.nativeKeyEvent.repeatCount == 0) {
                            now = System.currentTimeMillis()
                            digitBuffer = ""
                            showOsd = false
                            drawer = PlayerDrawer.Services
                            true
                        } else false
                    }
                    else -> false
                }
            }
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(drawer, showOsd) {
                    detectTapGestures(onTap = {
                        if (drawer != PlayerDrawer.None) {
                            drawer = PlayerDrawer.None
                        } else {
                            now = System.currentTimeMillis()
                            showOsd = !showOsd
                        }
                    })
                }
        )

        // Mini EPG (UP/DOWN or CH+/CH-): previous / selected / next channel, now + next 2 hours
        AnimatedVisibility(
            visible = drawer == PlayerDrawer.None && !showOsd && miniEpgIndex != null,
            // 1.52.2.20: flat, full-width, docked above the ticker when ticker is enabled.
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (sportsTickerEnabled) 44.dp else 0.dp),
            enter = fadeIn(animationSpec = tween(150)) + slideInVertically(animationSpec = tween(150)) { it / 2 },
            exit = fadeOut(animationSpec = tween(200)) + slideOutVertically(animationSpec = tween(200)) { it / 2 }
        ) {
            val idx = miniEpgIndex
            if (idx != null && channels.isNotEmpty()) {
                val size = channels.size
                val selectedCh = channels[idx.coerceIn(0, size - 1)]
                com.glztv.app.ui.components.DtvMiniEpgBar(
                    previous = if (size > 1) channels[(idx - 1 + size) % size] else null,
                    selected = selectedCh,
                    next = if (size > 2) channels[(idx + 1) % size] else null,
                    tunedChannel = channel,
                    guide = guide,
                    nowMillis = now,
                    countdownProgress = surfCountdown.value
                )
            }
        }

        // New Year's Eve Top-Right Broadcast Corner Bug (final 15 min on Dec 31, 2 min Jan 1 celebration, or 15s Stream Options preview)
        val showNyeCornerBug = (nyeCountdown is com.glztv.app.ui.components.NewYearCountdownState.Final15Min ||
            nyeCountdown is com.glztv.app.ui.components.NewYearCountdownState.Celebration) &&
            !showOsd && drawer == PlayerDrawer.None && digitBuffer.isEmpty()
        AnimatedVisibility(
            visible = showNyeCornerBug,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 24.dp, end = 32.dp),
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(350))
        ) {
            com.glztv.app.ui.components.NewYearCornerBroadcastBug(state = nyeCountdown)
        }

        // Smart Stream Unavailable Quick-Recovery Banner with 1-click Next Working Channel
        AnimatedVisibility(
            visible = streamUnavailableBanner && drawer == PlayerDrawer.None && !showOsd && miniEpgIndex == null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (sportsTickerEnabled) 52.dp else 24.dp),
            enter = fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 }
        ) {
            val nextWorking = remember(channel.id, channels) {
                if (channels.size <= 1) null
                else {
                    val curIdx = currentChannelIndex()
                    channels[(curIdx + 1) % channels.size]
                }
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xF00B1018))
                    .border(1.5.dp, Color(0xFFFF4D4D).copy(alpha = 0.85f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Column {
                    Text(
                        text = "STREAM UNAVAILABLE",
                        color = Color(0xFFFF6B6B),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 0.8.sp
                    )
                    Text(
                        text = "${channel.name} is temporarily offline and auto-recovering in the background",
                        color = DtvChrome.SecondaryText,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (nextWorking != null) {
                    Button(
                        onClick = {
                            streamUnavailableBanner = false
                            onClearStreamUnavailable()
                            onTune(nextWorking)
                        },
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = DtvChrome.ElectricBlue,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "Next Channel (${nextWorking.number.ifBlank { nextWorking.name }})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        // Direct 0-9 Channel Number Entry HUD (top-right)
        AnimatedVisibility(
            visible = drawer == PlayerDrawer.None && digitBuffer.isNotEmpty(),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 24.dp, end = 36.dp),
            enter = fadeIn(animationSpec = tween(120)),
            exit = fadeOut(animationSpec = tween(180))
        ) {
            DtvChannelNumberHud(
                digits = digitBuffer,
                matchedChannel = matchedDigitChannel,
                guide = guide
            )
        }

        AnimatedVisibility(
            visible = drawer == PlayerDrawer.MiniGuide,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(animationSpec = tween(180)) + slideInVertically(animationSpec = tween(180)) { it },
            exit = fadeOut(animationSpec = tween(200)) + slideOutVertically(animationSpec = tween(200)) { it }
        ) {
            Box(
                Modifier.drawerFocusContainment(null, KeyEvent.KEYCODE_DPAD_DOWN) {
                    drawer = PlayerDrawer.None
                }
            ) {
                GoogleTvMiniGuide(
                    currentChannel = channel,
                    channels = channels,
                    guide = guide,
                    now = now,
                    favorites = favorites,
                    onTune = { newCh ->
                        drawer = PlayerDrawer.None
                        onTune(newCh)
                    },
                    onDismiss = { drawer = PlayerDrawer.None }
                )
            }
        }

        // Smooth Bottom App Drawer (triggered from OSD "Apps" button)
        AnimatedVisibility(
            visible = drawer == PlayerDrawer.Apps,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(animationSpec = tween(220)) + slideInVertically(animationSpec = tween(220)) { it },
            exit = fadeOut(animationSpec = tween(200)) + slideOutVertically(animationSpec = tween(200)) { it }
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xF5151A22), Color(0xFA090C11))
                        )
                    )
                    .drawerFocusContainment(firstAppDrawerFocus, KeyEvent.KEYCODE_DPAD_DOWN) {
                        drawer = PlayerDrawer.None
                    }
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(DtvChrome.ElectricBlue)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "ENTERTAINMENT APPS",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "OK TO LAUNCH  ·  BACK TO CLOSE",
                        color = DtvChrome.MutedText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp
                    )
                }
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp),
                    contentPadding = PaddingValues(horizontal = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(entertainmentApps, key = { _, app -> "bottom-app-${app.packageName}" }) { index, app ->
                        val launchIntent = remember(app.packageName) {
                            findAppLaunchIntent(context, app.packageName)
                        }
                        val bannerBitmap = remember(app.packageName) {
                            val pm = context.packageManager
                            (runCatching { pm.getApplicationBanner(app.packageName) }.getOrNull()
                                ?: runCatching { pm.getApplicationIcon(app.packageName) }.getOrNull())
                                ?.let { drawable ->
                                    runCatching {
                                        val w = drawable.intrinsicWidth.coerceIn(128, 320)
                                        val h = drawable.intrinsicHeight.coerceIn(128, 180)
                                        val bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                                        val canvas = android.graphics.Canvas(bmp)
                                        drawable.setBounds(0, 0, w, h)
                                        drawable.draw(canvas)
                                        bmp.asImageBitmap()
                                    }.getOrNull()
                                }
                        }
                        var isFocused by remember(app.packageName) { mutableStateOf(false) }
                        val appInteraction = remember(app.packageName) { MutableInteractionSource() }
                        val openApp = {
                            drawer = PlayerDrawer.None
                            GlzHubManager.reportLaunchedApp(prefs, app.name, app.packageName)
                            scope.launch(Dispatchers.IO) {
                                GlzHubManager.heartbeat(prefs, client)
                            }
                            launchEntertainmentApp(context, app.packageName, launchIntent)
                        }
                        Box(
                            modifier = Modifier
                                .then(if (index == 0) Modifier.focusRequester(firstAppDrawerFocus) else Modifier)
                                .width(164.dp)
                                .height(92.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            app.accent.copy(alpha = 0.92f),
                                            app.accent.copy(alpha = 0.50f),
                                            Color(0xFF0E131D)
                                        )
                                    )
                                )
                                .border(
                                    width = if (isFocused) 2.5.dp else 1.dp,
                                    color = if (isFocused) DtvChrome.ElectricBlue else DtvChrome.Divider,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .onFocusChanged { isFocused = it.isFocused }
                                .onKeyEvent { keyEvent ->
                                    if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                        when (keyEvent.nativeKeyEvent.keyCode) {
                                            KeyEvent.KEYCODE_DPAD_CENTER,
                                            KeyEvent.KEYCODE_ENTER,
                                            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                                openApp()
                                                return@onKeyEvent true
                                            }
                                            KeyEvent.KEYCODE_DPAD_UP -> {
                                                drawer = PlayerDrawer.None
                                                playerFocus.requestFocus()
                                                return@onKeyEvent true
                                            }
                                        }
                                    }
                                    false
                                }
                                .clickable(interactionSource = appInteraction, indication = null, onClick = openApp)
                        ) {
                            if (bannerBitmap != null) {
                                Image(
                                    bitmap = bannerBitmap,
                                    contentDescription = app.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = app.name.uppercase(Locale.getDefault()),
                                    color = Color.White,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Black,
                                    letterSpacing = 0.8.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(horizontal = 10.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .background(
                                        Brush.verticalGradient(
                                            listOf(Color.Transparent, Color(0xCC06090F), Color(0xEE06090F))
                                        )
                                    )
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = app.name,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = if (isFocused) FontWeight.Bold else FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = drawer == PlayerDrawer.Channels,
            enter = panelEnter(fromLeft = true),
            exit = panelExit(fromLeft = true),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            val drawerWidth = if (maxWidth < 520.dp) maxWidth * .88f else 430.dp
            Box(
                Modifier
                    .width(drawerWidth)
                    .fillMaxHeight()
                    .background(DtvPanelBgGradient)
                    .drawerFocusContainment(selectedChannelFocus, KeyEvent.KEYCODE_DPAD_RIGHT) {
                        drawer = PlayerDrawer.None
                    }
            ) {
                // Crisp DirecTV 1dp vertical border on the right inner edge
                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .align(Alignment.CenterEnd)
                        .background(DtvPanelDivider)
                )

                Column(Modifier.fillMaxSize()) {
                    // DirecTV Glossy Dark Channel Header Bar
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(DtvPanelHeaderGradient)
                            .padding(horizontal = 20.dp, vertical = 16.dp)
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            GoogleTvChannelLogo(
                                channel = channel,
                                size = 44.dp,
                                guide = guide,
                                shape = RoundedCornerShape(6.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        channel.number.ifBlank { "LIVE" },
                                        color = DtvPanelPrimaryText,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    if (channel.id in favorites) {
                                        Spacer(Modifier.width(8.dp))
                                        Icon(
                                            Icons.Default.Star,
                                            contentDescription = "Favorite",
                                            tint = GoogleTvTokens.StarGold,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                                Text(
                                    channel.name,
                                    color = DtvPanelSecondaryText,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                androidx.compose.foundation.Image(
                                    painter = androidx.compose.ui.res.painterResource(id = R.drawable.glztv_logo_bug),
                                    contentDescription = "GlzTV",
                                    contentScale = ContentScale.Fit,
                                    alpha = 0.78f,
                                    modifier = Modifier.height(14.dp)
                                )
                                Text(
                                    text = com.glztv.app.ui.theme.formatDtvCompactTime(now),
                                    color = DtvPanelPrimaryText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        Text(
                            currentProgramme?.title ?: "Live Broadcast",
                            color = DtvPanelPrimaryText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier
                                .fillMaxWidth()
                                .basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    initialDelayMillis = 1200,
                                    velocity = 34.dp
                                )
                        )
                        currentProgramme?.let { prog ->
                            val start = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(prog.startMillis))
                            val end = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(prog.endMillis))
                            val progProgress = ((now - prog.startMillis).toFloat() / (prog.endMillis - prog.startMillis).coerceAtLeast(1L)).coerceIn(0f, 1f)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "$start - $end",
                                color = DtvPanelSecondaryText,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.height(6.dp))
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(Color.White.copy(alpha = 0.14f))
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(progProgress)
                                        .fillMaxHeight()
                                        .background(DtvPanelBlue)
                                )
                            }
                        }
                    }

                    // Section Strip
                    DrawerSectionLabel(
                        if (selectingMultiViewChannel) "SELECT SECOND CHANNEL FOR MULTI-VIEW"
                        else "CHANNELS (${channels.size})"
                    )

                    // DirecTV-Style Dense Hairline-Separated Channels List
                    LazyColumn(
                        Modifier.fillMaxSize(),
                        state = channelListState,
                        contentPadding = PaddingValues(bottom = 20.dp)
                    ) {
                        itemsIndexed(
                            drawerRows,
                            key = { index, row -> row.second?.let { "ch-drawer-$index-${it.id}" } ?: "ppv-drawer-${row.first}" }
                        ) { _, row ->
                            val prefix = row.first
                            val item = row.second
                            if (item == null && prefix != null) {
                                val groupedCount = channels.count { ppvChannelPrefix(it) == prefix }
                                val collapsed = prefix in collapsedPpvPrefixes
                                var headerFocused by remember(prefix) { mutableStateOf(false) }
                                val headerInteraction = remember(prefix) { MutableInteractionSource() }
                                val label = prefix
                                val toggleGroup = {
                                    collapsedPpvPrefixes = if (collapsed) {
                                        collapsedPpvPrefixes - prefix
                                    } else {
                                        collapsedPpvPrefixes + prefix
                                    }
                                }
                                Column(Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (headerFocused) Color.Black else Color(0xFF14181F))
                                            .onFocusChanged { headerFocused = it.isFocused }
                                            .onKeyEvent { keyEvent ->
                                                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                                    when (keyEvent.nativeKeyEvent.keyCode) {
                                                        KeyEvent.KEYCODE_DPAD_CENTER,
                                                        KeyEvent.KEYCODE_ENTER,
                                                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                                            toggleGroup()
                                                            return@onKeyEvent true
                                                        }
                                                    }
                                                }
                                                false
                                            }
                                            .clickable(
                                                interactionSource = headerInteraction,
                                                indication = null,
                                                onClick = toggleGroup
                                            )
                                    ) {
                                        if (headerFocused) {
                                            Box(
                                                Modifier
                                                    .width(4.dp)
                                                    .height(46.dp)
                                                    .align(Alignment.CenterStart)
                                                    .background(DtvPanelBlue)
                                            )
                                        }
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 20.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                prefix,
                                                color = DtvPanelBlue,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.width(34.dp)
                                            )
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    label,
                                                    color = if (headerFocused) Color.White else DtvPanelPrimaryText,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    letterSpacing = 0.5.sp
                                                )
                                                Text(
                                                    "$groupedCount channel${if (groupedCount == 1) "" else "s"}",
                                                    fontSize = 11.sp,
                                                    color = DtvPanelSecondaryText
                                                )
                                            }
                                            Icon(
                                                if (collapsed) Icons.Default.ChevronRight else Icons.Default.KeyboardArrowDown,
                                                contentDescription = if (collapsed) "Expand channel $prefix" else "Collapse channel $prefix",
                                                tint = if (headerFocused) Color.White else DtvPanelSecondaryText,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(DtvPanelDivider))
                                }
                            } else if (item != null) {
                                val isTuned = item.id == channel.id
                                var isFocused by remember(item.id) { mutableStateOf(false) }
                                val rowInteraction = remember(item.id) { MutableInteractionSource() }
                                val itemProgramme = remember(item.id, guide, now) {
                                    guide.nowProgrammeForChannel(item, now)
                                }
                                val selectItem = {
                                    if (selectingMultiViewChannel) {
                                        onAddToMultiView(item)
                                        selectingMultiViewChannel = false
                                    } else {
                                        onTune(item)
                                    }
                                    drawer = PlayerDrawer.None
                                }

                                Column(Modifier.fillMaxWidth()) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .then(if (isTuned) Modifier.focusRequester(selectedChannelFocus) else Modifier)
                                            .background(
                                                when {
                                                    isFocused -> Color.Black
                                                    isTuned -> DtvPanelBlue.copy(alpha = 0.16f)
                                                    else -> Color.Transparent
                                                }
                                            )
                                            .onFocusChanged { isFocused = it.isFocused }
                                            .onKeyEvent { keyEvent ->
                                                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                                    when (keyEvent.nativeKeyEvent.keyCode) {
                                                        KeyEvent.KEYCODE_DPAD_CENTER,
                                                        KeyEvent.KEYCODE_ENTER,
                                                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                                            selectItem()
                                                            return@onKeyEvent true
                                                        }
                                                    }
                                                }
                                                false
                                            }
                                            .clickable(
                                                interactionSource = rowInteraction,
                                                indication = null,
                                                onClick = selectItem
                                            )
                                    ) {
                                        if (isFocused) {
                                            Box(
                                                Modifier
                                                    .width(4.dp)
                                                    .height(54.dp)
                                                    .align(Alignment.CenterStart)
                                                    .background(DtvPanelBlue)
                                            )
                                        }
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 18.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                item.number.ifBlank { "—" },
                                                color = when {
                                                    isFocused -> Color.White
                                                    isTuned -> DtvPanelBlue
                                                    else -> DtvPanelSecondaryText
                                                },
                                                fontSize = 14.sp,
                                                fontWeight = if (isFocused || isTuned) FontWeight.SemiBold else FontWeight.Medium,
                                                maxLines = 1,
                                                modifier = Modifier.width(42.dp)
                                            )
                                            GoogleTvChannelLogo(
                                                channel = item,
                                                size = 34.dp,
                                                guide = guide,
                                                shape = RoundedCornerShape(4.dp)
                                            )
                                            Spacer(Modifier.width(12.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    item.name,
                                                    color = if (isFocused) Color.White else DtvPanelPrimaryText,
                                                    fontSize = 14.sp,
                                                    fontWeight = if (isFocused || isTuned) FontWeight.SemiBold else FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    itemProgramme?.title ?: "Live Programming",
                                                    fontSize = 12.sp,
                                                    color = if (isFocused) DtvPanelPrimaryText.copy(alpha = 0.72f) else DtvPanelSecondaryText,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (isTuned) {
                                                Spacer(Modifier.width(8.dp))
                                                Box(
                                                    Modifier
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(DtvPanelBlue)
                                                )
                                            } else if (item.id in favorites) {
                                                Spacer(Modifier.width(8.dp))
                                                Icon(
                                                    Icons.Default.Star,
                                                    contentDescription = null,
                                                    tint = GoogleTvTokens.StarGold,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                    Box(Modifier.fillMaxWidth().height(1.dp).background(DtvPanelRowDivider))
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = drawer == PlayerDrawer.Services,
            enter = panelEnter(fromLeft = false),
            exit = panelExit(fromLeft = false),
            modifier = Modifier.align(Alignment.CenterEnd)
        ) {
            val drawerWidth = if (maxWidth < 520.dp) maxWidth * .92f else 420.dp
            Box(
                Modifier
                    .width(drawerWidth)
                    .fillMaxHeight()
                    .background(DtvPanelBgGradient)
                    .drawerFocusContainment(firstServiceFocus, KeyEvent.KEYCODE_DPAD_LEFT) {
                        drawer = PlayerDrawer.None
                    }
            ) {
                // Crisp DirecTV 1dp vertical border on the left inner edge
                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .align(Alignment.CenterStart)
                        .background(DtvPanelDivider)
                )

                Column(Modifier.fillMaxSize()) {
                    // DirecTV Glossy Dark Header Bar
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .background(DtvPanelHeaderGradient)
                            .padding(horizontal = 20.dp, vertical = 18.dp)
                    ) {
                        Text(
                            "AUDIO / VIDEO & OPTIONS",
                            color = DtvPanelBlue,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Stream Options",
                            color = DtvPanelPrimaryText,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Normal
                        )
                        Text(
                            "${channel.number.ifBlank { "LIVE" }}  ${channel.name}",
                            color = DtvPanelSecondaryText,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    LazyColumn(
                        Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 24.dp)
                    ) {
                        // --- PLAYBACK CONTROLS ---
                        item { DrawerSectionLabel("PLAYBACK CONTROLS") }
                        item {
                            Column {
                                GoogleTvDrawerActionRow(
                                    title = "Previous Channel",
                                    subtitle = "Return to last watched channel",
                                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                                    onClick = { onPreviousChannel(); drawer = PlayerDrawer.None },
                                    modifier = Modifier.fillMaxWidth().focusRequester(firstServiceFocus)
                                )
                                GoogleTvDrawerActionRow(
                                    title = "Recent Channels",
                                    subtitle = "Browse channel history",
                                    icon = Icons.Default.History,
                                    onClick = { now = System.currentTimeMillis(); drawer = PlayerDrawer.Recent },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                GoogleTvDrawerActionRow(
                                    title = "Add to Multi-View",
                                    subtitle = "Split-screen dual playback",
                                    icon = Icons.Default.Dashboard,
                                    onClick = { now = System.currentTimeMillis(); selectingMultiViewChannel = true; drawer = PlayerDrawer.Channels },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                GoogleTvDrawerActionRow(
                                    title = if (showDiagnostics) "Hide Stream Diagnostics" else "Stream Diagnostics",
                                    subtitle = if (showDiagnostics) "Diagnostics overlay visible" else "View live bitrate, codecs & dropped frames",
                                    icon = Icons.Default.Info,
                                    active = showDiagnostics,
                                    onClick = { showDiagnostics = !showDiagnostics },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                GoogleTvDrawerActionRow(
                                    title = if (sportsTickerEnabled) "Hide Live Sports Ticker" else "Live Sports Ticker",
                                    subtitle = if (sportsTickerEnabled) "Bottom scoreboard ticker active" else "Show scrolling live scores on player",
                                    icon = Icons.Default.SportsBasketball,
                                    active = sportsTickerEnabled,
                                    onClick = { onToggleSportsTicker() },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                GoogleTvDrawerActionRow(
                                    title = if (nyePreviewSec != null) "Stop NYE Preview" else "Preview NYE Countdown",
                                    subtitle = if (nyePreviewSec != null) "15-second New Year's Eve demo running" else "Preview the 15s midnight countdown & celebration",
                                    icon = Icons.Default.Star,
                                    active = nyePreviewSec != null,
                                    onClick = {
                                        if (nyePreviewSec != null) {
                                            nyePreviewSec = null
                                        } else {
                                            nyePreviewSec = 0
                                            drawer = PlayerDrawer.None
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }

                        if (playbackControls.audioTracks.isNotEmpty()) {
                            item { DrawerSectionLabel("AUDIO TRACKS") }
                            item {
                                Column {
                                    playbackControls.audioTracks.forEach { track ->
                                        GoogleTvDrawerActionRow(
                                            title = track.label,
                                            subtitle = if (track.selected) "Currently selected" else "Select audio feed",
                                            icon = Icons.AutoMirrored.Filled.VolumeUp,
                                            active = track.selected,
                                            onClick = { playbackControls.chooseAudio(track.id) },
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                            }
                        }

                        item { DrawerSectionLabel("SUBTITLES / CC") }
                        item {
                            Column {
                                GoogleTvDrawerActionRow(
                                    title = "Off",
                                    subtitle = if (!captionsEnabled) "Captions disabled" else "Turn off captions",
                                    icon = Icons.Default.ClosedCaption,
                                    active = !captionsEnabled,
                                    onClick = { playbackControls.chooseSubtitle(null) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                playbackControls.subtitleTracks.forEach { track ->
                                    val isSelected = track.selected && captionsEnabled
                                    GoogleTvDrawerActionRow(
                                        title = track.label,
                                        subtitle = if (isSelected) "Active captions" else "Select subtitle language",
                                        icon = Icons.Default.ClosedCaption,
                                        active = isSelected,
                                        onClick = { playbackControls.chooseSubtitle(track.id) },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showDiagnostics && drawer == PlayerDrawer.Services) {
            PlaybackDiagnosticsPanel(
                diagnostics = playbackControls.diagnostics,
                speedTestResult = speedTestResult,
                onRunSpeedTest = onRunSpeedTest?.let { action -> { action(channel.streamUrl) } },
                modifier = Modifier.align(Alignment.TopStart).padding(30.dp)
            )
        }

        if (drawer == PlayerDrawer.Recent) {
            Surface(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(horizontal = 48.dp, vertical = 30.dp)
                    .drawerFocusContainment(firstRecentFocus, KeyEvent.KEYCODE_DPAD_DOWN) {
                        drawer = PlayerDrawer.None
                    },
                color = GoogleTvTokens.SurfaceCardTranslucent,
                contentColor = Color.White,
                shape = RoundedCornerShape(24.dp),
                border = androidx.compose.foundation.BorderStroke(0.5.dp, Color.White.copy(alpha = 0.08f)),
                shadowElevation = 0.dp
            ) {
                Column(Modifier.padding(22.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = GoogleTvTokens.BlueAccent.copy(alpha = 0.20f)
                        ) {
                            Text(
                                "HISTORY",
                                Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Black,
                                color = GoogleTvTokens.BlueAccent
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "RECENT CHANNELS",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 0.5.sp
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(recentChannels, key = { index, recent -> "recent-${recent.id}-$index" }) { index, recent ->
                            val programme = guide.forChannel(recent)
                                .firstOrNull { it.startMillis <= now && it.endMillis > now }
                            var isFocused by remember(recent.id) { mutableStateOf(false) }
                            Surface(
                                onClick = {
                                    onTune(recent)
                                    drawer = PlayerDrawer.None
                                },
                                modifier = Modifier
                                    .then(
                                        if (index == 0) Modifier.focusRequester(firstRecentFocus)
                                        else Modifier
                                    )
                                    .googleTvFocusable(
                                        shape = RoundedCornerShape(14.dp),
                                        focusedScale = 1.04f,
                                        onFocusChange = { isFocused = it }
                                    ),
                                shape = RoundedCornerShape(14.dp),
                                color = if (isFocused) Color.White else Color.White.copy(alpha = 0.08f),
                                contentColor = if (isFocused) Color.Black else Color.White
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    GoogleTvChannelLogo(recent, 32.dp, guide, shape = RoundedCornerShape(6.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.width(150.dp)) {
                                        Text(
                                            recent.name,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Text(
                                            programme?.title ?: "Live Broadcast",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontSize = 11.sp,
                                            color = if (isFocused) Color.Black.copy(alpha = 0.70f) else GoogleTvTokens.TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ── Bluebird Unified Bottom Broadcast Deck: [OSD Channel Banner + 8-Tab Strip] → [44 dp Ticker] ──
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
        ) {
            AnimatedVisibility(
                visible = drawer == PlayerDrawer.None && showOsd,
                enter = fadeIn(animationSpec = tween(180)) + slideInVertically(animationSpec = tween(180)) { it / 2 },
                exit = fadeOut(animationSpec = tween(260)) + slideOutVertically(animationSpec = tween(260)) { it / 2 }
            ) {
                GoogleTvPlayerOsd(
                    channel = channel,
                    currentProgramme = currentProgramme,
                    nextProgramme = nextProgramme,
                    guide = guide,
                    now = now,
                    isFavorite = channel.id in favorites,
                    captionsEnabled = captionsEnabled,
                    captionLanguage = captionLanguage,
                    diagnostics = playbackControls.diagnostics,
                    firstButtonFocusRequester = osdActionFocus,
                    showOptions = osdOptionsVisible,
                    onToggleFavorite = { onToggleFavorite?.invoke(channel.id) },
                    onToggleCaptions = {
                        val newEnabled = !captionsEnabled
                        onCaptionsChanged(newEnabled, captionLanguage)
                    },
                    onOpenAudioSelector = {
                        showOsd = false
                        drawer = PlayerDrawer.Services
                    },
                    onOpenApps = {
                        showOsd = false
                        drawer = PlayerDrawer.Apps
                    },
                    onOpenGuide = {
                        showOsd = false
                        onExit()
                    },
                    onOpenChannels = {
                        showOsd = false
                        selectingMultiViewChannel = false
                        drawer = PlayerDrawer.Channels
                    },
                    onOpenMultiView = {
                        showOsd = false
                        now = System.currentTimeMillis()
                        selectingMultiViewChannel = true
                        drawer = PlayerDrawer.Channels
                    },
                    sleepTimerRemainingMinutes = sleepTimerRemainingMinutes,
                    onCycleSleepTimer = {
                        osdRevision++
                        onCycleSleepTimer()
                    },
                    nyeCountdown = nyeCountdown,
                    onInteraction = {
                        osdRevision++
                    }
                )
            }

            // Optional ESPN BottomLine-style Live Sports Score Ticker (stays visible even when MiniGuide is open)
            AnimatedVisibility(
                visible = sportsTickerEnabled &&
                    drawer == PlayerDrawer.None,
                enter = fadeIn(animationSpec = tween(180)) + slideInVertically(animationSpec = tween(180)) { it },
                exit = fadeOut(animationSpec = tween(180)) + slideOutVertically(animationSpec = tween(180)) { it }
            ) {
                DtvSportsTickerBar(
                    games = sportsGames,
                    weather = weather,
                    trafficIncidents = trafficIncidents,
                    headlines = headlines,
                    options = tickerOptions
                )
            }
        }
    }
}

/** Min position advance (ms) over a 1 s tick that counts as "still playing". */
private const val PLAYBACK_PROGRESS_EPSILON_MS = 250L
/** Continuous stall (ms) before rolling over to the next source. */
private const val PLAYBACK_STALL_LIMIT_MS = 12_000L
/** Delay (ms) before re-probing when the last source is also dead. */
private const val DEAD_SOURCE_REPROBE_MS = 30_000L

@Composable
private fun SportsBarKioskScreen(
    channels: List<Channel>,
    prefs: SharedPreferences,
    client: OkHttpClient,
    captionLanguage: String,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var selectedChannelId by remember {
        mutableStateOf(prefs.getString(SPORTS_BAR_KIOSK_CHANNEL_ID, null))
    }
    var stations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var selectedStationCode by remember {
        mutableStateOf(prefs.getString(SPORTS_BAR_KIOSK_RADIO_CODE, null))
    }
    var chooser by remember { mutableStateOf<String?>(null) }
    var radioStatus by remember { mutableStateOf("Loading GLZ Radio…") }
    val channel = channels.firstOrNull { it.id == selectedChannelId } ?: channels.firstOrNull()
    val station = stations.firstOrNull { it.code == selectedStationCode } ?: stations.firstOrNull()
    val radioFactory = remember {
        DefaultHttpDataSource.Factory().setUserAgent("GLZ-TV-SportsBar/${BuildConfig.VERSION_NAME}")
    }
    val radioPlayer = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(radioFactory))
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .setUsage(C.USAGE_MEDIA).build(),
                    true
                )
                setHandleAudioBecomingNoisy(true)
                setWakeMode(C.WAKE_MODE_LOCAL)
            }
    }
    val chooserFocusRequester = remember { FocusRequester() }

    BackHandler(enabled = chooser == null) { onExit() }

    LaunchedEffect(Unit) {
        runCatching { withContext(Dispatchers.IO) { RadioCatalogManager.load(prefs, client) } }
            .onSuccess {
                stations = it.stations
                radioStatus = if (it.fromCache) "Saved GLZ Radio stations" else "GLZ Radio live"
            }
            .onFailure { radioStatus = "GLZ Radio is temporarily unavailable" }
    }
    LaunchedEffect(channels, selectedChannelId) {
        channel?.let {
            if (it.id != selectedChannelId) selectedChannelId = it.id
            prefs.edit().putString(SPORTS_BAR_KIOSK_CHANNEL_ID, it.id).apply()
            GlzHubManager.reportActivity(prefs, "sports_bar", it.name)
        }
    }
    LaunchedEffect(station?.code, station?.streamUrl) {
        val activeStation = station ?: return@LaunchedEffect
        if (activeStation.code != selectedStationCode) selectedStationCode = activeStation.code
        prefs.edit().putString(SPORTS_BAR_KIOSK_RADIO_CODE, activeStation.code).apply()
        radioPlayer.stop()
        radioFactory.setDefaultRequestProperties(activeStation.requestHeaders)
        radioPlayer.setMediaItem(
            MediaItem.Builder().setUri(activeStation.streamUrl)
                .setMediaMetadata(
                    MediaMetadata.Builder().setTitle(activeStation.name)
                        .setArtist(activeStation.genre).build()
                ).build()
        )
        radioPlayer.prepare()
        radioPlayer.play()
    }
    LaunchedEffect(chooser) {
        if (chooser != null) {
            chooserFocusRequester.requestFocus()
        }
    }
    DisposableEffect(radioPlayer) {
        onDispose {
            radioPlayer.release()
            GlzHubManager.reportActivity(prefs, "idle")
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_MENU -> { chooser = "channel"; true }
                    else -> false
                }
            }
    ) {
        channel?.let {
            VideoPlayer(
                channel = it,
                captionsEnabled = false,
                captionLanguage = captionLanguage,
                modifier = Modifier.fillMaxSize(),
                muted = true,
                createMediaSession = false,
                cropVideo = true
            )
        } ?: Surface(Modifier.align(Alignment.Center), color = Color.Black.copy(alpha = .72f)) {
            Text("No TV channels are available", Modifier.padding(24.dp), color = Color.White)
        }

        Surface(
            modifier = Modifier.align(Alignment.TopStart).padding(22.dp),
            color = Color.Black.copy(alpha = .68f),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) {
                Text("SPORTS BAR", color = Color(0xFFC4FF4D), fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp)
                Text("TV is muted · GLZ Radio is playing", color = Color.White.copy(alpha = .88f),
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(24.dp).focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TvOptionButton(
                "TV: ${channel?.name ?: "Choose channel"}",
                onClick = { if (chooser == null) chooser = "channel" }
            )
            TvOptionButton(
                "RADIO: ${station?.name ?: radioStatus}",
                onClick = { if (chooser == null) chooser = "radio" }
            )
            TvOptionButton("Exit", onClick = { if (chooser == null) onExit() })
        }

        chooser?.let { type ->
            BackHandler { chooser = null }
            Surface(
                modifier = Modifier.align(Alignment.Center).fillMaxWidth(.82f).fillMaxHeight(.78f),
                color = Color(0xF20B1114), contentColor = Color.White,
                shape = RoundedCornerShape(24.dp), tonalElevation = 18.dp
            ) {
                Column(Modifier.fillMaxSize().padding(22.dp)) {
                    Text(
                        if (type == "channel") "Choose background channel" else "Choose GLZ Radio station",
                        fontSize = 24.sp, fontWeight = FontWeight.Black
                    )
                    Text("Changes stay on this TV", color = Color.White.copy(alpha = .65f),
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (type == "channel") {
                            itemsIndexed(
                                channels,
                                key = { index, item -> "${item.id.ifBlank { "chan" }}_$index" }
                            ) { index, item ->
                                TvOptionButton(
                                    "${item.number.takeIf { it.isNotBlank() }?.plus(" · ").orEmpty()}${item.name}",
                                    onClick = { selectedChannelId = item.id; chooser = null },
                                    selected = item.id == channel?.id,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (index == 0) Modifier.focusRequester(chooserFocusRequester) else Modifier)
                                )
                            }
                        } else {
                            itemsIndexed(
                                stations,
                                key = { index, item -> "${item.code.ifBlank { "stat" }}_$index" }
                            ) { index, item ->
                                TvOptionButton(
                                    item.name,
                                    onClick = { selectedStationCode = item.code; chooser = null },
                                    selected = item.code == station?.code,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (index == 0) Modifier.focusRequester(chooserFocusRequester) else Modifier)
                                )
                            }
                        }
                    }
                    TvOptionButton("Close", onClick = { chooser = null }, modifier = Modifier.align(Alignment.End))
                }
            }
        }
    }
}

@Composable
private fun MoviePlaybackScreen(
    movie: Movie,
    captionsEnabled: Boolean,
    captionLanguage: String,
    prefs: SharedPreferences,
    openSubtitlesRepository: OpenSubtitlesRepository,
    initialResumePositionSec: Int = 0,
    onVodProgressUpdate: ((movieId: String, positionSec: Int, durationSec: Int, title: String, posterUrl: String) -> Unit)? = null,
    onCaptionsChanged: (Boolean, String) -> Unit = { _, _ -> },
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var localCaptionsEnabled by remember { mutableStateOf(captionsEnabled) }
    var currentCaptionLanguage by remember { mutableStateOf(captionLanguage.ifBlank { "es" }) }
    var activeSubtitles by remember(movie.id) { mutableStateOf(movie.subtitles) }
    var subtitleStatus by remember { mutableStateOf<String?>(null) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var autoSearched by remember(movie.id) { mutableStateOf(false) }
    var showOsd by remember(movie.id) { mutableStateOf(true) }
    var osdInteractionTick by remember(movie.id) { mutableStateOf(0) }

    // Auto-hide movie OSD after 4.5s of inactivity during playback
    LaunchedEffect(showOsd, osdInteractionTick, showSubtitleDialog) {
        if (showOsd && !showSubtitleDialog) {
            delay(4500L)
            showOsd = false
        }
    }

    // Load cached subtitles on mount
    LaunchedEffect(movie.id) {
        val cached = openSubtitlesRepository.getAllCachedSubtitles(context, movie.id)
        if (cached.isNotEmpty()) {
            activeSubtitles = (movie.subtitles + cached).distinctBy { "${it.language}_${it.uri}" }
        }
    }

    // Auto-search OpenSubtitles if captions enabled and not already cached for current language
    LaunchedEffect(movie.id, localCaptionsEnabled, currentCaptionLanguage) {
        if (!localCaptionsEnabled || autoSearched) return@LaunchedEffect
        val hasSubForLang = activeSubtitles.any { it.language.equals(currentCaptionLanguage, ignoreCase = true) }
        if (!hasSubForLang) {
            autoSearched = true
            subtitleStatus = "Searching subtitles (${currentCaptionLanguage.uppercase()})…"
            val results = openSubtitlesRepository.search(movie.title, movie.releaseYear, currentCaptionLanguage)
            if (results.isNotEmpty()) {
                val best = results.first()
                subtitleStatus = "Downloading subtitles…"
                val downloaded = openSubtitlesRepository.downloadSubtitle(context, movie.id, best)
                if (downloaded != null) {
                    val track = SubtitleTrack(
                        id = "os_${best.fileId}",
                        language = best.language.lowercase(),
                        label = best.label,
                        uri = Uri.fromFile(downloaded).toString()
                    )
                    activeSubtitles = (activeSubtitles + track).distinctBy { "${it.language}_${it.uri}" }
                    subtitleStatus = "Subtitles applied (${best.language.uppercase()})"
                    delay(3000)
                    subtitleStatus = null
                } else {
                    subtitleStatus = "Could not download subtitles"
                    delay(3000)
                    subtitleStatus = null
                }
            } else {
                subtitleStatus = "No subtitles found on OpenSubtitles"
                delay(3000)
                subtitleStatus = null
            }
        }
    }

    BackHandler(onBack = {
        when {
            showSubtitleDialog -> showSubtitleDialog = false
            showOsd -> showOsd = false
            else -> onExit()
        }
    })

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN,
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_MENU,
                        KeyEvent.KEYCODE_INFO,
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        KeyEvent.KEYCODE_MEDIA_PLAY,
                        KeyEvent.KEYCODE_MEDIA_PAUSE,
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
                        KeyEvent.KEYCODE_MEDIA_REWIND -> {
                            showOsd = true
                            osdInteractionTick++
                        }
                    }
                }
                false
            }
    ) {
        VideoPlayer(
            channel = movie.asChannel(),
            captionsEnabled = localCaptionsEnabled,
            captionLanguage = currentCaptionLanguage,
            extraSubtitles = activeSubtitles,
            showControls = true,
            initialResumePositionSec = initialResumePositionSec,
            onVodProgressUpdate = onVodProgressUpdate,
            modifier = Modifier.fillMaxSize()
        )
        AnimatedVisibility(
            visible = showOsd,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .82f), Color.Transparent)))
                    .padding(28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(movie.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    val details = listOfNotNull(
                        movie.releaseYear?.toString(),
                        movie.runtimeMinutes?.let { "$it min" },
                        movie.genres.takeIf { it.isNotEmpty() }?.joinToString(", ")
                    ).joinToString(" · ")
                    if (details.isNotBlank()) {
                        Text(details, color = Color.White.copy(alpha = .75f), fontSize = 13.sp)
                    }
                }

                // Quick Actions: CC Toggle & Subtitles Menu
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = {
                            osdInteractionTick++
                            val newEnabled = !localCaptionsEnabled
                            localCaptionsEnabled = newEnabled
                            onCaptionsChanged(newEnabled, currentCaptionLanguage)
                        },
                        shape = RoundedCornerShape(4.dp),
                        color = if (localCaptionsEnabled) DtvChrome.ElectricBlue else Color.Black.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, if (localCaptionsEnabled) DtvChrome.ElectricBlue else DtvChrome.Divider),
                        modifier = Modifier.googleTvFocusable(shape = RoundedCornerShape(4.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.ClosedCaption,
                                contentDescription = "Toggle CC",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (localCaptionsEnabled) "CC: ${currentCaptionLanguage.uppercase()}" else "CC: OFF",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Surface(
                        onClick = {
                            osdInteractionTick++
                            showSubtitleDialog = true
                        },
                        shape = RoundedCornerShape(4.dp),
                        color = Color.Black.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, DtvChrome.Divider),
                        modifier = Modifier.googleTvFocusable(shape = RoundedCornerShape(4.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = "Search Subtitles",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Subtitles",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        if (subtitleStatus != null) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color.Black.copy(alpha = 0.78f),
                border = BorderStroke(1.dp, DtvChrome.ElectricBlue.copy(alpha = 0.65f)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 36.dp)
            ) {
                Text(
                    text = subtitleStatus!!,
                    color = DtvChrome.ElectricBlueSoft,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        if (showSubtitleDialog) {
            MovieSubtitleDialog(
                movie = movie,
                captionsEnabled = localCaptionsEnabled,
                captionLanguage = currentCaptionLanguage,
                activeSubtitles = activeSubtitles,
                openSubtitlesRepository = openSubtitlesRepository,
                onToggleCaptions = { enabled ->
                    localCaptionsEnabled = enabled
                    onCaptionsChanged(enabled, currentCaptionLanguage)
                },
                onSelectLanguage = { lang ->
                    currentCaptionLanguage = lang
                    onCaptionsChanged(localCaptionsEnabled, lang)
                },
                onApplySubtitleTrack = { track ->
                    localCaptionsEnabled = true
                    currentCaptionLanguage = track.language
                    activeSubtitles = (activeSubtitles + track).distinctBy { "${it.language}_${it.uri}" }
                    onCaptionsChanged(true, track.language)
                },
                onDismiss = { showSubtitleDialog = false }
            )
        }
    }
}

@Composable
private fun VideoPlayer(
    channel: Channel,
    captionsEnabled: Boolean,
    captionLanguage: String,
    modifier: Modifier = Modifier,
    muted: Boolean = false,
    createMediaSession: Boolean = true,
    keepScreenOn: Boolean = true,
    cropVideo: Boolean = false,
    showControls: Boolean = false,
    useTextureView: Boolean = false,
    loop: Boolean = false,
    controlState: PlaybackControlState? = null,
    preferredAudioLanguage: String? = null,
    extraSubtitles: List<SubtitleTrack> = emptyList(),
    initialResumePositionSec: Int = 0,
    captionBottomPadding: Dp = 0.dp,
    onVodProgressUpdate: ((movieId: String, positionSec: Int, durationSec: Int, title: String, posterUrl: String) -> Unit)? = null,
    onAudioLanguageChanged: (String?) -> Unit = {},
    onSubtitleChanged: (Boolean, String?) -> Unit = { _, _ -> },
    onPlaybackError: (PlaybackErrorCategory) -> Unit = {},
    onPlaybackReady: (String) -> Unit = {},
    onStreamUnavailable: (Channel) -> Unit = {}
) {
    val context = LocalContext.current
    val isVodMovie = channel.id.startsWith("movie:")
    val vodMovieId = remember(channel.id) {
        if (isVodMovie) channel.id.removePrefix("movie:") else ""
    }
    val latestVodPosSec = remember(channel.id) { AtomicLong(0L) }
    val latestVodDurSec = remember(channel.id) { AtomicLong(0L) }
    val latestVodCallback by rememberUpdatedState(onVodProgressUpdate)
    var resumeSeekApplied by remember(channel.id) { mutableStateOf(false) }
    val httpFactory = remember(isVodMovie) {
        DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(if (isVodMovie) 15_000 else 10_000)
            .setReadTimeoutMs(if (isVodMovie) 30_000 else 12_000)
    }
    val player = remember(isVodMovie) {
        val loadControl = androidx.media3.exoplayer.DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                if (isVodMovie) 15_000 else 6_000,
                if (isVodMovie) 50_000 else 20_000,
                if (isVodMovie) 2_500 else 1_200,
                if (isVodMovie) 5_000 else 2_500
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
        val renderersFactory = DefaultRenderersFactory(context)
            .setEnableDecoderFallback(true)
            .forceEnableMediaCodecAsynchronousQueueing()
        ExoPlayer.Builder(context, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(httpFactory))
            .build()
    }
    var activeVideoDecoder by remember(channel.id) { mutableStateOf<String?>(null) }
    DisposableEffect(player, channel.id) {
        val analyticsListener = object : androidx.media3.exoplayer.analytics.AnalyticsListener {
            override fun onVideoDecoderInitialized(
                eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                decoderName: String,
                initializedTimestampMs: Long,
                initializationDurationMs: Long
            ) {
                activeVideoDecoder = decoderName
            }
        }
        player.addAnalyticsListener(analyticsListener)
        onDispose { player.removeAnalyticsListener(analyticsListener) }
    }
    LaunchedEffect(player, loop) {
        player.repeatMode = if (loop) Player.REPEAT_MODE_ALL else Player.REPEAT_MODE_OFF
    }
    val mediaSession = remember(createMediaSession, channel.id, player) {
        if (createMediaSession) {
            runCatching {
                MediaSession.Builder(context, player)
                    .setId("glz_tv_${channel.id}_${System.identityHashCode(player)}")
                    .build()
            }.getOrNull()
        } else null
    }
    var retryAttempt by remember(channel.id) { mutableStateOf(0) }
    var sourceIndex by remember(channel.id) { mutableStateOf(0) }
    var playbackMessage by remember(channel.id) { mutableStateOf<String?>("Connecting…") }
    var lastPlaybackError by remember(channel.id) { mutableStateOf<PlaybackErrorCategory?>(null) }
    // Primary URL plus any GLZ Hub-provisioned fallbacks for this channel, in priority order.
    val streamUrls = remember(channel.id, channel.streamUrl) {
        val overrides = PreferencesRepository.parseChannelFallbacks(
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(CHANNEL_FALLBACKS, "").orEmpty()
        )
        val backups = overrides[channel.number.trim()] ?: overrides[channel.id] ?: emptyList()
        (listOf(channel.streamUrl) + backups).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }
    val activeUrl = streamUrls.getOrElse(sourceIndex) { channel.streamUrl }
    // Advance to the next configured fallback URL. Returns false when none is left.
    val switchToNextSource = switch@{
        if (sourceIndex >= streamUrls.lastIndex) return@switch false
        sourceIndex += 1
        retryAttempt = 0
        playbackMessage = "Switching to backup source…"
        true
    }
    DisposableEffect(player, channel.id, streamUrls) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val category = PlaybackErrorCategorizer.categorize(error)
                lastPlaybackError = category
                onPlaybackError(category)
                if (retryAttempt < 3) {
                    retryAttempt += 1
                    playbackMessage = if (retryAttempt >= 2) "Trying compatibility mode…"
                    else "Retrying stream…"
                } else if (!switchToNextSource()) {
                    playbackMessage = "Stream unavailable"
                    onStreamUnavailable(channel)
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    playbackMessage = null
                } else if (playbackState == Player.STATE_BUFFERING && retryAttempt == 0) {
                    playbackMessage = "Connecting…"
                } else if (playbackState == Player.STATE_ENDED) {
                    if (isVodMovie && vodMovieId.isNotBlank()) {
                        val durSec = (player.duration.takeIf { it > 0L && it != C.TIME_UNSET }?.div(1000L)
                            ?: latestVodDurSec.get()).toInt()
                        if (durSec >= 60) {
                            latestVodPosSec.set(durSec.toLong())
                            latestVodCallback?.invoke(vodMovieId, durSec, durSec, channel.name, channel.logoUrl)
                        }
                    } else if (!switchToNextSource()) {
                        playbackMessage = "Stream unavailable"
                        onStreamUnavailable(channel)
                    }
                }
            }

            override fun onRenderedFirstFrame() {
                PlaybackPerformance.firstFrameRendered(channel.id)
                onPlaybackReady(channel.id)
            }

            override fun onTracksChanged(tracks: Tracks) {
                val audioSelections = mutableMapOf<String, Pair<Tracks.Group, Int>>()
                val subtitleSelections = mutableMapOf<String, Pair<Tracks.Group, Int>>()
                val audio = mutableListOf<TrackOption>()
                val subtitles = mutableListOf<TrackOption>()
                tracks.groups.forEachIndexed { groupIndex, group ->
                    for (trackIndex in 0 until group.length) {
                        if (!group.isTrackSupported(trackIndex)) continue
                        val format = group.getTrackFormat(trackIndex)
                        val id = "$groupIndex:$trackIndex"
                        val option = TrackOption(
                            id = id,
                            label = trackLabel(format.label, format.language, format.channelCount),
                            language = format.language,
                            selected = group.isTrackSelected(trackIndex)
                        )
                        when (group.type) {
                            C.TRACK_TYPE_AUDIO -> {
                                audio += option
                                audioSelections[id] = group to trackIndex
                            }
                            C.TRACK_TYPE_TEXT -> {
                                subtitles += option
                                subtitleSelections[id] = group to trackIndex
                            }
                        }
                    }
                }
                controlState?.audioTracks = audio
                controlState?.subtitleTracks = subtitles
                controlState?.selectAudio = { id ->
                    audioSelections[id]?.let { (group, index) ->
                        val language = group.getTrackFormat(index).language
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_AUDIO)
                            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(index)))
                            .build()
                        onAudioLanguageChanged(language)
                    }
                }
                controlState?.selectSubtitle = { id ->
                    if (id == null) {
                        // Keep TRACK_TYPE_TEXT enabled so ExoPlayer never flushes/blanks video on CC toggle;
                        // caption visibility is toggled instantaneously on PlayerView.subtitleView.
                        onSubtitleChanged(false, null)
                    } else subtitleSelections[id]?.let { (group, index) ->
                        val language = group.getTrackFormat(index).language
                        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                            .clearOverridesOfType(C.TRACK_TYPE_TEXT)
                            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .addOverride(TrackSelectionOverride(group.mediaTrackGroup, listOf(index)))
                            .build()
                        onSubtitleChanged(true, language)
                    }
                }
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
    // Keep text renderer always enabled so toggling CC on/off never triggers a Media3 track-selection reset
    // or video blanking on live TS/HLS streams. Only update parameters when language preference changes.
    LaunchedEffect(player, captionLanguage, preferredAudioLanguage) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setPreferredTextLanguage(captionLanguage.ifBlank { null })
            .setPreferredAudioLanguage(preferredAudioLanguage)
            .setSelectUndeterminedTextLanguage(true)
            .build()
    }
    // Load external sidecar subtitles (e.g. OpenSubtitles SRT/VTT) without reloading ExoPlayer MediaItem
    var sidecarCues by remember { mutableStateOf<List<com.glztv.app.player.SubtitleCue>>(emptyList()) }
    var activeSidecarText by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(extraSubtitles, captionLanguage) {
        if (extraSubtitles.isEmpty()) {
            sidecarCues = emptyList()
            activeSidecarText = null
            return@LaunchedEffect
        }
        val selectedTrack = extraSubtitles.lastOrNull {
            it.language.equals(captionLanguage, ignoreCase = true)
        } ?: extraSubtitles.last()
        sidecarCues = withContext(Dispatchers.IO) {
            com.glztv.app.player.SidecarSubtitleParser.loadFromUri(context, selectedTrack.uri)
        }
    }
    LaunchedEffect(player, captionsEnabled, sidecarCues) {
        if (!captionsEnabled || sidecarCues.isEmpty()) {
            activeSidecarText = null
            return@LaunchedEffect
        }
        while (true) {
            activeSidecarText = com.glztv.app.player.SidecarSubtitleParser.activeCueText(
                sidecarCues,
                player.currentPosition
            )
            delay(150L)
        }
    }
    LaunchedEffect(activeUrl, retryAttempt) {
        if (retryAttempt > 0) delay((1L shl (retryAttempt - 1)) * 1_000L)
        httpFactory
            .setDefaultRequestProperties(channel.headers)
            .setUserAgent(channel.headers["User-Agent"] ?: "GLZ-TV/2.0")
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setPreferredTextLanguage(captionLanguage.ifBlank { null })
            .setPreferredAudioLanguage(preferredAudioLanguage)
            .setSelectUndeterminedTextLanguage(true)
            .build()

        val resolvedMimeType = if (
            channel.id.startsWith("movie:") &&
            !PlaybackErrorCategorizer.hasExplicitExtension(activeUrl)
        ) {
            val guessed = PlaybackErrorCategorizer.mediaMimeType(activeUrl, forceHls = false)
            guessed ?: withContext(Dispatchers.IO) {
                runCatching {
                    val probeReq = okhttp3.Request.Builder()
                        .url(activeUrl)
                        .head()
                        .apply {
                            channel.headers.forEach { (k, v) -> header(k, v) }
                            if (!channel.headers.keys.any { it.equals("User-Agent", ignoreCase = true) }) {
                                header("User-Agent", "GLZ-TV/2.0")
                            }
                        }
                        .build()
                    createPermissiveOkHttpClient().newCall(probeReq).execute().use { resp ->
                        val ct = resp.header("Content-Type")
                        val cd = resp.header("Content-Disposition")
                        when {
                            !ct.isNullOrBlank() && ct.contains("mpegurl", ignoreCase = true) ->
                                PlaybackErrorCategorizer.mimeTypeFromContentType(ct)
                            !ct.isNullOrBlank() && (
                                ct.startsWith("video/", ignoreCase = true) ||
                                ct.contains("octet-stream", ignoreCase = true)
                            ) -> null
                            !cd.isNullOrBlank() && (
                                cd.contains(".mp4", ignoreCase = true) ||
                                cd.contains(".mkv", ignoreCase = true) ||
                                cd.contains(".webm", ignoreCase = true) ||
                                cd.contains(".m4v", ignoreCase = true)
                            ) -> null
                            else -> PlaybackErrorCategorizer.mediaMimeType(activeUrl, forceHls = true)
                        }
                    }
                }.getOrElse {
                    PlaybackErrorCategorizer.mediaMimeType(activeUrl, forceHls = false)
                }
            }
        } else {
            PlaybackErrorCategorizer.mediaMimeType(
                activeUrl,
                forceHls = channel.id.startsWith("movie:")
            )
        }

        val mediaItem = MediaItem.Builder()
                .setUri(activeUrl)
                .setMediaId(channel.id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(channel.name)
                        .setArtist(channel.group)
                        .setArtworkUri(channel.logoUrl.takeIf { it.isNotBlank() }?.let(Uri::parse))
                        .build()
                )
                .apply {
                    resolvedMimeType?.let(::setMimeType)
                }
                .build()
        val isSameSource = player.currentMediaItem?.mediaId == channel.id
        if (isVodMovie && initialResumePositionSec >= 10 && !resumeSeekApplied && !isSameSource) {
            resumeSeekApplied = true
            val resumeMs = initialResumePositionSec * 1000L
            player.setMediaItem(mediaItem, resumeMs)
            player.prepare()
            player.seekTo(resumeMs)
            val resumeText = "Resuming at ${GlzHubManager.formatResumeTime(initialResumePositionSec)}"
            Toast.makeText(context, resumeText, Toast.LENGTH_SHORT).show()
        } else {
            player.setMediaItem(mediaItem, !isSameSource)
            player.prepare()
        }
        player.playWhenReady = true
    }
    LaunchedEffect(player, channel.id, isVodMovie) {
        if (!isVodMovie || vodMovieId.isBlank()) return@LaunchedEffect
        var ticksSinceSave = 0
        while (true) {
            delay(1_000L)
            val posSec = (player.currentPosition / 1000L).coerceAtLeast(0L)
            val durSec = player.duration.takeIf { it > 0L && it != C.TIME_UNSET }?.div(1000L) ?: 0L
            if (posSec > 0L) latestVodPosSec.set(posSec)
            if (durSec > 0L) latestVodDurSec.set(durSec)
            ticksSinceSave += 1
            if (ticksSinceSave >= 15) {
                ticksSinceSave = 0
                if (posSec >= 10L) {
                    latestVodCallback?.invoke(
                        vodMovieId,
                        posSec.toInt(),
                        durSec.toInt(),
                        channel.name,
                        channel.logoUrl
                    )
                }
            }
        }
    }
    DisposableEffect(player, channel.id, isVodMovie) {
        val flushVodProgress = {
            if (isVodMovie && vodMovieId.isNotBlank()) {
                val posSec = runCatching { player.currentPosition / 1000L }
                    .getOrNull()?.takeIf { it > 0L } ?: latestVodPosSec.get()
                val durSec = runCatching {
                    player.duration.takeIf { it > 0L && it != C.TIME_UNSET }?.div(1000L)
                }.getOrNull() ?: latestVodDurSec.get()
                if (posSec >= 10L) {
                    latestVodCallback?.invoke(
                        vodMovieId,
                        posSec.toInt(),
                        durSec.toInt(),
                        channel.name,
                        channel.logoUrl
                    )
                }
            }
        }
        val owner = context as? LifecycleOwner
        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                flushVodProgress()
                runCatching {
                    player.playWhenReady = false
                    player.pause()
                    player.stop()
                }
            }
        }
        owner?.lifecycle?.addObserver(lifecycleObserver)
        onDispose {
            owner?.lifecycle?.removeObserver(lifecycleObserver)
            flushVodProgress()
        }
    }
    LaunchedEffect(player, channel.id, controlState, sourceIndex) {
        if (controlState == null) return@LaunchedEffect
        controlState.togglePlayPauseAction = {
            if (player.isPlaying) {
                player.pause()
                controlState.isPlaying = false
            } else {
                player.play()
                controlState.isPlaying = true
            }
        }
        controlState.toggleMuteAction = {
            val nextMuted = player.volume > 0f
            player.volume = if (nextMuted) 0f else 1f
            controlState.isMuted = nextMuted
        }
        controlState.seekToAction = { posMs ->
            val target = posMs.coerceAtLeast(0L)
            player.seekTo(target)
            controlState.currentPositionMs = target
        }
        controlState.seekByAction = { deltaMs ->
            val dur = player.duration.takeIf { it > 0L }
            val next = (player.currentPosition + deltaMs)
                .coerceAtLeast(0L)
                .let { if (dur != null) it.coerceAtMost(dur) else it }
            player.seekTo(next)
            controlState.currentPositionMs = next
        }
        while (true) {
            controlState.isPlaying = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            controlState.isMuted = player.volume <= 0f
            controlState.currentPositionMs = player.currentPosition.coerceAtLeast(0L)
            controlState.durationMs = player.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: 0L
            val video = player.videoFormat
            val audio = player.audioFormat
            controlState.diagnostics = PlaybackDiagnostics(
                channelName = if (sourceIndex > 0) "${channel.name} (backup ${sourceIndex})" else channel.name,
                protocol = PlaybackErrorCategorizer.protocol(activeUrl),
                resolution = if (video != null && video.width > 0 && video.height > 0)
                    "${video.width} × ${video.height}" else null,
                videoCodec = video?.codecs ?: video?.sampleMimeType,
                audioCodec = audio?.codecs ?: audio?.sampleMimeType,
                bitrate = listOfNotNull(video?.bitrate, audio?.bitrate)
                    .filter { it > 0 }.takeIf { it.isNotEmpty() }?.sum(),
                bufferDurationMs = player.totalBufferedDuration.coerceAtLeast(0),
                droppedFrames = player.videoDecoderCounters?.droppedBufferCount?.toLong() ?: 0,
                networkTransport = currentNetworkTransport(context),
                playbackState = playbackStateLabel(player.playbackState),
                lastError = lastPlaybackError,
                frameRate = video?.frameRate?.takeIf { it > 0f },
                audioChannels = audio?.channelCount?.takeIf { it > 0 },
                videoDecoder = activeVideoDecoder
            )
            delay(500)
        }
    }
    // Detects a frozen / endlessly-buffering feed (connection loss with no hard error)
    // and rolls over to the next configured source, or re-probes a dead last source.
    LaunchedEffect(player, channel.id, streamUrls, sourceIndex) {
        var lastPosition = -1L
        var stalledMs = 0L
        var reprobeArmed = false
        while (true) {
            delay(1_000)
            val state = player.playbackState
            val position = player.currentPosition
            val advancing = lastPosition >= 0 && position - lastPosition >= PLAYBACK_PROGRESS_EPSILON_MS
            lastPosition = position
            val watching = player.playWhenReady &&
                (state == Player.STATE_READY || state == Player.STATE_BUFFERING)
            if (watching && !advancing) {
                stalledMs += 1_000
            } else {
                stalledMs = 0
                reprobeArmed = false
            }
            if (stalledMs >= PLAYBACK_STALL_LIMIT_MS) {
                if (switchToNextSource()) {
                    stalledMs = 0
                } else if (!reprobeArmed) {
                    reprobeArmed = true
                    playbackMessage = "Stream unavailable"
                    onStreamUnavailable(channel)
                    launch {
                        delay(DEAD_SOURCE_REPROBE_MS)
                        player.prepare()
                        player.playWhenReady = true
                    }
                }
            }
        }
    }
    LaunchedEffect(muted) { player.volume = if (muted) 0f else 1f }
    // Register player first so Compose disposes mediaSession before releasing player.
    DisposableEffect(player) { onDispose { player.release() } }
    DisposableEffect(mediaSession) { onDispose { mediaSession?.release() } }
    val isMobilePlayer = remember(context) { DeviceFormFactor.isMobileExperience(context) }
    val showEmbeddedSubtitles = captionsEnabled && sidecarCues.isEmpty()
    val captionBottomPx = with(LocalDensity.current) { captionBottomPadding.roundToPx() }
    Box(modifier.background(Color.Black, if (useTextureView || isMobilePlayer) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(24.dp))) {
        if (useTextureView) {
            AndroidView(
                factory = { ctx ->
                    (android.view.LayoutInflater.from(ctx)
                        .inflate(R.layout.player_view_texture, null, false) as PlayerView).apply {
                        this.player = player
                        this.keepScreenOn = keepScreenOn
                        resizeMode = if (cropVideo) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        else AspectRatioFrameLayout.RESIZE_MODE_FIT
                        useController = false
                        controllerAutoShow = false
                        isFocusable = false
                        isFocusableInTouchMode = false
                        subtitleView?.visibility = if (showEmbeddedSubtitles) android.view.View.VISIBLE else android.view.View.GONE
                        subtitleView?.setPadding(0, 0, 0, captionBottomPx)
                    }
                },
                update = {
                    it.player = player
                    it.keepScreenOn = keepScreenOn
                    it.resizeMode = if (cropVideo) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    else AspectRatioFrameLayout.RESIZE_MODE_FIT
                    it.subtitleView?.visibility = if (showEmbeddedSubtitles) android.view.View.VISIBLE else android.view.View.GONE
                    it.subtitleView?.setPadding(0, 0, 0, captionBottomPx)
                },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            AndroidView(
                factory = {
                    PlayerView(it).apply {
                        this.player = player
                        this.keepScreenOn = keepScreenOn
                        resizeMode = if (cropVideo) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        else AspectRatioFrameLayout.RESIZE_MODE_FIT
                        useController = showControls
                        controllerAutoShow = false
                        controllerShowTimeoutMs = 4500
                        controllerHideOnTouch = true
                        isFocusable = showControls
                        isFocusableInTouchMode = showControls
                        subtitleView?.visibility = if (showEmbeddedSubtitles) android.view.View.VISIBLE else android.view.View.GONE
                        subtitleView?.setPadding(0, 0, 0, captionBottomPx)
                        if (!isMobilePlayer) {
                            (videoSurfaceView as? SurfaceView)?.setZOrderMediaOverlay(true)
                        }
                    }
                },
                update = {
                    it.player = player
                    it.keepScreenOn = keepScreenOn
                    it.resizeMode = if (cropVideo) AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    else AspectRatioFrameLayout.RESIZE_MODE_FIT
                    it.useController = showControls
                    it.controllerAutoShow = false
                    it.controllerShowTimeoutMs = 4500
                    it.subtitleView?.visibility = if (showEmbeddedSubtitles) android.view.View.VISIBLE else android.view.View.GONE
                    it.subtitleView?.setPadding(0, 0, 0, captionBottomPx)
                },
                onRelease = { it.player = null },
                modifier = Modifier.fillMaxSize()
            )
        }
        AnimatedVisibility(
            visible = captionsEnabled && !activeSidecarText.isNullOrBlank(),
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(120)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 48.dp, end = 48.dp, top = 36.dp, bottom = 36.dp + captionBottomPadding)
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = activeSidecarText.orEmpty(),
                    color = Color.White,
                    fontSize = 20.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
        playbackMessage?.let { message ->
            Surface(
                color = Color.Black.copy(alpha = .82f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(
                    Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (retryAttempt in 1..3) LinearProgressIndicator(Modifier.width(180.dp))
                    Text(message, Modifier.padding(top = 10.dp), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun trackLabel(label: String?, language: String?, channelCount: Int): String {
    val languageLabel = language?.let { code ->
        runCatching { Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()) }
            .getOrNull()?.takeIf(String::isNotBlank)
    }
    val base = label?.takeIf(String::isNotBlank) ?: languageLabel ?: "Original"
    val layout = when {
        channelCount >= 6 -> "5.1"
        channelCount == 2 -> "Stereo"
        channelCount == 1 -> "Mono"
        else -> null
    }
    return listOfNotNull(base, layout).distinct().joinToString(" · ")
}

private fun playbackStateLabel(state: Int) = when (state) {
    Player.STATE_IDLE -> "Idle"
    Player.STATE_BUFFERING -> "Buffering"
    Player.STATE_READY -> "Playing"
    Player.STATE_ENDED -> "Ended"
    else -> "Unavailable"
}

private fun currentNetworkTransport(context: Context): String? {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return null
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return null
    return when {
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        else -> "Other"
    }
}

private val OSD_VALUES = listOf(5, 7, 8, 10)
private val START_DESTINATIONS = listOf(
    AppSection.Home to "Home Screen",
    AppSection.Live to "Live TV",
    AppSection.Radio to "Radio",
    AppSection.Weather to "Weather",
    AppSection.You to "You & Apps"
)

private val UPDATE_CHANNEL_IDS = GithubUpdateManager.UpdateChannel.values().map { it.id }

private fun onOff(value: Boolean, language: String = "en") =
    if (language.startsWith("es", ignoreCase = true)) {
        if (value) "Activado" else "Desactivado"
    } else {
        if (value) "On" else "Off"
    }

private fun startDestinationLabel(name: String, language: String = "en"): String {
    val isEs = language.startsWith("es", ignoreCase = true)
    return when (name) {
        AppSection.Home.name -> if (isEs) "Pantalla de Inicio" else "Home Screen"
        AppSection.Live.name -> if (isEs) "TV en Vivo" else "Live TV"
        AppSection.Radio.name -> "Radio"
        AppSection.Weather.name -> if (isEs) "Clima" else "Weather"
        AppSection.You.name -> if (isEs) "Tú y Apps" else "You & Apps"
        else -> if (isEs) "Pantalla de Inicio" else "Home Screen"
    }
}
private fun updateChannelLabel(id: String) = GithubUpdateManager.UpdateChannel.from(id).label

/** Wrap-around step through [values]; returns [current] unchanged if it is not in the list and the list is empty. */
private fun <T> cycleList(values: List<T>, current: T, direction: Int): T {
    if (values.isEmpty()) return current
    val index = values.indexOf(current).let { if (it < 0) 0 else it }
    val next = ((index + direction) % values.size + values.size) % values.size
    return values[next]
}

/**
 * One settings row: NAME on the left, a value between chevrons on the right.
 * D-Pad Left / Right (or OK = next) changes the value without moving focus.
 */
@Composable
private fun SettingsChoiceRow(
    name: String,
    valueText: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
    first: Boolean = false,
    focusRequester: FocusRequester? = null
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .then(if (first && focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .background(if (focused) Color.Black else Color.Transparent)
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { event ->
                    if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> { onPrev(); true }
                        KeyEvent.KEYCODE_DPAD_RIGHT -> { onNext(); true }
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> { onNext(); true }
                        else -> false
                    }
                }
                .clickable(interactionSource = interactionSource, indication = null, onClick = onNext)
        ) {
            if (focused) {
                Box(
                    Modifier
                        .width(4.dp)
                        .height(52.dp)
                        .align(Alignment.CenterStart)
                        .background(DtvChrome.ElectricBlue)
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    name,
                    Modifier.weight(1f),
                    fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 15.sp,
                    color = if (focused) Color.White else DtvChrome.PrimaryText
                )
                Text(
                    "‹",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = if (focused) DtvChrome.ElectricBlue else DtvChrome.MutedText
                )
                Text(
                    valueText,
                    Modifier.padding(horizontal = 12.dp),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (focused) DtvChrome.ElectricBlueSoft else DtvChrome.PrimaryText
                )
                Text(
                    "›",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = if (focused) DtvChrome.ElectricBlue else DtvChrome.MutedText
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(DtvChrome.RowDivider))
    }
}

/** A settings row that runs an action on OK. Shows [valueText] as a status subtitle. */
@Composable
private fun SettingsActionRow(
    name: String,
    valueText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    first: Boolean = false,
    focusRequester: FocusRequester? = null
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Column(Modifier.fillMaxWidth()) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .then(if (first && focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .background(if (focused) Color.Black else Color.Transparent)
                .onFocusChanged { focused = it.isFocused }
                .onKeyEvent { keyEvent ->
                    if (enabled && keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                        when (keyEvent.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_CENTER,
                            KeyEvent.KEYCODE_ENTER,
                            KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                onClick()
                                return@onKeyEvent true
                            }
                        }
                    }
                    false
                }
                .clickable(enabled = enabled, interactionSource = interactionSource, indication = null, onClick = onClick)
        ) {
            if (focused) {
                Box(
                    Modifier
                        .width(4.dp)
                        .height(54.dp)
                        .align(Alignment.CenterStart)
                        .background(DtvChrome.ElectricBlue)
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        name,
                        fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 15.sp,
                        color = if (focused) Color.White else DtvChrome.PrimaryText
                    )
                    if (valueText.isNotBlank()) {
                        Text(
                            valueText,
                            fontSize = 12.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = if (focused) DtvChrome.PrimaryText.copy(alpha = 0.72f) else DtvChrome.SecondaryText
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    "▸",
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = if (focused) DtvChrome.ElectricBlue else DtvChrome.MutedText
                )
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(DtvChrome.RowDivider))
    }
}

@Composable
private fun SettingsDialog(
    playlist: String,
    epg: String,
    headers: String,
    weatherLocation: String,
    guestName: String,
    customConnectionLabel: String,
    customIspName: String,
    themeMode: String,
    captionsEnabled: Boolean,
    captionLanguage: String,
    osdTimeoutSeconds: Int = 8,
    autoUpdate: Boolean,
    wifiOnly: Boolean,
    autoStart: Boolean,
    resumeLast: Boolean,
    startDestination: String,
    updateChannel: String,
    sourceStatus: String,
    hubStatus: String,
    screensaverTimeoutMinutes: Int = 5,
    appLanguage: String = "en",
    holidayThemeEnabled: Boolean = false,
    onToggleHolidayTheme: () -> Unit = {},
    sportsTickerEnabled: Boolean = false,
    onToggleSportsTicker: () -> Unit = {},
    tickerOptions: TickerDisplayOptions = TickerDisplayOptions(),
    onUpdateTickerOptions: (TickerDisplayOptions) -> Unit = {},
    hubManagedWeatherLocation: String? = null,
    onOpenSpeedTest: () -> Unit,
    onOpenSetupWizard: () -> Unit = {},
    profileLabel: String = "",
    onOpenProfile: () -> Unit = {},
    onSyncNow: suspend ((Int, String) -> Unit) -> String,
    onCheckForUpdate: suspend () -> String,
    onBeginHubEnrollment: suspend () -> String,
    onDismiss: () -> Unit,
    onSave: (
        String, String, String, String, String, String, String, String, Boolean, String, Int, Int,
        Boolean, Boolean, Boolean, Boolean, String, String, String
    ) -> Unit
) {
    val context = LocalContext.current
    var showAdvanced by remember { mutableStateOf(false) }
    var playlistValue by remember { mutableStateOf(playlist) }
    var epgValue by remember { mutableStateOf(epg) }
    var headerValue by remember { mutableStateOf(headers) }
    var weatherLocationValue by remember { mutableStateOf(weatherLocation) }
    var guestNameValue by remember { mutableStateOf(guestName) }
    var connectionLabelValue by remember { mutableStateOf(customConnectionLabel) }
    var ispNameValue by remember { mutableStateOf(customIspName) }
    // Legacy light/adaptive selections collapse into the dark palette (GLZ TV is dark-only).
    var themeValue by remember {
        mutableStateOf(if (themeMode == "light" || themeMode == "adaptive") "dark" else themeMode)
    }
    var appLanguageValue by remember { mutableStateOf(appLanguage) }
    val strings = GlzStrings.get(appLanguageValue)
    var captionsValue by remember { mutableStateOf(captionsEnabled) }
    var languageValue by remember { mutableStateOf(captionLanguage) }
    var osdTimeoutValue by remember { mutableStateOf(osdTimeoutSeconds) }
    var screensaverTimeoutValue by remember { mutableStateOf(screensaverTimeoutMinutes) }
    var autoUpdateValue by remember { mutableStateOf(autoUpdate) }
    var wifiOnlyValue by remember { mutableStateOf(wifiOnly) }
    var autoStartValue by remember { mutableStateOf(autoStart) }
    var resumeLastValue by remember { mutableStateOf(resumeLast) }
    var startDestinationValue by remember { mutableStateOf(startDestination) }
    var updateChannelValue by remember { mutableStateOf(updateChannel) }
    var updateStatus by remember { mutableStateOf("Version ${BuildConfig.VERSION_NAME}") }
    var hubMessage by remember(hubStatus) { mutableStateOf(hubStatus) }
    var hubLoading by remember { mutableStateOf(false) }
    var syncLoading by remember { mutableStateOf(false) }
    var syncProgress by remember { mutableStateOf(0) }
    var syncMessage by remember(sourceStatus) { mutableStateOf(sourceStatus) }
    val settingsScope = rememberCoroutineScope()
    val initialFocus = remember { FocusRequester() }
    val bodyScrollState = rememberScrollState()

    LaunchedEffect(showAdvanced) {
        bodyScrollState.scrollTo(0)
        delay(80)
        runCatching { initialFocus.requestFocus() }
    }

    val viewport = LocalTvViewport.current
    val isMobileSettings = DeviceFormFactor.isMobileExperience(context) || !viewport.isTvLayout
    BackHandler(onBack = onDismiss)
    BackHandler(enabled = showAdvanced) { showAdvanced = false }
    // DirecTV HD Right-Side Settings Pane over dimmed scrim (full-width on portrait mobile)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.CenterEnd
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .then(
                    if (isMobileSettings) {
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    } else {
                        Modifier
                            .widthIn(min = 420.dp, max = 600.dp)
                            .fillMaxWidth(0.52f)
                    }
                )
                .background(DtvChrome.PanelBgGradient)
        ) {
            if (!isMobileSettings) {
                Box(
                    Modifier
                        .width(1.dp)
                        .fillMaxHeight()
                        .align(Alignment.CenterStart)
                        .background(DtvChrome.Divider)
                )
            }
        Column(Modifier.fillMaxSize()) {
            // DirecTV Glossy Dark Header Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DtvChrome.TopBarGradient)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (isMobileSettings) 16.dp else 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = if (showAdvanced) "ADVANCED CONFIGURATION" else "SYSTEM & PREFERENCES",
                            color = DtvChrome.ElectricBlue,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.0.sp
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            if (showAdvanced) strings.advancedOptions else strings.settingsTitle,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Normal,
                            color = Color.White
                        )
                        Text(
                            when {
                                showAdvanced -> "Playlist, EPG, headers & network labels"
                                isMobileSettings -> "Tap options to adjust settings"
                                else -> "◀ / ▶ to adjust  ·  OK to select"
                            },
                            color = DtvChrome.SecondaryText,
                            fontSize = 12.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(DtvChrome.ElectricBlue.copy(alpha = 0.16f))
                            .border(1.dp, DtvChrome.ElectricBlue.copy(alpha = 0.45f), RoundedCornerShape(3.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "v${BuildConfig.VERSION_NAME} · ${BuildConfig.CODENAME}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = DtvChrome.ElectricBlueSoft
                        )
                    }
                    if (isMobileSettings) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close Settings",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(DtvChrome.Divider))
            }

            // Main Body — hairline-separated DirecTV settings rows.
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(bodyScrollState),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    Modifier.fillMaxWidth().focusGroup()
                ) {
                    if (showAdvanced) {
                        SettingsActionRow(
                            name = "‹  Back to Settings",
                            valueText = "",
                            onClick = { showAdvanced = false },
                            first = true,
                            focusRequester = initialFocus
                        )
                        SettingsLabel("PLAYLIST & EPG")
                        ProtectedSourceField(playlistValue, { playlistValue = it }, "M3U Playlist URL")
                        ProtectedSourceField(epgValue, { epgValue = it }, "XMLTV EPG URL")
                        ProtectedSourceField(
                            headerValue, { headerValue = it },
                            "Request Headers", "One Name: value header per line",
                            singleLine = false, minLines = 3
                        )
                        SettingsLabel("CAPTIONS")
                        ProtectedSourceField(
                            languageValue, { languageValue = it },
                            "Preferred Caption Language", "Examples: en, es, fr",
                            enabled = captionsValue
                        )
                        SettingsLabel("VIEWER & NETWORK LABELS")
                        ProtectedSourceField(guestNameValue, { guestNameValue = it }, "Viewer Display Name", "Shown on the Home welcome card")
                        ProtectedSourceField(weatherLocationValue, { weatherLocationValue = it }, "Weather Location", "City or municipality used by Open-Meteo")
                        ProtectedSourceField(connectionLabelValue, { connectionLabelValue = it }, "Connection Label", "Example: Home Fiber or Living Room Wi-Fi")
                        ProtectedSourceField(ispNameValue, { ispNameValue = it }, "ISP or Network Name", "Example: GLZ Fiber or Charter Spectrum")
                    } else {
                        // The viewer name used to be in the top bar.
                        val showProfile = !isMobileSettings && profileLabel.isNotBlank()
                        if (showProfile) {
                            SettingsActionRow(
                                name = profileLabel,
                                valueText = if (appLanguageValue == "es") "Perfil e información del lugar" else "Profile & property info",
                                onClick = onOpenProfile,
                                first = true,
                                focusRequester = initialFocus
                            )
                        }
                        SettingsLabel(strings.sectionAppearance.uppercase())
                        SettingsChoiceRow(
                            name = if (appLanguageValue == "es") "Tema Navideño" else "Holiday Theme",
                            valueText = onOff(holidayThemeEnabled, appLanguageValue),
                            onPrev = { onToggleHolidayTheme() },
                            onNext = { onToggleHolidayTheme() },
                            first = !showProfile,
                            focusRequester = if (showProfile) null else initialFocus
                        )
                        SettingsChoiceRow(
                            name = if (appLanguageValue == "es") "Barra en Vivo" else "Live Ticker",
                            valueText = onOff(sportsTickerEnabled, appLanguageValue),
                            onPrev = { onToggleSportsTicker() },
                            onNext = { onToggleSportsTicker() }
                        )
                        if (sportsTickerEnabled) {
                            SettingsLabel(if (appLanguageValue == "es") "AJUSTES DE BARRA" else "TICKER SETTINGS")
                            SettingsChoiceRow(
                                name = if (appLanguageValue == "es") "Mostrar Deportes" else "Show Sports",
                                valueText = onOff(tickerOptions.showSports, appLanguageValue),
                                onPrev = { onUpdateTickerOptions(tickerOptions.copy(showSports = !tickerOptions.showSports)) },
                                onNext = { onUpdateTickerOptions(tickerOptions.copy(showSports = !tickerOptions.showSports)) }
                            )
                            SettingsChoiceRow(
                                name = if (appLanguageValue == "es") "Mostrar Hora" else "Show Time",
                                valueText = onOff(tickerOptions.showTime, appLanguageValue),
                                onPrev = { onUpdateTickerOptions(tickerOptions.copy(showTime = !tickerOptions.showTime)) },
                                onNext = { onUpdateTickerOptions(tickerOptions.copy(showTime = !tickerOptions.showTime)) }
                            )
                            SettingsChoiceRow(
                                name = if (appLanguageValue == "es") "Mostrar Ubicación" else "Show Location",
                                valueText = onOff(tickerOptions.showLocation, appLanguageValue),
                                onPrev = { onUpdateTickerOptions(tickerOptions.copy(showLocation = !tickerOptions.showLocation)) },
                                onNext = { onUpdateTickerOptions(tickerOptions.copy(showLocation = !tickerOptions.showLocation)) }
                            )
                            SettingsChoiceRow(
                                name = if (appLanguageValue == "es") "Mostrar Clima" else "Show Weather",
                                valueText = onOff(tickerOptions.showWeather, appLanguageValue),
                                onPrev = { onUpdateTickerOptions(tickerOptions.copy(showWeather = !tickerOptions.showWeather)) },
                                onNext = { onUpdateTickerOptions(tickerOptions.copy(showWeather = !tickerOptions.showWeather)) }
                            )
                            SettingsChoiceRow(
                                name = if (appLanguageValue == "es") "Mostrar Tráfico" else "Show Traffic",
                                valueText = onOff(tickerOptions.showTraffic, appLanguageValue),
                                onPrev = { onUpdateTickerOptions(tickerOptions.copy(showTraffic = !tickerOptions.showTraffic)) },
                                onNext = { onUpdateTickerOptions(tickerOptions.copy(showTraffic = !tickerOptions.showTraffic)) }
                            )
                            SettingsChoiceRow(
                                name = if (appLanguageValue == "es") "Mostrar Vuelos" else "Show Flights",
                                valueText = onOff(tickerOptions.showFlights, appLanguageValue),
                                onPrev = { onUpdateTickerOptions(tickerOptions.copy(showFlights = !tickerOptions.showFlights)) },
                                onNext = { onUpdateTickerOptions(tickerOptions.copy(showFlights = !tickerOptions.showFlights)) }
                            )
                            SettingsChoiceRow(
                                name = if (appLanguageValue == "es") "Mostrar Noticias" else "Show News Headlines",
                                valueText = onOff(tickerOptions.showNews, appLanguageValue),
                                onPrev = { onUpdateTickerOptions(tickerOptions.copy(showNews = !tickerOptions.showNews)) },
                                onNext = { onUpdateTickerOptions(tickerOptions.copy(showNews = !tickerOptions.showNews)) }
                            )
                            val locationLockedByHub = !hubManagedWeatherLocation.isNullOrBlank()
                            ProtectedSourceField(
                                value = if (locationLockedByHub) hubManagedWeatherLocation.orEmpty() else weatherLocationValue,
                                onValueChange = { if (!locationLockedByHub) weatherLocationValue = it },
                                label = if (appLanguageValue == "es") "Ubicación (Clima, Tráfico y Vuelos)" else "Ticker Location (Weather, Traffic & Flights)",
                                help = if (locationLockedByHub) {
                                    if (appLanguageValue == "es") "Administrado por GlzHub (siempre tiene prioridad)"
                                    else "Managed by GlzHub (Hub always overrides)"
                                } else {
                                    if (appLanguageValue == "es") "Código postal, ciudad o municipio (ej. 33844, 00901, San Juan, PR). GlzHub tiene prioridad"
                                    else "ZIP, city or municipality (e.g. 33844, 00901, San Juan, PR). GlzHub always overrides"
                                },
                                enabled = !locationLockedByHub
                            )
                        }
                        SettingsChoiceRow(
                            name = strings.appLanguage,
                            valueText = if (appLanguageValue == "es") "Español" else "English",
                            onPrev = { appLanguageValue = if (appLanguageValue == "es") "en" else "es" },
                            onNext = { appLanguageValue = if (appLanguageValue == "es") "en" else "es" }
                        )
                        // 1.52.1.70: app-wide font. Applies live (the screen behind is the preview) and is saved on this device.
                        val fontPrefsContext = androidx.compose.ui.platform.LocalContext.current
                        val fontPrefs = remember(fontPrefsContext) {
                            fontPrefsContext.getSharedPreferences(PreferencesRepository.FILE_NAME, Context.MODE_PRIVATE)
                        }
                        val fontChoices = com.glztv.app.ui.theme.GlzFontChoice.entries
                        val currentFont = com.glztv.app.ui.theme.GlzFonts.choice
                        fun stepFont(delta: Int) {
                            val next = fontChoices[(fontChoices.indexOf(currentFont) + delta + fontChoices.size) % fontChoices.size]
                            com.glztv.app.ui.theme.GlzFonts.set(fontPrefs, next)
                        }
                        SettingsChoiceRow(
                            name = if (appLanguageValue == "es") "Tipografía" else "Font",
                            valueText = currentFont.label + if (currentFont == com.glztv.app.ui.theme.GlzFontChoice.Barlow) " (default)" else "",
                            onPrev = { stepFont(-1) },
                            onNext = { stepFont(1) }
                        )

                        SettingsLabel(strings.sectionPlayer.uppercase())
                        SettingsChoiceRow(
                            name = strings.osdTimeout,
                            valueText = "$osdTimeoutValue ${strings.seconds}" + if (osdTimeoutValue == 8) " (default)" else "",
                            onPrev = { osdTimeoutValue = cycleList(OSD_VALUES, osdTimeoutValue, -1) },
                            onNext = { osdTimeoutValue = cycleList(OSD_VALUES, osdTimeoutValue, 1) }
                        )
                        SettingsChoiceRow(
                            name = strings.screensaverTimeout,
                            valueText = when (screensaverTimeoutValue) {
                                0 -> strings.off
                                2 -> "2 ${strings.minutes}"
                                5 -> "5 ${strings.minutes} (default)"
                                10 -> "10 ${strings.minutes}"
                                15 -> "15 ${strings.minutes}"
                                else -> "$screensaverTimeoutValue ${strings.minutes}"
                            },
                            onPrev = { screensaverTimeoutValue = cycleList(listOf(0, 2, 5, 10, 15), screensaverTimeoutValue, -1) },
                            onNext = { screensaverTimeoutValue = cycleList(listOf(0, 2, 5, 10, 15), screensaverTimeoutValue, 1) }
                        )
                        SettingsChoiceRow(
                            name = strings.closedCaptions,
                            valueText = onOff(captionsValue, appLanguageValue),
                            onPrev = { captionsValue = !captionsValue },
                            onNext = { captionsValue = !captionsValue }
                        )

                        SettingsLabel(strings.sectionStartup.uppercase())
                        SettingsChoiceRow(
                            name = strings.startDestination,
                            valueText = startDestinationLabel(startDestinationValue, appLanguageValue),
                            onPrev = { startDestinationValue = cycleList(START_DESTINATIONS.map { it.first.name }, startDestinationValue, -1) },
                            onNext = { startDestinationValue = cycleList(START_DESTINATIONS.map { it.first.name }, startDestinationValue, 1) }
                        )
                        SettingsChoiceRow(
                            name = strings.autoStart,
                            valueText = onOff(autoStartValue, appLanguageValue),
                            onPrev = { autoStartValue = !autoStartValue },
                            onNext = { autoStartValue = !autoStartValue }
                        )
                        SettingsChoiceRow(
                            name = strings.resumeLast,
                            valueText = onOff(resumeLastValue, appLanguageValue),
                            onPrev = { resumeLastValue = !resumeLastValue },
                            onNext = { resumeLastValue = !resumeLastValue }
                        )

                        SettingsLabel(strings.sectionUpdates.uppercase())
                        SettingsChoiceRow(
                            name = strings.updateChannel,
                            valueText = updateChannelLabel(updateChannelValue),
                            onPrev = { updateChannelValue = cycleList(UPDATE_CHANNEL_IDS, updateChannelValue, -1) },
                            onNext = { updateChannelValue = cycleList(UPDATE_CHANNEL_IDS, updateChannelValue, 1) }
                        )
                        SettingsChoiceRow(
                            name = strings.autoUpdateCheck,
                            valueText = onOff(autoUpdateValue, appLanguageValue),
                            onPrev = { autoUpdateValue = !autoUpdateValue },
                            onNext = { autoUpdateValue = !autoUpdateValue }
                        )
                        SettingsChoiceRow(
                            name = strings.wifiOnly,
                            valueText = onOff(wifiOnlyValue, appLanguageValue),
                            onPrev = { wifiOnlyValue = !wifiOnlyValue },
                            onNext = { wifiOnlyValue = !wifiOnlyValue }
                        )
                        SettingsActionRow(
                            name = strings.checkUpdates,
                            valueText = updateStatus,
                            onClick = {
                                updateStatus = strings.checkingUpdate
                                settingsScope.launch { updateStatus = onCheckForUpdate() }
                            }
                        )

                        SettingsLabel(strings.sectionSources.uppercase())
                        SettingsActionRow(
                            name = if (syncLoading) "${strings.buffering}  $syncProgress%" else strings.syncNow,
                            valueText = syncMessage,
                            enabled = !syncLoading,
                            onClick = {
                                syncLoading = true
                                syncProgress = 0
                                syncMessage = "Contacting GLZ Hub and refreshing all managed data…"
                                settingsScope.launch {
                                    syncMessage = runCatching {
                                        onSyncNow { percent, message ->
                                            syncProgress = percent
                                            syncMessage = message
                                        }
                                    }.getOrElse { "Sync failed · ${it.message}" }
                                    syncLoading = false
                                }
                            }
                        )
                        SettingsActionRow(
                            name = if (hubLoading) "Connecting to GLZ Hub…" else strings.hubStatus,
                            valueText = hubMessage,
                            enabled = !hubLoading,
                            onClick = {
                                hubLoading = true
                                settingsScope.launch {
                                    runCatching { onBeginHubEnrollment() }
                                        .onSuccess { hubMessage = "Pairing code: $it · expires in 1 hour" }
                                        .onFailure { hubMessage = "Could not reach GLZ Hub: ${it.message}" }
                                    hubLoading = false
                                }
                            }
                        )
                        SettingsActionRow(
                            name = strings.advancedOptions,
                            valueText = "Playlist, EPG, headers, viewer & network labels",
                            onClick = { showAdvanced = true }
                        )

                        SettingsLabel("NETWORK & DIAGNOSTICS")
                        SettingsActionRow(
                            name = "Stream & Network Speed Test",
                            valueText = "Benchmark latency, jitter & download throughput",
                            onClick = onOpenSpeedTest
                        )

                        SettingsLabel("ANDROID TV SETTINGS")
                        SettingsActionRow(
                            name = "Android TV Settings",
                            valueText = "Device preferences, storage & accounts",
                            onClick = { LauncherAppsManager.openAndroidSettings(context) }
                        )
                        SettingsActionRow(
                            name = "Display & Sound",
                            valueText = "Resolution, HDR, audio output & screen settings",
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(android.provider.Settings.ACTION_DISPLAY_SETTINGS)
                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }.onFailure { LauncherAppsManager.openAndroidSettings(context) }
                            }
                        )
                        SettingsActionRow(
                            name = "Apps & Storage",
                            valueText = "Manage installed Android TV applications",
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        android.content.Intent(android.provider.Settings.ACTION_APPLICATION_SETTINGS)
                                            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }.onFailure { LauncherAppsManager.openAndroidSettings(context) }
                            }
                        )
                        SettingsActionRow(
                            name = "Wi-Fi & Network Settings",
                            valueText = "Configure Android network connections",
                            onClick = { LauncherAppsManager.openWifiSettings(context) }
                        )
                        SettingsActionRow(
                            name = "Remotes & Accessories",
                            valueText = "Bluetooth TV accessories, remotes & audio",
                            onClick = { LauncherAppsManager.openBluetoothSettings(context) }
                        )
                        SettingsActionRow(
                            name = "Developer & Debug Options",
                            valueText = "Android developer options & debugging",
                            onClick = { LauncherAppsManager.openDeveloperSettings(context) }
                        )

                        if (GithubUpdateManager.UpdateChannel.from(updateChannelValue) in setOf(
                            GithubUpdateManager.UpdateChannel.WEEKLY,
                            GithubUpdateManager.UpdateChannel.TESTING
                        )) {
                            SettingsLabel("HOME LAUNCHER (FAMILY LABS)")
                            var launcherEnabled by remember {
                                mutableStateOf(LauncherAppsManager.isHomeLauncherAliasEnabled(context))
                            }
                            SettingsChoiceRow(
                                name = "Home Launcher Role",
                                valueText = if (launcherEnabled) "Active (Enabled)" else "Inactive (Disabled)",
                                onPrev = {
                                    val next = !launcherEnabled
                                    LauncherAppsManager.setHomeLauncherAliasEnabled(context, next)
                                    launcherEnabled = next
                                },
                                onNext = {
                                    val next = !launcherEnabled
                                    LauncherAppsManager.setHomeLauncherAliasEnabled(context, next)
                                    launcherEnabled = next
                                }
                            )
                            SettingsActionRow(
                                name = "Default Home App Settings",
                                valueText = "Open Android default home application picker",
                                onClick = { LauncherAppsManager.openHomeSettings(context) }
                            )
                            SettingsActionRow(
                                name = "Run First-Run Setup Wizard",
                                valueText = "Welcome, GlzHub pairing & initial sync",
                                onClick = onOpenSetupWizard
                            )
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
            }

            // DirecTV HD Bottom Action Bar
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DtvChrome.TopBarGradient)
            ) {
                Box(Modifier.fillMaxWidth().height(1.dp).background(DtvChrome.Divider))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.End)
                ) {
                    TvSettingsButton(
                        label = strings.close,
                        onClick = onDismiss
                    )
                    TvSettingsButton(
                        label = strings.saveAndApply,
                        primary = true,
                        onClick = {
                            onSave(
                                playlistValue.trim(), epgValue.trim(), headerValue.trim(),
                                weatherLocationValue.trim().ifBlank { DEFAULT_WEATHER_LOCATION },
                                normalizeViewerName(guestNameValue),
                                connectionLabelValue.trim(), ispNameValue.trim(),
                                themeValue, captionsValue, languageValue.trim(), osdTimeoutValue,
                                screensaverTimeoutValue,
                                autoUpdateValue, wifiOnlyValue, autoStartValue, resumeLastValue,
                                startDestinationValue, updateChannelValue,
                                appLanguageValue
                            )
                        },
                        enabled = playlistValue.startsWith("http")
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun TvSettingsButton(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    primary: Boolean? = null,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isPrimary = primary ?: (
        label.contains("Save", ignoreCase = true) ||
            label.contains("Guardar", ignoreCase = true) ||
            label.contains("Sync", ignoreCase = true) ||
            label.contains("Sincronizar", ignoreCase = true) ||
            label.contains("Generate", ignoreCase = true) ||
            label.contains("Generar", ignoreCase = true)
        )
    val bg = when {
        focused && isPrimary -> Color.White
        focused -> Color.Black
        isPrimary -> DtvChrome.ElectricBlue
        else -> Color(0xFF171B22)
    }
    val fg = when {
        focused && isPrimary -> Color.Black
        focused -> Color.White
        isPrimary -> Color.White
        else -> DtvChrome.PrimaryText
    }
    val borderColor = when {
        focused -> DtvChrome.ElectricBlue
        isPrimary -> DtvChrome.ElectricBlue
        else -> DtvChrome.Divider
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, borderColor, RoundedCornerShape(3.dp))
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { keyEvent ->
                if (enabled && keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            onClick()
                            return@onKeyEvent true
                        }
                    }
                }
                false
            }
            .clickable(enabled = enabled, interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp)
    ) {
        Text(
            label,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun ProtectedSourceField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    help: String = "",
    enabled: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
    modifier: Modifier = Modifier
) {
    var editing by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(editing) {
        if (editing) {
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .tvFocusableWithPhysics(
                shape = RoundedCornerShape(4.dp),
                focusedScale = 1.01f,
                glowColor = DtvChrome.ElectricBlue,
                onFocusChange = {
                    focused = it
                    if (!it) editing = false
                }
            )
            .clickable(enabled = enabled) { editing = true },
        shape = RoundedCornerShape(4.dp),
        color = if (focused) Color.Black else Color(0xFF13171E),
        border = BorderStroke(if (focused) 2.dp else 1.dp, if (focused) DtvChrome.ElectricBlue else DtvChrome.Divider)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .focusProperties { canFocus = editing },
            label = { Text(label, fontWeight = FontWeight.SemiBold) },
            readOnly = !editing,
            enabled = enabled,
            singleLine = singleLine,
            minLines = minLines,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = DtvChrome.ElectricBlue,
                focusedLabelColor = DtvChrome.ElectricBlueSoft,
                cursorColor = DtvChrome.ElectricBlue,
                unfocusedBorderColor = Color.Transparent
            ),
            supportingText = {
                Text(
                    when {
                        editing -> "Keyboard active · Press Back when done editing"
                        focused -> "Press OK to edit${help.takeIf(String::isNotBlank)?.let { " · $it" }.orEmpty()}"
                        help.isNotBlank() -> help
                        else -> "Press OK to edit"
                    },
                    color = if (focused) DtvChrome.ElectricBlueSoft else DtvChrome.SecondaryText
                )
            }
        )
    }
}

@Composable
private fun SettingsLabel(value: String) {
    DrawerSectionLabel(value)
}

private fun normalizeViewerName(raw: String?): String =
    raw?.trim()?.takeIf { it.isNotEmpty() && !it.equals("Guest", ignoreCase = true) } ?: "Viewer"

private fun toggleFavorite(values: Set<String>, id: String) =
    if (id in values) values - id else values + id

private fun channelNumberValue(value: String): Double =
    value.trim().toDoubleOrNull()
        ?: Regex("\\d+(?:\\.\\d+)?").find(value)?.value?.toDoubleOrNull()
        ?: Double.MAX_VALUE

private fun fetchNetworkInfo(
    context: Context,
    prefs: SharedPreferences,
    client: OkHttpClient
): NetworkInfo {
    val connectivity = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val capabilities = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
    val detectedConnection = when {
        capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi: Connected"
        capabilities?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true ->
            "Ethernet: Connected"
        else -> "Network: Connected"
    }
    val connection = prefs.getString("custom_connection_label", null)
        ?.trim()?.takeIf(String::isNotBlank) ?: detectedConnection
    val configuredIsp = prefs.getString("custom_isp_name", null)
        ?.trim()?.takeIf(String::isNotBlank)
    val rawIsp = configuredIsp ?: runCatching {
        JSONObject(fetchText(client, "https://ipwho.is/", emptyMap()))
            .optJSONObject("connection")
            ?.optString("isp")
            ?.takeIf(String::isNotBlank)
    }.getOrNull() ?: "Internet connected"
    val isp = when {
        rawIsp.contains("charter", ignoreCase = true) ||
            rawIsp.contains("spectrum", ignoreCase = true) -> "Charter Spectrum"
        rawIsp.contains("t-mobile", ignoreCase = true) ||
            rawIsp.contains("tmobile", ignoreCase = true) -> "T-Mobile 5G Home"
        else -> rawIsp
    }
    return NetworkInfo(connection, isp)
}

private fun fetchText(client: OkHttpClient, url: String, headers: Map<String, String>): String {
    val request = Request.Builder().url(url).apply {
        headers.forEach { (name, value) -> header(name, value) }
    }.build()
    client.newCall(request).execute().use {
        check(it.isSuccessful) { "HTTP ${it.code}" }
        val bytes = it.body?.bytes() ?: error("Empty response")
        if (bytes.isEmpty()) error("Empty response")
        val isGzip = bytes.size >= 2 &&
            bytes[0].toInt() and 0xff == 0x1f &&
            bytes[1].toInt() and 0xff == 0x8b
        return if (isGzip) {
            GZIPInputStream(ByteArrayInputStream(bytes)).bufferedReader(Charsets.UTF_8).use { reader ->
                reader.readText()
            }
        } else {
            bytes.toString(Charsets.UTF_8)
        }
    }
}

/** True on cellular or other metered connections (respects the "Wi-Fi only updates" setting). */
private fun isMeteredConnection(context: Context): Boolean = runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    cm.isActiveNetworkMetered
}.getOrDefault(false)
