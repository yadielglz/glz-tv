package com.glztv.app.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glztv.app.GlzHubManager
import com.glztv.app.GroupedCatalog
import com.glztv.app.Movie
import com.glztv.app.TvSeriesGroup
import com.glztv.app.ui.components.DialReel
import com.glztv.app.ui.components.DialTape
import com.glztv.app.ui.components.FocusWhenOpen
import com.glztv.app.ui.components.IndexMenu
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.components.OkHints
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.components.tvHoldable
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.GlzModuleTheme
import com.glztv.app.ui.theme.LocalTvViewport
import com.glztv.app.ui.theme.sentenceCase
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/** A film or a series as the Stage, Index and Dial themes show it. */
internal data class MovieItem(
    val key: String,
    val title: String,
    val poster: String,
    val backdrop: String,
    val description: String,
    val facts: String,
    val progress: Float?,
    val resumeAt: String?,
    val movie: Movie? = null,
    val series: TvSeriesGroup? = null,
    val resumeEpisode: Movie? = null
) {
    val okHint: String
        get() = if (series != null) "OK shows the episodes" else if (resumeAt != null) "OK resumes at $resumeAt" else "OK plays"
    val holdHint: String?
        get() = when {
            resumeEpisode != null -> "Hold OK to resume ${resumeEpisode.resolvedSeriesMetadata()?.let { "S${it.seasonNumber}E${it.episodeNumber}" } ?: "the last episode"}"
            movie != null && resumeAt != null -> "Hold OK to start over"
            else -> null
        }
}

internal data class MovieShelf(val id: String, val title: String, val items: List<MovieItem>)

private fun GlzHubManager.VodProgressEntry?.started() = this?.takeIf { !it.completed && it.positionSec >= 10 }

private fun movieItem(movie: Movie, progress: Map<String, GlzHubManager.VodProgressEntry>): MovieItem {
    val entry = progress[movie.id].started()
    return MovieItem(
        "m:${movie.id}", movie.title, movie.posterUrl, movie.backdropUrl, movie.description,
        listOfNotNull(
            movie.releaseYear?.toString(), movie.runtimeMinutes?.takeIf { it > 0 }?.let(::formatRuntimeMinutes),
            *movie.genres.take(2).toTypedArray(), "CC".takeIf { movie.subtitles.isNotEmpty() }
        ).joinToString("  ·  "),
        entry?.fraction, entry?.let { GlzHubManager.formatResumeTime(it.positionSec) }, movie = movie
    )
}

private fun seriesItem(group: TvSeriesGroup, progress: Map<String, GlzHubManager.VodProgressEntry>): MovieItem {
    val last = group.allEpisodes.mapNotNull { ep -> progress[ep.id].started()?.let { ep to it } }.maxByOrNull { it.second.updatedAt }
    return MovieItem(
        "s:${group.seriesTitle}", group.seriesTitle, group.posterUrl, group.backdropUrl, group.description,
        listOfNotNull(formatSeriesCountBadge(group.seasonCount, group.totalEpisodes), group.releaseYear?.toString(), *group.genres.take(2).toTypedArray())
            .joinToString("  ·  "),
        last?.second?.fraction, null, series = group, resumeEpisode = last?.first
    )
}

/** Everything first, then what was started, what is new, the series and one shelf per genre. Empty ones are left out. */
internal fun movieShelves(movies: List<Movie>, catalog: GroupedCatalog, progress: Map<String, GlzHubManager.VodProgressEntry>): List<MovieShelf> {
    val films = catalog.standaloneMovies.map { movieItem(it, progress) }
    val series = catalog.series.map { seriesItem(it, progress) }
    val genres = movies.flatMap { it.genres }.map { it.trim() }.filter { it.isNotBlank() }.distinctBy { it.lowercase(Locale.ROOT) }
    fun List<String>.has(genre: String) = any { it.trim().equals(genre, ignoreCase = true) }
    return buildList {
        add(MovieShelf("all", "All titles", films + series))
        add(
            MovieShelf(
                "continue", "Continue watching",
                movies.mapNotNull { m -> progress[m.id].started()?.let { m to it } }.sortedByDescending { it.second.updatedAt }.map { movieItem(it.first, progress) }
            )
        )
        add(MovieShelf("recent", "Recently added", films.asReversed().take(20)))
        add(MovieShelf("series", "Series", series))
        genres.forEach { genre ->
            add(MovieShelf("g:${genre.lowercase(Locale.ROOT)}", genre.sentenceCase(), (films + series).filter { (it.movie?.genres ?: it.series?.genres).orEmpty().has(genre) }))
        }
    }.filter { it.items.isNotEmpty() }
}

/** Where the viewer was, kept while a series is open. */
internal class MoviePlace {
    var shelf by mutableStateOf<String?>(null)
    var item by mutableStateOf<String?>(null)
}

internal class MovieActions(val play: (Movie) -> Unit, val restart: (Movie) -> Unit, val openSeries: (TvSeriesGroup) -> Unit) {
    fun ok(item: MovieItem) {
        item.movie?.let(play)
        item.series?.let(openSeries)
    }

    fun hold(item: MovieItem): (() -> Unit)? = when {
        item.holdHint == null -> null
        item.resumeEpisode != null -> ({ play(item.resumeEpisode) })
        else -> item.movie?.let { movie -> { restart(movie) } }
    }
}

@Composable
internal fun ThemedMovies(
    theme: GlzModuleTheme, shelves: List<MovieShelf>, place: MoviePlace, actions: MovieActions,
    topBar: (@Composable () -> Unit)?, modifier: Modifier = Modifier
) {
    val pad = LocalTvViewport.current.safeHorizontal.coerceAtLeast(28.dp)
    Box(modifier.fillMaxSize().background(DtvChrome.ScreenBg)) {
        when (theme) {
            GlzModuleTheme.Index -> IndexMovies(shelves, place, actions, pad, topBar)
            GlzModuleTheme.Dial -> DialMovies(shelves, place, actions, topBar)
            else -> StageMovies(shelves, place, actions, pad, topBar)
        }
    }
}

// Stage

@Composable
private fun StageMovies(all: List<MovieShelf>, place: MoviePlace, actions: MovieActions, pad: Dp, topBar: (@Composable () -> Unit)?) {
    // "All titles" is the longest and says the least, so it goes last here.
    val shelves = remember(all) { all.filter { it.id != "all" } + all.filter { it.id == "all" } }
    val startRow = remember { shelves.indexOfFirst { it.id == place.shelf }.coerceAtLeast(0) }
    val startItem = remember { shelves[startRow].items.indexOfFirst { it.key == place.item }.coerceAtLeast(0) }
    var focusedKey by remember { mutableStateOf(shelves[startRow].id to shelves[startRow].items[startItem].key) }
    val shelf = shelves.firstOrNull { it.id == focusedKey.first } ?: shelves.first()
    val item = shelf.items.firstOrNull { it.key == focusedKey.second } ?: shelf.items.first()
    val firstFocus = remember { FocusRequester() }
    val list = rememberLazyListState(startRow)
    val scope = rememberCoroutineScope()
    val compact = LocalTvViewport.current.isCompactHeight
    FocusWhenOpen(firstFocus)

    val longTitle = item.title.length > 22

    // The picture follows once the focus rests, so moving fast along a row doesn't load every one of them.
    var art by remember { mutableStateOf(item.backdrop.ifBlank { item.poster }) }
    LaunchedEffect(item.key) {
        delay(220L)
        art = item.backdrop.ifBlank { item.poster }
    }
    val ground = DtvChrome.ScreenBg
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.align(Alignment.TopEnd).fillMaxWidth(0.72f).fillMaxHeight(0.74f)) {
            Crossfade(art, animationSpec = tween(300), label = "stage-art") { url ->
                if (url.isNotBlank()) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else Spacer(Modifier.fillMaxSize())
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to ground, 0.32f to ground.copy(alpha = 0.82f), 0.75f to ground.copy(alpha = 0.12f), 1f to ground.copy(alpha = 0.12f))))
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to ground.copy(alpha = 0.92f), 0.2f to ground.copy(alpha = 0.1f), 0.6f to Color.Transparent, 1f to ground)))
        }
        Column(Modifier.fillMaxSize()) {
            topBar?.invoke()
            Column(
                Modifier.height(if (compact) 178.dp else 246.dp).padding(start = pad, end = pad, top = if (compact) 6.dp else 22.dp).fillMaxWidth(0.56f),
                verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 10.dp)
            ) {
                Text(
                    item.title, color = DtvChrome.PrimaryText, fontWeight = FontWeight.Bold, overflow = TextOverflow.Ellipsis,
                    fontSize = if (compact) 30.sp else if (longTitle) 32.sp else 44.sp, lineHeight = if (compact) 34.sp else if (longTitle) 36.sp else 48.sp,
                    maxLines = if (longTitle && !compact) 2 else 1
                )
                Facts(item.facts)
                if (item.description.isNotBlank()) Text(
                    item.description, color = DtvChrome.PrimaryText, fontSize = 16.sp, lineHeight = 22.sp,
                    maxLines = if (compact || longTitle) 2 else 3, overflow = TextOverflow.Ellipsis
                )
                OkHints(item.okHint, item.holdHint)
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), state = list, contentPadding = PaddingValues(bottom = 26.dp)) {
                itemsIndexed(shelves, key = { _, s -> s.id }) { row, s ->
                    Column(Modifier.padding(bottom = 18.dp)) {
                        Text(
                            s.title, color = if (s.id == shelf.id) DtvChrome.PrimaryText else DtvChrome.SecondaryText, fontSize = 17.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, modifier = Modifier.padding(start = pad, top = 2.dp, bottom = 10.dp)
                        )
                        LazyRow(
                            state = rememberLazyListState(if (row == startRow) startItem else 0),
                            contentPadding = PaddingValues(horizontal = pad), horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            itemsIndexed(s.items, key = { _, it -> it.key }) { i, movie ->
                                MovieCard(
                                    movie, movie.backdrop.ifBlank { movie.poster }, actions,
                                    Modifier.width(166.dp).height(94.dp).then(if (row == startRow && i == startItem) Modifier.focusRequester(firstFocus) else Modifier)
                                ) {
                                    if (focusedKey.first != s.id) scope.launch { list.animateScrollToItem(row) }
                                    focusedKey = s.id to movie.key
                                    place.shelf = s.id
                                    place.item = movie.key
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Index

@Composable
private fun IndexMovies(shelves: List<MovieShelf>, place: MoviePlace, actions: MovieActions, pad: Dp, topBar: (@Composable () -> Unit)?) {
    val shelf = shelves.firstOrNull { it.id == place.shelf } ?: shelves.first()
    val item = shelf.items.firstOrNull { it.key == place.item } ?: shelf.items.first()
    val menuFocus = remember { FocusRequester() }
    val firstFocus = remember { FocusRequester() }
    FocusWhenOpen(firstFocus)
    Column(Modifier.fillMaxSize()) {
        topBar?.invoke()
        BoxWithConstraints(Modifier.fillMaxSize().padding(start = pad, end = pad, top = 10.dp)) {
            val narrow = maxWidth < 800.dp
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                IndexMenu(shelves, shelf, { if (it.id == "continue") "Continue" else it.title }, { place.shelf = it.id; place.item = null }, menuFocus, Modifier.width(148.dp).fillMaxHeight())
                key(shelf.id) {
                    val start = remember { shelf.items.indexOf(item).coerceAtLeast(0) }
                    LazyVerticalGrid(
                        GridCells.Adaptive(96.dp), Modifier.weight(1f).fillMaxHeight(), state = rememberLazyGridState(start),
                        contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(13.dp)
                    ) {
                        gridItemsIndexed(shelf.items, key = { _, it -> it.key }) { i, movie ->
                            MovieCard(
                                movie, movie.poster.ifBlank { movie.backdrop }, actions,
                                Modifier.fillMaxWidth().aspectRatio(0.7f).then(if (i == start) Modifier.focusRequester(firstFocus) else Modifier), titleSize = 13.sp
                            ) { place.shelf = shelf.id; place.item = movie.key }
                        }
                    }
                }
                Column(
                    Modifier.width(if (narrow) 226.dp else 268.dp).fillMaxHeight().padding(top = 6.dp, bottom = 20.dp)
                        .clip(RoundedCornerShape(GlzLooks.palette.cardRadius)).background(DtvChrome.CardFill)
                ) {
                    MovieArt(item.backdrop.ifBlank { item.poster }, item.title, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    Column(Modifier.padding(16.dp).weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            item.title, color = DtvChrome.PrimaryText, fontSize = 23.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold,
                            maxLines = 2, overflow = TextOverflow.Ellipsis
                        )
                        Facts(item.facts, lines = 2)
                        if (item.progress != null) LookProgress(item.progress.coerceIn(0.03f, 1f), Modifier.fillMaxWidth())
                        OkHints(item.okHint, null)
                        item.holdHint?.let { OkHints(it, null) }
                        Text(
                            item.description, color = DtvChrome.PrimaryText, fontSize = 14.sp, lineHeight = 20.sp,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }
            }
        }
    }
}

// Dial

@Composable
private fun DialMovies(shelves: List<MovieShelf>, place: MoviePlace, actions: MovieActions, topBar: (@Composable () -> Unit)?) {
    val shelfIndex = shelves.indexOfFirst { it.id == place.shelf }.coerceAtLeast(0)
    val shelf = shelves[shelfIndex]
    val index = shelf.items.indexOfFirst { it.key == place.item }.coerceAtLeast(0)
    val item = shelf.items[index]
    val reelFocus = remember { FocusRequester() }
    FocusWhenOpen(reelFocus)
    BoxWithConstraints(Modifier.fillMaxSize()) { val reel = (maxHeight - 282.dp).coerceIn(150.dp, 258.dp); Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        topBar?.invoke()
        Spacer(Modifier.height(8.dp))
        // Stands above the key: another category must not take the focus away from the tape.
        key(shelf.id) {
            DialReel(
                shelf.items.size, index, { place.shelf = shelf.id; place.item = shelf.items[it].key },
                { actions.ok(item) }, actions.hold(item), { shelf.items[it].key }, Modifier.focusRequester(reelFocus),
                width = reel * 0.667f, height = reel
            ) { i -> MoviePicture(shelf.items[i], shelf.items[i].poster.ifBlank { shelf.items[i].backdrop }, 16.sp) }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth(0.76f), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterVertically)
        ) {
            Text(item.title, color = DtvChrome.PrimaryText, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Facts(item.facts)
            OkHints(item.okHint, item.holdHint, align = TextAlign.Center)
        }
        DialTape(shelves.map { it.title }, shelfIndex, { place.shelf = shelves[it].id; place.item = null })
        Spacer(Modifier.height(22.dp))
    } }
}

// Shared

@Composable
private fun Facts(text: String, lines: Int = 1) {
    if (text.isNotBlank()) Text(
        text, color = DtvChrome.SecondaryText, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = lines, overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun MovieArt(url: String, title: String, modifier: Modifier) = Box(modifier.background(DtvChrome.CellFill)) {
    if (url.isNotBlank()) AsyncImage(url, title, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
}

@Composable
private fun MovieCard(
    item: MovieItem, art: String, actions: MovieActions, modifier: Modifier, titleSize: TextUnit = 14.sp, onFocused: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val radius = GlzLooks.palette.radius
    Box(
        modifier
            .focusRing(focused, radius)
            .clip(RoundedCornerShape(radius))
            .background(DtvChrome.CellFill)
            .tvHoldable({ now ->
                if (now && !focused) onFocused()
                focused = now
            }, { actions.ok(item) }, actions.hold(item))
    ) { MoviePicture(item, art, titleSize) }
}

/** Picture with the title over its lower edge, and how far it was watched. */
@Composable
private fun MoviePicture(item: MovieItem, art: String, titleSize: TextUnit) = Box(Modifier.fillMaxSize()) {
    MovieArt(art, item.title, Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.82f))))
    Text(
        item.title, color = Color.White, fontSize = titleSize, lineHeight = titleSize * 1.2f, fontWeight = FontWeight.SemiBold,
        maxLines = 2, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.align(Alignment.BottomStart).padding(start = 9.dp, end = 9.dp, bottom = if (item.progress != null) 11.dp else 8.dp)
    )
    if (item.progress != null) LookProgress(item.progress.coerceIn(0.03f, 1f), Modifier.align(Alignment.BottomCenter).fillMaxWidth(), onVideo = true)
}
