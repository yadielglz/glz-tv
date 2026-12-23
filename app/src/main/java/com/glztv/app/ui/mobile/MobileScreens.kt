package com.glztv.app.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.GlzHubManager.VodProgressEntry
import com.glztv.app.Movie
import com.glztv.app.RadioStation
import com.glztv.app.TvSeriesGroup
import com.glztv.app.data.SportsChannelMatcher
import com.glztv.app.data.SportsGame
import com.glztv.app.model.WeatherInfo
import com.glztv.app.player.RadioPlaybackState
import com.glztv.app.player.RadioPlaybackStatus
import com.glztv.app.ui.components.DtvWeatherIcon
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.formatDtvCompactTime
import com.glztv.app.ui.theme.sentenceCase
import java.text.SimpleDateFormat
import java.util.Locale

/** The Guide, Movies and Radio tabs, and the pages that open above them. */

@Composable
internal fun MobileGuideTab(
    channels: List<Channel>,
    guide: EpgGuide,
    games: List<SportsGame>,
    favorites: Set<String>,
    now: Long,
    category: String,
    bottom: Dp,
    playing: Channel?,
    onCategory: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onWatchChannel: (Channel) -> Unit,
    onSearch: () -> Unit
) {
    val filter = remember(channels, guide, games, now) { ChannelFilter(channels, guide, games, now) }
    val shownCategory = if (category in filter.categories) category else FILTER_ALL
    val list = remember(filter, shownCategory, favorites) { filter.list(shownCategory, favorites) }
    // 0 is "Now", which moves with the clock; any other value is a half hour that was picked.
    var picked by rememberSaveable { mutableStateOf(0L) }
    val slots = remember(now / 60_000L) { listOf(0L) + guideSlots(now) }
    val slot = if (picked in slots) picked else 0L
    val at = if (slot == 0L) now else slot
    val listState = rememberLazyListState()
    LaunchedEffect(shownCategory) { listState.scrollToItem(0) }

    Column(Modifier.fillMaxSize()) {
        MobHeader(tr("Guide", "Guía")) { MobSquareButton(onSearch, icon = Icons.Default.Search, description = tr("Search", "Buscar")) }
        MobChipRow(filter.categories, shownCategory, { categoryLabel(it) }, onSelect = onCategory)
        MobChipRow(slots, slot, { if (it == 0L) tr("Now", "Ahora") else formatDtvCompactTime(it) }, Modifier.padding(top = 12.dp, bottom = 12.dp)) { picked = it }
        if (list.isEmpty()) MobNote(
            if (shownCategory == FILTER_FAVORITES) tr("Tap the star on a channel to keep it here.", "Toca la estrella de un canal para guardarlo aquí.")
            else tr("No channels here.", "No hay canales aquí."),
            Modifier.padding(MobGutter)
        ) else LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(start = MobGutter, end = MobGutter, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(list, key = { i, ch -> "$i-${ch.id}" }) { _, ch ->
                GuideRow(ch, guide, games, at, isNow = slot == 0L, ch.id in favorites, ch.id == playing?.id, { onToggleFavorite(ch.id) }) { onWatchChannel(ch) }
            }
        }
    }
}

@Composable
private fun GuideRow(
    channel: Channel, guide: EpgGuide, games: List<SportsGame>, at: Long, isNow: Boolean,
    favorite: Boolean, selected: Boolean, onToggleFavorite: () -> Unit, onClick: () -> Unit
) {
    val on = rememberChannelNow(channel, guide, games, at)
    MobCardBox(selected = selected, onClick = onClick) {
        Row(
            Modifier.fillMaxWidth().padding(start = 13.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ChannelBox(channel, guide)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(channelLine(channel), color = DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(on.title, color = DtvChrome.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val progress = progressOf(on.programme, at)
                if (isNow && progress != null) LookProgress(progress, Modifier.fillMaxWidth().padding(vertical = 5.dp))
                else on.programme?.let {
                    Text(timeRange(it.startMillis, it.endMillis), color = DtvChrome.SecondaryText, fontSize = 14.sp)
                }
                on.next?.let {
                    Text("${formatDtvCompactTime(it.startMillis)} ${it.title}", color = DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            FavoriteStar(favorite, onToggle = onToggleFavorite)
        }
    }
}

@Composable
internal fun timeRange(start: Long, end: Long): String =
    "${formatDtvCompactTime(start)} ${tr("to", "a")} ${formatDtvCompactTime(end)}"

// ---- Movies ----

private const val GENRE_ALL = "\u0000all"
private const val GENRE_SERIES = "\u0000series"

@Composable
internal fun MobileMoviesTab(
    catalog: List<CatalogItem>,
    movies: List<Movie>,
    progress: Map<String, VodProgressEntry>,
    bottom: Dp,
    onPlay: (Movie, Boolean) -> Unit,
    onOpen: (MobilePage) -> Unit,
    onSearch: () -> Unit
) {
    var genre by rememberSaveable { mutableStateOf(GENRE_ALL) }
    val genres = remember(catalog) {
        listOf(GENRE_ALL) + (if (catalog.any { it is CatalogItem.Series }) listOf(GENRE_SERIES) else emptyList()) + catalogGenres(catalog)
    }
    val shown = remember(catalog, genre) {
        when (genre) {
            GENRE_ALL -> catalog
            GENRE_SERIES -> catalog.filterIsInstance<CatalogItem.Series>()
            else -> catalog.filter { item -> item.genres.any { it.trim().equals(genre, ignoreCase = true) } }
        }
    }
    val keep = remember(movies, progress) { keepWatching(movies, progress) }

    Column(Modifier.fillMaxSize()) {
        MobHeader(tr("Movies", "Películas")) { MobSquareButton(onSearch, icon = Icons.Default.Search, description = tr("Search", "Buscar")) }
        LazyVerticalGrid(
            GridCells.Adaptive(104.dp), Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = MobGutter, end = MobGutter, bottom = bottom),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (keep.isNotEmpty()) item("keep", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MobSectionTitle(tr("Keep watching", "Seguir viendo"))
                    if (keep.size == 1) KeepCard(keep[0].first, keep[0].second, Modifier.fillMaxWidth(), onPlay, onOpen)
                    else LazyRow(Modifier.bleed(), contentPadding = PaddingValues(horizontal = MobGutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(keep, key = { it.first.id }) { (movie, entry) -> KeepCard(movie, entry, Modifier.width(300.dp), onPlay, onOpen) }
                    }
                }
            }
            item("genres", span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(Modifier.bleed(), contentPadding = PaddingValues(horizontal = MobGutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(genres) { g ->
                        MobChip(
                            when (g) {
                                GENRE_ALL -> tr("All", "Todas")
                                GENRE_SERIES -> tr("Series", "Series")
                                else -> g.sentenceCase()
                            }, g == genre
                        ) { genre = g }
                    }
                }
            }
            items(shown, key = { it.key }) { item -> Poster(item) { onOpen(pageFor(item)) } }
        }
    }
}

internal fun pageFor(item: CatalogItem): MobilePage = when (item) {
    is CatalogItem.Film -> MobilePage.Film(item.movie)
    is CatalogItem.Series -> MobilePage.Series(item.key)
}

/** "2021, comedy, 48 min left" */
@Composable
private fun movieLine(movie: Movie, entry: VodProgressEntry? = null): String {
    val left = entry?.takeIf { it.durationSec > it.positionSec }?.let { (it.durationSec - it.positionSec + 59) / 60 }
    return listOfNotNull(
        movie.releaseYear?.toString(),
        movie.genres.firstOrNull { it.isNotBlank() }?.trim()?.lowercase(),
        left?.let { "$it ${tr("min left", "min restantes")}" } ?: movie.runtimeMinutes?.takeIf { it > 0 }?.let { "$it min" }
    ).joinToString(", ")
}

/** Series name and episode, or the film's title. */
@Composable
private fun playableTitle(movie: Movie): String {
    val meta = movie.resolvedSeriesMetadata() ?: return movie.title
    return "${meta.seriesTitle}, ${tr("season", "temporada")} ${meta.seasonNumber}, ${tr("episode", "episodio")} ${meta.episodeNumber}"
}

@Composable
private fun KeepCard(movie: Movie, entry: VodProgressEntry, modifier: Modifier, onPlay: (Movie, Boolean) -> Unit, onOpen: (MobilePage) -> Unit) {
    val details = {
        val meta = movie.resolvedSeriesMetadata()
        onOpen(if (meta == null) MobilePage.Film(movie) else MobilePage.Series("series:${meta.seriesTitle.lowercase(Locale.ROOT)}"))
    }
    MobCardBox(modifier, onClick = details) {
        Box(Modifier.fillMaxWidth().aspectRatio(2.2f).background(DtvChrome.CardFill)) {
            Artwork(movie.backdropUrl.ifBlank { movie.posterUrl }, movie.title)
            LookProgress(entry.fraction, Modifier.align(Alignment.BottomCenter).fillMaxWidth(), height = 5.dp)
        }
        Column(Modifier.padding(14.dp)) {
            Text(playableTitle(movie), color = DtvChrome.PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(movieLine(movie, entry), color = DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MobButton(tr("Resume", "Continuar"), { onPlay(movie, false) }, Modifier.weight(1f), icon = Icons.Default.PlayArrow, primary = true)
                MobButton(tr("Details", "Detalles"), details)
            }
        }
    }
}

@Composable
private fun Artwork(url: String, title: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Icon(Icons.Default.Movie, null, tint = DtvChrome.MutedText, modifier = Modifier.size(30.dp))
        if (url.isNotBlank()) AsyncImage(url, title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun Poster(item: CatalogItem, onClick: () -> Unit) {
    Column(Modifier.clip(MobControl).clickable(onClick = onClick), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).clip(MobControl).background(DtvChrome.CellFill)) { Artwork(item.posterUrl, item.title) }
        Text(
            item.title, color = DtvChrome.PrimaryText, fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 5.dp)
        )
        val detail = when (item) {
            is CatalogItem.Film -> item.movie.releaseYear?.toString().orEmpty()
            is CatalogItem.Series -> episodeCount(item.group.totalEpisodes)
        }
        if (detail.isNotEmpty()) Text(detail, color = DtvChrome.SecondaryText, fontSize = 13.sp, maxLines = 1)
    }
}

@Composable
private fun episodeCount(count: Int): String =
    "$count " + if (count == 1) tr("episode", "episodio") else tr("episodes", "episodios")

@Composable
private fun PlayButtons(movie: Movie, entry: VodProgressEntry?, onPlay: (Movie, Boolean) -> Unit) {
    val started = entry != null && !entry.completed && entry.positionSec >= 10
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MobButton(
            if (started) tr("Resume", "Continuar") else tr("Play", "Ver"),
            { onPlay(movie, false) }, Modifier.weight(1f), icon = Icons.Default.PlayArrow, primary = true
        )
        if (started) MobButton(tr("Start over", "Desde el inicio"), { onPlay(movie, true) })
    }
}

@Composable
internal fun MobileFilmPage(movie: Movie, entry: VodProgressEntry?, bottom: Dp, onBack: () -> Unit, onPlay: (Movie, Boolean) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        MobHeader(movie.title, onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = MobGutter, end = MobGutter, bottom = bottom), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            item {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(MobCard).background(DtvChrome.CellFill)) {
                    Artwork(movie.backdropUrl.ifBlank { movie.posterUrl }, movie.title)
                }
            }
            val started = entry?.takeIf { !it.completed && it.positionSec >= 10 }
            item { MobNote(movieLine(movie, started)) }
            if (started != null) item { LookProgress(started.fraction, Modifier.fillMaxWidth()) }
            item { PlayButtons(movie, entry, onPlay) }
            if (movie.description.isNotBlank()) item {
                Text(movie.description, color = DtvChrome.PrimaryText, fontSize = 16.sp, lineHeight = 23.sp)
            }
        }
    }
}

@Composable
internal fun MobileSeriesPage(group: TvSeriesGroup, progress: Map<String, VodProgressEntry>, bottom: Dp, onBack: () -> Unit, onPlay: (Movie, Boolean) -> Unit) {
    val next = remember(group, progress) { nextEpisode(group, progress) }
    var season by remember(group.seriesTitle) {
        mutableStateOf(next?.resolvedSeriesMetadata()?.seasonNumber ?: group.seasons.first().seasonNumber)
    }
    val episodes = group.seasons.firstOrNull { it.seasonNumber == season }?.episodes.orEmpty()
    Column(Modifier.fillMaxSize()) {
        MobHeader(group.seriesTitle, onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottom), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Box(Modifier.padding(horizontal = MobGutter).fillMaxWidth().aspectRatio(16f / 9f).clip(MobCard).background(DtvChrome.CellFill)) {
                    Artwork(group.backdropUrl.ifBlank { group.posterUrl }, group.seriesTitle)
                }
            }
            item {
                Column(Modifier.padding(horizontal = MobGutter), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    MobNote(listOfNotNull(group.releaseYear?.toString(), group.genres.firstOrNull()?.lowercase(), episodeCount(group.totalEpisodes)).joinToString(", "))
                    if (next != null) {
                        val meta = next.resolvedSeriesMetadata()
                        val started = progress[next.id]?.let { !it.completed && it.positionSec >= 10 } == true
                        val name = "${tr("episode", "episodio")} ${meta?.episodeNumber ?: 1}"
                        MobButton(
                            (if (started) tr("Resume ", "Continuar ") else tr("Play ", "Ver ")) + name,
                            { onPlay(next, false) }, Modifier.fillMaxWidth(), icon = Icons.Default.PlayArrow, primary = true
                        )
                    }
                    if (group.description.isNotBlank()) Text(group.description, color = DtvChrome.PrimaryText, fontSize = 16.sp, lineHeight = 23.sp, maxLines = 5, overflow = TextOverflow.Ellipsis)
                }
            }
            if (group.seasons.size > 1) item {
                MobChipRow(group.seasons.map { it.seasonNumber }, season, { "${tr("Season", "Temporada")} $it" }) { season = it }
            }
            items(episodes, key = { it.id }) { ep ->
                val meta = ep.resolvedSeriesMetadata()
                val entry = progress[ep.id]
                val number = "${tr("Episode", "Episodio")} ${meta?.episodeNumber ?: 1}"
                val name = meta?.episodeTitle?.takeIf { it.isNotBlank() }
                MobCardBox(Modifier.padding(horizontal = MobGutter), onClick = { onPlay(ep, false) }) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(name ?: number, color = DtvChrome.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val detail = listOfNotNull(
                                number.takeIf { name != null },
                                if (entry?.completed == true) tr("watched", "visto") else ep.runtimeMinutes?.takeIf { it > 0 }?.let { "$it min" }
                            ).joinToString(", ")
                            if (detail.isNotEmpty()) Text(detail, color = DtvChrome.SecondaryText, fontSize = 14.sp)
                            if (entry != null && !entry.completed) LookProgress(entry.fraction, Modifier.padding(top = 7.dp).fillMaxWidth())
                        }
                        Icon(Icons.Default.PlayArrow, tr("Play", "Ver"), tint = DtvChrome.PrimaryText)
                    }
                }
            }
        }
    }
}

// ---- Radio ----

/** Two lines for a station that is on: the song when the station sends it, else what it is doing. */
@Composable
internal fun radioLines(station: RadioStation, radio: RadioPlaybackState): Pair<String, String> {
    val song = radio.icyTitle?.trim().orEmpty()
    val state = when (radio.status) {
        RadioPlaybackStatus.Buffering -> tr("Connecting…", "Conectando…")
        RadioPlaybackStatus.Reconnecting -> tr("Reconnecting…", "Reconectando…")
        RadioPlaybackStatus.Error -> tr("This station isn't answering", "Esta estación no responde")
        RadioPlaybackStatus.Paused -> tr("Paused", "En pausa")
        else -> null
    }
    return if (state == null && song.isNotEmpty()) song to station.name
    else station.name to (state ?: station.genre.sentenceCase())
}

@Composable
internal fun MobileRadioTab(
    stations: List<RadioStation>,
    radio: RadioPlaybackState,
    bottom: Dp,
    onPlayStation: (RadioStation) -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onSearch: () -> Unit
) {
    val current = radio.station?.takeIf { radio.isActive }
    Column(Modifier.fillMaxSize()) {
        MobHeader("Radio") { MobSquareButton(onSearch, icon = Icons.Default.Search, description = tr("Search", "Buscar")) }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = MobGutter, end = MobGutter, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (current != null) item("now") {
                val on = radio.isPlaying || radio.isBuffering
                val (title, detail) = radioLines(current, radio)
                val artist = radio.icyArtist?.trim().orEmpty()
                val hasSong = title != current.name
                MobCardBox {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        StationBox(current, 76.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (hasSong) Text(
                                listOf(current.name, current.genre.lowercase()).filter { it.isNotBlank() }.joinToString(", "),
                                color = DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                            Text(title, color = DtvChrome.PrimaryText, fontSize = 20.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val last = if (hasSong) artist else detail
                            if (last.isNotEmpty()) Text(last, color = DtvChrome.SecondaryText, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Row(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        MobButton(
                            if (on) tr("Pause", "Pausar") else tr("Play", "Escuchar"), onTogglePlayPause, Modifier.weight(1f),
                            icon = if (on) Icons.Default.Pause else Icons.Default.PlayArrow, primary = true
                        )
                        MobButton(tr("Stop", "Detener"), onStop)
                    }
                }
            }
            if (stations.isEmpty()) item { MobNote(tr("No stations yet.", "Todavía no hay estaciones.")) }
            else item("title") { MobSectionTitle(tr("Stations", "Estaciones"), Modifier.padding(top = if (current != null) 10.dp else 0.dp)) }
            stationRows(stations.filter { it.code != current?.code }, onPlayStation)
        }
    }
}

private fun LazyListScope.stationRows(stations: List<RadioStation>, onPlay: (RadioStation) -> Unit) {
    itemsIndexed(stations, key = { i, s -> "station-$i-${s.code}" }) { _, station ->
        MobCardBox(onClick = { onPlay(station) }) {
            Row(Modifier.padding(horizontal = 13.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StationBox(station)
                Column(Modifier.weight(1f)) {
                    Text(station.name, color = DtvChrome.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (station.genre.isNotBlank()) Text(station.genre.sentenceCase(), color = DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.size(42.dp).clip(CircleShape).background(DtvChrome.FocusFill), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.PlayArrow, tr("Play", "Escuchar"), tint = DtvChrome.PrimaryText, modifier = Modifier.size(22.dp))
                }
            }
        }
    }
}

// ---- Search ----

@Composable
internal fun MobileSearchPage(
    channels: List<Channel>,
    guide: EpgGuide,
    games: List<SportsGame>,
    favorites: Set<String>,
    catalog: List<CatalogItem>,
    stations: List<RadioStation>,
    now: Long,
    bottom: Dp,
    query: String,
    onQuery: (String) -> Unit,
    onBack: () -> Unit,
    onWatchChannel: (Channel) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOpen: (MobilePage) -> Unit,
    onPlayStation: (RadioStation) -> Unit
) {
    val filter = remember(channels, guide, games, now) { ChannelFilter(channels, guide, games, now) }
    val foundChannels = remember(filter, query) {
        if (query.isBlank()) emptyList() else filter.list(FILTER_ALL, emptySet()).filter { ch ->
            matchesSearch(
                query, ch.name, ch.callSign, ch.number, ch.eventTitle, guide.nowProgrammeForChannel(ch, now)?.title,
                SportsChannelMatcher.resolveChannelShowTitle(ch, guide, games, now)
            )
        }.take(40)
    }
    val foundMovies = remember(catalog, query) { catalog.filter { matchesSearch(query, it.title, it.genres.joinToString(" ")) }.take(24) }
    val foundStations = remember(stations, query) { stations.filter { matchesSearch(query, it.name, it.genre) }.take(20) }

    Column(Modifier.fillMaxSize()) {
        MobHeader(tr("Search", "Buscar"), onBack)
        MobSearchField(query, onQuery, tr("Channels, shows, movies or radio", "Canales, programas, películas o radio"), Modifier.padding(horizontal = MobGutter))
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = MobGutter, end = MobGutter, top = 16.dp, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (query.isNotBlank() && foundChannels.isEmpty() && foundMovies.isEmpty() && foundStations.isEmpty()) {
                item { MobNote(tr("Nothing found for “$query”.", "No se encontró nada para “$query”.")) }
            }
            if (foundChannels.isNotEmpty()) {
                item("tv") { MobSectionTitle(tr("On TV now", "En la TV ahora")) }
                itemsIndexed(foundChannels, key = { i, ch -> "tv-$i-${ch.id}" }) { _, ch ->
                    ChannelRow(ch, guide, games, now, channelLine(ch), ch.id in favorites, onToggleFavorite = { onToggleFavorite(ch.id) }) { onWatchChannel(ch) }
                }
            }
            if (foundMovies.isNotEmpty()) {
                item("movies") { MobSectionTitle(tr("Movies and series", "Películas y series"), Modifier.padding(top = 8.dp)) }
                item("posters") {
                    LazyRow(Modifier.bleed(), contentPadding = PaddingValues(horizontal = MobGutter), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                        items(foundMovies, key = { it.key }) { item -> Box(Modifier.width(112.dp)) { Poster(item) { onOpen(pageFor(item)) } } }
                    }
                }
            }
            if (foundStations.isNotEmpty()) {
                item("radio") { MobSectionTitle("Radio", Modifier.padding(top = 8.dp)) }
                stationRows(foundStations, onPlayStation)
            }
        }
    }
}

// ---- Weather ----

@Composable
private fun weatherWords(code: Int): String = when (code) {
    0 -> tr("Clear", "Despejado")
    1 -> tr("Mostly clear", "Mayormente despejado")
    2 -> tr("Partly cloudy", "Parcialmente nublado")
    45, 48 -> tr("Fog", "Neblina")
    in 51..57 -> tr("Drizzle", "Llovizna")
    in 61..67 -> tr("Rain", "Lluvia")
    in 71..77 -> tr("Snow", "Nieve")
    in 80..82 -> tr("Showers", "Aguaceros")
    85, 86 -> tr("Snow showers", "Nevadas")
    95, 96, 99 -> tr("Thunderstorms", "Tormentas")
    else -> tr("Cloudy", "Nublado")
}

@Composable
private fun dayName(date: String, first: Boolean): String {
    if (first) return tr("Today", "Hoy")
    val locale = if (isSpanish) Locale("es") else Locale.US
    return runCatching { SimpleDateFormat("EEEE", locale).format(SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)!!) }
        .getOrDefault(date).replaceFirstChar { it.titlecase(locale) }
}

@Composable
internal fun MobileWeatherPage(weather: WeatherInfo?, bottom: Dp, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        MobHeader(weather?.location?.ifBlank { null } ?: tr("Weather", "Clima"), onBack)
        if (weather == null) {
            MobNote(tr("No forecast yet.", "Todavía no hay pronóstico."), Modifier.padding(MobGutter))
            return@Column
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = MobGutter, end = MobGutter, bottom = bottom), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(weather.alerts) { alert ->
                Text(
                    alert, color = androidx.compose.ui.graphics.Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().clip(MobCard).background(DtvChrome.LiveRed).padding(14.dp)
                )
            }
            item {
                MobCardBox {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        DtvWeatherIcon(weatherCode = weather.weatherCode, size = 58.dp)
                        Column {
                            Text("${weather.temperature}°", color = DtvChrome.PrimaryText, fontSize = 44.sp, fontWeight = FontWeight.SemiBold)
                            Text(weatherWords(weather.weatherCode), color = DtvChrome.PrimaryText, fontSize = 17.sp)
                        }
                    }
                    MobNote(
                        tr(
                            "Feels like ${weather.feelsLike}°. Humidity ${weather.humidity}%. Wind ${weather.windSpeedMph} mph ${weather.windDirection}.",
                            "Se siente como ${weather.feelsLike}°. Humedad ${weather.humidity}%. Viento ${weather.windSpeedMph} mph ${weather.windDirection}."
                        ),
                        Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)
                    )
                }
            }
            if (weather.hourly.isNotEmpty()) item {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MobSectionTitle(tr("Next hours", "Próximas horas"))
                    LazyRow(Modifier.bleed(), contentPadding = PaddingValues(horizontal = MobGutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(weather.hourly.take(24)) { hour ->
                            Column(
                                Modifier.width(70.dp).clip(MobControl).background(DtvChrome.CellFill).padding(vertical = 11.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(hour.timeLabel, color = DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1)
                                DtvWeatherIcon(weatherCode = hour.weatherCode, size = 24.dp)
                                Text("${hour.temperature}°", color = DtvChrome.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                                Text("${hour.precipitationChance}%", color = DtvChrome.SecondaryText, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
            if (weather.forecast.isNotEmpty()) item {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MobSectionTitle(tr("Next days", "Próximos días"))
                    MobCardBox {
                        weather.forecast.forEachIndexed { i, day ->
                            Row(Modifier.padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text(dayName(day.date, i == 0), color = DtvChrome.PrimaryText, fontSize = 16.sp, modifier = Modifier.weight(1f))
                                Text("${day.precipitationChance}%", color = DtvChrome.SecondaryText, fontSize = 14.sp)
                                DtvWeatherIcon(weatherCode = day.weatherCode, size = 24.dp)
                                Text("${day.high}°", color = DtvChrome.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text("${day.low}°", color = DtvChrome.SecondaryText, fontSize = 16.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}
