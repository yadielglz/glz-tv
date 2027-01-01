@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.glztv.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.glztv.app.data.EpgRepository
import com.glztv.app.data.OpenSubtitlesRepository
import com.glztv.app.data.PlaylistRepository
import com.glztv.app.data.PreferencesRepository
import com.glztv.app.data.SportsGame
import com.glztv.app.data.SportsScoreboardRepository
import com.glztv.app.data.WeatherRepository
import com.glztv.app.data.createPermissiveOkHttpClient
import com.glztv.app.launcher.LauncherAppsManager
import com.glztv.app.model.NetworkInfo
import com.glztv.app.model.TrafficIncident
import com.glztv.app.model.WeatherInfo
import com.glztv.app.player.HomeBackExitAction
import com.glztv.app.player.PlaybackControlState
import com.glztv.app.player.PlaybackErrorCategorizer
import com.glztv.app.player.PlaybackLifecyclePolicy
import com.glztv.app.player.PlaybackPerformance
import com.glztv.app.player.RadioPlayerController
import com.glztv.app.player.RecentChannelManager
import com.glztv.app.player.SpeedTestResult
import com.glztv.app.player.StreamHealthManager
import com.glztv.app.player.TrackPreferenceManager
import com.glztv.app.player.VideoPlayer
import com.glztv.app.ui.GlzTvApp
import com.glztv.app.ui.components.DtvSportsTickerBar
import com.glztv.app.ui.components.ExitAppConfirmationDialog
import com.glztv.app.ui.components.LiveMiniPlayerOverlay
import com.glztv.app.ui.components.StreamSpeedTestDialog
import com.glztv.app.ui.components.TickerDisplayOptions
import com.glztv.app.ui.components.UpdateModalDialog
import com.glztv.app.ui.i18n.LocalGlzStrings
import com.glztv.app.ui.mobile.GlzMobileRoot
import com.glztv.app.ui.mobile.MobileSettings
import com.glztv.app.ui.mobile.MobileSettingsScreen
import com.glztv.app.ui.navigation.AppSection
import com.glztv.app.ui.screens.AmbientScreensaverScreen
import com.glztv.app.ui.screens.AppsScreen
import com.glztv.app.ui.screens.GlzSplashScreen
import com.glztv.app.ui.screens.GoogleTvGuideScreen
import com.glztv.app.ui.components.SideMenu
import com.glztv.app.ui.components.sideMenuWidth
import com.glztv.app.ui.components.LookChip
import com.glztv.app.ui.components.SideMenuHeader
import com.glztv.app.ui.screens.CeibaHomeScreen
import com.glztv.app.ui.screens.FlamboyanHomeScreen
import com.glztv.app.ui.screens.HomePlace
import com.glztv.app.ui.screens.MaleconHomeScreen
import com.glztv.app.ui.screens.PaseoHomeScreen
import com.glztv.app.ui.screens.TideHomeScreen
import com.glztv.app.ui.theme.GlzLayout
import com.glztv.app.ui.theme.GlzLayouts
import com.glztv.app.ui.screens.GoogleTvHomeScreen
import com.glztv.app.ui.screens.GuestProfileScreen
import com.glztv.app.ui.screens.ImmersivePlayerScreen
import com.glztv.app.ui.screens.MoviePlaybackScreen
import com.glztv.app.ui.screens.MoviesScreen
import com.glztv.app.ui.screens.MultiViewScreen
import com.glztv.app.ui.screens.RadioScreen
import com.glztv.app.ui.screens.SettingsDialog
import com.glztv.app.ui.screens.SportsBarKioskScreen
import com.glztv.app.ui.screens.SportsScreen
import com.glztv.app.ui.screens.WeatherScreen
import com.glztv.app.ui.screens.startSection
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvNavTab
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.DtvTopCommandBar
import com.glztv.app.ui.theme.LivePipNavState
import com.glztv.app.ui.theme.LocalLivePipNav
import com.glztv.app.ui.theme.LocalTvViewport
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val deepLinkChannelId = mutableStateOf<String?>(null)
    private val networkPermissionRevision = mutableStateOf(0)

    /** Phone or TV, chosen in setup or GLZ Hub: starts over in the other layout as soon as it changes. */
    private val layoutChoiceListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { saved, key ->
        // A theme or accent chosen in the Hub: repaint at once.
        if (key == GlzLayouts.PREF_KEY) runOnUiThread { GlzLayouts.load(saved) }
        if (key == GlzLooks.PREF_KEY) runOnUiThread { GlzLooks.load(saved) }
        if (key == GlzHubManager.APP_TYPE) runOnUiThread {
            if (!isFinishing && !isDestroyed &&
                DeviceFormFactor.chosenLayoutIsPhone(this) != DeviceFormFactor.isMobileExperience(this)
            ) recreate()
        }
    }

    override fun onDestroy() {
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).unregisterOnSharedPreferenceChangeListener(layoutChoiceListener)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Before anything is drawn: only the phone theme has a status bar.
        val phoneLayout = DeviceFormFactor.startLayout(this)
        setTheme(if (phoneLayout) R.style.Theme_GlzTv_Phone else R.style.Theme_GlzTv)
        super.onCreate(savedInstanceState)
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).registerOnSharedPreferenceChangeListener(layoutChoiceListener)
        if (phoneLayout) {
            runCatching { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
            // Before the first frame, so nothing jumps when the bars come in.
            enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
            @Suppress("DEPRECATION") // How Android 10 and older report the keyboard's height.
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        } else {
            // Coming from the phone layout, the activity would keep its upright lock.
            runCatching { requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
            applyImmersiveFullscreen()
        }
        GlzBackgroundSync.schedule(applicationContext)
        deepLinkChannelId.value = intent?.data?.takeIf { it.host == "channel" }?.lastPathSegment
        // App font (Settings → Font) is loaded before the first frame so nothing flashes in another one.
        com.glztv.app.ui.theme.GlzLooks.load(getSharedPreferences(PreferencesRepository.FILE_NAME, MODE_PRIVATE))
        com.glztv.app.ui.theme.GlzLayouts.load(getSharedPreferences(PreferencesRepository.FILE_NAME, MODE_PRIVATE))
        com.glztv.app.ui.theme.GlzModuleThemes.load(getSharedPreferences(PreferencesRepository.FILE_NAME, MODE_PRIVATE))
        com.glztv.app.ui.theme.GlzFonts.load(getSharedPreferences(PreferencesRepository.FILE_NAME, MODE_PRIVATE))
        setContent {
            if (DeviceFormFactor.isMobileExperience(this)) PhoneBars()
            GlzTvApp(deepLinkChannelId.value, networkPermissionRevision.value)
        }
        requestWifiIdentityPermission()
    }

    /**
     * Phones draw edge to edge: both system bars stay visible and see-through, and each screen pads itself with
     * statusBarsPadding/navigationBarsPadding. Their icons are dark on the light look and light on the others.
     */
    @Composable
    private fun PhoneBars() {
        val light = com.glztv.app.ui.theme.GlzLooks.palette.isLight
        androidx.compose.runtime.LaunchedEffect(light) {
            val clear = android.graphics.Color.TRANSPARENT
            val style = if (light) SystemBarStyle.light(clear, android.graphics.Color.argb(0x66, 0, 0, 0)) else SystemBarStyle.dark(clear)
            enableEdgeToEdge(style, style)
        }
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

    override fun onPause() {
        GithubUpdateManager.appOnScreen = false
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        GithubUpdateManager.appOnScreen = true
        GithubUpdateManager.pendingConfirm?.let { confirm ->
            GithubUpdateManager.pendingConfirm = null
            runCatching { startActivity(confirm) }
        }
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
    var showOldAppRemoval by remember { mutableStateOf(false) }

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
            startSection(prefs.getString(START_DESTINATION, null))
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
    // The screensaver came from the sleep timer: the TV may go to sleep.
    var sleepTimerEnded by remember { mutableStateOf(false) }
    LaunchedEffect(showScreensaver) { if (!showScreensaver) sleepTimerEnded = false }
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
                sleepTimerEnded = true
                showScreensaver = true
                break
            }
            sleepTimerRemainingMin = ((remainingMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
            delay(15_000L)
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
        val phoneApp = DeviceFormFactor.updatesWithPhoneFile(context)
        return runCatching {
            withContext(Dispatchers.IO) { GithubUpdateManager.check(client, channel, isMobileBuild = phoneApp) }
        }.fold(
            onSuccess = { update ->
                availableUpdate = update
                val state = when {
                    update == null -> GithubUpdateManager.UpdateState.CURRENT
                    !GithubUpdateManager.canInstall(context) -> GithubUpdateManager.UpdateState.NO_PERMISSION
                    update.version == readyUpdateVersion -> GithubUpdateManager.UpdateState.READY
                    else -> GithubUpdateManager.UpdateState.AVAILABLE
                }
                GithubUpdateManager.noteState(prefs, state, update?.version.orEmpty())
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
            GithubUpdateManager.noteState(prefs, GithubUpdateManager.UpdateState.NO_PERMISSION, update.version)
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
            }.getOrElse {
                GithubUpdateManager.noteState(prefs, GithubUpdateManager.UpdateState.FAILED, update.version, "Download failed: ${it.message}")
                return "Update download failed: ${it.message}"
            }
        }
        readyUpdateApk = apk
        readyUpdateVersion = update.version
        GithubUpdateManager.noteState(prefs, GithubUpdateManager.UpdateState.READY, update.version)
        if (!installNow) return "Version ${update.version} downloaded · Restart to update"
        return runCatching {
            withContext(Dispatchers.IO) { GithubUpdateManager.installUpdate(context, apk, update.version) }
            "Installing ${update.version} · GlzTV will restart"
        }.getOrElse {
            GithubUpdateManager.noteState(prefs, GithubUpdateManager.UpdateState.FAILED, update.version, it.message.orEmpty())
            "Update install failed: ${it.message}"
        }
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
            if (error is HubNotPairedException && GlzHubManager.pairingCode(prefs) == null) hubStatus = "Not connected"
            runCatching {
                report(
                    100,
                    if (error is HubNotPairedException) error.message.orEmpty()
                    else if (BuildConfig.DEBUG) "Sync failed · ${error.message}" else "Sync didn't finish — try again",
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

    val isMobileExperience = remember(context) { DeviceFormFactor.isMobileExperience(context) }
    // A stream that buffers or reconnects is still on: letting go there brought Android's screensaver up over ours.
    val keepScreenAwake = radioState.isOn || section == AppSection.SportsBarKiosk ||
        (!isMobileExperience && liveStreamChannel != null) ||
        (section == AppSection.Home && keepAwakeAtHome) ||
        ownScreensaverKeepsAwake(
            isTv = !isMobileExperience,
            timeoutMinutes = screensaverTimeoutMinutes,
            showing = showScreensaver,
            canStart = !isVideoPlaybackActive && !showSettings && !showSpeedTestDialog && !showFirstRunSetup,
            fellAsleep = sleepTimerEnded
        )
    DisposableEffect(keepScreenAwake) {
        val window = (context as? Activity)?.window
        if (keepScreenAwake) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            if (keepScreenAwake) window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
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
    // The app had another id until October 2026, so the old one stays beside this one. Home offers to remove it, once this
    // app is paired and has its settings, and never over a picture.
    val mayOfferOldAppRemoval = !isMobileExperience && section == AppSection.Home && !isVideoPlaybackActive && !showSplash && !showSettings &&
        !showYouModal && !showUpdateModal && !isForceUpdate && !showSpeedTestDialog && !showFirstRunSetup && !showScreensaver
    LaunchedEffect(mayOfferOldAppRemoval) {
        if (!mayOfferOldAppRemoval) showOldAppRemoval = false
        while (mayOfferOldAppRemoval) {
            delay(2_000L)
            showOldAppRemoval = withContext(Dispatchers.IO) { OldAppRemoval.isDue(context, prefs) }
        }
    }
    // "Update automatically" on a TV: a downloaded update installs itself while nobody is using the TV. Android 11 and
    // older always ask first, so there the update window opens instead, once a day and never over a picture.
    val updateBusy = isVideoPlaybackActive || radioPlaying || showSettings || showSpeedTestDialog || showFirstRunSetup || showYouModal
    LaunchedEffect(updateReady, updateBusy, showScreensaver) {
        if (!updateReady || updateBusy || DeviceFormFactor.isMobileExperience(context)) return@LaunchedEffect
        while (prefs.getBoolean(AUTO_UPDATE_CHECK, true)) {
            delay(30_000L)
            val now = System.currentTimeMillis()
            if (now - prefs.getLong("update_last_try", 0L) < 24 * 60 * 60_000L) continue
            if (GithubUpdateManager.installsSilently(context)) {
                if (!GithubUpdateManager.mayInstallNow(showScreensaver, false, now - lastUserInteractionTime)) continue
                prefs.edit().putLong("update_last_try", now).apply()
                prepareAppUpdate(installNow = true)
            } else if (!showScreensaver) {
                prefs.edit().putLong("update_last_try", now).apply()
                GithubUpdateManager.noteState(prefs, GithubUpdateManager.UpdateState.WAITING_OK, availableUpdate?.version.orEmpty())
                showUpdateModal = true
            }
        }
    }
    // Crashes of earlier runs go to the Hub once the network has had a moment.
    LaunchedEffect(Unit) {
        delay(20_000L)
        withContext(Dispatchers.IO) { runCatching { ProblemReports.sendKept(context, prefs, client) } }
    }
    val resumeChannel = remember(ordered, recentRevision) {
        prefs.getString(LAST_CHANNEL_ID, null)?.let { id -> ordered.firstOrNull { it.id == id } }
    }
    val managedEntertainmentApps = remember(visibleAppPackages, appVisibilityManaged) {
        if (!appVisibilityManaged) EntertainmentApps
        else EntertainmentApps.filter { it.packageName in visibleAppPackages }
    }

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
    // The guide has no picture behind it: the channel keeps playing for its sound, which spares weak boxes a full
    // screen of video under a full screen of guide.
    val themeLayout = if (isMobileExperience) GlzLayout.Caribe else GlzLayouts.current
    // Tide is the exception: there the picture stays on, full screen, behind Home and the guide.
    val isLiveBackdrop = persistentLiveChannel != null && !immersive && themeLayout == GlzLayout.Tide &&
        (section == AppSection.Live || section == AppSection.Home)
    val isLiveBehindGuide = persistentLiveChannel != null && !immersive && !isLiveBackdrop &&
        (section == AppSection.Live || (section == AppSection.Home && themeLayout.hasSideMenu))
    // Home shows the live channel inside its big card, so there is no floating player there.
    val isLiveHomeCard = persistentLiveChannel != null && section == AppSection.Home && !immersive && !isLiveBehindGuide && !isLiveBackdrop
    // Every Home can mute the channel that goes on playing, wherever its picture is.
    val isLiveOnHome = persistentLiveChannel != null && section == AppSection.Home && !immersive
    var homeLiveFrame by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val isLivePip = persistentLiveChannel != null && !isLiveFullscreen && !isLiveBehindGuide && !isLiveHomeCard && !isLiveBackdrop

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
    BackHandler(enabled = !showSettings && !showYouModal && !immersive && pendingExitDialog == null) {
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
    val tickerContext = remember(weatherLocation, channels.size) {
        com.glztv.app.ui.components.TickerContext(
            stateCode = com.glztv.app.ui.components.tickerStateCode(weatherLocation),
            includePuertoRico = com.glztv.app.ui.components.lineupHasPuertoRico(
                channels.asSequence().map { "${it.group} ${it.name}" }
            ),
            channels = channels
        )
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalLivePipNav provides livePipNav,
        com.glztv.app.ui.components.LocalScreenCovered provides (showSettings || showYouModal || showUpdateModal || showOldAppRemoval || showSpeedTestDialog || showFirstRunSetup || showScreensaver),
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
            fun toggleCaptions() {
                captionsEnabled = !captionsEnabled
                prefs.edit().putBoolean(CAPTIONS_ENABLED, captionsEnabled).apply()
            }
            fun phoneResumeSec(id: String): Int =
                if (movieRestartOverride) 0
                else vodProgress[id]?.takeIf { !it.completed && it.positionSec >= 10 }?.positionSec ?: 0
            GlzMobileRoot(
                channels = ordered,
                guide = guide,
                sportsGames = sportsGames,
                movies = managedMovies,
                vodProgress = vodProgress,
                radioStations = radioStations,
                radio = radioState,
                favorites = favorites,
                recentChannels = remember(recentRevision, channels.size) {
                    recentChannelManager.recentIds().mapNotNull { id ->
                        channels.firstOrNull { it.id == id }
                    }
                },
                weather = weather,
                loading = loading,
                hasUpdate = availableUpdate != null,
                captionsEnabled = captionsEnabled,
                sleepTimerRemainingMinutes = sleepTimerRemainingMin,
                liveChannel = liveStreamChannel,
                playerExpanded = playerActive,
                selectedMovie = selectedMovie,
                onWatchChannel = { tuneChannel(it) },
                onPreviousChannel = {
                    selected?.id
                        ?.let { recentChannelManager.previousId(it) }
                        ?.let { id -> channels.firstOrNull { it.id == id } }
                        ?.let { tuneChannel(it) }
                },
                onExpandPlayer = { playerActive = true },
                onMinimizePlayer = { playerActive = false },
                onCloseLive = { stopLiveStream(reportIdle = true) },
                onPlayMovie = { movie, fromStart ->
                    stopRadio()
                    stopLiveStream()
                    movieRestartOverride = fromStart
                    selectedMovie = movie
                },
                onExitMoviePlayer = {
                    selectedMovie = null
                    movieRestartOverride = false
                    GlzHubManager.reportActivity(prefs, "idle")
                },
                onPlayRadio = ::playRadioStation,
                onToggleRadioPlayPause = ::toggleRadioPlayPause,
                onStopRadio = ::stopRadio,
                onToggleFavorite = ::handleToggleFavorite,
                onToggleCaptions = ::toggleCaptions,
                onCycleSleepTimer = { cycleSleepTimer() },
                onOpenSettings = { showSettings = true },
                videoPlayerSlot = { ch, controlState, mini, mod ->
                    VideoPlayer(
                        channel = ch,
                        captionsEnabled = captionsEnabled && !mini,
                        captionLanguage = captionLanguage,
                        modifier = mod,
                        controlState = controlState,
                        showMessages = !mini,
                        onPlaybackReady = {
                            scope.launch(Dispatchers.IO) { ProblemReports.channelBack(context, prefs, client, ch) }
                        },
                        onStreamUnavailable = { failed ->
                            scope.launch(Dispatchers.IO) { ProblemReports.channelDown(context, prefs, client, failed, controlState?.diagnostics?.lastError) }
                        }
                    )
                },
                youtubeResumeSec = { id -> phoneResumeSec(id) },
                onYouTubeProgress = ::handleVodProgressUpdate,
                moviePlayerSlot = { movie, controlState, mod ->
                    // Read once: progress is saved while the movie plays and must not move the starting point.
                    val savedSec = remember(movie.id) { phoneResumeSec(movie.id) }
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
                        .background(DtvChrome.ScreenBg)
                        .border(
                            width = if (livePipFocused) 2.5.dp else 1.25.dp,
                            color = if (livePipFocused) DtvChrome.ElectricBlue else DtvChrome.ElectricBlueSoft.copy(alpha = 0.60f),
                            shape = pipShape
                        )
                } else if (isLiveHomeCard) {
                    Modifier
                        .zIndex(0f)
                        .layout { measurable, constraints ->
                            // Follows the card while Home scrolls; parked at 1 px when the card isn't placed yet.
                            val f = homeLiveFrame
                            val w = f?.width?.toInt()?.coerceAtLeast(1) ?: 1
                            val h = f?.height?.toInt()?.coerceAtLeast(1) ?: 1
                            val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, h))
                            layout(constraints.maxWidth, constraints.maxHeight) {
                                p.place(f?.left?.toInt() ?: 0, f?.top?.toInt() ?: 0)
                            }
                        }
                        .background(Color.Black)
                } else if (isLiveBehindGuide) {
                    // Not gone, only tiny and covered: taking the picture away and back would interrupt the sound.
                    Modifier.zIndex(0f).size(width = 16.dp, height = 9.dp)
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
                    muted = (isLivePip || isLiveOnHome) && livePipMuted,
                    createMediaSession = true,
                    keepScreenOn = isLiveFullscreen || isLiveBehindGuide || (isLiveBackdrop && section == AppSection.Live),
                    cropVideo = isLivePip || isLiveHomeCard,
                    behindWindow = true,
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
                            scope.launch(Dispatchers.IO) { ProblemReports.channelBack(context, prefs, client, persistentLiveChannel) }
                        }
                    },
                    onStreamUnavailable = { failedChannel ->
                        if (failedChannel.id == persistentLiveChannel.id) {
                            liveUnavailableChannelId = failedChannel.id
                        }
                        streamHealth.markUnavailable(failedChannel)
                        scope.launch(Dispatchers.IO) {
                            ProblemReports.channelDown(context, prefs, client, failedChannel, livePlaybackControls.diagnostics?.lastError)
                        }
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
    ) { padding ->
        var topBarNow by remember { mutableStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) {
            while (true) {
                delay(30_000L)
                topBarNow = System.currentTimeMillis()
            }
        }
        val openSection: (DtvNavTab) -> Unit = { tab ->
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
        }
        val sharedDtvTopBar: @Composable (DtvNavTab) -> Unit = { activeTab ->
            if (themeLayout.hasSideMenu) SideMenuHeader(
                // Apps has its own title on the page.
                if (activeTab == DtvNavTab.Apps) "" else activeTab.label, topBarNow, weather,
                Modifier.padding(start = if (activeTab == DtvNavTab.Guide) 21.dp else 36.dp, end = 36.dp, top = 21.dp)
            ) {
                // With the menu at the side, this is the D-pad's way into the floating player.
                LocalLivePipNav.current?.let { pip ->
                    LookChip(
                        "Live ${pip.channelNumber.ifBlank { pip.channelName.take(10) }}", pip.onExpand, height = 28.dp,
                        modifier = Modifier.focusRequester(livePipPillFocusRequester).onPreviewKeyEvent { e ->
                            val down = e.nativeKeyEvent.keyCode == KeyEvent.KEYCODE_DPAD_DOWN && e.nativeKeyEvent.action == KeyEvent.ACTION_DOWN
                            if (down) pip.onFocusPip()
                            down
                        }
                    )
                }
            } else DtvTopCommandBar(
                activeTab = activeTab,
                nowMillis = topBarNow,
                weather = weather,
                hasUpdate = availableUpdate != null,
                updateReady = updateReady,
                showMoviesTab = managedMovies.isNotEmpty(),
                sportsBarKioskEnabled = sportsBarKioskEnabled,
                onSelectTab = openSection,
                onOpenUpdate = { showUpdateModal = true },
                onOpenSettings = { showSettings = true },
                livePipPillFocusRequester = livePipPillFocusRequester
            )
        }
        // Malecon's menu, along the bottom of Home and of the guide.
        val maleconPlaces = listOfNotNull(
            HomePlace("All channels") { openSection(DtvNavTab.Guide) },
            HomePlace("Sports") { openSection(DtvNavTab.Sports) },
            HomePlace("VOD") { openSection(DtvNavTab.Movies) }.takeIf { managedMovies.isNotEmpty() },
            HomePlace("Radio") { openSection(DtvNavTab.Radio) },
            HomePlace("Apps") { openSection(DtvNavTab.Apps) },
            HomePlace("Weather") { openSection(DtvNavTab.Weather) },
            HomePlace("Sports Bar") { openSection(DtvNavTab.SportsBar) }.takeIf { sportsBarKioskEnabled },
            HomePlace("Wi-Fi") { showYouModal = true }.takeIf { !guestExperience.wifiName.isNullOrBlank() },
            HomePlace("Settings") { showSettings = true },
            HomePlace(if (updateReady) "Restart to update" else "Update") { showUpdateModal = true }.takeIf { availableUpdate != null }
        )
        val sideMenuPanel: @Composable () -> Unit = { SideMenu(
            active = when (section) {
                AppSection.Home -> DtvNavTab.Home
                AppSection.Live -> DtvNavTab.Guide
                AppSection.Sports -> DtvNavTab.Sports
                AppSection.Movies -> DtvNavTab.Movies
                AppSection.Weather -> DtvNavTab.Weather
                else -> DtvNavTab.Apps
            },
            showMovies = managedMovies.isNotEmpty(),
            sportsBarEnabled = sportsBarKioskEnabled,
            updateLabel = if (availableUpdate == null) null else if (updateReady) "Restart to update" else "Update",
            onSelect = openSection,
            onOpenUpdate = { showUpdateModal = true },
            onOpenSettings = { showSettings = true }
        ) }
        // Home draws the menu itself, so that the ticker under it takes the whole width.
        val sideMenu = themeLayout.hasSideMenu && !immersive && section != AppSection.Home
        if (sideMenu) sideMenuPanel()
        Box(Modifier.fillMaxSize().padding(start = if (sideMenu) sideMenuWidth else 0.dp)) {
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
                    reminders = reminders,
                    onToggleReminder = ::handleToggleReminder,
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
                    topBar = { sharedDtvTopBar(DtvNavTab.Guide) },
                    liveBehind = persistentLiveChannel.takeIf { isLiveBackdrop },
                    places = listOf(HomePlace("Home") { openSection(DtvNavTab.Home) }) + maleconPlaces,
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

                val homeLive = persistentLiveChannel?.takeIf { isLiveOnHome }?.let { live ->
                    com.glztv.app.ui.screens.HomeLiveState(
                        channel = live,
                        muted = livePipMuted,
                        onExpand = {
                            livePipMuted = false
                            selected = live
                            section = AppSection.Live
                            playerActive = true
                        },
                        onToggleMute = { livePipMuted = !livePipMuted },
                        onStop = {
                            runCatching { homeActionFocusRequester.requestFocus() }
                            closeLivePip()
                        },
                        onFrame = { homeLiveFrame = it }
                    )
                }
                val homeRecent = remember(recentRevision, channels.size) {
                    recentChannelManager.recentIds().mapNotNull { id -> channels.firstOrNull { it.id == id } }
                }
                val watchFromHome: (Channel) -> Unit = { channel ->
                    stopRadio()
                    section = AppSection.Live
                    tuneChannel(channel)
                }
                val homeBottomBar: @Composable () -> Unit = {
                    currentRadioStation?.let { station ->
                        com.glztv.app.ui.components.HomeRadioPlayerBar(
                            station = station, isPlaying = radioPlaying, playbackState = radioState,
                            onTogglePlayPause = { toggleRadioPlayPause() }, onStop = { stopRadio() }
                        )
                    }
                    if (sportsTickerEnabled) DtvSportsTickerBar(
                        games = sportsGames, weather = weather, trafficIncidents = trafficIncidents,
                        headlines = newsHeadlines, options = tickerOptions, showBrand = false
                    )
                }
                if (themeLayout.hasSideMenu) CeibaHomeScreen(
                    channels = ordered, guide = guide, sportsGames = sportsGames,
                    resumeChannel = liveStreamChannel ?: resumeChannel, favorites = favorites, recentChannels = homeRecent,
                    experience = guestExperience, weather = weather, trafficIncidents = trafficIncidents, liveState = homeLive,
                    onWatchChannel = watchFromHome,
                    onOpenWeather = { openSection(DtvNavTab.Weather) },
                    onOpenProfile = { showYouModal = true },
                    menu = sideMenuPanel, bottomBar = homeBottomBar, firstFocus = homeActionFocusRequester
                ) else if (themeLayout == GlzLayout.Flamboyan) FlamboyanHomeScreen(
                    channels = ordered, guide = guide, sportsGames = sportsGames,
                    resumeChannel = liveStreamChannel ?: resumeChannel, favorites = favorites, recentChannels = homeRecent,
                    experience = guestExperience, weather = weather, trafficIncidents = trafficIncidents, liveState = homeLive,
                    reminders = reminders, onToggleReminder = ::handleToggleReminder,
                    onWatchChannel = watchFromHome,
                    onOpenWeather = { openSection(DtvNavTab.Weather) },
                    onOpenProfile = { showYouModal = true },
                    topBar = { sharedDtvTopBar(DtvNavTab.Home) },
                    bottomBar = homeBottomBar, firstFocus = homeActionFocusRequester
                ) else if (themeLayout == GlzLayout.Tide) TideHomeScreen(
                    channels = ordered, guide = guide, sportsGames = sportsGames,
                    resumeChannel = liveStreamChannel ?: resumeChannel, favorites = favorites, recentChannels = homeRecent,
                    experience = guestExperience, trafficIncidents = trafficIncidents, liveState = homeLive,
                    onWatchChannel = watchFromHome,
                    onOpenProfile = { showYouModal = true },
                    topBar = { sharedDtvTopBar(DtvNavTab.Home) },
                    bottomBar = homeBottomBar, firstFocus = homeActionFocusRequester
                ) else if (themeLayout == GlzLayout.Malecon) MaleconHomeScreen(
                    channels = ordered, guide = guide, sportsGames = sportsGames,
                    resumeChannel = liveStreamChannel ?: resumeChannel, favorites = favorites, recentChannels = homeRecent,
                    weather = weather, liveState = homeLive,
                    reminders = reminders, onToggleReminder = ::handleToggleReminder,
                    onWatchChannel = watchFromHome,
                    places = maleconPlaces,
                    bottomBar = homeBottomBar, firstFocus = homeActionFocusRequester
                ) else if (themeLayout == GlzLayout.Paseo) PaseoHomeScreen(
                    channel = liveStreamChannel ?: resumeChannel ?: ordered.firstOrNull(), guide = guide, sportsGames = sportsGames,
                    weather = weather, liveState = homeLive,
                    onWatchChannel = watchFromHome, onOpenGuide = { openSection(DtvNavTab.Guide) },
                    before = com.glztv.app.ui.screens.paseoBefore(managedMovies.size, ordered.size, openSection),
                    after = com.glztv.app.ui.screens.paseoAfter(
                        sportsGames.count { it.isLive }, sportsBarKioskEnabled, guestExperience.wifiName.orEmpty(),
                        if (availableUpdate == null) null else if (updateReady) "Restart to update" else "Update", openSection,
                        onOpenWifi = { showYouModal = true }, onOpenSettings = { showSettings = true }, onOpenUpdate = { showUpdateModal = true }
                    ),
                    bottomBar = homeBottomBar, firstFocus = homeActionFocusRequester
                ) else GoogleTvHomeScreen(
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
                    guestName = guestName,
                    experience = guestExperience,
                    weather = weather,
                    onWatchChannel = { channel ->
                        stopRadio()
                        section = AppSection.Live
                        tuneChannel(channel)
                    },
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
                    onOpenProfile = { showYouModal = true },
                    liveState = homeLive,
                    sportsBarKioskEnabled = sportsBarKioskEnabled,
                    onStartSportsBarKiosk = {
                        stopLiveStream()
                        section = AppSection.SportsBarKiosk
                    },
                    previewContent = if (glzHubPreviewChannel != null) {
                        {
                            val overlayActive = showScreensaver || showSettings || showYouModal || showFirstRunSetup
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
                                val overlayActive = showScreensaver || showSettings || showYouModal || showFirstRunSetup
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
                    homeFocusRequester = homeActionFocusRequester,
                    modifier = Modifier.fillMaxSize()
                )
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

    if (showSettings && isMobileExperience) {
        var autoUpdate by remember { mutableStateOf(prefs.getBoolean(AUTO_UPDATE_CHECK, true)) }
        var wifiOnly by remember { mutableStateOf(prefs.getBoolean(WIFI_ONLY_UPDATES, true)) }
        Box(Modifier.fillMaxSize().zIndex(3f)) {
        MobileSettingsScreen(
            settings = MobileSettings(
                captions = captionsEnabled,
                captionLanguage = captionLanguage,
                sleepMinutes = sleepTimerRemainingMin,
                language = appLanguage,
                // hubStatus is read so the row follows a pairing that finishes while this is open.
                hubConnected = remember(hubStatus) { GlzHubManager.isEnrolled(prefs) },
                weatherLocation = weatherLocation,
                hubWeatherLocation = GlzHubManager.activeHubWeatherLocation(prefs),
                autoUpdate = autoUpdate,
                wifiOnly = wifiOnly,
                updateChannel = currentUpdateChannel,
                updateVersion = availableUpdate?.version,
                updateReady = updateReady,
                playlist = prefs.getString(PLAYLIST_URL, DEFAULT_PLAYLIST_URL).orEmpty().ifBlank { DEFAULT_PLAYLIST_URL },
                epg = prefs.getString(EPG_URL, DEFAULT_EPG_URL).orEmpty().ifBlank { DEFAULT_EPG_URL },
                headers = prefs.getString(REQUEST_HEADERS, "").orEmpty()
            ),
            onToggleCaptions = {
                captionsEnabled = !captionsEnabled
                prefs.edit().putBoolean(CAPTIONS_ENABLED, captionsEnabled).apply()
            },
            onCycleSleepTimer = { cycleSleepTimer() },
            onLanguage = { lang ->
                prefs.edit().putString(GlzHubManager.APP_LANGUAGE, lang).apply()
                appLanguage = lang
                onLanguageChanged(lang)
            },
            onWeatherLocation = { place ->
                prefs.edit().putString(WEATHER_LOCATION, place).apply()
                weatherLocation = place
            },
            onUpdatePolicy = { auto, wifi ->
                autoUpdate = auto
                wifiOnly = wifi
                prefs.edit().putBoolean(AUTO_UPDATE_CHECK, auto).putBoolean(WIFI_ONLY_UPDATES, wifi).apply()
            },
            onUpdateChannel = { id ->
                prefs.edit().putString(UPDATE_CHANNEL, id).apply()
                currentUpdateChannel = id
            },
            onSaveSources = { playlist, epg, headers, language ->
                prefs.edit().putString(PLAYLIST_URL, playlist).putString(EPG_URL, epg)
                    .putString(REQUEST_HEADERS, headers).putString(CAPTION_LANGUAGE, language).apply()
                captionLanguage = language
                scope.launch { loadSources() }
            },
            onSync = { progress -> syncEverythingNow(progress) },
            onPair = {
                withContext(Dispatchers.IO) { GlzHubManager.beginEnrollment(prefs, client) }
                    .also { code -> hubStatus = "Pairing code: $code" }
            },
            onCheckForUpdate = { checkForAppUpdate() },
            onOpenUpdate = { showUpdateModal = true },
            onOpenSpeedTest = {
                speedTestTargetUrl = null
                showSpeedTestDialog = true
            },
            onOpenSetup = {
                showSettings = false
                showFirstRunSetup = true
            },
            onDismiss = { showSettings = false }
        )
        }
    } else if (showSettings) {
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
            initialAppType = if (isMobileExperience) "mobile" else "tv",
            onAppTypeSelected = { type -> prefs.edit().putString(GlzHubManager.APP_TYPE, type).apply() },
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
                        keepScreenOn = !sleepTimerEnded,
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

    if (showOldAppRemoval && mayOfferOldAppRemoval) Box(Modifier.fillMaxSize().zIndex(10f)) {
        com.glztv.app.ui.components.OldAppRemovalDialog(
            onRemove = {
                OldAppRemoval.asked(prefs)
                showOldAppRemoval = false
                com.glztv.app.launcher.LauncherAppsManager.uninstallApp(context, com.glztv.app.data.DataMigrationManager.LEGACY_PACKAGE)
            },
            onLater = {
                OldAppRemoval.asked(prefs)
                showOldAppRemoval = false
            }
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
                        if (appLanguage == "es") "Permite que GlzTV instale apps y vuelve a tocar Actualizar." else "Allow GlzTV to install apps, then choose Update now again."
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
                            updateDownloadStatus = "Installing · GlzTV will restart…"
                            // Android 12+: no confirmation, the app restarts on the new version.
                            // Older Android shows the system install prompt.
                            withContext(Dispatchers.IO) { GithubUpdateManager.installUpdate(context, apk, update.version) }
                        }.onFailure {
                            GithubUpdateManager.noteState(prefs, GithubUpdateManager.UpdateState.FAILED, update.version, it.message.orEmpty())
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
            primaryLabel = if (updateReady) (if (appLanguage == "es") "Reiniciar y actualizar" else "Restart to update") else null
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
                color = DtvChrome.CardFill.copy(alpha = 0.94f),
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
                            text = "Starting now",
                            color = DtvChrome.ElectricBlueSoft,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "${alert.programTitle} on ${alert.channelTitle.ifBlank { alert.channelNum.ifBlank { "Live TV" } }}",
                            color = DtvChrome.PrimaryText,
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
                                color = DtvChrome.PrimaryText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Surface(
                        onClick = { activeReminderAlert = null },
                        shape = RoundedCornerShape(4.dp),
                        color = DtvChrome.PrimaryText.copy(alpha = 0.12f)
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
