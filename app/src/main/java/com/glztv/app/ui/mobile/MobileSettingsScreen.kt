package com.glztv.app.ui.mobile

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.BuildConfig
import com.glztv.app.GithubUpdateManager
import com.glztv.app.data.PreferencesRepository
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzFontChoice
import com.glztv.app.ui.theme.GlzFonts
import com.glztv.app.ui.theme.GlzLook
import com.glztv.app.ui.theme.GlzLooks
import kotlinx.coroutines.launch

/** What the phone's Settings shows. Every change is saved the moment it is made; only text fields have a Save button. */
data class MobileSettings(
    val captions: Boolean,
    val captionLanguage: String,
    val sleepMinutes: Int?,
    val language: String,
    val hubConnected: Boolean,
    val weatherLocation: String,
    /** Set when GLZ Hub decides the location, so it can't be changed here. */
    val hubWeatherLocation: String?,
    val autoUpdate: Boolean,
    val wifiOnly: Boolean,
    val updateChannel: String,
    val updateVersion: String?,
    val updateReady: Boolean,
    val playlist: String,
    val epg: String,
    val headers: String
)

private enum class SettingsPage { Main, Updates, Weather, Advanced }

@Composable
fun MobileSettingsScreen(
    settings: MobileSettings,
    onToggleCaptions: () -> Unit,
    onCycleSleepTimer: () -> Unit,
    onLanguage: (String) -> Unit,
    onWeatherLocation: (String) -> Unit,
    onUpdatePolicy: (autoUpdate: Boolean, wifiOnly: Boolean) -> Unit,
    onUpdateChannel: (String) -> Unit,
    onSaveSources: (playlist: String, epg: String, headers: String, captionLanguage: String) -> Unit,
    onSync: suspend ((Int, String) -> Unit) -> String,
    onPair: suspend () -> String,
    onCheckForUpdate: suspend () -> String,
    onOpenUpdate: () -> Unit,
    onOpenSpeedTest: () -> Unit,
    onOpenSetup: () -> Unit,
    onDismiss: () -> Unit
) {
    var page by remember { mutableStateOf(SettingsPage.Main) }
    var syncText by remember { mutableStateOf<String?>(null) }
    var syncing by remember { mutableStateOf(false) }
    var pairText by remember { mutableStateOf<String?>(null) }
    var updateText by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val prefs = LocalContext.current.getSharedPreferences(PreferencesRepository.FILE_NAME, Context.MODE_PRIVATE)
    val es = isSpanish
    val onOff = { on: Boolean -> if (es) (if (on) "Sí" else "No") else (if (on) "On" else "Off") }
    val back = { if (page == SettingsPage.Main) onDismiss() else page = SettingsPage.Main }
    BackHandler(onBack = back)

    Column(
        Modifier.fillMaxSize().background(DtvChrome.ScreenBg)
            .clickable(interactionSource = null, indication = null) {}
            .statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        MobHeader(
            when (page) {
                SettingsPage.Main -> tr("Settings", "Ajustes")
                SettingsPage.Updates -> tr("Updates", "Actualizaciones")
                SettingsPage.Weather -> tr("Weather location", "Lugar del clima")
                SettingsPage.Advanced -> tr("Advanced", "Avanzado")
            },
            onBack = back
        )
        // A new scroll position for each page.
        androidx.compose.runtime.key(page) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = MobGutter, end = MobGutter, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (page) {
                    SettingsPage.Main -> {
                        if (settings.updateVersion != null) MobCardBox {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (settings.updateReady) tr("Update ready", "Actualización lista") else tr("Update available", "Hay una actualización"),
                                        color = DtvChrome.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold
                                    )
                                    Text(tr("Version ", "Versión ") + settings.updateVersion, color = DtvChrome.SecondaryText, fontSize = 14.sp)
                                }
                                MobButton(tr("Install", "Instalar"), onOpenUpdate, primary = true)
                            }
                        }
                        SettingsGroup(tr("Watching", "Para ver")) {
                            SettingsRow(tr("Captions", "Subtítulos"), onOff(settings.captions), onToggleCaptions)
                            SettingsRow(tr("Sleep timer", "Temporizador"), settings.sleepMinutes?.let { "$it min" } ?: onOff(false), onCycleSleepTimer)
                            val look = GlzLooks.current
                            SettingsRow(tr("Accent", "Color"), tr(look.label, look.labelEs)) {
                                val looks = GlzLook.choices
                                GlzLooks.set(prefs, looks[(looks.indexOf(look) + 1) % looks.size])
                            }
                            SettingsRow(tr("Language", "Idioma"), if (es) "Español" else "English", last = true) { onLanguage(if (es) "en" else "es") }
                        }
                        SettingsGroup(tr("Your channels", "Tus canales")) {
                            SettingsRow(
                                "GLZ Hub",
                                pairText ?: if (settings.hubConnected) tr("Connected", "Conectado") else tr("Tap to connect", "Toca para conectar"),
                                onClick = if (settings.hubConnected) null else {
                                    {
                                        pairText = if (es) "Un momento…" else "One moment…"
                                        scope.launch {
                                            pairText = runCatching { onPair() }.fold(
                                                { if (es) "Código $it" else "Code $it" },
                                                { if (es) "GLZ Hub no responde" else "GLZ Hub isn't answering" }
                                            )
                                        }
                                    }
                                }
                            )
                            SettingsRow(
                                tr("Refresh channels and guide", "Actualizar canales y guía"),
                                syncText.orEmpty(),
                                onClick = if (syncing) null else {
                                    {
                                        syncing = true
                                        syncText = "0%"
                                        scope.launch {
                                            syncText = runCatching { onSync { percent, _ -> syncText = "$percent%" } }.fold(
                                                { if (es) "Listo" else "Done" }, { if (it is com.glztv.app.HubNotPairedException) it.message.orEmpty() else if (es) "Falló, intenta de nuevo" else "Failed, try again" }
                                            )
                                            syncing = false
                                        }
                                    }
                                }
                            )
                            SettingsRow(
                                tr("Weather location", "Lugar del clima"),
                                settings.hubWeatherLocation ?: settings.weatherLocation, last = true
                            ) { page = SettingsPage.Weather }
                        }
                        SettingsGroup("App") {
                            SettingsRow(
                                tr("Updates", "Actualizaciones"),
                                when {
                                    !settings.autoUpdate -> tr("Manual", "Manuales")
                                    settings.wifiOnly -> tr("Automatic, Wi-Fi only", "Automáticas, solo Wi-Fi")
                                    else -> tr("Automatic", "Automáticas")
                                }
                            ) { page = SettingsPage.Updates }
                            SettingsRow(tr("Speed test", "Prueba de velocidad"), "", onOpenSpeedTest)
                            SettingsRow(tr("Advanced", "Avanzado"), "", last = true) { page = SettingsPage.Advanced }
                        }
                        Text("GlzTV ${BuildConfig.VERSION_NAME} ${BuildConfig.CODENAME}", color = DtvChrome.MutedText, fontSize = 13.sp)
                    }

                    SettingsPage.Updates -> SettingsGroup(null) {
                        SettingsRow(tr("Check automatically", "Buscar automáticamente"), onOff(settings.autoUpdate)) { onUpdatePolicy(!settings.autoUpdate, settings.wifiOnly) }
                        SettingsRow(tr("Download on Wi-Fi only", "Descargar solo por Wi-Fi"), onOff(settings.wifiOnly)) { onUpdatePolicy(settings.autoUpdate, !settings.wifiOnly) }
                        val channels = GithubUpdateManager.UpdateChannel.entries
                        val channel = GithubUpdateManager.UpdateChannel.from(settings.updateChannel)
                        SettingsRow(tr("Release channel", "Canal de versiones"), channel.label) {
                            onUpdateChannel(channels[(channels.indexOf(channel) + 1) % channels.size].id)
                        }
                        SettingsRow(tr("Check now", "Buscar ahora"), updateText ?: BuildConfig.VERSION_NAME, last = true) {
                            updateText = if (es) "Buscando…" else "Checking…"
                            scope.launch { updateText = onCheckForUpdate() }
                        }
                    }

                    SettingsPage.Weather -> {
                        val managed = settings.hubWeatherLocation
                        if (managed != null) MobNote(tr("GLZ Hub sets the location for this phone: $managed.", "GLZ Hub decide el lugar de este teléfono: $managed."))
                        else {
                            var value by remember { mutableStateOf(settings.weatherLocation) }
                            SettingsField(value, { value = it }, tr("City or ZIP code", "Ciudad o código postal"))
                            MobButton(
                                tr("Save", "Guardar"), { onWeatherLocation(value.trim()); page = SettingsPage.Main },
                                Modifier.fillMaxWidth(), primary = true, enabled = value.isNotBlank()
                            )
                        }
                    }

                    SettingsPage.Advanced -> {
                        SettingsGroup(null) {
                            val fonts = GlzFontChoice.entries
                            SettingsRow(tr("Font", "Letra"), GlzFonts.choice.label) { GlzFonts.set(prefs, fonts[(fonts.indexOf(GlzFonts.choice) + 1) % fonts.size]) }
                            SettingsRow(tr("Run setup again", "Repetir la configuración"), "", onOpenSetup, last = true)
                        }
                        MobSectionTitle(tr("Channel sources", "Fuentes de canales"), Modifier.padding(top = 8.dp))
                        MobNote(tr("GLZ Hub normally fills these in.", "Normalmente GLZ Hub llena estos datos."))
                        var playlist by remember { mutableStateOf(settings.playlist) }
                        var epg by remember { mutableStateOf(settings.epg) }
                        var headers by remember { mutableStateOf(settings.headers) }
                        var captionLanguage by remember { mutableStateOf(settings.captionLanguage) }
                        SettingsField(playlist, { playlist = it }, tr("Channel list link (M3U)", "Enlace de canales (M3U)"))
                        SettingsField(epg, { epg = it }, tr("Guide link (XMLTV)", "Enlace de guía (XMLTV)"))
                        SettingsField(headers, { headers = it }, tr("Request headers, one per line", "Encabezados, uno por línea"), lines = 3)
                        SettingsField(captionLanguage, { captionLanguage = it }, tr("Caption language, such as en or es", "Idioma de subtítulos, como en o es"))
                        MobButton(
                            tr("Save", "Guardar"), { onSaveSources(playlist.trim(), epg.trim(), headers.trim(), captionLanguage.trim()); page = SettingsPage.Main },
                            Modifier.fillMaxWidth(), primary = true, enabled = playlist.trim().startsWith("http")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String?, rows: @Composable ColumnScope.() -> Unit) {
    if (title != null) MobSectionTitle(title, Modifier.padding(top = 8.dp))
    MobCardBox(content = rows)
}

@Composable
private fun SettingsRow(name: String, value: String, onClick: (() -> Unit)?, last: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 15.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(name, color = DtvChrome.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.Medium)
        Text(
            value, color = DtvChrome.SecondaryText, fontSize = 15.sp, textAlign = TextAlign.End,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
    }
    if (!last) Box(Modifier.fillMaxWidth().height(1.dp).background(DtvChrome.CardBorder))
}

@Composable
private fun SettingsRow(name: String, value: String, last: Boolean = false, onClick: () -> Unit) = SettingsRow(name, value, onClick, last)

@Composable
private fun SettingsField(value: String, onChange: (String) -> Unit, label: String, lines: Int = 1) {
    OutlinedTextField(
        value = value, onValueChange = onChange, modifier = Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = lines == 1, minLines = lines, shape = MobControl,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = DtvChrome.PrimaryText, unfocusedTextColor = DtvChrome.PrimaryText,
            focusedContainerColor = DtvChrome.CellFill, unfocusedContainerColor = DtvChrome.CellFill,
            focusedBorderColor = DtvChrome.ElectricBlue, unfocusedBorderColor = DtvChrome.CardBorder,
            focusedLabelColor = DtvChrome.ElectricBlueSoft, unfocusedLabelColor = DtvChrome.SecondaryText,
            cursorColor = DtvChrome.ElectricBlue
        )
    )
}
