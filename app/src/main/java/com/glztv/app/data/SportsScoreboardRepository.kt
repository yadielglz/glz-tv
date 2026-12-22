package com.glztv.app.data

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Immutable
data class SportsTeam(
    val abbreviation: String,
    val shortName: String,
    val displayName: String,
    val score: String,
    val logoUrl: String,
    val rank: Int? = null,
    val winner: Boolean = false,
    val tokens: List<String> = emptyList()
) {
    val rankedShortName: String
        get() = if (rank != null && rank in 1..25) "#$rank $shortName" else shortName

    val rankedAbbr: String
        get() = if (rank != null && rank in 1..25) "#$rank $abbreviation" else abbreviation
}

@Immutable
data class SportsGame(
    val id: String,
    val league: String,
    val subLeague: String,
    val state: String, // "in", "pre", "post"
    val statusDetail: String,
    val startTimeMillis: Long,
    val awayTeam: SportsTeam,
    val homeTeam: SportsTeam,
    val broadcasts: List<String>,
    val clock: String = "",
    val periodLabel: String = "",
    val situationText: String = ""
) {
    val isLive: Boolean get() = state == "in"
    val isFinal: Boolean get() = state == "post"
    val isUpcoming: Boolean get() = state == "pre"

    /**
     * Returns true if this ended (Final) game finished within the last [hours] hours,
     * estimating end time from startTimeMillis + typical game duration per sport.
     */
    fun endedWithinHours(hours: Int, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (!isFinal) return false
        if (startTimeMillis <= 0L) return true
        val typicalDurationMs = when (subLeague.uppercase(Locale.US)) {
            "NFL", "NCAAF", "MLB" -> 3L * 3600_000L
            "NBA", "WNBA", "NHL", "NCAAB" -> 150L * 60_000L
            "MLS", "EPL", "UCL", "SOCCER" -> 120L * 60_000L
            else -> 150L * 60_000L
        }
        val estimatedEnd = startTimeMillis + typicalDurationMs
        val elapsedSinceEnd = nowMillis - estimatedEnd
        return elapsedSinceEnd <= hours.toLong() * 3600_000L
    }

    val primaryBroadcast: String
        get() = broadcasts.firstOrNull { it.isNotBlank() }.orEmpty()

    val matchupTitle: String
        get() = "${awayTeam.rankedShortName} vs ${homeTeam.rankedShortName}"

    /** Regular scoreboard scoreline: "LAL 98 - 94 BOS" (or "LAL @ BOS" for upcoming). */
    val regularScoreLine: String
        get() = if (isUpcoming) {
            "${awayTeam.abbreviation} @ ${homeTeam.abbreviation}"
        } else {
            "${awayTeam.abbreviation} ${awayTeam.score.ifBlank { "0" }} - ${homeTeam.score.ifBlank { "0" }} ${homeTeam.abbreviation}"
        }

    /** Regular scoreboard clock + period: "4:12 Q4", "Bot 7", "7:30 PM", or "FINAL". */
    val clockPeriodLabel: String
        get() = when {
            isLive -> {
                val parts = listOfNotNull(
                    clock.takeIf { it.isNotBlank() && it != "0:00" },
                    periodLabel.takeIf { it.isNotBlank() }
                )
                if (parts.isNotEmpty()) parts.joinToString(" ")
                else statusDetail.ifBlank { "LIVE" }
            }
            isFinal -> statusDetail.ifBlank { "FINAL" }
            else -> {
                if (startTimeMillis > 0L) {
                    SimpleDateFormat("h:mm a", Locale.getDefault()).format(java.util.Date(startTimeMillis))
                } else {
                    statusDetail.ifBlank { "TODAY" }
                }
            }
        }

    /** Full single-line scoreboard: "[ TEAM XX - XX TEAM  MM:SS Period ]" */
    val regularScoreboardLine: String
        get() = "$regularScoreLine  $clockPeriodLabel"

    val liveHeadline: String
        get() = when {
            isLive -> {
                val scorePart = "${awayTeam.rankedShortName} ${awayTeam.score} – ${homeTeam.rankedShortName} ${homeTeam.score}"
                if (statusDetail.isNotBlank()) "$scorePart · $statusDetail" else scorePart
            }
            isFinal -> "${awayTeam.shortName} ${awayTeam.score} – ${homeTeam.shortName} ${homeTeam.score} · Final"
            else -> {
                val base = "${awayTeam.rankedShortName} @ ${homeTeam.rankedShortName}"
                if (statusDetail.isNotBlank()) "$base · $statusDetail" else base
            }
        }
}

class SportsScoreboardRepository(private val client: OkHttpClient) {

    private data class FeedSpec(
        val league: String,
        val subLeague: String,
        val url: String
    )

    companion object {
        private val FEEDS = listOf(
            FeedSpec("NFL", "NFL", "https://site.api.espn.com/apis/site/v2/sports/football/nfl/scoreboard"),
            FeedSpec("NBA", "NBA", "https://site.api.espn.com/apis/site/v2/sports/basketball/nba/scoreboard"),
            FeedSpec("MLB", "MLB", "https://site.api.espn.com/apis/site/v2/sports/baseball/mlb/scoreboard"),
            FeedSpec("NHL", "NHL", "https://site.api.espn.com/apis/site/v2/sports/hockey/nhl/scoreboard"),
            FeedSpec("NCAA", "NCAAF", "https://site.api.espn.com/apis/site/v2/sports/football/college-football/scoreboard"),
            FeedSpec("NCAA", "NCAAB", "https://site.api.espn.com/apis/site/v2/sports/basketball/mens-college-basketball/scoreboard"),
            FeedSpec("F1", "F1", "https://site.api.espn.com/apis/site/v2/sports/racing/f1/scoreboard"),
            FeedSpec("WNBA", "WNBA", "https://site.api.espn.com/apis/site/v2/sports/basketball/wnba/scoreboard"),
            FeedSpec("SOCCER", "MLS", "https://site.api.espn.com/apis/site/v2/sports/soccer/usa.1/scoreboard"),
            FeedSpec("SOCCER", "EPL", "https://site.api.espn.com/apis/site/v2/sports/soccer/eng.1/scoreboard"),
            FeedSpec("SOCCER", "UCL", "https://site.api.espn.com/apis/site/v2/sports/soccer/uefa.champions/scoreboard"),
            FeedSpec("SOCCER", "LIGA MX", "https://site.api.espn.com/apis/site/v2/sports/soccer/mex.1/scoreboard")
        )

        private val MAJOR_BROADCAST_NETWORKS = setOf(
            "ABC", "CBS", "FOX", "NBC", "ESPN", "ESPN2", "FS1", "TNT", "TBS", "CW",
            "NFL NETWORK", "NBA TV", "MLB NETWORK", "NHL NETWORK", "BTN", "SEC NETWORK", "ACC NETWORK"
        )

        private fun formatPeriodLabel(subLeague: String, period: Int, shortDetail: String): String {
            val d = shortDetail.trim()
            if (d.contains("Halftime", ignoreCase = true) || d.equals("HT", ignoreCase = true)) return "HALF"
            if (subLeague == "MLB") {
                val m = Regex("(Top|Bot|Mid|End)\\s+\\d+(?:st|nd|rd|th)?", RegexOption.IGNORE_CASE).find(d)
                if (m != null) return m.value
                return if (period > 0) "Inn $period" else ""
            }
            if (subLeague == "NHL") {
                return when (period) {
                    1 -> "P1"
                    2 -> "P2"
                    3 -> "P3"
                    4 -> "OT"
                    else -> if (period > 4) "SO" else ""
                }
            }
            if (subLeague == "NCAAB") {
                return when (period) {
                    1 -> "1H"
                    2 -> "2H"
                    else -> if (period > 2) "OT${if (period > 3) period - 2 else ""}" else ""
                }
            }
            return when (period) {
                1 -> "Q1"
                2 -> "Q2"
                3 -> "Q3"
                4 -> "Q4"
                else -> if (period > 4) "OT${if (period > 5) period - 4 else ""}" else ""
            }
        }

        fun parseScoreboardJson(
            rawJson: String,
            league: String,
            subLeague: String
        ): List<SportsGame> {
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
            val events = root.optJSONArray("events") ?: return emptyList()
            val games = mutableListOf<SportsGame>()
            for (i in 0 until events.length()) {
                val ev = events.optJSONObject(i) ?: continue
                val id = ev.optString("id").ifBlank { "$subLeague-$i" }
                val startMs = parseIsoDateMillis(ev.optString("date"))
                val competitions = ev.optJSONArray("competitions")
                val comp = competitions?.optJSONObject(0) ?: continue
                val statusObj = comp.optJSONObject("status") ?: ev.optJSONObject("status")
                val statusType = statusObj?.optJSONObject("type")
                val rawState = statusType?.optString("state", "pre").orEmpty().lowercase(Locale.US)
                val state = when (rawState) {
                    "in" -> "in"
                    "post" -> "post"
                    else -> "pre"
                }
                val detail = statusType?.optString("shortDetail").orEmpty()
                    .ifBlank { statusType?.optString("detail").orEmpty() }
                    .ifBlank { statusType?.optString("description").orEmpty() }
                val clock = statusObj?.optString("displayClock").orEmpty().trim()
                val period = statusObj?.optInt("period", 0) ?: 0
                val periodLabel = formatPeriodLabel(subLeague, period, detail)

                val competitors = comp.optJSONArray("competitors") ?: continue
                if (competitors.length() < 2) continue

                var homeJson: JSONObject? = null
                var awayJson: JSONObject? = null
                for (cIdx in 0 until competitors.length()) {
                    val c = competitors.optJSONObject(cIdx) ?: continue
                    when (c.optString("homeAway").lowercase(Locale.US)) {
                        "home" -> homeJson = c
                        "away" -> awayJson = c
                    }
                }
                val home = parseTeam(homeJson ?: competitors.optJSONObject(0) ?: continue)
                val away = parseTeam(awayJson ?: competitors.optJSONObject(1) ?: continue)
                if (home.shortName.isBlank() || away.shortName.isBlank()) continue

                val broadcasts = LinkedHashSet<String>()
                comp.optJSONArray("broadcasts")?.let { arr ->
                    for (bIdx in 0 until arr.length()) {
                        val b = arr.optJSONObject(bIdx) ?: continue
                        val names = b.optJSONArray("names") ?: continue
                        for (nIdx in 0 until names.length()) {
                            val name = names.optString(nIdx).trim()
                            if (name.isNotEmpty()) broadcasts += name
                        }
                    }
                }
                comp.optJSONArray("geoBroadcasts")?.let { arr ->
                    for (bIdx in 0 until arr.length()) {
                        val b = arr.optJSONObject(bIdx) ?: continue
                        val media = b.optJSONObject("media")
                        val shortName = media?.optString("shortName").orEmpty().trim()
                        if (shortName.isNotEmpty()) broadcasts += shortName
                    }
                }

                val sitObj = if (state == "in") comp.optJSONObject("situation") else null
                val situationText = buildList {
                    if (sitObj != null) {
                        if (sitObj.optBoolean("isRedZone", false)) add("RED ZONE")
                        val dd = sitObj.optString("shortDownDistanceText", "").trim()
                        if (dd.isNotEmpty()) add(dd)
                        else if (sitObj.has("outs")) {
                            val outs = sitObj.optInt("outs", -1)
                            if (outs >= 0) add("$outs OUT")
                        }
                    }
                }.joinToString(" · ")

                games += SportsGame(
                    id = "$subLeague:$id",
                    league = league,
                    subLeague = subLeague,
                    state = state,
                    statusDetail = detail,
                    startTimeMillis = startMs,
                    awayTeam = away,
                    homeTeam = home,
                    broadcasts = broadcasts.toList(),
                    clock = clock,
                    periodLabel = periodLabel,
                    situationText = situationText
                )
            }
            return games
        }

        private fun parseTeam(comp: JSONObject): SportsTeam {
            val team = comp.optJSONObject("team") ?: comp.optJSONObject("athlete") ?: JSONObject()
            val abbr = team.optString("abbreviation").trim()
                .ifBlank { team.optString("shortName").trim() }
            val shortName = team.optString("shortDisplayName").trim()
                .ifBlank { team.optString("shortName").trim() }
                .ifBlank { team.optString("name").trim() }
                .ifBlank { abbr }
            val displayName = team.optString("displayName").trim().ifBlank { shortName }
            val location = team.optString("location").trim()
            val mascot = team.optString("name").trim()
            val score = comp.optString("score").trim().ifBlank { "0" }
            val logo = team.optString("logo").trim()
            val rawRank = comp.optJSONObject("curatedRank")?.optInt("current", 99) ?: 99
            val rank = if (rawRank in 1..25) rawRank else null
            val winner = comp.optBoolean("winner", false)
            val tokens = LinkedHashSet<String>().apply {
                listOf(displayName, shortName, mascot, location, abbr).forEach { raw ->
                    val cleaned = raw.trim().uppercase(Locale.US)
                    if (cleaned.length >= 2) add(cleaned)
                }
            }.toList()
            return SportsTeam(
                abbreviation = abbr.ifBlank { shortName.take(4).uppercase(Locale.US) },
                shortName = shortName,
                displayName = displayName,
                score = score,
                logoUrl = logo,
                rank = rank,
                winner = winner,
                tokens = tokens
            )
        }

        private fun parseIsoDateMillis(raw: String): Long {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return 0L
            val patterns = listOf(
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm'Z'"
            )
            val normalized = trimmed.replace(Regex("\\.\\d+"), "")
            for (pattern in patterns) {
                runCatching {
                    val sdf = SimpleDateFormat(pattern, Locale.US).apply {
                        timeZone = TimeZone.getTimeZone("UTC")
                    }
                    sdf.parse(normalized)?.time
                }.getOrNull()?.let { return it }
            }
            return 0L
        }

        fun sortGames(games: List<SportsGame>): List<SportsGame> =
            games.sortedWith(
                compareBy<SportsGame>(
                    {
                        when (it.state) {
                            "in" -> 0
                            "pre" -> 1
                            else -> 2
                        }
                    },
                    {
                        // Prioritize national TV broadcasts and ranked matchups within the same state
                        val hasNational = it.broadcasts.any { b -> b.uppercase(Locale.US) in MAJOR_BROADCAST_NETWORKS }
                        val isRanked = (it.awayTeam.rank != null) || (it.homeTeam.rank != null)
                        val proLeague = it.league in setOf("NFL", "NBA", "MLB")
                        when {
                            hasNational && (proLeague || isRanked) -> 0
                            hasNational -> 1
                            proLeague || isRanked -> 2
                            else -> 3
                        }
                    },
                    { if (it.startTimeMillis > 0L) it.startTimeMillis else Long.MAX_VALUE }
                )
            )
    }

    suspend fun loadAllScores(): List<SportsGame> = coroutineScope {
        val fetched = FEEDS.map { feed ->
            async(Dispatchers.IO) {
                runCatching {
                    val req = Request.Builder()
                        .url(feed.url)
                        .header("User-Agent", "GLZ-TV/2.0")
                        .get()
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use emptyList()
                        val body = resp.body?.string().orEmpty()
                        if (body.isBlank()) return@use emptyList()
                        parseScoreboardJson(body, feed.league, feed.subLeague)
                    }
                }.getOrDefault(emptyList())
            }
        }.awaitAll().flatten()

        val now = System.currentTimeMillis()
        val upcomingStart = now - 2 * 3600_000L
        val upcomingEnd = now + 16 * 3600_000L
        val currentGames = fetched.filter { game ->
            when {
                game.isLive -> true
                game.isFinal -> game.endedWithinHours(6, now)
                else -> game.startTimeMillis == 0L || (game.startTimeMillis in upcomingStart..upcomingEnd)
            }
        }
        sortGames(if (currentGames.isNotEmpty()) currentGames else fetched)
    }
}
