package com.glztv.app.ui.screens

import com.glztv.app.ui.theme.sentenceCase
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.GlzModule
import com.glztv.app.ui.theme.GlzModuleTheme
import com.glztv.app.ui.theme.GlzModuleThemes
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.components.LookChip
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
import com.glztv.app.ui.theme.DtvOnVideo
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
    val place = remember { MoviePlace() }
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

    // Settings → Advanced theme. The episodes of a series look the same in all of them.
    val theme = GlzModuleThemes[GlzModule.Movies]
    if (theme != GlzModuleTheme.Standard && movies.isNotEmpty()) {
        ThemedMovies(
            theme, remember(movies, catalog, vodProgress) { movieShelves(movies, catalog, vodProgress) }, place,
            MovieActions(onWatchMovie, onRestartMovie ?: onWatchMovie) { activeSeriesTitle = it.seriesTitle }, topBar, modifier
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
                        text = "No movies yet",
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
            val heroHeight = if (viewport.isCompactHeight) 204.dp else 236.dp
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
            .background(DtvChrome.ScreenBg)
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
                            0.00f to DtvChrome.ScreenBg.copy(alpha = 0.98f),
                            0.36f to DtvChrome.ScreenBg.copy(alpha = 0.92f),
                            0.62f to DtvChrome.ScreenBg.copy(alpha = 0.65f),
                            0.84f to DtvChrome.ScreenBg.copy(alpha = 0.24f),
                            1.00f to DtvChrome.ScreenBg.copy(alpha = 0.12f)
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
                            0.00f to DtvChrome.ScreenBg.copy(alpha = 0.22f),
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
                    text = eyebrow.sentenceCase(),
                    color = DtvChrome.ElectricBlueSoft,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = title,
                    color = DtvChrome.PrimaryText,
                    fontSize = if (compact) 30.sp else 34.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                MovieFacts(
                    listOfNotNull(
                        seriesBadge, releaseYear?.toString(), runtimeMinutes?.takeIf { it > 0 }?.let(::formatRuntimeMinutes),
                        *genres.take(3).toTypedArray(), "CC".takeIf { hasCc }
                    )
                )

                if (description.isNotBlank()) {
                    Text(
                        text = description,
                        color = DtvChrome.PrimaryText.copy(alpha = 0.86f),
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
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
                                "Resume at ${GlzHubManager.formatResumeTime(progressEntry.positionSec)}"
                            } else {
                                "Play"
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
                            label = "See episodes",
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
                                label = "Resume $epCode at ${GlzHubManager.formatResumeTime(progressEntry.positionSec)}",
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
                    .background(DtvChrome.PrimaryText.copy(alpha = 0.12f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progressEntry.fraction.coerceIn(0.02f, 1f))
                        .fillMaxHeight()
                        .background(DtvChrome.ElectricBlue)
                )
            }
        }

    }
}

/** Year, runtime, genres… as one plain line. */
@Composable
private fun MovieFacts(facts: List<String>, modifier: Modifier = Modifier) {
    if (facts.isEmpty()) return
    Text(
        facts.joinToString(", "), color = DtvChrome.SecondaryText, fontSize = 15.sp, fontWeight = FontWeight.Medium,
        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier
    )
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
    val showProgress = progressFraction != null && progressFraction > 0f
    val radius = GlzLooks.palette.radius
    Box(
        modifier = modifier
            .width(136.dp)
            .height(184.dp)
            .focusRing(isFocused, radius)
            .clip(RoundedCornerShape(radius))
            .background(DtvChrome.CellFill)
            .tvPressable({ focused ->
                if (focused && !isFocused) onFocused?.invoke()
                isFocused = focused
            }, onClick)
    ) {
        val art = series.posterUrl.ifBlank { series.backdropUrl }
        if (art.isNotBlank()) {
            AsyncImage(art, series.seriesTitle, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to DtvOnVideo.ScreenBg.copy(alpha = 0.95f))))
        Column(
            Modifier.align(Alignment.BottomStart).padding(horizontal = 10.dp, vertical = if (showProgress) 13.dp else 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                series.seriesTitle, color = Color.White, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text(
                "Series, ${series.totalEpisodes} episode${if (series.totalEpisodes == 1) "" else "s"}",
                color = DtvOnVideo.SecondaryText, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        if (showProgress && progressFraction != null) {
            LookProgress(progressFraction.coerceIn(0.03f, 1f), Modifier.align(Alignment.BottomCenter).fillMaxWidth())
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
        val bannerHeight = if (viewport.isCompactHeight) 196.dp else 212.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(bannerHeight)
                .background(DtvChrome.ScreenBg)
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
                                0.00f to DtvChrome.ScreenBg.copy(alpha = 0.98f),
                                0.42f to DtvChrome.ScreenBg.copy(alpha = 0.92f),
                                0.72f to DtvChrome.ScreenBg.copy(alpha = 0.60f),
                                1.00f to DtvChrome.ScreenBg.copy(alpha = 0.20f)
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
                    MovieFacts(
                        listOfNotNull(
                            formatSeriesCountBadge(series.seasonCount, series.totalEpisodes), series.releaseYear?.toString(),
                            *series.genres.take(2).toTypedArray()
                        )
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = series.seriesTitle,
                        color = DtvChrome.PrimaryText,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (series.description.isNotBlank()) {
                        Text(
                            text = series.description,
                            color = DtvChrome.PrimaryText.copy(alpha = 0.84f),
                            fontSize = 14.sp,
                            lineHeight = 19.sp,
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
                            "Resume $code at ${GlzHubManager.formatResumeTime(resumeTarget.second.positionSec)}"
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
private fun SeriesBackChip(onClick: () -> Unit) =
    LookChip("Movies", onClick, icon = Icons.AutoMirrored.Filled.ArrowBack, height = 34.dp, fontSize = 14.sp, contentDescription = "Back to Movies")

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
    val meta = remember(episode) { episode.resolvedSeriesMetadata() }
    val epNumberLabel = meta?.let { "Episode ${it.episodeNumber}" } ?: "Episode"
    val epDisplayTitle = remember(episode) { episode.displayEpisodeTitle() }
    val thumbUrl = episode.backdropUrl.ifBlank { episode.posterUrl }.ifBlank { fallbackArtwork }

    val radius = GlzLooks.palette.cardRadius
    Row(
        modifier = modifier
            .fillMaxWidth()
            .focusRing(isFocused, radius)
            .clip(RoundedCornerShape(radius))
            .background(if (isFocused) DtvChrome.FocusFill else DtvChrome.CardFill)
            .tvPressable({ isFocused = it }, onWatch)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(164.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(GlzLooks.palette.radius)).background(DtvChrome.CellFill)) {
            if (thumbUrl.isNotBlank()) {
                AsyncImage(thumbUrl, epDisplayTitle, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                Icon(Icons.Default.PlayArrow, null, tint = DtvChrome.SecondaryText, modifier = Modifier.align(Alignment.Center).size(34.dp))
            }
            if (progressEntry != null && progressEntry.fraction > 0f) {
                LookProgress(progressEntry.fraction.coerceIn(0.03f, 1f), Modifier.align(Alignment.BottomCenter).fillMaxWidth())
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            MovieFacts(
                listOfNotNull(
                    epNumberLabel, episode.runtimeMinutes?.takeIf { it > 0 }?.let(::formatRuntimeMinutes),
                    progressEntry?.let { "resume at ${GlzHubManager.formatResumeTime(it.positionSec)}" }
                )
            )
            Text(
                epDisplayTitle, color = DtvChrome.PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            if (episode.description.isNotBlank()) {
                Text(
                    episode.description, color = DtvChrome.SecondaryText, fontSize = 14.sp, lineHeight = 18.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onRestart != null) LookChip("Restart", onRestart, icon = Icons.Default.Replay, height = 38.dp, fontSize = 14.sp)
    }
}

internal fun formatRuntimeMinutes(minutes: Int): String {
    val hours = minutes / 60
    val mins = minutes % 60
    return when {
        hours > 0 && mins > 0 -> "${hours}h ${mins}m"
        hours > 0 -> "${hours}h"
        else -> "${mins}m"
    }
}

internal fun formatSeriesCountBadge(seasons: Int, episodes: Int): String {
    val sLabel = if (seasons == 1) "1 season" else "$seasons seasons"
    val eLabel = if (episodes == 1) "1 episode" else "$episodes episodes"
    return "$sLabel, $eLabel"
}
