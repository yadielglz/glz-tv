package com.glztv.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLDecoder
import java.util.Calendar
import java.util.TimeZone

object GithubUpdateManager {
    private const val RELEASES =
        "https://api.github.com/repos/yadielglz/glz-tv/releases?per_page=30"
    private const val APK_MIME = "application/vnd.android.package-archive"

    /**
     * Which GitHub release ring this install follows. The [markers] are matched against the
     * lowercased tag suffix (the part after the first `-`). Stable releases (no suffix) are
     * offered on every channel; a channel additionally accepts its own pre-release tags.
     */
    enum class UpdateChannel(
        val id: String,
        val label: String,
        val markers: List<String>,
        val legacyIds: List<String> = emptyList()
    ) {
        PRODUCTION(
            id = "production",
            label = "Production Stable",
            markers = emptyList(),
            legacyIds = listOf("prod")
        ),
        WEEKLY(
            id = "weekly",
            label = "Weekly",
            markers = listOf("weekly", "family"),
            legacyIds = listOf("family")
        ),
        BIWEEKLY(
            id = "biweekly",
            label = "Bi-Weekly",
            markers = listOf("biweekly", "rc"),
            legacyIds = listOf("rc")
        ),
        MONTHLY(
            id = "monthly",
            label = "Stable (Monthly)",
            markers = listOf("monthly")
        ),
        TESTING(
            id = "testing",
            label = "Testing",
            markers = listOf("testing", "beta"),
            legacyIds = listOf("beta")
        );

        val marker: String? get() = markers.firstOrNull()

        companion object {
            // Legacy enum aliases to preserve compatibility with existing code and tests
            val FAMILY get() = WEEKLY
            val BETA get() = TESTING
            val RELEASE_CANDIDATE get() = BIWEEKLY

            fun from(id: String?): UpdateChannel =
                values().firstOrNull { channel ->
                    channel.id.equals(id, ignoreCase = true) ||
                    channel.legacyIds.any { it.equals(id, ignoreCase = true) }
                } ?: PRODUCTION
        }
    }

    /**
     * The first release on the Production ring. Every stable release tagged before this one
     * belongs to the legacy Family ring, so Production installs are never offered an older build.
     */
    internal const val PRODUCTION_FLOOR = "26.902.05"

    data class MilestoneStatus(
        val milestoneDeadlineMillis: Long,
        val forceDeadlineMillis: Long,
        val isPastMilestone: Boolean,
        val isForceRequired: Boolean
    )

    data class UpdateInfo(
        val version: String,
        val downloadUrl: String,
        val releaseUrl: String,
        val notes: String,
        val publishedAt: String? = null
    )

    /**
     * Parse release date from a version name: "2.01.01.02" (year.month.week of the month.version), before year 2
     * "1.42.6.02" (year.week.day.version), or legacy "2026.1016.15".
     * Returns timestamp in millis at start of day in GMT-5, or null if unparseable.
     */
    fun parseReleaseDate(versionName: String): Long? {
        val weekMatch = Regex("""^(?:v)?(\d{1,2})\.(\d{1,2})\.(\d{1,2})\.(\d{1,2})""").find(versionName)
        if (weekMatch != null) {
            val (yearStr, second, third, _) = weekMatch.destructured
            val month = second.toIntOrNull() ?: return null
            val week = third.toIntOrNull() ?: return null
            val year = yearStr.toIntOrNull() ?: return null
            val tz = TimeZone.getTimeZone("GMT-5")
            // Fixed to US weeks (Sunday first): the box's own language must not move the date.
            val cal = Calendar.getInstance(tz, java.util.Locale.US).apply {
                clear()
                if (year <= 1) {
                    set(Calendar.YEAR, 2026)
                    set(Calendar.WEEK_OF_YEAR, second.toInt())
                    set(Calendar.DAY_OF_WEEK, Calendar.SUNDAY)
                    // The day can go past 7 when a week runs long (1.53.8 is the day after 1.53.7).
                    timeInMillis
                    add(Calendar.DAY_OF_MONTH, third.toInt() - 1)
                } else {
                    // Year 2 is 2027. Week 1 is the 1st to the 7th, week 5 what is left after the 28th.
                    // 2.0.0.10 came before this scheme and counts as January 1.
                    set(2025 + year, month.coerceIn(1, 12) - 1, (week.coerceIn(1, 5) - 1) * 7 + 1)
                }
            }
            return cal.timeInMillis
        }
        val match = Regex("""^(?:v)?(\d{4})\.(\d{2})(\d{2})""").find(versionName) ?: return null
        val (yStr, mStr, dStr) = match.destructured
        val cal = Calendar.getInstance(TimeZone.getTimeZone("GMT-5")).apply {
            set(Calendar.YEAR, yStr.toInt())
            set(Calendar.MONTH, mStr.toInt() - 1)
            set(Calendar.DAY_OF_MONTH, dStr.toInt())
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    /**
     * Calculates the monthly milestone deadline for a release on the Monthly channel.
     * The milestone deadline is the 9th of the month or the 2nd Friday of the month
     * at 23:59:00 GMT-5, whichever comes first in the cycle, ensuring a ~30-day
     * rolling period (e.g. 2026.1016.15 released 10/16 is valid to 11/13 23:59:00 GMT-5).
     */
    fun getMonthlyMilestoneDeadline(releaseDateMillis: Long): Long {
        val tz = TimeZone.getTimeZone("GMT-5")
        val cal = Calendar.getInstance(tz).apply { timeInMillis = releaseDateMillis }
        val releaseYear = cal.get(Calendar.YEAR)
        val releaseMonth = cal.get(Calendar.MONTH)

        // Check subsequent month
        var targetYear = releaseYear
        var targetMonth = releaseMonth + 1
        if (targetMonth > 11) {
            targetMonth = 0
            targetYear += 1
        }

        val d9 = Calendar.getInstance(tz).apply {
            set(Calendar.YEAR, targetYear)
            set(Calendar.MONTH, targetMonth)
            set(Calendar.DAY_OF_MONTH, 9)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val f2 = Calendar.getInstance(tz).apply {
            set(Calendar.YEAR, targetYear)
            set(Calendar.MONTH, targetMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            val firstDow = get(Calendar.DAY_OF_WEEK)
            val daysToFriday = (Calendar.FRIDAY - firstDow + 7) % 7
            val firstFriday = 1 + daysToFriday
            val secondFriday = firstFriday + 7
            set(Calendar.DAY_OF_MONTH, secondFriday)
        }.timeInMillis

        val earlier = minOf(d9, f2)
        val later = maxOf(d9, f2)

        // If the earlier date provides at least 25 days of life, use it.
        // If not (e.g. released 10/16 where Nov 9 is only 24 days away), use the 2nd Friday (11/13)
        // so it stays within the 30 rolling days milestone period.
        val twentyFiveDays = 25L * 24 * 60 * 60 * 1000L
        return if ((earlier - releaseDateMillis) >= twentyFiveDays) {
            earlier
        } else {
            later
        }
    }

    /**
     * Checks whether the current build on the Monthly channel is past its milestone deadline,
     * and if it is 7+ days overdue (triggering a mandatory force update).
     */
    fun checkMilestoneStatus(
        versionName: String = BuildConfig.VERSION_NAME,
        currentTimeMillis: Long = System.currentTimeMillis()
    ): MilestoneStatus {
        val releaseDate = parseReleaseDate(versionName) ?: currentTimeMillis
        val milestoneDeadline = getMonthlyMilestoneDeadline(releaseDate)
        val sevenDays = 7L * 24 * 60 * 60 * 1000L
        val forceDeadline = milestoneDeadline + sevenDays

        val isPastMilestone = currentTimeMillis >= milestoneDeadline
        val isForceRequired = currentTimeMillis >= forceDeadline

        return MilestoneStatus(
            milestoneDeadlineMillis = milestoneDeadline,
            forceDeadlineMillis = forceDeadline,
            isPastMilestone = isPastMilestone,
            isForceRequired = isForceRequired
        )
    }

    fun check(
        client: OkHttpClient,
        channel: UpdateChannel = UpdateChannel.PRODUCTION,
        isMobileBuild: Boolean = BuildConfig.IS_MOBILE
    ): UpdateInfo? {
        val response = client.newCall(
            Request.Builder()
                .url(RELEASES)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "GLZ-TV/${BuildConfig.VERSION_NAME}")
                .build()
        ).execute()
        val text = response.body?.string().orEmpty()
        check(response.isSuccessful) { "GitHub returned ${response.code}" }
        val releases = JSONArray(text)
        // The phone build calls itself 1.2.3.4-mob but ships in release v1.2.3.4.
        val currentVersion = BuildConfig.VERSION_NAME.removeSuffix("-mob")
        val currentBase = currentVersion.substringBefore("-")
        val currentTag = "v$currentVersion"

        // The newest published release on the selected channel. published_at is ISO-8601,
        // so lexical comparison matches chronological order.
        val newest = (0 until releases.length())
            .map { releases.getJSONObject(it) }
            .filterNot { it.optBoolean("draft", false) }
            .filter { matchesChannel(it.getString("tag_name"), channel) && apkFor(assetNames(it), isMobileBuild) != null }
            .maxByOrNull { it.optString("published_at") }
            ?: return null

        val tag = newest.getString("tag_name")
        val version = tag.removePrefix("v")
        // The same version still counts as an update when it swaps the TV app for the phone app, or back.
        val sameApp = isMobileBuild == BuildConfig.IS_MOBILE
        if (sameApp && tag.equals(currentTag, ignoreCase = true)) return null
        // Never step onto an older base version (e.g. a Beta user must not be pulled back
        // to an older stable). Equal base is allowed so rc1 -> rc2 -> final still flows.
        if (compareVersions(version.substringBefore("-"), currentBase) < 0) return null
        val assets = newest.optJSONArray("assets") ?: return null
        val apkName = apkFor(assetNames(newest), isMobileBuild)
        val asset = (0 until assets.length())
            .map { assets.getJSONObject(it) }
            .firstOrNull { it.optString("name") == apkName }
            ?: return null
        return UpdateInfo(
            version = version,
            downloadUrl = asset.getString("browser_download_url"),
            releaseUrl = newest.optString("html_url"),
            notes = newest.optString("body").take(1_600),
            publishedAt = newest.optString("published_at").ifBlank { null }
        )
    }

    /**
     * Converts release notes into clean, user-facing bullet points by stripping
     * raw GitHub boilerplate ("## What's Changed", "**Full Changelog**: ...",
     * "by @user in https://...", PR numbers, and commit hashes).
     */
    fun sanitizeReleaseNotes(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence()
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !line.startsWith("#") &&
                    !line.startsWith("**Full Changelog**", ignoreCase = true) &&
                    !line.contains("/compare/", ignoreCase = true) &&
                    !line.equals("What's Changed", ignoreCase = true) &&
                    !line.equals("New Contributors", ignoreCase = true)
            }
            .map { line ->
                line.removePrefix("- ")
                    .removePrefix("* ")
                    .removePrefix("• ")
                    .replace(Regex("""\s+by\s+@[\w-]+\s+in\s+https?://\S+""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""\s*\(#\d+\)"""), "")
                    .replace(Regex("""^(?:feat|fix|perf|refactor|ui|chore)(?:\([^)]*\))?:\s*""", RegexOption.IGNORE_CASE), "")
                    .replace(Regex("""\*\*([^*]+)\*\*"""), "$1")
                    .replace(Regex("""`([^`]+)`"""), "$1")
                    .trim()
                    .replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
            .filter { it.length >= 4 && !it.startsWith("http://") && !it.startsWith("https://") }
            .distinct()
            .take(8)
            .toList()
    }

    /**
     * Year.month.week.version since 2.01.01.02, year.week.day.version before that. The numbering before both
     * (26.902.05, 2026.1016.12) has three or four digits in the second place, so it never matches.
     */
    internal fun isNewEra(version: String): Boolean {
        return Regex("""^(?:v)?\d{1,2}\.\d{1,2}\.\d{1,2}\.\d{1,2}""").containsMatchIn(version) ||
            Regex("""^(?:v)?1\.(?:[4-9]\d|\d{3,})\.\d{3}(?:$|-).*""").containsMatchIn(version)
    }

    private fun assetNames(release: JSONObject): List<String> {
        val assets = release.optJSONArray("assets") ?: return emptyList()
        return (0 until assets.length()).map { assets.getJSONObject(it).optString("name") }
    }

    /**
     * The file for this device in a release that holds both: `GLZ-TV-<version>.apk` for TVs and
     * `GLZ-TV-Mobile-<version>.apk` for phones. Null when the release has none for it.
     */
    internal fun apkFor(names: List<String>, isMobileBuild: Boolean): String? =
        names.firstOrNull { name ->
            name.endsWith(".apk", ignoreCase = true) &&
                name.contains(Regex("mob", RegexOption.IGNORE_CASE)) == isMobileBuild
        }

    /** Phones had releases of their own, tagged like this, up to 1.53.4.15. */
    internal fun isMobileTag(tag: String): Boolean {
        val version = tag.removePrefix("v")
        val base = version.substringBefore("-")
        val suffix = version.substringAfter("-", "").lowercase()
        return base.endsWith("M") ||
            suffix == "m" ||
            suffix.startsWith("m-") ||
            suffix == "mob" ||
            suffix.startsWith("mob-") ||
            suffix == "mobile" ||
            suffix.startsWith("mobile-")
    }

    internal fun matchesChannel(
        tag: String,
        channel: UpdateChannel
    ): Boolean {
        if (isMobileTag(tag)) return false
        val version = tag.removePrefix("v")
        val base = version.substringBefore("-")
        val suffix = version.substringAfter("-", "").lowercase()
        val numericBase = base.isNotEmpty() && base.all { it.isDigit() || it == '.' }
        val stable = suffix.isEmpty() && numericBase
        return when (channel) {
            // Production: stable tags from new era or floor onward
            UpdateChannel.PRODUCTION -> stable && (isNewEra(base) || compareVersions(base, PRODUCTION_FLOOR) >= 0)
            // Monthly: tags with -monthly, or stable tags from new era or floor onward
            UpdateChannel.MONTHLY -> (numericBase && suffix.startsWith("monthly")) || (stable && (isNewEra(base) || compareVersions(base, PRODUCTION_FLOOR) >= 0))
            // Pre-release and cadence rings: accept their own markers (and legacy markers) OR any newer stable release
            UpdateChannel.WEEKLY,
            UpdateChannel.BIWEEKLY,
            UpdateChannel.TESTING -> stable || (numericBase && channel.markers.any { suffix.startsWith(it) })
        }
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    fun requestInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                )
            )
        }
    }

    fun download(context: Context, client: OkHttpClient, update: UpdateInfo): File {
        return downloadApk(context, client, update.downloadUrl, context.packageName,
            "GLZ-TV-${update.version}.apk")
    }

    fun downloadApk(
        context: Context,
        client: OkHttpClient,
        downloadUrl: String,
        expectedPackageName: String,
        suggestedName: String? = null,
        requestHeaders: Map<String, String> = emptyMap(),
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): File {
        val request = Request.Builder()
            .url(downloadUrl)
            .header("User-Agent", "GLZ-TV/${BuildConfig.VERSION_NAME}")
            .apply { requestHeaders.forEach { (name, value) -> header(name, value) } }
            .build()
        val apk = client.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Download failed (${response.code})" }
            val directory = File(context.cacheDir, "updates").apply {
                deleteRecursively()
                mkdirs()
            }
            val remoteName = response.header("Content-Disposition")
                ?.substringAfter("filename=", "")
                ?.trim(' ', '"')
                ?.takeIf(String::isNotBlank)
                ?: runCatching {
                    URLDecoder.decode(response.request.url.pathSegments.lastOrNull(), "UTF-8")
                }.getOrNull()
            val safeName = (suggestedName ?: remoteName ?: "managed-app.apk")
                .replace(Regex("[^A-Za-z0-9._-]"), "_")
                .let { if (it.endsWith(".apk", true)) it else "$it.apk" }
            val target = File(directory, safeName)
            val body = response.body ?: error("Server returned an empty APK")
            val totalBytes = body.contentLength()
            body.byteStream().use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var bytesRead = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        bytesRead += count
                        onProgress(bytesRead, totalBytes)
                    }
                }
            }
            target
        }
        check(apk.length() > 0) { "Downloaded APK is empty" }
        val packageInfo = context.packageManager.getPackageArchiveInfo(apk.absolutePath, 0)
            ?: error("Downloaded file is not a valid APK")
        check(packageInfo.packageName == expectedPackageName ||
              (expectedPackageName == "com.glztv.app" && packageInfo.packageName == "glz.tv.app") ||
              (expectedPackageName == "glz.tv.app" && packageInfo.packageName == "com.glztv.app")) {
            "Downloaded APK is ${packageInfo.packageName}, expected $expectedPackageName"
        }
        return apk
    }

    /** Set before a self-update is committed; BootReceiver reopens the app once the new version is in. */
    const val PREF_RELAUNCH_AFTER_UPDATE = "relaunch_after_update"
    const val PREF_LAST_UPDATE_ERROR = "last_update_error"
    const val EXTRA_VERSION = "glz_update_version"
    private const val PREF_UPDATE_STATE = "update_state"
    private const val PREF_UPDATE_VERSION = "update_state_version"

    /** Where this device stands with an update. The Hub shows it, so a TV that waits for someone says so. */
    enum class UpdateState { CURRENT, AVAILABLE, DOWNLOADING, READY, WAITING_OK, NO_PERMISSION, FAILED }

    fun noteState(prefs: SharedPreferences, state: UpdateState, version: String = "", message: String = "") {
        prefs.edit()
            .putString(PREF_UPDATE_STATE, state.name)
            .putString(PREF_UPDATE_VERSION, version)
            .apply { if (state == UpdateState.FAILED) putString(PREF_LAST_UPDATE_ERROR, message.take(200)) }
            .apply()
    }

    /** For the heartbeat. Null until the first check. */
    fun updateReport(prefs: SharedPreferences): JSONObject? {
        val state = prefs.getString(PREF_UPDATE_STATE, null) ?: return null
        val failed = state == UpdateState.FAILED.name
        return JSONObject()
            .put("state", state.lowercase())
            .put("version", prefs.getString(PREF_UPDATE_VERSION, "").orEmpty())
            .put("message", if (failed) prefs.getString(PREF_LAST_UPDATE_ERROR, "").orEmpty() else "")
    }

    /** Android 12 and newer install an update of the app itself without asking, once "install unknown apps" is allowed. */
    fun installsSilently(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && canInstall(context)

    /**
     * Whether an update may install itself now: the TV sits idle, nothing plays and no window is open. [idleMillis]
     * is the time since the last key.
     */
    internal fun mayInstallNow(screensaver: Boolean, busy: Boolean, idleMillis: Long): Boolean =
        !busy && (screensaver || idleMillis >= 20 * 60_000L)

    /** Android's own install question, kept while GLZ TV isn't on screen: Android 10+ doesn't let it open then. */
    @Volatile
    var pendingConfirm: Intent? = null

    @Volatile
    var appOnScreen = false
    private const val PREFS_NAME = "glz_tv"

    /**
     * Installs [apk] over the running app through PackageInstaller.
     *
     * On Android 12+ (API 31) a self-update with USER_ACTION_NOT_REQUIRED, the
     * UPDATE_PACKAGES_WITHOUT_USER_ACTION permission and "install unknown apps" allowed goes through
     * with no confirmation screen. Android then stops the app, swaps in the new version and
     * BootReceiver reopens it. On older Android, or if the system still wants confirmation,
     * UpdateInstallReceiver shows the normal install prompt instead.
     */
    fun installUpdate(context: Context, apk: File, version: String = "") {
        val app = context.applicationContext
        val installer = app.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(app.packageName)
            setSize(apk.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                apk.inputStream().use { input ->
                    session.openWrite("base.apk", 0, apk.length()).use { output ->
                        input.copyTo(output)
                        session.fsync(output)
                    }
                }
                val callback = Intent(app, UpdateInstallReceiver::class.java).putExtra(EXTRA_VERSION, version)
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
                val pending = PendingIntent.getBroadcast(app, sessionId, callback, flags)
                app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .putBoolean(PREF_RELAUNCH_AFTER_UPDATE, true)
                    .remove(PREF_LAST_UPDATE_ERROR)
                    .commit()
                session.commit(pending.intentSender)
            }
        } catch (error: Throwable) {
            runCatching { installer.abandonSession(sessionId) }
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putBoolean(PREF_RELAUNCH_AFTER_UPDATE, false)
                .apply()
            throw error
        }
    }

    fun launchInstaller(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.updates",
            apk
        )
        context.startActivity(
            Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        )
    }

    internal fun compareVersions(left: String, right: String): Int {
        val leftNewEra = isNewEra(left)
        val rightNewEra = isNewEra(right)
        if (leftNewEra && !rightNewEra) return 1
        if (!leftNewEra && rightNewEra) return -1

        val leftParts = left.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        val rightParts = right.split('.').map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }
        return (0 until maxOf(leftParts.size, rightParts.size))
            .firstNotNullOfOrNull { index ->
                val comparison = (leftParts.getOrNull(index) ?: 0)
                    .compareTo(rightParts.getOrNull(index) ?: 0)
                comparison.takeIf { it != 0 }
            } ?: 0
    }
}
