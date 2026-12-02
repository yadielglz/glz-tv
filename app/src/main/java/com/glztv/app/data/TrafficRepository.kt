package com.glztv.app.data

import com.glztv.app.model.TrafficIncident
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Multi-source no-key live local traffic feed:
 * 1. Waze Live Map rtserver TGeoRSS (tries North America + Rest-of-World endpoints)
 * 2. Google News local traffic RSS fallback (last 12h breaking accidents/delays)
 *
 * Honest empty state:
 * - Only emits a "CLEAR" incident when Waze actually returned HTTP 200 with 0 incidents.
 * - Returns an empty list if all live feeds fail/block so the ticker skips TRAFFIC cleanly.
 */
class TrafficRepository(private val client: OkHttpClient) {

    fun loadNearby(latitude: Double, longitude: Double, locationName: String): List<TrafficIncident> {
        val cleanLocation = locationName.trim()
        if (latitude == 0.0 && longitude == 0.0) {
            if (cleanLocation.isBlank()) return emptyList()
            return fetchGoogleNewsTraffic(cleanLocation)
        }

        val deltaLat = 0.22 // ~24 km radius
        val deltaLon = 0.24
        val top = latitude + deltaLat
        val bottom = latitude - deltaLat
        val left = longitude - deltaLon
        val right = longitude + deltaLon

        val probeClient = client.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()

        // Try Waze live-map rtserver endpoints (NA & ROW, plus legacy georss)
        val isAmericas = longitude < -30.0
        val wazeUrls = buildList {
            val query = "top=$top&bottom=$bottom&left=$left&right=$right&ma=200&mj=100&mu=20"
            if (isAmericas) {
                add("https://www.waze.com/rtserver/web/TGeoRSS?$query")
                add("https://www.waze.com/row-rtserver/web/TGeoRSS?$query")
                add("https://www.waze.com/live-map/api/georss?top=$top&bottom=$bottom&left=$left&right=$right&env=na&types=alerts,traffic")
                add("https://www.waze.com/live-map/api/georss?top=$top&bottom=$bottom&left=$left&right=$right&env=row&types=alerts,traffic")
            } else {
                add("https://www.waze.com/row-rtserver/web/TGeoRSS?$query")
                add("https://www.waze.com/rtserver/web/TGeoRSS?$query")
                add("https://www.waze.com/live-map/api/georss?top=$top&bottom=$bottom&left=$left&right=$right&env=row&types=alerts,traffic")
            }
        }

        var wazeConfirmedLive = false
        for (url in wazeUrls) {
            val body = fetchText(
                probeClient,
                url,
                referer = "https://www.waze.com/live-map/",
                accept = "application/json, text/plain, */*"
            )
            if (body.isNotBlank() && body.trimStart().startsWith("{")) {
                val parsed = parseWazeGeoRss(body)
                if (parsed.isNotEmpty()) return parsed.take(3)
                if (isValidWazePayload(body)) {
                    wazeConfirmedLive = true
                    break
                }
            }
        }

        // Fallback: Google News local traffic RSS for breaking road incidents (no API key required)
        if (cleanLocation.isNotBlank()) {
            val newsIncidents = fetchGoogleNewsTraffic(cleanLocation, probeClient)
            if (newsIncidents.isNotEmpty()) return newsIncidents.take(3)
        }

        // Only report "Roads clear" when Waze actually responded with valid JSON and 0 incidents
        if (wazeConfirmedLive) {
            return listOf(
                TrafficIncident(
                    road = cleanLocation.ifBlank { "LOCAL ROADS" }.uppercase(Locale.US),
                    summary = "Roads clear · No active incidents reported",
                    severity = "CLEAR"
                )
            )
        }

        // All live feeds failed or were blocked — return empty so ticker skips TRAFFIC honestly
        return emptyList()
    }

    private fun fetchGoogleNewsTraffic(
        locationName: String,
        probeClient: OkHttpClient = client.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()
    ): List<TrafficIncident> {
        val cityOnly = locationName.substringBefore(",").trim().ifBlank { locationName.trim() }
        val query = "\"$cityOnly\" (traffic OR accident OR crash OR highway OR \"road closed\") when:12h"
        val encoded = runCatching { URLEncoder.encode(query, "UTF-8") }.getOrNull() ?: return emptyList()
        val rssUrl = "https://news.google.com/rss/search?q=$encoded&hl=en-US&gl=US&ceid=US:en"
        val xml = fetchText(probeClient, rssUrl, accept = "application/rss+xml, application/xml, text/xml")
        return parseGoogleNewsTrafficRss(xml, cityOnly)
    }

    private fun fetchText(
        httpClient: OkHttpClient,
        url: String,
        referer: String? = null,
        accept: String = "*/*"
    ): String {
        return runCatching {
            val builder = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 13; TV) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
                )
                .header("Accept", accept)
                .header("Accept-Language", "en-US,en;q=0.9")
            if (!referer.isNullOrBlank()) {
                builder.header("Referer", referer)
            }
            httpClient.newCall(builder.build()).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")
    }

    companion object {
        private val ITEM_REGEX = Regex("<item>([\\s\\S]*?)</item>", RegexOption.IGNORE_CASE)
        private val TITLE_REGEX = Regex("<title>(?:<!\\[CDATA\\[)?([\\s\\S]*?)(?:\\]\\]>)?</title>", RegexOption.IGNORE_CASE)
        private val TRAFFIC_KEYWORDS = listOf(
            "traffic", "accident", "crash", "collision", "highway", "freeway",
            "expressway", "interstate", "road closed", "lane closed", "lanes blocked",
            "pileup", "congestion", "delay", "delays", "detour", "construction",
            "tráfico", "accidente", "choque", "expreso", "carretera", "tapón"
        )
        private val MAJOR_KEYWORDS = listOf(
            "accident", "crash", "collision", "pileup", "fatal", "closed", "closure",
            "blocked", "accidente", "choque", "cerrado", "cerrada"
        )

        fun isValidWazePayload(rawJson: String): Boolean {
            if (rawJson.isBlank()) return false
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return false
            return root.has("alerts") || root.has("jams") || root.has("endTimeMillis")
        }

        fun parseWazeGeoRss(rawJson: String): List<TrafficIncident> {
            if (rawJson.isBlank()) return emptyList()
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
            val out = mutableListOf<TrafficIncident>()
            val seenRoads = HashSet<String>()

            // 1. Prioritize accidents, road closures, and hazards from alerts
            val alerts = root.optJSONArray("alerts")
            if (alerts != null) {
                for (i in 0 until alerts.length()) {
                    val a = alerts.optJSONObject(i) ?: continue
                    val type = a.optString("type").uppercase(Locale.US)
                    if (type != "ACCIDENT" && type != "ROAD_CLOSED" && type != "HAZARD" && type != "JAM") continue
                    val street = a.optString("street").trim()
                        .ifBlank { a.optString("city").trim() }
                    if (street.isBlank() || !seenRoads.add(street.uppercase(Locale.US))) continue
                    val city = a.optString("city").trim()
                    val label = when (type) {
                        "ACCIDENT" -> "Accident reported"
                        "ROAD_CLOSED" -> "Road closure"
                        "JAM" -> "Heavy traffic"
                        else -> "Road hazard"
                    }
                    val detail = if (city.isNotBlank() && !city.equals(street, ignoreCase = true)) {
                        "$label near $city"
                    } else {
                        label
                    }
                    out.add(
                        TrafficIncident(
                            road = street,
                            summary = detail,
                            severity = if (type == "ACCIDENT" || type == "ROAD_CLOSED") "MAJOR" else "MODERATE"
                        )
                    )
                    if (out.size >= 3) return out
                }
            }

            // 2. Active traffic jams with measurable delay (60s+ or level 2+)
            val jams = root.optJSONArray("jams")
            if (jams != null) {
                val parsedJams = mutableListOf<Triple<Int, Int, TrafficIncident>>()
                for (i in 0 until jams.length()) {
                    val j = jams.optJSONObject(i) ?: continue
                    val street = j.optString("street").trim()
                        .ifBlank { j.optString("endNode").trim() }
                    if (street.isBlank() || !seenRoads.add(street.uppercase(Locale.US))) continue
                    val delaySec = j.optInt("delay", 0)
                    val level = j.optInt("level", 0)
                    if (delaySec < 60 && level < 2) continue
                    val delayMin = (delaySec / 60.0).roundToInt().coerceAtLeast(1)
                    val endNode = j.optString("endNode").trim()
                    val summary = buildString {
                        append(if (level >= 4) "Heavy congestion" else "Slow traffic")
                        if (endNode.isNotBlank() && !endNode.equals(street, ignoreCase = true)) {
                            append(" toward $endNode")
                        }
                        append(" (+${delayMin} min)")
                    }
                    parsedJams.add(
                        Triple(
                            level,
                            delaySec,
                            TrafficIncident(
                                road = street,
                                summary = summary,
                                severity = if (level >= 4) "MAJOR" else "MODERATE"
                            )
                        )
                    )
                }
                parsedJams
                    .sortedWith(compareByDescending<Triple<Int, Int, TrafficIncident>> { it.first }.thenByDescending { it.second })
                    .forEach { (_, _, incident) ->
                        if (out.size < 3) out.add(incident)
                    }
            }
            return out
        }

        fun parseGoogleNewsTrafficRss(xml: String, locationLabel: String): List<TrafficIncident> {
            if (xml.isBlank()) return emptyList()
            val out = mutableListOf<TrafficIncident>()
            val seen = HashSet<String>()
            val roadHeader = locationLabel.ifBlank { "LOCAL TRAFFIC" }.uppercase(Locale.US)

            for (match in ITEM_REGEX.findAll(xml)) {
                val itemBlock = match.groupValues[1]
                val rawTitle = TITLE_REGEX.find(itemBlock)?.groupValues?.get(1).orEmpty().trim()
                if (rawTitle.isBlank()) continue
                val decoded = decodeHtmlEntities(rawTitle)
                // Google News titles end with " - Publisher Name"
                val headline = decoded.substringBeforeLast(" - ").trim()
                if (headline.length < 12) continue
                val lower = headline.lowercase(Locale.US)
                if (TRAFFIC_KEYWORDS.none { lower.contains(it) }) continue
                if (!seen.add(lower)) continue

                val severity = if (MAJOR_KEYWORDS.any { lower.contains(it) }) "MAJOR" else "MODERATE"
                out.add(
                    TrafficIncident(
                        road = roadHeader,
                        summary = headline.take(110),
                        severity = severity
                    )
                )
                if (out.size >= 3) break
            }
            return out
        }

        private fun decodeHtmlEntities(input: String): String {
            return input
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
        }
    }
}
