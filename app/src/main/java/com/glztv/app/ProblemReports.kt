package com.glztv.app

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.annotation.RequiresApi
import com.glztv.app.player.PlaybackErrorCategory
import okhttp3.OkHttpClient
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tells GLZ Hub (TVs → Problems) about crashes and channels that don't play.
 *
 * A crash is written down when it happens and sent the next time the app runs. A channel is sent at once or not at
 * all: a TV without internet would otherwise report every channel as dead. Links never leave the device, because
 * they can hold the provider's user name and password.
 */
internal object ProblemReports {
    private const val STORE = "glz_problems"
    private const val CRASHES = "crashes"
    private const val DEAD_CHANNELS = "dead_channels"
    private const val LAST_EXIT = "last_exit"
    private const val MAX_KEPT = 10

    private fun store(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(STORE, Context.MODE_PRIVATE)

    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Written synchronously: the process is about to go away.
            runCatching { keep(app, "crash", crashTitle(error), crashDetail(error), System.currentTimeMillis()) }
            previous?.uncaughtException(thread, error)
        }
    }

    private fun keep(context: Context, kind: String, title: String, detail: String, at: Long) {
        val prefs = store(context)
        val kept = runCatching { JSONArray(prefs.getString(CRASHES, "[]")) }.getOrDefault(JSONArray())
        if (kept.length() >= MAX_KEPT) return
        kept.put(problem(kind, title, title, detail).put("at", at))
        prefs.edit().putString(CRASHES, kept.toString()).commit()
    }

    private fun problem(kind: String, key: String, title: String, detail: String): JSONObject = JSONObject()
        .put("kind", kind)
        .put("key", key.take(160))
        .put("title", title.take(160))
        .put("detail", detail.take(1_200))
        .put("appVersion", BuildConfig.VERSION_NAME)

    /** Sends what earlier runs left behind. Call off the main thread. */
    fun sendKept(context: Context, prefs: SharedPreferences, client: OkHttpClient) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) runCatching { readSystemExits(context) }
        val store = store(context)
        val kept = runCatching { JSONArray(store.getString(CRASHES, "[]")) }.getOrDefault(JSONArray())
        if (kept.length() == 0) return
        if (runCatching { GlzHubManager.reportProblems(prefs, client, kept) }.getOrDefault(false)) {
            store.edit().remove(CRASHES).apply()
        }
    }

    /** Freezes, crashes in native code and low memory never reach the handler above; Android keeps a list of them. */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun readSystemExits(context: Context) {
        val store = store(context)
        val since = store.getLong(LAST_EXIT, 0L)
        val exits = context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(null, 0, 5)
            .filter { it.timestamp > since }
        for (exit in exits) {
            val onScreen = exit.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_VISIBLE
            val title = when (exit.reason) {
                ApplicationExitInfo.REASON_ANR -> "The app stopped responding"
                ApplicationExitInfo.REASON_CRASH_NATIVE -> "Crash in the video or system code"
                ApplicationExitInfo.REASON_LOW_MEMORY -> if (onScreen) "Closed because the TV ran out of memory" else null
                else -> null
            } ?: continue
            keep(context, "crash", title, withoutLinks(exit.description.orEmpty()), exit.timestamp)
        }
        exits.maxOfOrNull { it.timestamp }?.let { store.edit().putLong(LAST_EXIT, it).apply() }
    }

    /** The channel failed on its own link and on every backup. Call off the main thread. */
    fun channelDown(context: Context, prefs: SharedPreferences, client: OkHttpClient, channel: Channel, category: PlaybackErrorCategory?) {
        val key = channelKey(channel)
        val store = store(context)
        val known = store.getStringSet(DEAD_CHANNELS, emptySet()).orEmpty()
        val title = listOf(channel.number.trim(), channel.name.trim()).filter(String::isNotEmpty).joinToString(" ")
        val detail = category?.name?.lowercase()?.replace('_', ' ') ?: "no picture"
        val sent = runCatching {
            GlzHubManager.reportProblems(prefs, client, JSONArray().put(problem("channel", key, title, detail)))
        }.getOrDefault(false)
        if (sent && key !in known) store.edit().putStringSet(DEAD_CHANNELS, known + key).apply()
    }

    /** The channel plays again. Only says so for one that was reported. */
    fun channelBack(context: Context, prefs: SharedPreferences, client: OkHttpClient, channel: Channel) {
        val key = channelKey(channel)
        val store = store(context)
        val known = store.getStringSet(DEAD_CHANNELS, emptySet()).orEmpty()
        if (key !in known) return
        val sent = runCatching {
            GlzHubManager.reportProblems(
                prefs, client,
                JSONArray().put(JSONObject().put("kind", "channel").put("key", key).put("resolved", true))
            )
        }.getOrDefault(false)
        if (sent) store.edit().putStringSet(DEAD_CHANNELS, known - key).apply()
    }

    private fun channelKey(channel: Channel) = channel.name.trim().lowercase().take(160)

    internal fun withoutLinks(text: String): String =
        text.replace(Regex("""[A-Za-z][A-Za-z0-9+.-]*://\S+"""), "(link)").trim()

    private fun rootOf(error: Throwable): Throwable {
        var root = error
        repeat(10) { root = root.cause ?: return root }
        return root
    }

    /** The kind of error and the first line of ours it went through, so the same crash gets the same title. */
    internal fun crashTitle(error: Throwable): String {
        val root = rootOf(error)
        val place = root.stackTrace.firstOrNull { it.className.startsWith("com.glztv") } ?: root.stackTrace.firstOrNull()
        val at = place?.let { " in ${it.fileName ?: it.className.substringAfterLast('.')}:${it.lineNumber}" }.orEmpty()
        return "${root.javaClass.simpleName.ifBlank { "Crash" }}$at"
    }

    internal fun crashDetail(error: Throwable): String {
        val root = rootOf(error)
        val frames = root.stackTrace.take(8).joinToString("\n") { "${it.className}.${it.methodName}:${it.lineNumber}" }
        return "${root.javaClass.name}: ${withoutLinks(root.message.orEmpty())}\n$frames"
    }
}
