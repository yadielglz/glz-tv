package com.glztv.app.ui.mobile

import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.GlzHubManager.VodProgressEntry
import com.glztv.app.Movie
import com.glztv.app.TvSeriesGroup
import com.glztv.app.data.SportsChannelMatcher
import com.glztv.app.data.SportsGame
import com.glztv.app.groupMoviesAndSeries
import java.util.Locale

/** What the phone screens show, worked out without any UI so it can be tested. */

private const val HALF_HOUR = 30 * 60_000L

/** The guide's time buttons after "Now": the next [count] half hours. */
internal fun guideSlots(now: Long, count: Int = 5): List<Long> {
    val next = now - Math.floorMod(now, HALF_HOUR) + HALF_HOUR
    return List(count) { next + it * HALF_HOUR }
}

/** Home's "Your channels": what was watched last, then favorites, then older recents. No channel twice. */
internal fun yourChannels(
    channels: List<Channel>,
    favorites: Set<String>,
    recent: List<Channel>,
    exceptId: String? = null,
    limit: Int = 10
): List<Channel> =
    (recent.take(3) + channels.filter { it.id in favorites } + recent.drop(3))
        .distinctBy { it.id }
        .filter { it.id != exceptId }
        .take(limit)

/** One poster in Movies: a film, or a whole series. */
internal sealed interface CatalogItem {
    val key: String
    val title: String
    val posterUrl: String
    val genres: List<String>

    data class Film(val movie: Movie) : CatalogItem {
        override val key get() = "film:${movie.id}"
        override val title get() = movie.title
        override val posterUrl get() = movie.posterUrl
        override val genres get() = movie.genres
    }

    data class Series(val group: TvSeriesGroup) : CatalogItem {
        override val key get() = "series:${group.seriesTitle.lowercase(Locale.ROOT)}"
        override val title get() = group.seriesTitle
        override val posterUrl get() = group.posterUrl
        override val genres get() = group.genres
    }
}

/** The library in its own order, with every series as one item where its first episode was. */
internal fun mobileCatalog(movies: List<Movie>): List<CatalogItem> {
    val series = groupMoviesAndSeries(movies).series.associateBy { it.seriesTitle.lowercase(Locale.ROOT) }
    val seen = mutableSetOf<String>()
    return movies.mapNotNull { movie ->
        val show = movie.resolvedSeriesMetadata()?.seriesTitle?.lowercase(Locale.ROOT)
            ?: return@mapNotNull CatalogItem.Film(movie)
        if (seen.add(show)) series[show]?.let(CatalogItem::Series) else null
    }
}

/** Genres for the Movies buttons, most common first. */
internal fun catalogGenres(items: List<CatalogItem>, limit: Int = 12): List<String> =
    items.flatMap { item -> item.genres.map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase(Locale.ROOT) } }
        .groupBy { it.lowercase(Locale.ROOT) }
        .values
        .sortedByDescending { it.size }
        .map { it.first() }
        .take(limit)

/** Started and not finished, newest first. */
internal fun keepWatching(movies: List<Movie>, progress: Map<String, VodProgressEntry>, limit: Int = 8): List<Pair<Movie, VodProgressEntry>> =
    movies.mapNotNull { m -> progress[m.id]?.takeIf { !it.completed && it.positionSec >= 10 }?.let { m to it } }
        .distinctBy { it.first.id }
        .sortedByDescending { it.second.updatedAt }
        .take(limit)

/** The episode to play from a series page: the one in progress, else the one after the last finished, else the first. */
internal fun nextEpisode(group: TvSeriesGroup, progress: Map<String, VodProgressEntry>): Movie? {
    val episodes = group.allEpisodes
    val last = episodes.filter { it.id in progress }.maxByOrNull { progress.getValue(it.id).updatedAt }
        ?: return episodes.firstOrNull()
    if (!progress.getValue(last.id).completed) return last
    return episodes.getOrNull(episodes.indexOf(last) + 1) ?: episodes.firstOrNull()
}

/** Filter ids that aren't category names from the lineup. */
internal const val FILTER_ALL = "\u0000all"
internal const val FILTER_FAVORITES = "\u0000favorites"
internal const val FILTER_EVENTS = "\u0000events"

/** The category buttons and channel list shared by Guide and the player. Event feeds with nothing on are left out. */
internal class ChannelFilter(
    private val channels: List<Channel>,
    guide: EpgGuide,
    games: List<SportsGame>,
    now: Long
) {
    private val liveEvents = SportsChannelMatcher.filterValidLiveEvents(channels, guide, games, now)
        .mapTo(HashSet()) { "${it.id}|${it.streamUrl}" }

    val categories: List<String> = buildList {
        add(FILTER_ALL)
        add(FILTER_FAVORITES)
        val groups = channels.map { it.group.trim() }.filter { it.isNotEmpty() }.distinct().filterNot { name ->
            liveEvents.isEmpty() && (name.contains("event", true) || name.contains("ppv", true))
        }
        if (liveEvents.isNotEmpty() && groups.none { it.equals("Live Events", ignoreCase = true) }) add(FILTER_EVENTS)
        addAll(groups)
    }

    fun list(category: String, favorites: Set<String>, keep: Channel? = null): List<Channel> = channels.filter { ch ->
        if (ch != keep && ch.isLiveEvent() && "${ch.id}|${ch.streamUrl}" !in liveEvents) return@filter false
        when (category) {
            FILTER_ALL -> true
            FILTER_FAVORITES -> ch.id in favorites
            FILTER_EVENTS -> ch.isLiveEvent()
            else -> ch.group.trim() == category
        }
    }
}

/** True when every word of [query] is somewhere in [fields]. */
internal fun matchesSearch(query: String, vararg fields: String?): Boolean {
    val words = query.trim().lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return false
    val text = fields.filterNotNull().joinToString(" ").lowercase(Locale.ROOT)
    return words.all { it in text }
}

internal fun List<Channel>.indexOfChannel(target: Channel): Int {
    val exact = indexOfFirst {
        it === target || (it.id == target.id && it.streamUrl == target.streamUrl && it.number == target.number && it.name == target.name)
    }
    if (exact >= 0) return exact
    return indexOfFirst { it.id == target.id && it.streamUrl == target.streamUrl }
        .takeIf { it >= 0 }
        ?: indexOfFirst { it.id == target.id }
}
