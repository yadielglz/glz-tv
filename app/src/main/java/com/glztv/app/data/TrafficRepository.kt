package com.glztv.app.data

import com.glztv.app.model.TrafficIncident
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Lightweight local traffic feed using public Waze Live Map GeoRSS alerts & jams
 * within ~20km of the user's weather coordinates. Falls back gracefully to a clear-roads status.
 */
class TrafficRepository(private val client: OkHttpClient) {

    fun loadNearby(latitude: Double, longitude: Double, locationName: String): List<TrafficIncident> {
        if (latitude == 0.0 && longitude == 0.0) {
            return listOf(
                TrafficIncident(
                    road = locationName.ifBlank { "LOCAL AREA" }.uppercase(Locale.US),
                    summary = "No major delays reported",
                    severity = "CLEAR"
                )
            )
        }
        val deltaLat = 0.18 // ~20 km
        val deltaLon = 0.20
        val top = latitude + deltaLat
        val bottom = latitude - deltaLat
        val left = longitude - deltaLon
        val right = longitude + deltaLon

        val url = "https://www.waze.com/live-map/api/georss" +
            "?top=$top&bottom=$bottom&left=$left&right=$right&env=na&types=alerts,traffic"

        val probeClient = client.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(5, TimeUnit.SECONDS)
            .build()

        val raw = runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0 (compatible; GLZ-TV/2.0)")
                .header("Referer", "https://www.waze.com/live-map/")
                .get()
                .build()
            probeClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
            }
        }.getOrDefault("")

        val parsed = parseWazeGeoRss(raw)
        if (parsed.isNotEmpty()) return parsed.take(3)

        return listOf(
            TrafficIncident(
                road = locationName.ifBlank { "LOCAL ROADS" }.uppercase(Locale.US),
                summary = "Traffic flowing smoothly · No major incidents reported",
                severity = "CLEAR"
            )
        )
    }

    companion object {
        fun parseWazeGeoRss(rawJson: String): List<TrafficIncident> {
            if (rawJson.isBlank()) return emptyList()
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
            val out = mutableListOf<TrafficIncident>()
            val seenRoads = HashSet<String>()

            // 1. Prioritize accidents & road closures from alerts
            val alerts = root.optJSONArray("alerts")
            if (alerts != null) {
                for (i in 0 until alerts.length()) {
                    val a = alerts.optJSONObject(i) ?: continue
                    val type = a.optString("type").uppercase(Locale.US)
                    if (type != "ACCIDENT" && type != "ROAD_CLOSED" && type != "HAZARD") continue
                    val street = a.optString("street").trim()
                    if (street.isBlank() || !seenRoads.add(street.uppercase(Locale.US))) continue
                    val city = a.optString("city").trim()
                    val label = when (type) {
                        "ACCIDENT" -> "Accident reported"
                        "ROAD_CLOSED" -> "Road closure"
                        else -> "Road hazard"
                    }
                    val detail = if (city.isNotBlank()) "$label near $city" else label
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

            // 2. Heavy traffic jams with measurable delay
            val jams = root.optJSONArray("jams")
            if (jams != null) {
                for (i in 0 until jams.length()) {
                    val j = jams.optJSONObject(i) ?: continue
                    val street = j.optString("street").trim()
                    if (street.isBlank() || !seenRoads.add(street.uppercase(Locale.US))) continue
                    val delaySec = j.optInt("delay", 0)
                    val level = j.optInt("level", 0)
                    if (delaySec < 120 && level < 3) continue
                    val delayMin = (delaySec / 60.0).roundToInt().coerceAtLeast(2)
                    val endNode = j.optString("endNode").trim()
                    val summary = buildString {
                        append(if (level >= 4) "Heavy congestion" else "Slow traffic")
                        if (endNode.isNotBlank()) append(" toward $endNode")
                        append(" (+${delayMin} min)")
                    }
                    out.add(
                        TrafficIncident(
                            road = street,
                            summary = summary,
                            severity = if (level >= 4) "MAJOR" else "MODERATE"
                        )
                    )
                    if (out.size >= 3) break
                }
            }
            return out
        }
    }
}
