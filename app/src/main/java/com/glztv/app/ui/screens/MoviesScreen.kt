package com.glztv.app.ui.screens

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glztv.app.GlzHubManager
import com.glztv.app.Movie
import com.glztv.app.TvSeriesGroup
import com.glztv.app.groupMoviesAndSeries
import com.glztv.app.ui.theme.BarlowCondensedFontFamily
import com.glztv.app.ui.theme.DtvActionButton
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvSectionHeader
import com.glztv.app.ui.theme.DtvSegmentedStripBar
import com.glztv.app.ui.theme.LocalTvViewport
import kotlinx.coroutines.delay
import java.util.Locale

private sealed interface MoviesSpotlightTarget {
    data class SingleMovie(val movie: Movie) : MoviesSpotlightTarget
    data class Series(val group: TvSeriesGroup) : MoviesSpotlightTarget
}

/**
 * Cinematic DirecTV On Demand Movies & TV Series Screen.
 *
 * Features:
 * - Shared DirecTV HD Top Command Bar (`Movies` tab active).
 * - DirecTV Segmented Genre Filter Strip for instant filtering.
 * - Cinematic Full-Bleed Hero Spotlight with dark left-to-right gradient scrim,
 *   metadata pills, synopsis, and Play/Resume + Restart actions.
 * - Multi-Rail Browse Layout (Continue Watching, Recently Added, TV Series, Genre Rails).
 * - D-pad-friendly TV Series Drill-In View with Season tabs & Episode cards.
 */
@Composable
fun MoviesScreen(
    movies: List<Movie>,
    onWatchMovie: (Movie) -> Unit,
    vodProgress: Map<String, GlzHubManager.VodProgressEntry> = emptyMap(),
    onRestartMovie: ((Movie) -> Unit)? = null,
    topBar: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val viewport = LocalTvViewport.current
    val horizontalPad = viewport.safeHorizontal.coerceAtLeast(28.dp)

    val catalog = remember(movies) { groupMoviesAndSeries(movies) }
    var activeSeriesTitle by remember { mutableStateOf<String?>(null) }
    val activeSeries = remember(activeSeriesTitle, catalog) {
        activeSeriesTitle?.let { key ->
            catalog.series.firstOrNull { it.seriesTitle.equals(key, ignoreCase = true) }
        }
    }

    if (activeSeries != null) {
        SeriesDrillInView(
            series = activeSeries,
            vodProgress = vodProgress,
            horizontalPad = horizontalPad,
            topBar = topBar,
            onWatchEpisode = onWatchMovie,
            onRestartEpisode = { ep -> (onRestartMovie ?: onWatchMovie).invoke(ep) },
            onBack = { activeSeriesTitle = null },
            modifier = modifier
        )
        return
    }

    var selectedGenre by remember { mutableStateOf("ALL") }
    val genres = remember(movies) {
        val unique = movies.flatMap { it.genres }
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
        buildList {
            add("ALL")
            addAll(unique)
        }
    }

    val continueWatchingItems = remember(movies, vodProgress) {
        movies.mapNotNull { movie ->
            val entry = vodProgress[movie.id]
            if (entry != null && !entry.completed && entry.positionSec >= 10) movie to entry else null
        }.sortedByDescending { it.second.updatedAt }
    }

    val recentlyAddedMovies = remember(catalog.standaloneMovies) {
        catalog.standaloneMovies.asReversed().take(20)
    }

    val genreRails = remember(catalog.standaloneMovies, genres) {
        genres.drop(1).mapNotNull { genre ->
            val matching = catalog.standaloneMovies.filter { m ->
                m.genres.any { it.equals(genre, ignoreCase = true) }
            }
            if (matching.isNotEmpty()) genre to matching else null
        }
    }

    val filteredStandalone = remember(catalog.standaloneMovies, selectedGenre) {
        if (selectedGenre == "ALL") catalog.standaloneMovies
        else catalog.standaloneMovies.filter { m ->
            m.genres.any { it.equals(selectedGenre, ignoreCase = true) }
        }
    }
    val filteredSeries = remember(catalog.series, selectedGenre) {
        if (selectedGenre == "ALL") catalog.series
        else catalog.series.filter { s ->
            s.genres.any { it.equals(selectedGenre, ignoreCase = true) }
        }
    }

    val defaultSpotlight: MoviesSpotlightTarget? = remember(
        selectedGenre,
        continueWatchingItems,
        recentlyAddedMovies,
        filteredStandalone,
        filteredSeries
    ) {
        when {
            selectedGenre == "ALL" && continueWatchingItems.isNotEmpty() ->
                MoviesSpotlightTarget.SingleMovie(continueWatchingItems.first().first)
            selectedGenre == "ALL" && recentlyAddedMovies.isNotEmpty() ->
                MoviesSpotlightTarget.SingleMovie(recentlyAddedMovies.first())
            filteredStandalone.isNotEmpty() ->
                MoviesSpotlightTarget.SingleMovie(filteredStandalone.first())
            filteredSeries.isNotEmpty() ->
                MoviesSpotlightTarget.Series(filteredSeries.first())
            else -> null
        }
    }

    var focusedSpotlight by remember(selectedGenre, movies) {
        mutableStateOf<MoviesSpotlightTarget?>(defaultSpotlight)
    }
    val displaySpotlight = focusedSpotlight ?: defaultSpotlight

    val firstRailFocus = remember { FocusRequester() }
    val hasAnyContent = filteredStandalone.isNotEmpty() || filteredSeries.isNotEmpty() ||
        (selectedGenre == "ALL" && continueWatchingItems.isNotEmpty())

    LaunchedEffect(hasAnyContent, selectedGenre) {
        if (hasAnyContent) {
            delay(100L)
            runCatching { firstRailFocus.requestFocus() }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DtvChrome.ScreenBg)
    ) {
        topBar?.invoke()

        if (genres.size > 1) {
            DtvSegmentedStripBar(
                items = genres,
                selectedItem = selectedGenre,
                onSelect = { selectedGenre = it }
            )
        }

        if (displaySpotlight == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "No Movies Available",
                        color = DtvChrome.PrimaryText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Add movies or TV series in GLZ Hub to browse On Demand titles here.",
                        color = DtvChrome.SecondaryText,
                        fontSize = 13.sp
                    )
                }
            }
        } else {
            // Cinematic Full-Bleed Featured Hero Spotlight
            val heroHeight = if (viewport.isCompactHeight) 186.dp else 224.dp
            CinematicHeroSpotlight(
                target = displaySpotlight,
                vodProgress = vodProgress,
                horizontalPad = horizontalPad,
                height = heroHeight,
                compact = viewport.isCompactHeight,
                onWatchMovie = onWatchMovie,
                onRestartMovie = { movie -> (onRestartMovie ?: onWatchMovie).invoke(movie) },
                onOpenSeries = { group -> activeSeriesTitle = group.seriesTitle }
            )

            // Multi-Rail Browse Area
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(top = 14.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                var focusAssigned = false
                fun nextFocusMod(index: Int): Modifier {
                    if (!focusAssigned && index == 0) {
                        focusAssigned = true
                        return Modifier.focusRequester(firstRailFocus)
                    }
                    return Modifier
                }

                if (selectedGenre == "ALL") {
                    if (continueWatchingItems.isNotEmpty()) {
                        item(key = "rail-continue-watching") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                DtvSectionHeader(
                                    title = "CONTINUE WATCHING",
                                    trailing = "${continueWatchingItems.size} IN PROGRESS",
                                    horizontalPad = horizontalPad
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPad),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(
                                        continueWatchingItems,
                                        key = { _, pair -> "cw-${pair.first.id}" }
                                    ) { index, (movie, entry) ->
                                        DtvMoviePosterCard(
                                            movie = movie,
                                            progressFraction = entry.fraction,
                                            modifier = nextFocusMod(index),
                                            onFocused = {
                                                focusedSpotlight = MoviesSpotlightTarget.SingleMovie(movie)
                                            },
                                            onClick = { onWatchMovie(movie) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (recentlyAddedMovies.isNotEmpty()) {
                        item(key = "rail-recently-added") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                DtvSectionHeader(
                                    title = "RECENTLY ADDED",
                                    trailing = "${recentlyAddedMovies.size} TITLES",
                                    horizontalPad = horizontalPad
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPad),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(
                                        recentlyAddedMovies,
                                        key = { _, m -> "recent-${m.id}" }
                                    ) { index, movie ->
                                        val prog = vodProgress[movie.id]
                                            ?.takeIf { !it.completed && it.positionSec >= 10 }
                                        DtvMoviePosterCard(
                                            movie = movie,
                                            progressFraction = prog?.fraction,
                                            modifier = nextFocusMod(index),
                                            onFocused = {
                                                focusedSpotlight = MoviesSpotlightTarget.SingleMovie(movie)
                                            },
                                            onClick = { onWatchMovie(movie) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (catalog.series.isNotEmpty()) {
                        item(key = "rail-tv-series") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                DtvSectionHeader(
                                    title = "TV SERIES",
                                    trailing = "${catalog.series.size} SHOWS",
                                    horizontalPad = horizontalPad
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPad),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(
                                        catalog.series,
                                        key = { _, s -> "series-${s.seriesTitle}" }
                                    ) { index, group ->
                                        val latestEpProgress = remember(group, vodProgress) {
                                            group.allEpisodes
                                                .mapNotNull { vodProgress[it.id]?.takeIf { p -> !p.completed && p.positionSec >= 10 } }
                                                .maxByOrNull { it.updatedAt }
                                        }
                                        DtvSeriesPosterCard(
                                            series = group,
                                            progressFraction = latestEpProgress?.fraction,
                                            modifier = nextFocusMod(index),
                                            onFocused = {
                                                focusedSpotlight = MoviesSpotlightTarget.Series(group)
                                            },
                                            onClick = { activeSeriesTitle = group.seriesTitle }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    genreRails.forEach { (genreName, genreMovies) ->
                        item(key = "rail-genre-${genreName.lowercase(Locale.ROOT)}") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                DtvSectionHeader(
                                    title = genreName.uppercase(Locale.ROOT),
                                    trailing = "${genreMovies.size} TITLES",
                                    horizontalPad = horizontalPad
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPad),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(
                                        genreMovies,
                                        key = { _, m -> "genre-$genreName-${m.id}" }
                                    ) { index, movie ->
                                        val prog = vodProgress[movie.id]
                                            ?.takeIf { !it.completed && it.positionSec >= 10 }
                                        DtvMoviePosterCard(
                                            movie = movie,
                                            progressFraction = prog?.fraction,
                                            modifier = nextFocusMod(index),
                                            onFocused = {
                                                focusedSpotlight = MoviesSpotlightTarget.SingleMovie(movie)
                                            },
                                            onClick = { onWatchMovie(movie) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (genreRails.isEmpty() && recentlyAddedMovies.isEmpty() && catalog.series.isEmpty() && movies.isNotEmpty()) {
                        item(key = "rail-all-fallback") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                DtvSectionHeader(
                                    title = "ALL MOVIES",
                                    trailing = "${movies.size} TITLES",
                                    horizontalPad = horizontalPad
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPad),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(movies, key = { _, m -> "all-${m.id}" }) { index, movie ->
                                        val prog = vodProgress[movie.id]
                                            ?.takeIf { !it.completed && it.positionSec >= 10 }
                                        DtvMoviePosterCard(
                                            movie = movie,
                                            progressFraction = prog?.fraction,
                                            modifier = nextFocusMod(index),
                                            onFocused = {
                                                focusedSpotlight = MoviesSpotlightTarget.SingleMovie(movie)
                                            },
                                            onClick = { onWatchMovie(movie) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    if (filteredSeries.isNotEmpty()) {
                        item(key = "filtered-series-rail") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                DtvSectionHeader(
                                    title = "${selectedGenre.uppercase(Locale.ROOT)} SERIES",
                                    trailing = "${filteredSeries.size} SHOWS",
                                    horizontalPad = horizontalPad
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPad),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(
                                        filteredSeries,
                                        key = { _, s -> "fseries-${s.seriesTitle}" }
                                    ) { index, group ->
                                        DtvSeriesPosterCard(
                                            series = group,
                                            modifier = nextFocusMod(index),
                                            onFocused = {
                                                focusedSpotlight = MoviesSpotlightTarget.Series(group)
                                            },
                                            onClick = { activeSeriesTitle = group.seriesTitle }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (filteredStandalone.isNotEmpty()) {
                        item(key = "filtered-movies-rail") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                DtvSectionHeader(
                                    title = selectedGenre.uppercase(Locale.ROOT),
                                    trailing = "${filteredStandalone.size} TITLES",
                                    horizontalPad = horizontalPad
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = horizontalPad),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    itemsIndexed(
                                        filteredStandalone,
                                        key = { _, m -> "fmovie-${m.id}" }
                                    ) { index, movie ->
                                        val prog = vodProgress[movie.id]
                                            ?.takeIf { !it.completed && it.positionSec >= 10 }
                                        DtvMoviePosterCard(
                                            movie = movie,
                                            progressFraction = prog?.fraction,
                                            modifier = nextFocusMod(index),
                                            onFocused = {
                                                focusedSpotlight = MoviesSpotlightTarget.SingleMovie(movie)
                                            },
                                            onClick = { onWatchMovie(movie) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CinematicHeroSpotlight(
    target: MoviesSpotlightTarget,
    vodProgress: Map<String, GlzHubManager.VodProgressEntry>,
    horizontalPad: Dp,
    height: Dp,
    compact: Boolean,
    onWatchMovie: (Movie) -> Unit,
    onRestartMovie: (Movie) -> Unit,
    onOpenSeries: (TvSeriesGroup) -> Unit
) {
    val artUrl: String
    val eyebrow: String
    val title: String
    val description: String
    val releaseYear: Int?
    val runtimeMinutes: Int?
    val genres: List<String>
    val hasCc: Boolean
    val seriesBadge: String?
    val progressEntry: GlzHubManager.VodProgressEntry?
    val resumeEpisode: Movie?

    when (target) {
        is MoviesSpotlightTarget.SingleMovie -> {
            val m = target.movie
            artUrl = m.backdropUrl.ifBlank { m.posterUrl }
            progressEntry = vodProgress[m.id]?.takeIf { !it.completed && it.positionSec >= 10 }
            eyebrow = if (progressEntry != null) "CONTINUE WATCHING" else "FEATURED ON DEMAND"
            title = m.title
            description = m.description
            releaseYear = m.releaseYear
            runtimeMinutes = m.runtimeMinutes
            genres = m.genres
            hasCc = m.subtitles.isNotEmpty()
            seriesBadge = null
            resumeEpisode = null
        }
        is MoviesSpotlightTarget.Series -> {
            val s = target.group
            artUrl = s.backdropUrl.ifBlank { s.posterUrl }
            val latestPair = s.allEpisodes.mapNotNull { ep ->
                vodProgress[ep.id]?.takeIf { !it.completed && it.positionSec >= 10 }?.let { ep to it }
            }.maxByOrNull { it.second.updatedAt }
            resumeEpisode = latestPair?.first
            progressEntry = latestPair?.second
            eyebrow = "TV SERIES"
            title = s.seriesTitle
            description = s.description
            releaseYear = s.releaseYear
            runtimeMinutes = null
            genres = s.genres
            hasCc = s.allEpisodes.any { it.subtitles.isNotEmpty() }
            seriesBadge = formatSeriesCountBadge(s.seasonCount, s.totalEpisodes)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .background(Color(0xFF070A10))
            .clipToBounds()
    ) {
        // Full-bleed backdrop artwork
        if (artUrl.isNotBlank()) {
            AsyncImage(
                model = artUrl,
                contentDescription = title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Smooth cinematic left-to-right dark gradient scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0xFA06080B),
                            0.36f to Color(0xEB06080B),
                            0.62f to Color(0xA606080B),
                            0.84f to Color(0x3D06080B),
                            1.00f to Color(0x1F06080B)
                        )
                    )
                )
        )
        // Subtle bottom vignette blending cleanly into rails
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0x3806080B),
                            0.55f to Color.Transparent,
                            1.00f to DtvChrome.ScreenBg
                        )
                    )
                )
        )

        // Left Foreground Content
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.64f)
                .padding(horizontal = horizontalPad, vertical = if (compact) 12.dp else 16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp)) {
                Text(
                    text = eyebrow,
                    color = DtvChrome.ElectricBlueSoft,
                    fontSize = 11.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp
                )
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = if (compact) 23.sp else 28.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                // Metadata Pills Row (Year · Runtime · Series Badge · Genres · CC)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (seriesBadge != null) {
                        MovieMetaPill(
                            text = seriesBadge,
                            accent = true
                        )
                    }
                    releaseYear?.let { year ->
                        MovieMetaPill(text = year.toString())
                    }
                    runtimeMinutes?.takeIf { it > 0 }?.let { mins ->
                        MovieMetaPill(text = formatRuntimeMinutes(mins))
                    }
                    genres.take(3).forEach { genre ->
                        MovieMetaPill(text = genre)
                    }
                    if (hasCc) {
                        MovieMetaPill(text = "CC")
                    }
                }

                if (description.isNotBlank()) {
                    Text(
                        text = description,
                        color = DtvChrome.PrimaryText.copy(alpha = 0.86f),
                        fontSize = if (compact) 12.sp else 13.sp,
                        lineHeight = if (compact) 17.sp else 18.sp,
                        maxLines = if (compact) 2 else 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Action Buttons Row
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                when (target) {
                    is MoviesSpotlightTarget.SingleMovie -> {
                        val movie = target.movie
                        DtvActionButton(
                            label = if (progressEntry != null) {
                                "Resume · ${GlzHubManager.formatResumeTime(progressEntry.positionSec)}"
                            } else {
                                "Play Movie"
                            },
                            primary = true,
                            showPlayIcon = true,
                            onClick = { onWatchMovie(movie) }
                        )
                        if (progressEntry != null) {
                            DtvActionButton(
                                label = "Restart",
                                primary = false,
                                showPlayIcon = false,
                                onClick = { onRestartMovie(movie) }
                            )
                        }
                    }
                    is MoviesSpotlightTarget.Series -> {
                        val group = target.group
                        DtvActionButton(
                            label = "Browse Episodes",
                            primary = true,
                            showPlayIcon = true,
                            onClick = { onOpenSeries(group) }
                        )
                        if (resumeEpisode != null && progressEntry != null) {
                            val epMeta = resumeEpisode.resolvedSeriesMetadata()
                            val epCode = epMeta?.let {
                                "S${it.seasonNumber}E${it.episodeNumber}"
                            } ?: "Episode"
                            DtvActionButton(
                                label = "Resume $epCode · ${GlzHubManager.formatResumeTime(progressEntry.positionSec)}",
                                primary = false,
                                showPlayIcon = false,
                                onClick = { onWatchMovie(resumeEpisode) }
                            )
                        }
                    }
                }
            }
        }

        // Bottom Resume Progress Strip (when spotlighted item has resume progress)
        if (progressEntry != null && progressEntry.fraction > 0f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.White.copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressEntry.fraction.coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .background(DtvChrome.ElectricBlue)
                )
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .align(Alignment.BottomCenter)
                .background(DtvChrome.Divider.copy(alpha = 0.7f))
        )
    }
}

@Composable
private fun MovieMetaPill(
    text: String,
    accent: Boolean = false
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(
                if (accent) DtvChrome.ElectricBlue.copy(alpha = 0.22f)
                else Color(0xCC141A24)
            )
            .border(
                width = 1.dp,
                color = if (accent) DtvChrome.ElectricBlueSoft.copy(alpha = 0.65f)
                else Color.White.copy(alpha = 0.16f),
                shape = RoundedCornerShape(4.dp)
            )
            .padding(horizontal = 7.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = if (accent) DtvChrome.ElectricBlueSoft else DtvChrome.PrimaryText,
            fontSize = 11.sp,
            fontWeight = if (accent) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun DtvSeriesPosterCard(
    series: TvSeriesGroup,
    modifier: Modifier = Modifier,
    progressFraction: Float? = null,
    onFocused: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val showProgress = progressFraction != null && progressFraction > 0f
    val countBadge = remember(series.seasonCount, series.totalEpisodes) {
        formatSeriesCountBadge(series.seasonCount, series.totalEpisodes)
    }
    Box(
        modifier = modifier
            .width(136.dp)
            .height(184.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Color(0xFF13171E))
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) DtvChrome.ElectricBlue else DtvChrome.CardBorder,
                shape = RoundedCornerShape(5.dp)
            )
            .onFocusChanged {
                val focused = it.isFocused
                if (focused && !isFocused) onFocused?.invoke()
                isFocused = focused
            }
            .onKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            onClick()
                            true
                        }
                        else -> false
                    }
                } else false
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
    ) {
        val art = series.posterUrl.ifBlank { series.backdropUrl }
        if (art.isNotBlank()) {
            AsyncImage(
                model = art,
                contentDescription = series.seriesTitle,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.00f to Color(0x5506080B),
                            0.45f to Color.Transparent,
                            1.00f to Color(0xF005070A)
                        )
                    )
                )
        )
        // Top-left SERIES badge
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(DtvChrome.ElectricBlue.copy(alpha = 0.88f))
                .padding(horizontal = 5.dp, vertical = 2.dp)
        ) {
            Text(
                text = "SERIES",
                color = Color.White,
                fontSize = 9.sp,
                fontFamily = BarlowCondensedFontFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = if (showProgress) 10.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = series.seriesTitle,
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 14.sp
            )
            Text(
                text = countBadge,
                color = DtvChrome.ElectricBlueSoft,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (showProgress && progressFraction != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(Color.Black.copy(alpha = 0.65f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressFraction.coerceIn(0.03f, 1f))
                        .fillMaxHeight()
                        .background(DtvChrome.ElectricBlue)
                )
            }
        }
    }
}

@Composable
private fun SeriesDrillInView(
    series: TvSeriesGroup,
    vodProgress: Map<String, GlzHubManager.VodProgressEntry>,
    horizontalPad: Dp,
    topBar: (@Composable () -> Unit)?,
    onWatchEpisode: (Movie) -> Unit,
    onRestartEpisode: (Movie) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewport = LocalTvViewport.current
    BackHandler(onBack = onBack)

    var selectedSeasonNumber by remember(series.seriesTitle) {
        mutableStateOf(series.seasons.firstOrNull()?.seasonNumber ?: 1)
    }
    val selectedSeason = remember(series, selectedSeasonNumber) {
        series.seasons.firstOrNull { it.seasonNumber == selectedSeasonNumber }
            ?: series.seasons.firstOrNull()
    }
    val seasonLabels = remember(series.seasons) {
        series.seasons.map { s ->
            if (s.seasonNumber == 0) "Specials" else "Season ${s.seasonNumber}"
        }
    }
    val selectedSeasonLabel = if (selectedSeasonNumber == 0) "Specials" else "Season $selectedSeasonNumber"

    val resumeTarget = remember(series, vodProgress) {
        series.allEpisodes.mapNotNull { ep ->
            vodProgress[ep.id]?.takeIf { !it.completed && it.positionSec >= 10 }?.let { ep to it }
        }.maxByOrNull { it.second.updatedAt }
    }
    val firstEpisodeFocus = remember { FocusRequester() }
    LaunchedEffect(series.seriesTitle, selectedSeasonNumber) {
        delay(80L)
        runCatching { firstEpisodeFocus.requestFocus() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DtvChrome.ScreenBg)
    ) {
        topBar?.invoke()

        // Series Hero Banner
        val bannerHeight = if (viewport.isCompactHeight) 168.dp else 196.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(bannerHeight)
                .background(Color(0xFF070A10))
                .clipToBounds()
        ) {
            val backdrop = series.backdropUrl.ifBlank { series.posterUrl }
            if (backdrop.isNotBlank()) {
                AsyncImage(
                    model = backdrop,
                    contentDescription = series.seriesTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.00f to Color(0xFA06080B),
                                0.42f to Color(0xEB06080B),
                                0.72f to Color(0x9906080B),
                                1.00f to Color(0x3306080B)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.72f)
                    .padding(horizontal = horizontalPad, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SeriesBackChip(onClick = onBack)
                    MovieMetaPill(
                        text = formatSeriesCountBadge(series.seasonCount, series.totalEpisodes),
                        accent = true
                    )
                    series.releaseYear?.let { MovieMetaPill(text = it.toString()) }
                    series.genres.take(2).forEach { MovieMetaPill(text = it) }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = series.seriesTitle,
                        color = Color.White,
                        fontSize = if (viewport.isCompactHeight) 22.sp else 26.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (series.description.isNotBlank()) {
                        Text(
                            text = series.description,
                            color = DtvChrome.PrimaryText.copy(alpha = 0.84f),
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val primaryEp = resumeTarget?.first ?: series.allEpisodes.firstOrNull()
                    if (primaryEp != null) {
                        val primaryMeta = primaryEp.resolvedSeriesMetadata()
                        val code = primaryMeta?.let { "S${it.seasonNumber}E${it.episodeNumber}" } ?: "Ep 1"
                        val label = if (resumeTarget != null) {
                            "Resume $code · ${GlzHubManager.formatResumeTime(resumeTarget.second.positionSec)}"
                        } else {
                            "Play $code"
                        }
                        DtvActionButton(
                            label = label,
                            primary = true,
                            showPlayIcon = true,
                            onClick = { onWatchEpisode(primaryEp) }
                        )
                        if (resumeTarget != null) {
                            DtvActionButton(
                                label = "Restart $code",
                                primary = false,
                                showPlayIcon = false,
                                onClick = { onRestartEpisode(primaryEp) }
                            )
                        }
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .align(Alignment.BottomCenter)
                    .background(DtvChrome.Divider)
            )
        }

        // Season Selector Tabs
        if (seasonLabels.isNotEmpty()) {
            DtvSegmentedStripBar(
                items = seasonLabels,
                selectedItem = selectedSeasonLabel,
                onSelect = { label ->
                    val targetSeason = series.seasons.firstOrNull { s ->
                        val sLabel = if (s.seasonNumber == 0) "Specials" else "Season ${s.seasonNumber}"
                        sLabel.equals(label, ignoreCase = true)
                    }
                    if (targetSeason != null) {
                        selectedSeasonNumber = targetSeason.seasonNumber
                    }
                }
            )
        }

        // Episodes List
        val episodes = selectedSeason?.episodes.orEmpty()
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = horizontalPad, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(episodes, key = { _, ep -> "ep-${ep.id}" }) { index, episode ->
                val epProgress = vodProgress[episode.id]?.takeIf { !it.completed && it.positionSec >= 10 }
                SeriesEpisodeCard(
                    episode = episode,
                    fallbackArtwork = series.backdropUrl.ifBlank { series.posterUrl },
                    progressEntry = epProgress,
                    modifier = if (index == 0) Modifier.focusRequester(firstEpisodeFocus) else Modifier,
                    onWatch = { onWatchEpisode(episode) },
                    onRestart = if (epProgress != null) {
                        { onRestartEpisode(episode) }
                    } else null
                )
            }
        }
    }
}

@Composable
private fun SeriesBackChip(onClick: () -> Unit) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(if (isFocused) DtvChrome.ElectricBlue else Color(0xCC161C26))
            .border(
                width = 1.dp,
                color = if (isFocused) Color.White else DtvChrome.Divider,
                shape = RoundedCornerShape(4.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            onClick()
                            return@onKeyEvent true
                        }
                    }
                }
                false
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
            contentDescription = "Back to Movies",
            tint = Color.White,
            modifier = Modifier.size(14.dp)
        )
        Text(
            text = "Movies",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun SeriesEpisodeCard(
    episode: Movie,
    fallbackArtwork: String,
    progressEntry: GlzHubManager.VodProgressEntry?,
    modifier: Modifier = Modifier,
    onWatch: () -> Unit,
    onRestart: (() -> Unit)? = null
) {
    var isFocused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val meta = remember(episode) { episode.resolvedSeriesMetadata() }
    val epCode = meta?.let {
        String.format(Locale.US, "S%02dE%02d", it.seasonNumber, it.episodeNumber)
    } ?: "EP"
    val epNumberLabel = meta?.let { "Episode ${it.episodeNumber}" } ?: "Episode"
    val epDisplayTitle = remember(episode) { episode.displayEpisodeTitle() }
    val thumbUrl = episode.backdropUrl.ifBlank { episode.posterUrl }.ifBlank { fallbackArtwork }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(if (isFocused) Color(0xFF141E2E) else Color(0xFF0E121A))
            .border(
                width = if (isFocused) 2.dp else 1.dp,
                color = if (isFocused) DtvChrome.ElectricBlue else DtvChrome.CardBorder,
                shape = RoundedCornerShape(6.dp)
            )
            .onFocusChanged { isFocused = it.isFocused }
            .onKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            onWatch()
                            return@onKeyEvent true
                        }
                    }
                }
                false
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onWatch)
            .padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // 16:9 Episode Thumbnail with Code Badge + Resume Progress Bar
        Box(
            modifier = Modifier
                .width(164.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF171C24))
        ) {
            if (thumbUrl.isNotBlank()) {
                AsyncImage(
                    model = thumbUrl,
                    contentDescription = epDisplayTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = if (isFocused) 0.18f else 0.34f))
            )
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = null,
                tint = Color.White.copy(alpha = if (isFocused) 0.98f else 0.78f),
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(30.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(0xCC06080B))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = epCode,
                    color = DtvChrome.ElectricBlueSoft,
                    fontSize = 10.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold
                )
            }
            if (progressEntry != null && progressEntry.fraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(Color.Black.copy(alpha = 0.72f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressEntry.fraction.coerceIn(0.03f, 1f))
                            .fillMaxHeight()
                            .background(DtvChrome.ElectricBlue)
                    )
                }
            }
        }

        // Episode Metadata
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = epNumberLabel.uppercase(Locale.ROOT),
                    color = DtvChrome.ElectricBlueSoft,
                    fontSize = 11.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp
                )
                episode.runtimeMinutes?.takeIf { it > 0 }?.let { mins ->
                    MovieMetaPill(text = formatRuntimeMinutes(mins))
                }
                if (progressEntry != null) {
                    MovieMetaPill(
                        text = "Resume · ${GlzHubManager.formatResumeTime(progressEntry.positionSec)}",
                        accent = true
                    )
                }
            }
            Text(
                text = epDisplayTitle,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (episode.description.isNotBlank()) {
                Text(
                    text = episode.description,
                    color = DtvChrome.SecondaryText,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (onRestart != null) {
            var restartFocused by remember { mutableStateOf(false) }
            val restartInteraction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (restartFocused) DtvChrome.ElectricBlue else Color(0xFF171C26))
                    .border(
                        width = 1.dp,
                        color = if (restartFocused) Color.White else DtvChrome.Divider,
                        shape = RoundedCornerShape(4.dp)
                    )
                    .onFocusChanged { restartFocused = it.isFocused }
                    .onKeyEvent { keyEvent ->
                        if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                            when (keyEvent.nativeKeyEvent.keyCode) {
                                KeyEvent.KEYCODE_DPAD_CENTER,
                                KeyEvent.KEYCODE_ENTER,
                                KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                                    onRestart()
                                    return@onKeyEvent true
                                }
                            }
                        }
                        false
                    }
                    .clickable(interactionSource = restartInteraction, indication = null, onClick = onRestart)
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Replay,
                    contentDescription = "Restart episode",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = "Restart",
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

private fun formatRuntimeMinutes(minutes: Int): String {
    val hours = minutes / 60
    val mins = minutes % 60
    return when {
        hours > 0 && mins > 0 -> "${hours}h ${mins}m"
        hours > 0 -> "${hours}h"
        else -> "${mins}m"
    }
}

private fun formatSeriesCountBadge(seasons: Int, episodes: Int): String {
    val sLabel = if (seasons == 1) "1 Season" else "$seasons Seasons"
    val eLabel = if (episodes == 1) "1 Episode" else "$episodes Episodes"
    return "$sLabel · $eLabel"
}
