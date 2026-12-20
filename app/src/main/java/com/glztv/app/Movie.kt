package com.glztv.app

import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import org.json.JSONObject
import java.util.Locale

@Immutable
data class SubtitleTrack(
    val id: String,
    val language: String,
    val label: String,
    val uri: String,
    val mimeType: String = "application/x-subrip"
)

@Immutable
data class SeriesMetadata(
    val seriesTitle: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val episodeTitle: String? = null
)

@Immutable
data class SeriesSeason(
    val seasonNumber: Int,
    val episodes: List<Movie>
)

@Immutable
data class TvSeriesGroup(
    val seriesTitle: String,
    val seasons: List<SeriesSeason>,
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val description: String = "",
    val releaseYear: Int? = null,
    val genres: List<String> = emptyList()
) {
    val seasonCount: Int get() = seasons.size
    val totalEpisodes: Int get() = seasons.sumOf { it.episodes.size }
    val allEpisodes: List<Movie> get() = seasons.flatMap { it.episodes }
}

@Immutable
data class GroupedCatalog(
    val standaloneMovies: List<Movie>,
    val series: List<TvSeriesGroup>
)

private val SERIES_SXEX_REGEX = Regex(
    """^(.+?)\s*[-–:|(\[\s.]*\bS(\d{1,2})\s*[.\-_ ]*E(\d{1,3})\b[)\]\s.\-–:|]*(.*)$""",
    RegexOption.IGNORE_CASE
)

private val SERIES_SEASON_EPISODE_REGEX = Regex(
    """^(.+?)\s*[-–:|(\[\s]*\bSeason\s+(\d{1,2})\s*[,:\-– ]*(?:Episode|Ep\.?)\s+(\d{1,3})\b[)\]\s.\-–:|]*(.*)$""",
    RegexOption.IGNORE_CASE
)

private val SERIES_NXNN_REGEX = Regex(
    """^(.+?)\s*[-–:|(\[\s]+\b(\d{1,2})x(\d{2,3})\b[)\]\s.\-–:|]*(.*)$""",
    RegexOption.IGNORE_CASE
)

private fun cleanSeriesComponent(raw: String): String {
    var cleaned = raw.trim()
    if (cleaned.isNotEmpty() && !cleaned.contains(' ') && cleaned.contains('.')) {
        cleaned = cleaned.replace('.', ' ')
    }
    return cleaned
        .trim(' ', '-', '–', ':', '|', '(', ')', '[', ']', '.', ',')
        .replace(Regex("\\s{2,}"), " ")
}

/**
 * Parses series metadata from titles like:
 * - "Breaking Bad S01E02"
 * - "Breaking Bad - S01E02 - Cat's in the Bag"
 * - "The Office - Season 2 Episode 5"
 * - "Severance Season 1, Ep. 3: In Perpetuity"
 * - "Lost 1x04"
 */
fun parseSeriesMetadata(title: String): SeriesMetadata? {
    val trimmed = title.trim()
    if (trimmed.isEmpty()) return null
    val match = SERIES_SXEX_REGEX.find(trimmed)
        ?: SERIES_SEASON_EPISODE_REGEX.find(trimmed)
        ?: SERIES_NXNN_REGEX.find(trimmed)
        ?: return null
    val rawShow = cleanSeriesComponent(match.groupValues[1])
    val season = match.groupValues[2].toIntOrNull() ?: return null
    val episode = match.groupValues[3].toIntOrNull() ?: return null
    if (rawShow.isBlank() || season < 0 || episode <= 0) return null
    val rawEpTitle = cleanSeriesComponent(match.groupValues.getOrNull(4).orEmpty())
        .takeIf { it.isNotBlank() }
    return SeriesMetadata(
        seriesTitle = rawShow,
        seasonNumber = season,
        episodeNumber = episode,
        episodeTitle = rawEpTitle
    )
}

fun groupMoviesAndSeries(movies: List<Movie>): GroupedCatalog {
    val standalone = mutableListOf<Movie>()
    val seriesBuckets = LinkedHashMap<String, MutableList<Pair<Movie, SeriesMetadata>>>()

    for (movie in movies) {
        val meta = movie.resolvedSeriesMetadata()
        if (meta == null) {
            standalone.add(movie)
        } else {
            val key = meta.seriesTitle.lowercase(Locale.ROOT)
            seriesBuckets.getOrPut(key) { mutableListOf() }.add(movie to meta)
        }
    }

    val seriesGroups = seriesBuckets.values.map { entries ->
        val displayTitle = entries.first().second.seriesTitle
        val seasons = entries
            .groupBy { it.second.seasonNumber }
            .entries
            .sortedBy { it.key }
            .map { (seasonNum, seasonItems) ->
                val sortedEpisodes = seasonItems
                    .sortedWith(
                        compareBy<Pair<Movie, SeriesMetadata>> { it.second.episodeNumber }
                            .thenBy { it.first.title.lowercase(Locale.ROOT) }
                    )
                    .map { it.first }
                SeriesSeason(seasonNumber = seasonNum, episodes = sortedEpisodes)
            }
        val allMovies = seasons.flatMap { it.episodes }
        TvSeriesGroup(
            seriesTitle = displayTitle,
            seasons = seasons,
            posterUrl = allMovies.firstNotNullOfOrNull { it.posterUrl.takeIf(String::isNotBlank) }.orEmpty(),
            backdropUrl = allMovies.firstNotNullOfOrNull { it.backdropUrl.takeIf(String::isNotBlank) }.orEmpty(),
            description = allMovies.firstNotNullOfOrNull { it.description.takeIf(String::isNotBlank) }.orEmpty(),
            releaseYear = allMovies.mapNotNull { it.releaseYear }.minOrNull(),
            genres = allMovies.flatMap { it.genres }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase(Locale.ROOT) }
        )
    }

    return GroupedCatalog(standaloneMovies = standalone, series = seriesGroups)
}

@Immutable
data class Movie(
    val id: String,
    val title: String,
    val streamUrl: String,
    val posterUrl: String = "",
    val backdropUrl: String = "",
    val description: String = "",
    val releaseYear: Int? = null,
    val runtimeMinutes: Int? = null,
    val genres: List<String> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
    val subtitles: List<SubtitleTrack> = emptyList(),
    val seriesTitle: String? = null,
    val seasonNumber: Int? = null,
    val episodeNumber: Int? = null,
    /** YouTube titles play in YouTube's own player (see YouTubePlayerScreen), never through ExoPlayer. */
    val youtubeId: String? = null,
    val youtubePlaylistId: String? = null,
    val youtubeLive: Boolean = false
) {
    val isYouTube: Boolean get() = !youtubeId.isNullOrBlank() || !youtubePlaylistId.isNullOrBlank()

    /** Link for the YouTube app (fallback when the embedded player can't play it). */
    fun youtubeWatchUrl(): String = when {
        !youtubeId.isNullOrBlank() -> "https://www.youtube.com/watch?v=$youtubeId"
        else -> "https://www.youtube.com/playlist?list=$youtubePlaylistId"
    }

    fun resolvedSeriesMetadata(): SeriesMetadata? {
        val parsed = parseSeriesMetadata(title)
        val explicitShow = seriesTitle?.trim()?.takeIf { it.isNotBlank() }
        if (explicitShow != null) {
            return SeriesMetadata(
                seriesTitle = explicitShow,
                seasonNumber = seasonNumber ?: parsed?.seasonNumber ?: 1,
                episodeNumber = episodeNumber ?: parsed?.episodeNumber ?: 1,
                episodeTitle = parsed?.episodeTitle ?: title.takeUnless { it.equals(explicitShow, ignoreCase = true) }
            )
        }
        return parsed
    }

    fun displayEpisodeTitle(): String {
        val meta = resolvedSeriesMetadata() ?: return title
        val epTitle = meta.episodeTitle?.takeIf { it.isNotBlank() }
        return epTitle ?: "Episode ${meta.episodeNumber}"
    }

    fun asChannel(): Channel = Channel(
        "movie:$id", title, "Movies", "", posterUrl, streamUrl, headers
    )

    companion object {
        fun fromPreferences(prefs: SharedPreferences): List<Movie> {
            val raw = prefs.getString(GlzHubManager.MANAGED_MOVIES, null) ?: return emptyList()
            return runCatching {
                val array = org.json.JSONArray(raw)
                (0 until array.length()).mapNotNull { index ->
                    val item = array.optJSONObject(index) ?: return@mapNotNull null
                    val id = item.optString("id").trim()
                    val title = item.optString("title").trim()
                    val streamUrl = item.optString("streamUrl").trim()
                    if (id.isBlank() || title.isBlank() || streamUrl.isBlank()) return@mapNotNull null
                    val genresJson = item.optJSONArray("genres")
                    val headersJson = item.optJSONObject("requestHeaders") ?: JSONObject()
                    val subtitlesJson = item.optJSONArray("subtitles")
                    val parsedSubtitles = if (subtitlesJson == null) emptyList() else (0 until subtitlesJson.length()).mapNotNull { i ->
                        val subObj = subtitlesJson.optJSONObject(i) ?: return@mapNotNull null
                        val uri = subObj.optString("url").ifBlank { subObj.optString("uri") }.trim()
                        val lang = subObj.optString("language").ifBlank { subObj.optString("lang") }.trim()
                        val label = subObj.optString("label").ifBlank { lang.uppercase() }.trim()
                        if (uri.isBlank() || lang.isBlank()) null
                        else SubtitleTrack(
                            id = subObj.optString("id").ifBlank { "$id-$lang-$i" },
                            language = lang,
                            label = label,
                            uri = uri,
                            mimeType = subObj.optString("mimeType").ifBlank { "application/x-subrip" }
                        )
                    }
                    val parsedFromTitle = parseSeriesMetadata(title)
                    val explicitSeriesTitle = item.optString("seriesTitle")
                        .ifBlank { item.optString("seriesName") }
                        .trim()
                        .takeIf { it.isNotBlank() }
                    val explicitSeason = when {
                        item.has("seasonNumber") -> item.optInt("seasonNumber", -1).takeIf { it >= 0 }
                        item.has("season") -> item.optInt("season", -1).takeIf { it >= 0 }
                        else -> null
                    }
                    val explicitEpisode = when {
                        item.has("episodeNumber") -> item.optInt("episodeNumber", -1).takeIf { it > 0 }
                        item.has("episode") -> item.optInt("episode", -1).takeIf { it > 0 }
                        else -> null
                    }
                    Movie(
                        id = id,
                        title = title,
                        streamUrl = streamUrl,
                        posterUrl = item.optString("posterUrl"),
                        backdropUrl = item.optString("backdropUrl"),
                        description = item.optString("description"),
                        releaseYear = item.optInt("releaseYear").takeIf { item.has("releaseYear") && it > 0 },
                        runtimeMinutes = item.optInt("runtimeMinutes").takeIf { item.has("runtimeMinutes") && it > 0 },
                        genres = if (genresJson == null) emptyList() else (0 until genresJson.length()).mapNotNull {
                            genresJson.optString(it).takeIf(String::isNotBlank)
                        },
                        headers = headersJson.keys().asSequence().associateWith { headersJson.optString(it) },
                        subtitles = parsedSubtitles,
                        seriesTitle = explicitSeriesTitle ?: parsedFromTitle?.seriesTitle,
                        seasonNumber = explicitSeason ?: parsedFromTitle?.seasonNumber,
                        episodeNumber = explicitEpisode ?: parsedFromTitle?.episodeNumber,
                        youtubeId = item.optString("youtubeId").takeIf { item.optString("source") == "youtube" && it.isNotBlank() && it != "null" },
                        youtubePlaylistId = item.optString("youtubePlaylistId").takeIf { item.optString("source") == "youtube" && it.isNotBlank() && it != "null" },
                        youtubeLive = item.optBoolean("youtubeLive", false)
                    )
                }
            }.getOrDefault(emptyList())
        }
    }
}
