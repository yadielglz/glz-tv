@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.glztv.app

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Radio
import androidx.compose.ui.graphics.Color
import com.glztv.app.launcher.LauncherAppsManager
import com.glztv.app.model.EntertainmentApp
import com.glztv.app.model.NetworkInfo
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Keeps Android's own screensaver away while ours is up or still counting down to start; otherwise the one with the
 * shorter time wins. Not with ours turned off, not where ours can't start (Settings open), not after the sleep timer, and
 * never on a phone: there the screen should go off.
 */
internal fun ownScreensaverKeepsAwake(isTv: Boolean, timeoutMinutes: Int, showing: Boolean, canStart: Boolean, fellAsleep: Boolean): Boolean =
    isTv && !fellAsleep && (showing || (timeoutMinutes > 0 && canStart))

internal val EntertainmentApps = listOf(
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

internal fun launchEntertainmentApp(context: Context, packageName: String, launchIntent: Intent?) {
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

internal suspend fun handleManagedHubCommand(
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

internal fun findAppLaunchIntent(context: Context, packageName: String): Intent? {
    val packageManager = context.packageManager
    return packageManager.getLeanbackLaunchIntentForPackage(packageName)
        ?: packageManager.getLaunchIntentForPackage(packageName)
        ?: Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
            .setPackage(packageName)
            .takeIf { it.resolveActivity(packageManager) != null }
}

internal fun normalizeViewerName(raw: String?): String =
    raw?.trim()?.takeIf { it.isNotEmpty() && !it.equals("Guest", ignoreCase = true) } ?: "Viewer"

internal fun toggleFavorite(values: Set<String>, id: String) =
    if (id in values) values - id else values + id

internal fun channelNumberValue(value: String): Double =
    value.trim().toDoubleOrNull()
        ?: Regex("\\d+(?:\\.\\d+)?").find(value)?.value?.toDoubleOrNull()
        ?: Double.MAX_VALUE

internal fun fetchNetworkInfo(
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
internal fun isMeteredConnection(context: Context): Boolean = runCatching {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    cm.isActiveNetworkMetered
}.getOrDefault(false)
