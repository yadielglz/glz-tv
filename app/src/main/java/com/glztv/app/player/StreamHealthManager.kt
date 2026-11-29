package com.glztv.app.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.glztv.app.Channel
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/**
 * Robust, connection-safe Stream Health Auto-Hide & Fast Auto-Recovery Manager.
 *
 * - Only hides a channel AFTER all playback retries & backup URLs are exhausted.
 * - Probes hidden channels sequentially (1 lightweight HTTP HEAD/Range request at a time,
 *   3.5s timeout, zero video decoding) so it never consumes provider stream slots.
 * - Fast recovery schedule: 30s -> 60s -> 120s -> 180s (repeats every 3 min until back).
 * - Immediately re-enables the channel the moment a probe succeeds (HTTP 2xx/3xx) or on manual refresh.
 */
class StreamHealthManager {
    private data class HiddenRecord(
        val channel: Channel,
        val hiddenAtMillis: Long,
        var nextProbeAtMillis: Long,
        var probeCount: Int = 0
    )

    private val records = LinkedHashMap<String, HiddenRecord>()

    /** Observable set of temporarily hidden channel keys for Compose UI filtering. */
    var hiddenKeys by mutableStateOf<Set<String>>(emptySet())
        private set

    fun channelKey(channel: Channel): String =
        "${channel.id.trim()}|${channel.number.trim()}|${channel.streamUrl.trim()}"

    fun isHidden(channel: Channel): Boolean = channelKey(channel) in hiddenKeys

    fun markUnavailable(channel: Channel, nowMillis: Long = System.currentTimeMillis()) {
        if (channel.streamUrl.isBlank()) return
        val key = channelKey(channel)
        synchronized(records) {
            if (!records.containsKey(key)) {
                records[key] = HiddenRecord(
                    channel = channel,
                    hiddenAtMillis = nowMillis,
                    nextProbeAtMillis = nowMillis + 30_000L,
                    probeCount = 0
                )
                hiddenKeys = records.keys.toSet()
            }
        }
    }

    fun markHealthy(channel: Channel) {
        val key = channelKey(channel)
        synchronized(records) {
            if (records.remove(key) != null) {
                hiddenKeys = records.keys.toSet()
            }
        }
    }

    fun clearAll() {
        synchronized(records) {
            if (records.isNotEmpty()) {
                records.clear()
                hiddenKeys = emptySet()
            }
        }
    }

    /**
     * Sequentially probes any hidden channels whose backoff timer has elapsed.
     * Returns the number of channels recovered and re-enabled.
     */
    fun probeDueChannels(baseClient: OkHttpClient, nowMillis: Long = System.currentTimeMillis()): Int {
        val due = synchronized(records) {
            records.entries
                .filter { it.value.nextProbeAtMillis <= nowMillis }
                .map { it.key to it.value.channel }
        }
        if (due.isEmpty()) return 0

        val probeClient = baseClient.newBuilder()
            .connectTimeout(3500, TimeUnit.MILLISECONDS)
            .readTimeout(3500, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .build()

        var recovered = 0
        for ((key, ch) in due) {
            val isBackOnline = probeStreamUrl(probeClient, ch)
            synchronized(records) {
                if (isBackOnline) {
                    if (records.remove(key) != null) recovered++
                } else {
                    val rec = records[key]
                    if (rec != null) {
                        rec.probeCount++
                        val backoffMs = when (rec.probeCount) {
                            1 -> 60_000L
                            2 -> 120_000L
                            else -> 180_000L
                        }
                        rec.nextProbeAtMillis = System.currentTimeMillis() + backoffMs
                    }
                }
                hiddenKeys = records.keys.toSet()
            }
        }
        return recovered
    }

    private fun probeStreamUrl(client: OkHttpClient, channel: Channel): Boolean {
        val url = channel.streamUrl.trim()
        if (url.isEmpty()) return false
        // Try lightweight HEAD first; if provider rejects HEAD (405/403), fall back to 1-byte Range GET
        val headReq = Request.Builder()
            .url(url)
            .head()
            .header("User-Agent", channel.headers["User-Agent"] ?: "GLZ-TV/2.0")
            .apply {
                channel.headers.forEach { (k, v) ->
                    if (!k.equals("User-Agent", ignoreCase = true)) header(k, v)
                }
            }
            .build()
        val headResult = runCatching {
            client.newCall(headReq).execute().use { resp ->
                when {
                    resp.code in 200..399 -> true
                    resp.code == 405 || resp.code == 400 || resp.code == 501 -> null // retry with Range GET
                    else -> false
                }
            }
        }.getOrNull()
        if (headResult != null) return headResult

        val getReq = Request.Builder()
            .url(url)
            .get()
            .header("Range", "bytes=0-1023")
            .header("User-Agent", channel.headers["User-Agent"] ?: "GLZ-TV/2.0")
            .apply {
                channel.headers.forEach { (k, v) ->
                    if (!k.equals("User-Agent", ignoreCase = true)) header(k, v)
                }
            }
            .build()
        return runCatching {
            client.newCall(getReq).execute().use { resp ->
                resp.code in 200..399
            }
        }.getOrDefault(false)
    }
}
