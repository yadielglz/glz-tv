@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.glztv.app.ui.screens

import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.BuildConfig
import com.glztv.app.DEFAULT_WEATHER_LOCATION
import com.glztv.app.DeviceFormFactor
import com.glztv.app.GithubUpdateManager
import com.glztv.app.data.PreferencesRepository
import com.glztv.app.launcher.LauncherAppsManager
import com.glztv.app.normalizeViewerName
import com.glztv.app.ui.components.TickerDisplayOptions
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.components.keepDpadInside
import com.glztv.app.ui.components.tvFocusableWithPhysics
import com.glztv.app.ui.i18n.GlzStrings
import com.glztv.app.ui.navigation.AppSection
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzModule
import com.glztv.app.ui.theme.GlzModuleTheme
import com.glztv.app.ui.theme.GlzModuleThemes
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.sentenceCase
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.Request

@Composable
internal fun DrawerSectionLabel(text: String) {
    Text(
        text.sentenceCase(), color = DtvChrome.ElectricBlueSoft, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
        maxLines = 1, modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 6.dp)
    )
}

private val OSD_VALUES = listOf(5, 7, 8, 10)

private val START_DESTINATIONS = listOf(
    AppSection.Home to "Home Screen",
    AppSection.Live to "Live TV",
    AppSection.Radio to "Radio",
    AppSection.Weather to "Weather",
    AppSection.Apps to "Apps"
)

private val UPDATE_CHANNEL_IDS = GithubUpdateManager.UpdateChannel.values().map { it.id }

private fun onOff(value: Boolean, language: String = "en") =
    if (language.startsWith("es", ignoreCase = true)) {
        if (value) "Activado" else "Desactivado"
    } else {
        if (value) "On" else "Off"
    }

/** Older versions and the Hub call it "You"; that screen is now the Apps screen. */
private const val LEGACY_YOU_SECTION = "You"

internal fun startSection(saved: String?): AppSection =
    if (saved == LEGACY_YOU_SECTION) AppSection.Apps
    else AppSection.entries.firstOrNull { it.name == saved } ?: AppSection.Home

private fun startDestinationLabel(name: String, language: String = "en"): String {
    val isEs = language.startsWith("es", ignoreCase = true)
    return when (name) {
        AppSection.Home.name -> if (isEs) "Pantalla de Inicio" else "Home Screen"
        AppSection.Live.name -> if (isEs) "TV en Vivo" else "Live TV"
        AppSection.Radio.name -> "Radio"
        AppSection.Weather.name -> if (isEs) "Clima" else "Weather"
        AppSection.Apps.name, LEGACY_YOU_SECTION -> if (isEs) "Aplicaciones" else "Apps"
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
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .focusRing(focused, 10.dp, 2.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (focused) DtvChrome.FocusFill else Color.Transparent)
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
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    name,
                    Modifier.weight(1f),
                    fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
                    fontSize = 17.sp,
                    color = DtvChrome.PrimaryText
                )
                Text(
                    "‹",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = if (focused) DtvChrome.ElectricBlue else DtvChrome.SecondaryText
                )
                Text(
                    valueText,
                    Modifier.padding(horizontal = 12.dp),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (focused) DtvChrome.ElectricBlueSoft else DtvChrome.PrimaryText
                )
                Text(
                    "›",
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = if (focused) DtvChrome.ElectricBlue else DtvChrome.SecondaryText
                )
            }
        }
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
                .padding(horizontal = 12.dp, vertical = 2.dp)
                .focusRing(focused, 10.dp, 2.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (focused) DtvChrome.FocusFill else Color.Transparent)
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
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        name,
                        fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
                        fontSize = 17.sp,
                        color = DtvChrome.PrimaryText
                    )
                    if (valueText.isNotBlank()) {
                        Text(
                            valueText,
                            fontSize = 14.sp,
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
                    fontSize = 17.sp,
                    color = if (focused) DtvChrome.ElectricBlue else DtvChrome.SecondaryText
                )
            }
        }
    }
}

@Composable
internal fun SettingsDialog(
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
    var showAdvancedTheme by remember { mutableStateOf(false) }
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

    LaunchedEffect(showAdvanced, showAdvancedTheme) {
        bodyScrollState.scrollTo(0)
        delay(80)
        runCatching { initialFocus.requestFocus() }
    }

    val viewport = LocalTvViewport.current
    val isMobileSettings = DeviceFormFactor.isMobileExperience(context) || !viewport.isTvLayout
    BackHandler(onBack = onDismiss)
    BackHandler(enabled = showAdvanced) { showAdvanced = false }
    BackHandler(enabled = showAdvancedTheme) { showAdvancedTheme = false }
    // DirecTV HD Right-Side Settings Pane over dimmed scrim (full-width on portrait mobile)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f)),
        contentAlignment = Alignment.CenterEnd
    ) {
        Box(
            modifier = Modifier
                .keepDpadInside()
                .fillMaxHeight()
                .then(
                    if (isMobileSettings) {
                        Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    } else {
                        Modifier
                            .width(480.dp)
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
                    .background(DtvChrome.ScreenBg)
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
                            when {
                                showAdvanced -> strings.advancedOptions
                                showAdvancedTheme -> if (appLanguageValue == "es") "Tema avanzado" else "Advanced theme"
                                else -> strings.settingsTitle
                            },
                            fontSize = 26.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = DtvChrome.PrimaryText
                        )
                        Text(
                            when {
                                showAdvanced -> "Playlist, guide, headers and names"
                                isMobileSettings -> "Tap options to adjust settings"
                                else -> "Left or right changes a setting"
                            },
                            color = DtvChrome.SecondaryText,
                            fontSize = 12.sp
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(DtvChrome.CellFill)
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            "${BuildConfig.VERSION_NAME} ${BuildConfig.CODENAME}",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = DtvChrome.ElectricBlueSoft
                        )
                    }
                    if (isMobileSettings) {
                        IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Close Settings",
                                tint = DtvChrome.PrimaryText,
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
                        SettingsLabel("PLAYLIST AND GUIDE")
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
                        SettingsLabel("NAMES SHOWN ON SCREEN")
                        ProtectedSourceField(guestNameValue, { guestNameValue = it }, "Viewer Display Name", "Shown on the Home welcome card")
                        ProtectedSourceField(weatherLocationValue, { weatherLocationValue = it }, "Weather Location", "City or municipality used by Open-Meteo")
                        ProtectedSourceField(connectionLabelValue, { connectionLabelValue = it }, "Connection Label", "Example: Home Fiber or Living Room Wi-Fi")
                        ProtectedSourceField(ispNameValue, { ispNameValue = it }, "ISP or Network Name", "Example: GLZ Fiber or Charter Spectrum")
                    } else if (showAdvancedTheme) {
                        val spanish = appLanguageValue == "es"
                        SettingsActionRow(
                            name = if (spanish) "‹  Volver a Ajustes" else "‹  Back to Settings",
                            valueText = "",
                            onClick = { showAdvancedTheme = false },
                            first = true,
                            focusRequester = initialFocus
                        )
                        val modulePrefs = context.getSharedPreferences(PreferencesRepository.FILE_NAME, Context.MODE_PRIVATE)
                        GlzModule.values().forEach { module ->
                            val current = GlzModuleThemes[module]
                            SettingsChoiceRow(
                                name = if (spanish) module.labelEs else module.label,
                                valueText = current.label + if (current == GlzModuleTheme.Standard) " (default)" else "",
                                onPrev = { GlzModuleThemes.set(modulePrefs, module, current.step(-1)) },
                                onNext = { GlzModuleThemes.set(modulePrefs, module, current.step(1)) }
                            )
                        }
                        listOf(
                            if (spanish) "Stage: lo que escoges llena la pantalla. Es el más pesado para equipos lentos." else "Stage: what you pick fills the screen. The heaviest one for slow boxes.",
                            if (spanish) "Index: categorías, lista y detalles lado a lado." else "Index: categories, list and details side by side.",
                            if (spanish) "Dial: un sintonizador en el medio y números para saltar." else "Dial: a tuner in the middle, and numbers to jump."
                        ).forEach { line ->
                            Text(line, color = DtvChrome.SecondaryText, fontSize = 14.sp, lineHeight = 19.sp, modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp))
                        }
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
                        val currentLook = com.glztv.app.ui.theme.GlzLooks.current
                        val lookChoices = com.glztv.app.ui.theme.GlzLook.choices
                        val lookPrefs = androidx.compose.ui.platform.LocalContext.current
                            .getSharedPreferences(PreferencesRepository.FILE_NAME, Context.MODE_PRIVATE)
                        if (currentLook in lookChoices) {
                            fun stepLook(delta: Int) = com.glztv.app.ui.theme.GlzLooks.set(
                                lookPrefs, lookChoices[(lookChoices.indexOf(currentLook) + delta + lookChoices.size) % lookChoices.size]
                            )
                            if (!isMobileSettings) {
                                val layouts = com.glztv.app.ui.theme.GlzLayout.values()
                                val layout = com.glztv.app.ui.theme.GlzLayouts.current
                                fun stepLayout(delta: Int) = com.glztv.app.ui.theme.GlzLayouts.set(
                                    lookPrefs, layouts[(layout.ordinal + delta + layouts.size) % layouts.size]
                                )
                                SettingsChoiceRow(
                                    name = if (appLanguageValue == "es") "Tema" else "Theme",
                                    valueText = layout.label + if (layout.ordinal == 0) " (default)" else "",
                                    onPrev = { stepLayout(-1) },
                                    onNext = { stepLayout(1) }
                                )
                            }
                            SettingsChoiceRow(
                                name = if (appLanguageValue == "es") "Color" else "Accent",
                                valueText = (if (appLanguageValue == "es") currentLook.labelEs else currentLook.label) + if (currentLook == lookChoices.first()) " (default)" else "",
                                onPrev = { stepLook(-1) },
                                onNext = { stepLook(1) }
                            )
                        }
                        if (!isMobileSettings) SettingsActionRow(
                            name = if (appLanguageValue == "es") "Tema avanzado" else "Advanced theme",
                            valueText = if (appLanguageValue == "es") "Temas de Apps, Radio y Películas" else "Apps, Radio and Movies themes",
                            onClick = { showAdvancedTheme = true }
                        )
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
                            valueText = currentFont.label + if (currentFont == com.glztv.app.ui.theme.GlzFontChoice.Default) " (default)" else "",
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
                                    }.getOrElse { if (it is com.glztv.app.HubNotPairedException) it.message.orEmpty() else "Sync failed · ${it.message}" }
                                    syncLoading = false
                                }
                            }
                        )
                        SettingsActionRow(
                            name = if (hubLoading) "Connecting to GLZ Hub…" else strings.hubStatus,
                            valueText = hubMessage,
                            enabled = !hubLoading,
                            onClick = {
                                // Paired already: a new code would log this TV out. Remove it in the Hub to pair it again.
                                val hubPrefs = context.getSharedPreferences(PreferencesRepository.FILE_NAME, Context.MODE_PRIVATE)
                                if (com.glztv.app.GlzHubManager.isEnrolled(hubPrefs)) {
                                    hubMessage = if (appLanguageValue == "es") "Conectado a GLZ Hub · para cambiarlo, quita este TV en el Hub"
                                    else "Connected to GLZ Hub · to pair again, remove this TV in the Hub first"
                                    return@SettingsActionRow
                                }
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

                        SettingsLabel("NETWORK")
                        SettingsActionRow(
                            name = "Speed test",
                            valueText = "Check how fast this TV's connection is",
                            onClick = onOpenSpeedTest
                        )

                        SettingsLabel("THIS TV")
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
        focused -> DtvChrome.ElectricBlue
        isPrimary -> DtvChrome.FocusFill
        else -> DtvChrome.CellFill
    }
    val fg = when {
        focused -> DtvChrome.OnAccent
        isPrimary -> DtvChrome.PrimaryText
        else -> DtvChrome.PrimaryText
    }
    val borderColor = when {
        focused -> DtvChrome.ElectricBlue
        else -> Color.Transparent
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, borderColor, RoundedCornerShape(10.dp))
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
        color = if (focused) DtvChrome.FocusFill else DtvChrome.CellFill,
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
