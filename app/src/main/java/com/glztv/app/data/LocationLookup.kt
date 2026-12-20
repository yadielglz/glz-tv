package com.glztv.app.data

import org.json.JSONObject
import java.net.URLEncoder

/**
 * 1.52.1.40: location lookup by ZIP code, with Puerto Rico support.
 *
 * Accepts "33844", "Haines City, FL 33844", "00901" (PR), "San Juan, PR", "Ponce, Puerto Rico", "Orlando, FL".
 * ZIP → Open-Meteo postal search (countryCode PR first for PR ZIPs, then US) → Zippopotam fallback.
 * Names → Open-Meteo search filtered by country/state, so "San Juan, PR" never resolves to Argentina.
 * Mirrors geocodeLocation() in glzhub/public/tv/tv.js.
 */
object LocationLookup {

    data class Query(val zip: String, val name: String, val country: String, val state: String)

    data class Place(
        val name: String,
        val latitude: Double,
        val longitude: Double,
        val admin1: String = "",
        val countryCode: String = ""
    )

    private val US_STATES = mapOf(
        "AL" to "Alabama", "AK" to "Alaska", "AZ" to "Arizona", "AR" to "Arkansas", "CA" to "California",
        "CO" to "Colorado", "CT" to "Connecticut", "DE" to "Delaware", "DC" to "District of Columbia",
        "FL" to "Florida", "GA" to "Georgia", "HI" to "Hawaii", "ID" to "Idaho", "IL" to "Illinois",
        "IN" to "Indiana", "IA" to "Iowa", "KS" to "Kansas", "KY" to "Kentucky", "LA" to "Louisiana",
        "ME" to "Maine", "MD" to "Maryland", "MA" to "Massachusetts", "MI" to "Michigan", "MN" to "Minnesota",
        "MS" to "Mississippi", "MO" to "Missouri", "MT" to "Montana", "NE" to "Nebraska", "NV" to "Nevada",
        "NH" to "New Hampshire", "NJ" to "New Jersey", "NM" to "New Mexico", "NY" to "New York",
        "NC" to "North Carolina", "ND" to "North Dakota", "OH" to "Ohio", "OK" to "Oklahoma", "OR" to "Oregon",
        "PA" to "Pennsylvania", "RI" to "Rhode Island", "SC" to "South Carolina", "SD" to "South Dakota",
        "TN" to "Tennessee", "TX" to "Texas", "UT" to "Utah", "VT" to "Vermont", "VA" to "Virginia",
        "WA" to "Washington", "WV" to "West Virginia", "WI" to "Wisconsin", "WY" to "Wyoming"
    )

    private val ZIP_AT_END = Regex("""(?:^|\D)(\d{5})(?:-\d{4})?\s*$""")
    private val PUERTO_RICO = Regex("""^puerto\s*rico$""", RegexOption.IGNORE_CASE)
    private val USA = Regex("""^(usa?|united states)$""", RegexOption.IGNORE_CASE)

    /** PR ZIPs are 006xx, 007xx and 009xx (008xx is the USVI). */
    fun isPuertoRicoZip(zip: String): Boolean = Regex("""^00[679]\d\d$""").matches(zip)

    fun parse(raw: String): Query {
        val text = raw.trim()
        val zip = ZIP_AT_END.find(text)?.groupValues?.get(1).orEmpty()
        var rest = if (zip.isNotEmpty()) text.substring(0, text.lastIndexOf(zip)).trimEnd(' ', ',').trim() else text
        var country = when {
            zip.isEmpty() -> ""
            isPuertoRicoZip(zip) -> "PR"
            else -> "US"
        }
        var state = ""
        val parts = rest.split(",").map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
        if (parts.size > 1) {
            val tail = parts.last()
            val upper = tail.uppercase()
            val fullState = US_STATES.values.firstOrNull { it.equals(tail, ignoreCase = true) }
            when {
                upper == "PR" || PUERTO_RICO.matches(tail) -> { country = "PR"; parts.removeAt(parts.lastIndex) }
                US_STATES.containsKey(upper) -> {
                    if (country.isEmpty()) country = "US"
                    state = US_STATES.getValue(upper); parts.removeAt(parts.lastIndex)
                }
                fullState != null -> {
                    if (country.isEmpty()) country = "US"
                    state = fullState; parts.removeAt(parts.lastIndex)
                }
                USA.matches(tail) -> { if (country.isEmpty()) country = "US"; parts.removeAt(parts.lastIndex) }
            }
            rest = parts.joinToString(", ")
        } else if (PUERTO_RICO.matches(rest)) {
            country = "PR"
            rest = "San Juan"
        }
        return Query(zip, rest, country, state)
    }

    /** [fetch] returns the body or null on any failure. */
    fun resolve(raw: String, fetch: (String) -> String?): Place? {
        val q = parse(raw)

        fun json(url: String): JSONObject? = runCatching { fetch(url)?.let { JSONObject(it) } }.getOrNull()

        fun meteo(name: String, countryCode: String, count: Int = 10): JSONObject? = json(
            "https://geocoding-api.open-meteo.com/v1/search?name=${enc(name)}&count=$count&language=en&format=json" +
                if (countryCode.isNotEmpty()) "&countryCode=$countryCode" else ""
        )

        fun pick(geo: JSONObject?, state: String): Place? {
            val results = geo?.optJSONArray("results") ?: return null
            if (results.length() == 0) return null
            var hit = results.getJSONObject(0)
            if (state.isNotEmpty()) {
                for (i in 0 until results.length()) {
                    val r = results.getJSONObject(i)
                    if (r.optString("admin1").equals(state, ignoreCase = true)) { hit = r; break }
                }
            }
            return Place(
                name = hit.optString("name"),
                latitude = hit.getDouble("latitude"),
                longitude = hit.getDouble("longitude"),
                admin1 = hit.optString("admin1"),
                countryCode = hit.optString("country_code")
            )
        }

        if (q.zip.isNotEmpty()) {
            val countries = if (isPuertoRicoZip(q.zip)) listOf("PR", "US") else listOf("US")
            for (cc in countries) pick(meteo(q.zip, cc, 5), q.state)?.let { return it }
            for (cc in countries) {
                val p = json("https://api.zippopotam.us/${cc.lowercase()}/${q.zip}")
                    ?.optJSONArray("places")?.optJSONObject(0) ?: continue
                val pr = cc == "PR" || p.optString("state abbreviation") == "PR"
                return Place(
                    name = p.optString("place name"),
                    latitude = p.optString("latitude").toDoubleOrNull() ?: continue,
                    longitude = p.optString("longitude").toDoubleOrNull() ?: continue,
                    admin1 = if (pr) "Puerto Rico" else p.optString("state"),
                    countryCode = if (pr) "PR" else "US"
                )
            }
            if (q.name.isEmpty()) return null
        }

        if (q.name.isNotEmpty()) {
            pick(meteo(q.name, q.country), q.state)?.let { return it }
            if (q.country.isNotEmpty()) return pick(meteo(q.name, ""), q.state)
        }
        return null
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}
