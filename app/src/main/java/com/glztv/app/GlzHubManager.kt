package com.glztv.app

import android.content.SharedPreferences
import android.os.Build
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.UUID

/** This device has no login the Hub accepts: it was removed there, or its pairing was never finished. */
class HubNotPairedException(spanish: Boolean) : IllegalStateException(
    if (spanish) "Este dispositivo no está conectado a GLZ Hub. Conéctalo de nuevo en Ajustes."
    else "This device isn't connected to GLZ Hub. Pair it again in Settings."
)

object GlzHubManager {
    const val HUB_URL = "https://glzhub.glztech.com"
    const val MANAGED_PLAYLIST_URL = "$HUB_URL/api/v1/devices/playlist.m3u"
    const val INSTALLATION_ID = "hub_installation_id"
    const val DEVICE_TOKEN = "hub_device_token"
    const val PAIRING_CODE = "hub_pairing_code"
    const val CONFIG_VERSION = "hub_config_version"
    /** The Hub's captions as this TV last took or reported them. */
    private const val HUB_CAPTIONS = "hub_captions_enabled"
    private const val HUB_CAPTIONS_LANGUAGE = "hub_captions_language"
    const val EXPERIENCE_VERSION = "hub_experience_version"
    const val VISIBLE_APPS = "hub_visible_apps"
    const val VISIBLE_APPS_MANAGED = "hub_visible_apps_managed"
    const val GUEST_EXPERIENCE = "hub_guest_experience"
    const val APP_LANGUAGE = "app_language"
    const val SPORTS_BAR_KIOSK_ENABLED = "sports_bar_kiosk_enabled"
    /** "mobile", "tv" or "auto": which app this device should run, set in the Hub. */
    const val APP_TYPE = "hub_app_type"
    const val MANAGED_MOVIES = "hub_managed_movies"
    const val HUB_WEATHER_LOCATION = "hub_weather_location"
    const val VOD_PROGRESS_CACHE = "vod_progress"
    const val PROGRAM_REMINDERS_CACHE = "program_reminders"
    private const val ACTIVITY_TYPE = "hub_activity_type"
    private const val ACTIVITY_LABEL = "hub_activity_label"
    private const val ACTIVITY_PACKAGE = "hub_activity_package"
    /** Live streams this device has open (multi-view = 2). GLZ Hub uses it to share the provider's stream limit. */
    private const val ACTIVITY_STREAMS = "hub_activity_streams"
    private const val PREVIOUS_ACTIVITY_TYPE = "hub_previous_activity_type"
    private const val PREVIOUS_ACTIVITY_LABEL = "hub_previous_activity_label"
    private const val PREVIOUS_ACTIVITY_PACKAGE = "hub_previous_activity_package"

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    data class SyncResult(
        val changed: Boolean,
        val guestName: String?,
        val visibleApps: Set<String>,
        val commands: List<HubCommand> = emptyList(),
        val forceRefreshTriggered: Boolean = false
    )

    data class SyncProgress(
        val progress: Int,
        val message: String,
        val status: String = "syncing"
    )

    sealed interface HubCommand {
        val id: String
    }

    data class AppCommand(
        override val id: String,
        val packageName: String,
        val sourceType: String,
        val sourceUrl: String?
    ) : HubCommand

    data class ForceRefreshCommand(
        override val id: String
    ) : HubCommand

    data class CheckUpdateCommand(
        override val id: String,
        /** GLZ Hub "Update now": install right away (restart to update) instead of only checking. */
        val install: Boolean = false
    ) : HubCommand

    fun installationId(prefs: SharedPreferences): String {
        prefs.getString(INSTALLATION_ID, null)?.let { return it }
        return UUID.randomUUID().toString().also {
            prefs.edit().putString(INSTALLATION_ID, it).apply()
        }
    }

    fun pairingCode(prefs: SharedPreferences): String? =
        prefs.getString(PAIRING_CODE, null)

    fun isEnrolled(prefs: SharedPreferences): Boolean =
        !prefs.getString(DEVICE_TOKEN, null).isNullOrBlank() &&
            prefs.getString(PAIRING_CODE, null).isNullOrBlank()

    /** The Hub's own channel list needs this device's login. Without one, say so instead of asking and failing. */
    fun requirePairedFor(prefs: SharedPreferences, url: String) {
        if (url == MANAGED_PLAYLIST_URL && !isEnrolled(prefs)) {
            throw HubNotPairedException(prefs.getString(APP_LANGUAGE, "en") == "es")
        }
    }

    fun activeHubWeatherLocation(prefs: SharedPreferences): String? {
        if (!isEnrolled(prefs)) return null
        return prefs.getString(HUB_WEATHER_LOCATION, null)?.trim()?.takeIf(String::isNotBlank)
    }

    fun sourceRequestHeaders(
        prefs: SharedPreferences,
        url: String,
        headers: Map<String, String>
    ): Map<String, String> {
        if (url != MANAGED_PLAYLIST_URL) return headers
        val token = prefs.getString(DEVICE_TOKEN, null)?.takeIf(String::isNotBlank) ?: return headers
        return headers + ("Authorization" to "Bearer $token")
    }

    fun visibleApps(prefs: SharedPreferences): Set<String> =
        prefs.getStringSet(VISIBLE_APPS, emptySet()).orEmpty()

    fun reportActivity(
        prefs: SharedPreferences,
        type: String,
        label: String? = null,
        packageName: String? = null
    ) {
        prefs.edit()
            .putString(ACTIVITY_TYPE, type)
            .putString(ACTIVITY_LABEL, label?.take(160))
            .putString(ACTIVITY_PACKAGE, packageName?.take(180))
            .apply {
                // Keep a multi-view count while still on a live channel; reset it for anything else.
                if (type !in LIVE_ACTIVITY_TYPES) putInt(ACTIVITY_STREAMS, 0)
                else if (prefs.getInt(ACTIVITY_STREAMS, 0) <= 0) putInt(ACTIVITY_STREAMS, 1)
            }
            .apply()
    }

    /** Report how many live streams are open right now (1 normally, 2 in multi-view). */
    fun reportLiveStreamCount(prefs: SharedPreferences, streams: Int) {
        prefs.edit().putInt(ACTIVITY_STREAMS, streams.coerceIn(0, 9)).apply()
    }

    private val LIVE_ACTIVITY_TYPES = setOf("channel", "sports_bar")

    fun reportLaunchedApp(prefs: SharedPreferences, label: String, packageName: String) {
        prefs.edit()
            .putString(PREVIOUS_ACTIVITY_TYPE, prefs.getString(ACTIVITY_TYPE, "idle"))
            .putString(PREVIOUS_ACTIVITY_LABEL, prefs.getString(ACTIVITY_LABEL, null))
            .putString(PREVIOUS_ACTIVITY_PACKAGE, prefs.getString(ACTIVITY_PACKAGE, null))
            .putString(ACTIVITY_TYPE, "app")
            .putString(ACTIVITY_LABEL, label.take(160))
            .putString(ACTIVITY_PACKAGE, packageName.take(180))
            .apply()
    }

    fun restoreActivityAfterApp(prefs: SharedPreferences): Boolean {
        if (prefs.getString(ACTIVITY_TYPE, null) != "app") return false
        prefs.edit()
            .putString(ACTIVITY_TYPE, prefs.getString(PREVIOUS_ACTIVITY_TYPE, "idle"))
            .putString(ACTIVITY_LABEL, prefs.getString(PREVIOUS_ACTIVITY_LABEL, null))
            .putString(ACTIVITY_PACKAGE, prefs.getString(PREVIOUS_ACTIVITY_PACKAGE, null))
            .remove(PREVIOUS_ACTIVITY_TYPE)
            .remove(PREVIOUS_ACTIVITY_LABEL)
            .remove(PREVIOUS_ACTIVITY_PACKAGE)
            .apply()
        return true
    }

    /** What was chosen in setup, or else the app that is installed. The Hub keeps it as the device's type. */
    internal fun enrollmentPlatform(appType: String?, installedIsPhoneApp: Boolean): String =
        if (appType == "mobile" || (appType != "tv" && installedIsPhoneApp)) "Android Mobile" else "Android TV"

    fun beginEnrollment(
        prefs: SharedPreferences,
        client: OkHttpClient
    ): String {
        // A new code replaces this device's login, so a paired device would stop working until someone enters it.
        check(!isEnrolled(prefs)) { "Already connected to GLZ Hub" }
        val payload = JSONObject()
            .put("installationId", installationId(prefs))
            .put("platform", enrollmentPlatform(prefs.getString(APP_TYPE, null), BuildConfig.IS_MOBILE))
            .put("model", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
            .put("appVersion", BuildConfig.VERSION_NAME)
        val response = client.newCall(
            Request.Builder()
                .url("$HUB_URL/api/v1/enrollment")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        ).execute()
        val text = response.body?.string().orEmpty()
        check(response.isSuccessful) {
            runCatching { JSONObject(text).optString("error") }.getOrNull()
                ?.takeIf(String::isNotBlank) ?: "GLZ Hub returned ${response.code}"
        }
        val result = JSONObject(text)
        val code = result.getString("pairingCode")
        prefs.edit()
            .putString(DEVICE_TOKEN, result.getString("deviceToken"))
            .putString(PAIRING_CODE, code)
            .apply()
        return code
    }

    fun sync(
        prefs: SharedPreferences,
        client: OkHttpClient
    ): SyncResult {
        val token = prefs.getString(DEVICE_TOKEN, null)
            ?: return SyncResult(false, null, visibleApps(prefs))
        val (code, isSuccessful, text) = client.newCall(
            Request.Builder()
                .url("$HUB_URL/api/v1/devices/config")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
        ).execute().use { response ->
            Triple(response.code, response.isSuccessful, response.body?.string().orEmpty())
        }
        // A pairing started while this was on its way: the answer belongs to the old login, so it must not touch the new one.
        if (prefs.getString(DEVICE_TOKEN, null) != token) return SyncResult(false, null, visibleApps(prefs))
        if (code == 401) {
            // A newly generated token is not recognized by /devices/config until
            // an administrator claims its enrollment. Keep pending credentials so
            // the code remains visible and adoption can finish.
            if (!prefs.getString(PAIRING_CODE, null).isNullOrBlank()) {
                return SyncResult(false, null, visibleApps(prefs))
            }
            prefs.edit()
                .remove(DEVICE_TOKEN)
                .remove(PAIRING_CODE)
                .remove(CONFIG_VERSION)
                .remove(EXPERIENCE_VERSION)
                .apply()
            return SyncResult(true, null, visibleApps(prefs))
        }
        check(isSuccessful) { "GLZ Hub returned $code" }
        val config = JSONObject(text)
        val inlineCommands = if (config.has("commands")) {
            parseCommandsArray(config.optJSONArray("commands"))
        } else {
            null
        }
        // Before the version check: a TV that just updated to an app that knows looks has this version already.
        config.optJSONObject("look")?.let {
            com.glztv.app.ui.theme.GlzLayouts.takeHubChoice(prefs, it.stringOrNull("theme"), it.stringOrNull("accent"), it.optString("at"))
        }
        val version = config.optString("version", "0")
        val previousVersion = prefs.all[CONFIG_VERSION]?.toString()
        val experienceVersion = config.optString("experienceVersion", "default")
        val previousExperienceVersion = prefs.getString(EXPERIENCE_VERSION, null)
        val forceRefreshToken = config.stringOrNull("forceRefreshToken")
        val previousForceRefreshToken = prefs.getString("last_force_refresh_token", null)
        val forceRefreshTriggered =
            forceRefreshToken != null && forceRefreshToken != previousForceRefreshToken
        val epgRevision = config.stringOrNull("epgRevision")
        val previousEpgRevision = prefs.getString("last_epg_revision", null)
        val epgRevisionChanged = epgRevision != null && epgRevision != previousEpgRevision
        val playlistRevision = config.stringOrNull("playlistRevision")
        val previousPlaylistRevision = prefs.getString("last_playlist_revision", null)
        val playlistRevisionChanged = playlistRevision != null && playlistRevision != previousPlaylistRevision
        val appPackages = config.optJSONArray("visibleApps").toPackageSet()
        val needsMovieHydration = config.has("movies") && !prefs.contains(MANAGED_MOVIES)
        if (version == previousVersion &&
            experienceVersion == previousExperienceVersion &&
            !forceRefreshTriggered &&
            !epgRevisionChanged &&
            !playlistRevisionChanged &&
            !needsMovieHydration
        ) {
            return SyncResult(false, null, visibleApps(prefs), inlineCommands ?: commands(prefs, client))
        }

        val editor = prefs.edit()
            .putString(CONFIG_VERSION, version)
            .putString(EXPERIENCE_VERSION, experienceVersion)
            .remove(PAIRING_CODE)
        if (epgRevision != null) editor.putString("last_epg_revision", epgRevision)
        if (playlistRevision != null) editor.putString("last_playlist_revision", playlistRevision)
        config.stringOrNull("guestName")?.let { editor.putString("guest_name", it) }
        if (config.has("playlistUrl")) {
            if (config.isNull("playlistUrl")) editor.remove("playlist_url")
            else editor.putString("playlist_url", config.optString("playlistUrl"))
        }
        if (config.has("epgUrl")) {
            config.stringOrNull("epgUrl")?.takeIf(String::isNotBlank)
                ?.let { editor.putString("epg_url", it) }
        }
        config.stringOrNull("themeMode")?.let { editor.putString("theme_mode", it) }
        val remoteLang = config.stringOrNull("appLanguage") ?: config.stringOrNull("language")
        remoteLang?.let { lang ->
            val normalized = if (lang.trim().startsWith("es", ignoreCase = true)) "es" else "en"
            editor.putString(APP_LANGUAGE, normalized)
        }
        if (config.has("weatherLocation")) {
            val hubLoc = config.stringOrNull("weatherLocation")?.trim()
            if (hubLoc.isNullOrBlank()) {
                editor.remove(HUB_WEATHER_LOCATION)
            } else {
                editor.putString("weather_location", hubLoc)
                editor.putString(HUB_WEATHER_LOCATION, hubLoc)
            }
        }
        if (config.has("customConnectionLabel")) {
            if (config.isNull("customConnectionLabel")) editor.remove("custom_connection_label")
            else editor.putString("custom_connection_label", config.optString("customConnectionLabel"))
        }
        if (config.has("customIspName")) {
            if (config.isNull("customIspName")) editor.remove("custom_isp_name")
            else editor.putString("custom_isp_name", config.optString("customIspName"))
        }
        config.stringOrNull("startDestination")?.let { editor.putString("start_destination", it) }
        // Any sync brings the Hub's captions along: taking them every time turned off what the viewer had turned on.
        if (config.has("captionsEnabled")) {
            val enabled = config.optBoolean("captionsEnabled")
            if (hubChanged(enabled.toString(), prefs.getString(HUB_CAPTIONS, null), previousVersion)) editor.putBoolean(CAPTIONS_ENABLED, enabled)
            editor.putString(HUB_CAPTIONS, enabled.toString())
        }
        config.stringOrNull("captionsLanguage")?.let {
            if (hubChanged(it, prefs.getString(HUB_CAPTIONS_LANGUAGE, null), previousVersion)) editor.putString(CAPTION_LANGUAGE, it)
            editor.putString(HUB_CAPTIONS_LANGUAGE, it)
        }
        config.stringOrNull("openSubtitlesApiKey")?.let { editor.putString("opensubtitles_api_key", it) }
        if (config.has("keepAwakeHome")) editor.putBoolean("keep_awake_home", config.optBoolean("keepAwakeHome"))
        if (config.has("sportsBarKioskEnabled")) {
            editor.putBoolean(SPORTS_BAR_KIOSK_ENABLED, config.optBoolean("sportsBarKioskEnabled"))
        }
        if (config.has("homePreviewChannelId")) {
            if (config.isNull("homePreviewChannelId")) editor.remove("home_preview_channel_id")
            else editor.putString("home_preview_channel_id", config.optString("homePreviewChannelId"))
        }
        if (config.has("autoStart")) editor.putBoolean("auto_start", config.optBoolean("autoStart"))
        if (config.has("resumeLastChannel")) {
            editor.putBoolean("resume_last_channel", config.optBoolean("resumeLastChannel", true))
        }
        if (config.has("osdTimeoutSeconds")) {
            editor.putInt("osd_timeout_seconds", config.optInt("osdTimeoutSeconds", 8))
        }
        if (config.has("autoUpdate")) {
            val autoUpdate = config.optBoolean("autoUpdate", true)
            editor.putBoolean("auto_update", autoUpdate)
            editor.putBoolean("auto_update_check", autoUpdate)
        }
        if (config.has("wifiOnly")) {
            val wifiOnly = config.optBoolean("wifiOnly", false)
            editor.putBoolean("wifi_only", wifiOnly)
            editor.putBoolean("wifi_only_updates", wifiOnly)
        }
        config.stringOrNull("appType")?.let { editor.putString(APP_TYPE, it) }
        config.stringOrNull("updateChannel")?.let {
            editor.putString("update_channel", GithubUpdateManager.UpdateChannel.from(it).id)
        }
        if (forceRefreshTriggered) {
            editor.putString("last_force_refresh_token", forceRefreshToken)
        }
        config.optJSONObject("guestExperience")?.let {
            editor.putString(GUEST_EXPERIENCE, it.toString())
        }
        if (config.has("movies")) {
            editor.putString(MANAGED_MOVIES, config.optJSONArray("movies")?.toString() ?: "[]")
        }
        config.optJSONObject("requestHeaders")?.let { headers ->
            editor.putString(
                "request_headers",
                headers.keys().asSequence().joinToString("\n") { "$it: ${headers.optString(it)}" }
            )
        }
        if (config.has("channelFallbacks")) {
            val fallbacks = config.optJSONObject("channelFallbacks")
            if (fallbacks == null) {
                editor.remove("channel_fallbacks")
            } else {
                editor.putString(
                    "channel_fallbacks",
                    fallbacks.keys().asSequence().joinToString("\n") { key ->
                        val urls = when (val value = fallbacks.opt(key)) {
                            is JSONArray -> (0 until value.length())
                                .mapNotNull { value.optString(it).takeIf(String::isNotBlank) }
                            else -> listOf(fallbacks.optString(key)).filter(String::isNotBlank)
                        }
                        "$key = ${urls.joinToString(", ")}"
                    }
                )
            }
        }
        editor.putStringSet(VISIBLE_APPS, appPackages)
            .putBoolean(VISIBLE_APPS_MANAGED, true)
            .apply()
        return SyncResult(
            changed = true,
            guestName = config.stringOrNull("guestName"),
            visibleApps = appPackages,
            commands = inlineCommands ?: commands(prefs, client),
            forceRefreshTriggered = forceRefreshTriggered
        )
    }

    data class TickerFeeds(
        val incidents: List<com.glztv.app.model.TrafficIncident>,
        val headlines: List<com.glztv.app.model.NewsHeadline>,
        val flights: List<com.glztv.app.model.TickerFlight> = emptyList()
    )

    /**
     * Traffic (TomTom, via GLZ Hub so the API key stays on the server) and news headlines for the
     * ticker. Returns null when the TV isn't paired or the Hub can't be reached.
     */
    fun tickerFeeds(
        prefs: SharedPreferences,
        client: OkHttpClient,
        latitude: Double,
        longitude: Double,
        location: String
    ): TickerFeeds? {
        val token = prefs.getString(DEVICE_TOKEN, null)?.takeIf(String::isNotBlank) ?: return null
        val url = "$HUB_URL/api/v1/devices/ticker".toHttpUrl().newBuilder()
            .addQueryParameter("lat", latitude.toString())
            .addQueryParameter("lon", longitude.toString())
            .addQueryParameter("loc", location.take(80))
            .build()
        return client.newCall(Request.Builder().url(url).header("Authorization", "Bearer $token").get().build())
            .execute().use { response ->
                if (!response.isSuccessful) return@use null
                val json = JSONObject(response.body?.string().orEmpty())
                val incidents = json.optJSONArray("incidents")
                val headlines = json.optJSONArray("headlines")
                val flights = json.optJSONArray("flights")
                val from = json.optString("flightsFrom")
                TickerFeeds(
                    flights = tickerFlights(flights) + if (from.isEmpty()) emptyList() else directFlights(client, token, from, latitude, longitude),
                    incidents = buildList {
                        for (i in 0 until (incidents?.length() ?: 0)) {
                            val item = incidents?.optJSONObject(i) ?: continue
                            val summary = item.optString("summary")
                            if (summary.isBlank()) continue
                            add(com.glztv.app.model.TrafficIncident(
                                road = item.optString("road", "LOCAL ROADS"),
                                summary = summary,
                                roadName = item.optString("roadName", ""),
                                kind = item.optString("kind", ""),
                                route = item.optString("route", ""),
                                minutes = item.optInt("minutes", 0),
                                delayMinutes = item.optInt("delayMinutes", 0),
                                event = item.optString("event", ""),
                                direction = item.optString("direction", ""),
                                at = item.optString("at", ""),
                                toPlace = item.optString("toPlace", ""),
                                area = item.optString("area", ""),
                                mph = item.optInt("mph", 0),
                                severity = item.optString("severity", "MODERATE")
                            ))
                        }
                    },
                    headlines = buildList {
                        for (i in 0 until (headlines?.length() ?: 0)) {
                            val item = headlines?.optJSONObject(i) ?: continue
                            val title = item.optString("title")
                            if (title.isBlank()) continue
                            add(com.glztv.app.model.NewsHeadline(
                                title = title,
                                source = item.optString("source"),
                                scope = item.optString("scope", "national"),
                                lang = item.optString("lang", "en")
                            ))
                        }
                    }
                )
            }
    }

    /**
     * Aircraft overhead when the Hub was refused by the flight source (it limits requests per IP address, and
     * the Hub shares its address with others): asked from this TV's own connection, then posted to the Hub,
     * which adds airlines and routes and shares them with the other TVs in the area. Never fails the other feeds.
     */
    private fun directFlights(client: OkHttpClient, token: String, from: String, latitude: Double, longitude: Double): List<com.glztv.app.model.TickerFlight> = runCatching {
        if (!from.startsWith("https://api.adsb.lol/")) return emptyList()
        val quick = client.newBuilder().callTimeout(10, java.util.concurrent.TimeUnit.SECONDS).build()
        val aircraft = quick.newCall(Request.Builder().url(from).header("Accept", "application/json").get().build()).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            response.body?.string().orEmpty()
        }
        val url = "$HUB_URL/api/v1/devices/flights".toHttpUrl().newBuilder()
            .addQueryParameter("lat", latitude.toString())
            .addQueryParameter("lon", longitude.toString())
            .build()
        quick.newCall(Request.Builder().url(url).header("Authorization", "Bearer $token").post(aircraft.toRequestBody(jsonMediaType)).build()).execute().use { response ->
            if (!response.isSuccessful) emptyList() else tickerFlights(JSONObject(response.body?.string().orEmpty()).optJSONArray("flights"))
        }
    }.getOrDefault(emptyList())

    private fun tickerFlights(flights: JSONArray?): List<com.glztv.app.model.TickerFlight> = buildList {
        for (i in 0 until (flights?.length() ?: 0)) {
            val item = flights?.optJSONObject(i) ?: continue
            val flight = item.optString("flight")
            val kind = item.optString("kind")
            if (flight.isBlank() || kind.isBlank()) continue
            add(com.glztv.app.model.TickerFlight(
                kind = kind,
                flight = flight,
                airline = item.optString("airline", ""),
                airlineIata = item.optString("airlineIata", ""),
                airlineLogo = item.optString("airlineLogo", ""),
                origin = item.optString("origin", ""),
                originCity = item.optString("originCity", ""),
                destination = item.optString("destination", ""),
                destinationCity = item.optString("destinationCity", ""),
                aircraft = item.optString("aircraft", ""),
                altitudeFt = item.optInt("altitudeFt", 0),
                trend = item.optString("trend", ""),
                distanceMi = item.optInt("distanceMi", 0),
                bearing = item.optString("bearing", ""),
                time = item.optString("time", ""),
                gate = item.optString("gate", ""),
                status = item.optString("status", ""),
                airport = item.optString("airport", ""),
                squawk = item.optString("squawk", ""),
                emergency = item.optBoolean("emergency", false),
                isPrivate = item.optBoolean("isPrivate", false)
            ))
        }
    }

    fun commands(prefs: SharedPreferences, client: OkHttpClient): List<HubCommand> {
        val token = prefs.getString(DEVICE_TOKEN, null) ?: return emptyList()
        return client.newCall(Request.Builder()
            .url("$HUB_URL/api/v1/devices/commands")
            .header("Authorization", "Bearer $token").get().build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) return@use emptyList()
            parseCommandsArray(JSONObject(text).optJSONArray("commands"))
        }
    }

    private fun parseCommandsArray(items: JSONArray?): List<HubCommand> {
        if (items == null) return emptyList()
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val id = item.optString("id")
                val action = item.optString("action")
                if (id.isBlank()) continue
                if (action == "force_refresh") {
                    add(ForceRefreshCommand(id))
                } else if (action == "check_update") {
                    add(CheckUpdateCommand(id, install = item.optJSONObject("payload")?.optBoolean("install", false) == true))
                } else if (action == "install_app") {
                    val payload = item.optJSONObject("payload") ?: continue
                    val packageName = payload.optString("packageName")
                    if (packageName.isNotBlank()) add(AppCommand(
                        id, packageName, payload.optString("sourceType", "play_store"),
                        payload.stringOrNull("sourceUrl")
                    ))
                }
            }
        }
    }

    fun completeCommand(
        prefs: SharedPreferences,
        client: OkHttpClient,
        commandId: String,
        completed: Boolean,
        message: String
    ) {
        val token = prefs.getString(DEVICE_TOKEN, null) ?: return
        val payload = JSONObject().put("status", if (completed) "completed" else "failed").put("message", message)
        client.newCall(Request.Builder()
            .url("$HUB_URL/api/v1/devices/commands/$commandId/result")
            .header("Authorization", "Bearer $token")
            .post(payload.toString().toRequestBody(jsonMediaType)).build()).execute().close()
    }

    /** Crashes and dead channels, built by [ProblemReports]. True when the Hub has them. */
    fun reportProblems(prefs: SharedPreferences, client: OkHttpClient, problems: JSONArray): Boolean {
        if (!prefs.getString(PAIRING_CODE, null).isNullOrBlank()) return false
        val token = prefs.getString(DEVICE_TOKEN, null) ?: return false
        return client.newCall(Request.Builder()
            .url("$HUB_URL/api/v1/devices/problems")
            .header("Authorization", "Bearer $token")
            .post(JSONObject().put("problems", problems).toString().toRequestBody(jsonMediaType)).build()
        ).execute().use { it.isSuccessful }
    }

    data class HeartbeatResult(
        val configVersion: String? = null,
        val pendingCommandsCount: Int = 0,
        val needsSync: Boolean = false
    )

    /**
     * Whether somebody changed a setting in the Hub since this TV last took it ([seen]). A TV that was synced before
     * it kept track of that keeps its own; a newly paired one takes the Hub's.
     */
    internal fun hubChanged(hub: String, seen: String?, previousVersion: String?): Boolean =
        if (seen == null) previousVersion == null else hub != seen

    fun heartbeat(
        prefs: SharedPreferences,
        client: OkHttpClient,
        syncProgress: SyncProgress? = null,
        lastError: String? = null
    ): HeartbeatResult {
        if (!prefs.getString(PAIRING_CODE, null).isNullOrBlank()) return HeartbeatResult()
        val token = prefs.getString(DEVICE_TOKEN, null) ?: return HeartbeatResult()
        val payload = JSONObject()
            .put("appVersion", BuildConfig.VERSION_NAME)
            .put("updateChannel", prefs.getString("update_channel", null) ?: "production")
            .put("appLanguage", prefs.getString(APP_LANGUAGE, "en") ?: "en")
            .put("activity", JSONObject()
                .put("type", prefs.getString(ACTIVITY_TYPE, "idle"))
                .put("label", prefs.getString(ACTIVITY_LABEL, null))
                .put("packageName", prefs.getString(ACTIVITY_PACKAGE, null))
                .apply {
                    if (prefs.getString(ACTIVITY_TYPE, "idle") in LIVE_ACTIVITY_TYPES) {
                        put("streams", prefs.getInt(ACTIVITY_STREAMS, 1).coerceIn(1, 9))
                    }
                }
            )
            .put("androidVersion", Build.VERSION.RELEASE.orEmpty().take(20))
            .put("look", com.glztv.app.ui.theme.GlzLayouts.report(prefs))
        // The viewer changed it here: then the Hub should show that. It takes this only from a TV that has the Hub's latest settings.
        val captions = prefs.getBoolean(CAPTIONS_ENABLED, false)
        val reportedVersion = prefs.all[CONFIG_VERSION]?.toString()
        if (reportedVersion != null && prefs.getString(HUB_CAPTIONS, null).let { it != null && it != captions.toString() }) {
            payload.put("captions", JSONObject().put("enabled", captions).put("configVersion", reportedVersion))
        }
        GithubUpdateManager.updateReport(prefs)?.let { payload.put("update", it) }
        lastError?.take(200)?.let { payload.put("lastError", it) }
        syncProgress?.let { sync ->
            payload.put("sync", JSONObject()
                .put("status", sync.status)
                .put("progress", sync.progress.coerceIn(0, 100))
                .put("message", sync.message.take(160))
            )
        }
        return client.newCall(
            Request.Builder()
                .url("$HUB_URL/api/v1/devices/heartbeat")
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()
        ).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful || body.isBlank()) return@use HeartbeatResult()
            val json = runCatching { JSONObject(body) }.getOrNull() ?: return@use HeartbeatResult()
            val remoteVersion = json.optString("configVersion", "").takeIf(String::isNotBlank)
            val pendingCount = json.optInt("pendingCommandsCount", 0)
            val savedVersion = prefs.all[CONFIG_VERSION]?.toString()
            if (json.optBoolean("captionsTaken")) prefs.edit().putString(HUB_CAPTIONS, captions.toString()).apply()
            val versionChanged = remoteVersion != null && remoteVersion != savedVersion
            HeartbeatResult(
                configVersion = remoteVersion,
                pendingCommandsCount = pendingCount,
                needsSync = versionChanged || pendingCount > 0
            )
        }
    }

    data class VodProgressEntry(
        val positionSec: Int,
        val durationSec: Int,
        val title: String = "",
        val posterUrl: String = "",
        val updatedAt: Long = System.currentTimeMillis(),
        val completed: Boolean = false
    ) {
        val fraction: Float
            get() = if (durationSec > 0) (positionSec.toFloat() / durationSec.toFloat()).coerceIn(0f, 1f) else 0f
    }

    data class ProgramReminder(
        val id: String,
        val channelKey: String,
        val channelTitle: String,
        val channelNum: String = "",
        val programTitle: String,
        val startMs: Long,
        val stopMs: Long
    )

    data class SyncState(
        val favorites: List<String> = emptyList(),
        val vodProgress: Map<String, VodProgressEntry> = emptyMap(),
        val reminders: List<ProgramReminder> = emptyList()
    )

    fun canonicalChannelKey(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).take(160)

    fun isVodCompleted(positionSec: Int, durationSec: Int): Boolean =
        durationSec >= 60 && positionSec.toFloat() / durationSec.toFloat() >= 0.94f

    fun formatResumeTime(positionSec: Int): String {
        val clamped = positionSec.coerceAtLeast(0)
        val mins = clamped / 60
        val secs = clamped % 60
        return String.format(Locale.US, "%02d:%02d", mins, secs)
    }

    fun reminderId(channelKey: String, startMs: Long): String =
        "${canonicalChannelKey(channelKey)}:$startMs"

    fun loadLocalVodProgress(prefs: SharedPreferences): Map<String, VodProgressEntry> {
        val raw = prefs.getString(VOD_PROGRESS_CACHE, null) ?: return emptyMap()
        return runCatching { parseVodProgressJson(JSONObject(raw)) }.getOrDefault(emptyMap())
    }

    fun saveLocalVodProgress(prefs: SharedPreferences, progress: Map<String, VodProgressEntry>) {
        val cleaned = progress.filterValues { !it.completed && it.positionSec >= 10 }
        prefs.edit().putString(VOD_PROGRESS_CACHE, serializeVodProgressJson(cleaned).toString()).apply()
    }

    fun loadLocalReminders(
        prefs: SharedPreferences,
        nowMs: Long = System.currentTimeMillis()
    ): List<ProgramReminder> {
        val raw = prefs.getString(PROGRAM_REMINDERS_CACHE, null) ?: return emptyList()
        return runCatching { parseRemindersJson(JSONArray(raw), nowMs) }.getOrDefault(emptyList())
    }

    fun saveLocalReminders(
        prefs: SharedPreferences,
        reminders: List<ProgramReminder>,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val active = reminders
            .filter { it.stopMs >= nowMs - 5 * 60_000L }
            .distinctBy { it.id }
            .sortedBy { it.startMs }
            .take(80)
        prefs.edit().putString(PROGRAM_REMINDERS_CACHE, serializeRemindersJson(active).toString()).apply()
    }

    fun parseVodProgressJson(json: JSONObject?, includeCompleted: Boolean = false): Map<String, VodProgressEntry> {
        if (json == null) return emptyMap()
        val out = linkedMapOf<String, VodProgressEntry>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val rawKey = keys.next()
            val movieId = rawKey.trim().removePrefix("movie:").removePrefix("MOVIE:").take(80)
            if (movieId.isBlank()) continue
            val item = json.optJSONObject(rawKey) ?: continue
            val positionSec = item.optInt("positionSec", item.optInt("position_sec", 0)).coerceAtLeast(0)
            val durationSec = item.optInt("durationSec", item.optInt("duration_sec", 0)).coerceAtLeast(0)
            val updatedAt = item.optLong("updatedAt", item.optLong("updated_at", System.currentTimeMillis()))
            val completed = item.optBoolean("completed", false) || isVodCompleted(positionSec, durationSec)
            if (completed && !includeCompleted) continue
            if (!completed && positionSec < 10) continue
            out[movieId] = VodProgressEntry(
                positionSec = if (completed) 0 else positionSec,
                durationSec = durationSec,
                title = item.optString("title", "").trim().take(140),
                posterUrl = item.optString("posterUrl", item.optString("poster_url", "")).trim().take(500),
                updatedAt = updatedAt,
                completed = completed
            )
        }
        return out
    }

    fun serializeVodProgressJson(progress: Map<String, VodProgressEntry>): JSONObject {
        val obj = JSONObject()
        progress.entries
            .sortedByDescending { it.value.updatedAt }
            .take(120)
            .forEach { (rawId, entry) ->
                val movieId = rawId.trim().removePrefix("movie:").removePrefix("MOVIE:").take(80)
                if (movieId.isBlank()) return@forEach
                val item = JSONObject()
                    .put("positionSec", if (entry.completed) 0 else entry.positionSec.coerceAtLeast(0))
                    .put("durationSec", entry.durationSec.coerceAtLeast(0))
                    .put("updatedAt", entry.updatedAt)
                if (entry.title.isNotBlank()) item.put("title", entry.title.take(140))
                if (entry.posterUrl.isNotBlank()) item.put("posterUrl", entry.posterUrl.take(500))
                if (entry.completed) item.put("completed", true)
                obj.put(movieId, item)
            }
        return obj
    }

    fun parseRemindersJson(
        array: JSONArray?,
        nowMs: Long = System.currentTimeMillis()
    ): List<ProgramReminder> {
        if (array == null) return emptyList()
        val seen = HashSet<String>()
        val out = mutableListOf<ProgramReminder>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val channelKey = canonicalChannelKey(
                item.optString("channelKey", item.optString("channel_key", ""))
            )
            val programTitle = item.optString("programTitle", item.optString("program_title", "")).trim().take(180)
            val startMs = item.optLong("startMs", item.optLong("start_ms", 0L))
            val rawStopMs = item.optLong("stopMs", item.optLong("stop_ms", 0L))
            if (channelKey.isBlank() || programTitle.isBlank() || startMs <= 0L) continue
            val stopMs = if (rawStopMs > startMs) rawStopMs else startMs + 30 * 60_000L
            if (stopMs < nowMs - 5 * 60_000L) continue
            val id = item.optString("id", "").trim().ifBlank { "$channelKey:$startMs" }.take(200)
            if (!seen.add(id)) continue
            out.add(
                ProgramReminder(
                    id = id,
                    channelKey = channelKey,
                    channelTitle = item.optString("channelTitle", item.optString("channel_title", "")).trim().take(120),
                    channelNum = item.optString("channelNum", item.optString("channel_num", "")).trim().take(24),
                    programTitle = programTitle,
                    startMs = startMs,
                    stopMs = stopMs
                )
            )
            if (out.size >= 80) break
        }
        return out.sortedBy { it.startMs }
    }

    fun serializeRemindersJson(reminders: List<ProgramReminder>): JSONArray {
        val arr = JSONArray()
        reminders.distinctBy { it.id }.sortedBy { it.startMs }.take(80).forEach { r ->
            val obj = JSONObject()
                .put("id", r.id)
                .put("channelKey", canonicalChannelKey(r.channelKey))
                .put("channelTitle", r.channelTitle.take(120))
                .put("programTitle", r.programTitle.take(180))
                .put("startMs", r.startMs)
                .put("stopMs", r.stopMs)
            if (r.channelNum.isNotBlank()) obj.put("channelNum", r.channelNum.take(24))
            arr.put(obj)
        }
        return arr
    }

    fun parseSyncStateJson(
        json: JSONObject?,
        nowMs: Long = System.currentTimeMillis()
    ): SyncState {
        if (json == null) return SyncState()
        val favArray = json.optJSONArray("favorites")
        val favorites = buildList {
            if (favArray != null) {
                val seen = HashSet<String>()
                for (index in 0 until favArray.length()) {
                    val key = canonicalChannelKey(favArray.optString(index, ""))
                    if (key.isNotBlank() && seen.add(key)) add(key)
                }
            }
        }
        val vodJson = json.optJSONObject("vodProgress") ?: json.optJSONObject("vod_progress")
        val vodProgress = parseVodProgressJson(vodJson)
        val reminders = parseRemindersJson(json.optJSONArray("reminders"), nowMs)
        return SyncState(favorites = favorites, vodProgress = vodProgress, reminders = reminders)
    }

    fun mergeCloudFavorites(
        localFavorites: Set<String>,
        cloudFavorites: Collection<String>,
        channels: List<Channel>
    ): Set<String> {
        if (cloudFavorites.isEmpty()) return localFavorites
        val merged = linkedSetOf<String>()
        merged.addAll(localFavorites)
        val byCanonicalId = channels.associateBy { canonicalChannelKey(it.id) }
        val byCanonicalName = channels.associateBy { canonicalChannelKey(it.name) }
        for (raw in cloudFavorites) {
            val key = canonicalChannelKey(raw)
            if (key.isBlank()) continue
            val matched = byCanonicalId[key] ?: byCanonicalName[key]
            if (matched != null) {
                merged.add(matched.id)
            }
        }
        return merged
    }

    fun mergeVodProgress(
        local: Map<String, VodProgressEntry>,
        cloud: Map<String, VodProgressEntry>
    ): Map<String, VodProgressEntry> {
        val merged = linkedMapOf<String, VodProgressEntry>()
        merged.putAll(local.filterValues { !it.completed && it.positionSec >= 10 })
        for ((movieId, entry) in cloud) {
            val prev = merged[movieId]
            if (prev == null || entry.updatedAt >= prev.updatedAt) {
                if (entry.completed || entry.positionSec < 10) {
                    merged.remove(movieId)
                } else {
                    merged[movieId] = entry
                }
            }
        }
        return merged
    }

    fun mergeReminders(
        local: List<ProgramReminder>,
        cloud: List<ProgramReminder>,
        nowMs: Long = System.currentTimeMillis()
    ): List<ProgramReminder> {
        val byId = linkedMapOf<String, ProgramReminder>()
        for (item in local + cloud) {
            if (item.stopMs < nowMs - 5 * 60_000L) continue
            byId[item.id] = item
        }
        return byId.values.sortedBy { it.startMs }.take(80)
    }

    fun fetchSyncState(
        prefs: SharedPreferences,
        client: OkHttpClient
    ): SyncState? {
        if (!isEnrolled(prefs)) return null
        val token = prefs.getString(DEVICE_TOKEN, null)?.takeIf(String::isNotBlank) ?: return null
        return runCatching {
            client.newCall(
                Request.Builder()
                    .url("$HUB_URL/api/v1/devices/sync-state")
                    .header("Authorization", "Bearer $token")
                    .get()
                    .build()
            ).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use null
                val root = JSONObject(body)
                val syncObj = root.optJSONObject("syncState") ?: return@use null
                if (syncObj.optBoolean("tablePending", false)) return@use null
                parseSyncStateJson(syncObj)
            }
        }.getOrNull()
    }

    fun pushSyncState(
        prefs: SharedPreferences,
        client: OkHttpClient,
        favorites: Collection<String>? = null,
        vodProgress: Map<String, VodProgressEntry>? = null,
        reminders: List<ProgramReminder>? = null,
        favoritesMode: String = "replace",
        remindersMode: String = "replace"
    ): SyncState? {
        if (!isEnrolled(prefs)) return null
        val token = prefs.getString(DEVICE_TOKEN, null)?.takeIf(String::isNotBlank) ?: return null
        if (favorites == null && vodProgress == null && reminders == null) return null
        return runCatching {
            val payload = JSONObject()
            if (favorites != null) {
                val canonical = favorites.map(::canonicalChannelKey).filter(String::isNotBlank).distinct().take(300)
                payload.put("favorites", JSONArray(canonical))
                payload.put("favoritesMode", favoritesMode)
            }
            if (vodProgress != null) {
                payload.put("vodProgress", serializeVodProgressJson(vodProgress))
            }
            if (reminders != null) {
                payload.put("reminders", serializeRemindersJson(reminders))
                payload.put("remindersMode", remindersMode)
            }
            client.newCall(
                Request.Builder()
                    .url("$HUB_URL/api/v1/devices/sync-state")
                    .header("Authorization", "Bearer $token")
                    .put(payload.toString().toRequestBody(jsonMediaType))
                    .build()
            ).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use null
                val syncObj = JSONObject(body).optJSONObject("syncState") ?: return@use null
                parseSyncStateJson(syncObj)
            }
        }.getOrNull()
    }

    private fun JSONObject.stringOrNull(key: String): String? =
        if (isNull(key)) null else optString(key).takeIf(String::isNotBlank)

    private fun JSONArray?.toPackageSet(): Set<String> {
        if (this == null) return emptySet()
        return buildSet {
            for (index in 0 until length()) {
                when (val value = opt(index)) {
                    is String -> value.takeIf(String::isNotBlank)?.let(::add)
                    is JSONObject -> value.optString("packageName").takeIf(String::isNotBlank)?.let(::add)
                }
            }
        }
    }
}
