package com.glztv.app.player

import com.glztv.app.data.createPermissiveOkHttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class SpeedTestResult(
    val pingMs: Long,
    val jitterMs: Long,
    val speedMbps: Double,
    val rating: String,
    val isSuccess: Boolean,
    val errorMessage: String? = null
)

object StreamSpeedTester {
    private val DOWNLOAD_FALLBACK_URLS = listOf(
        "https://speed.cloudflare.com/__down?bytes=15000000",
        "https://ash-speed.hetzner.com/10MB.bin",
        "https://proof.ovh.net/files/10Mb.dat"
    )
    private const val PING_URL_FALLBACK = "https://1.1.1.1"
    private const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 14; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"

    suspend fun runTest(
        client: OkHttpClient = createPermissiveOkHttpClient(),
        targetStreamUrl: String? = null,
        onProgress: (Double) -> Unit = {}
    ): SpeedTestResult = withContext(Dispatchers.IO) {
        val speedClient = client.newBuilder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        val pingUrl = if (!targetStreamUrl.isNullOrBlank()) targetStreamUrl else PING_URL_FALLBACK
        val downloadUrls = buildList {
            if (!targetStreamUrl.isNullOrBlank()) add(targetStreamUrl)
            addAll(DOWNLOAD_FALLBACK_URLS)
        }

        // 1. Ping test (3 quick sample requests)
        val pings = mutableListOf<Long>()
        for (i in 0 until 3) {
            val start = System.currentTimeMillis()
            val ok = runCatching {
                val req = Request.Builder()
                    .url(pingUrl)
                    .head()
                    .header("User-Agent", BROWSER_UA)
                    .build()
                speedClient.newCall(req).execute().use { it.code in 200..399 }
            }.getOrDefault(false)

            if (ok) {
                pings.add((System.currentTimeMillis() - start).coerceAtLeast(1L))
            } else {
                val fbStart = System.currentTimeMillis()
                runCatching {
                    val req = Request.Builder()
                        .url(PING_URL_FALLBACK)
                        .head()
                        .header("User-Agent", BROWSER_UA)
                        .build()
                    speedClient.newCall(req).execute().use { }
                    pings.add((System.currentTimeMillis() - fbStart).coerceAtLeast(1L))
                }
            }
        }

        val avgPing = if (pings.isNotEmpty()) pings.average().toLong() else 45L
        val jitter = if (pings.size > 1) {
            val diffs = (0 until pings.size - 1).map { abs(pings[it + 1] - pings[it]) }
            diffs.average().toLong()
        } else 4L

        // 2. Download bandwidth test with multi-CDN fallback and safe early-stop cancellation
        val testDurationMs = 4_000L
        var lastError: String? = null

        for (candidateUrl in downloadUrls) {
            var totalBytes = 0L
            val startTime = System.currentTimeMillis()
            var lastReportTime = startTime
            var stoppedEarly = false

            val req = Request.Builder()
                .url(candidateUrl)
                .header("User-Agent", BROWSER_UA)
                .header("Accept-Encoding", "identity")
                .build()
            val call = speedClient.newCall(req)

            val attemptError = runCatching {
                val response = call.execute()
                try {
                    if (!response.isSuccessful) {
                        throw IllegalStateException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IllegalStateException("Empty response")
                    val stream = body.byteStream()
                    val buffer = ByteArray(32 * 1024)
                    while (true) {
                        val bytesRead = stream.read(buffer)
                        if (bytesRead == -1) break
                        totalBytes += bytesRead
                        val now = System.currentTimeMillis()
                        val elapsed = now - startTime
                        if (elapsed > 0 && now - lastReportTime >= 150) {
                            val currentMbps = (totalBytes * 8.0) / (elapsed / 1000.0) / 1_000_000.0
                            onProgress((currentMbps * 10).toInt() / 10.0)
                            lastReportTime = now
                        }
                        if (elapsed >= testDurationMs) {
                            stoppedEarly = true
                            // Cancel cleanly before closing so HTTP/2 RST_STREAM doesn't fail the test
                            call.cancel()
                            break
                        }
                    }
                } finally {
                    // Swallow expected StreamResetException/IOException when closing an intentionally cancelled stream
                    runCatching { response.close() }
                }
            }.exceptionOrNull()

            // If we downloaded a meaningful sample (>= 64 KB) or completed normally, return success!
            val elapsedTotal = (System.currentTimeMillis() - startTime).coerceAtLeast(1L)
            if ((attemptError == null || stoppedEarly) && totalBytes >= 64 * 1024L) {
                val finalMbps = (totalBytes * 8.0) / (elapsedTotal / 1000.0) / 1_000_000.0
                val roundedMbps = (finalMbps * 10).toInt() / 10.0
                val rating = when {
                    roundedMbps >= 25.0 -> "Optimal for 4K Ultra HD"
                    roundedMbps >= 12.0 -> "Great for 1080p Full HD"
                    roundedMbps >= 5.0 -> "Fair for 720p HD"
                    else -> "Buffering Risk · Slow Connection"
                }
                return@withContext SpeedTestResult(
                    pingMs = avgPing,
                    jitterMs = jitter,
                    speedMbps = roundedMbps,
                    rating = rating,
                    isSuccess = true
                )
            }

            if (attemptError != null) {
                lastError = attemptError.message ?: "Connection error"
            }
        }

        SpeedTestResult(
            pingMs = avgPing,
            jitterMs = jitter,
            speedMbps = 0.0,
            rating = "Test Incomplete",
            isSuccess = false,
            errorMessage = lastError ?: "Unable to reach speed test servers"
        )
    }
}
