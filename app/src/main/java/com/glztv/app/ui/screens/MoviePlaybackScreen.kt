@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.glztv.app.ui.screens

import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import com.glztv.app.ui.components.tvPressable
import android.content.SharedPreferences
import android.net.Uri
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ClosedCaption
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Movie
import com.glztv.app.SubtitleTrack
import com.glztv.app.data.OpenSubtitlesRepository
import com.glztv.app.player.VideoPlayer
import com.glztv.app.ui.components.MovieSubtitleDialog
import com.glztv.app.ui.theme.DtvOnVideo
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.googleTvFocusable
import kotlinx.coroutines.delay

@Composable
internal fun MoviePlaybackScreen(
    movie: Movie,
    captionsEnabled: Boolean,
    captionLanguage: String,
    prefs: SharedPreferences,
    openSubtitlesRepository: OpenSubtitlesRepository,
    initialResumePositionSec: Int = 0,
    onVodProgressUpdate: ((movieId: String, positionSec: Int, durationSec: Int, title: String, posterUrl: String) -> Unit)? = null,
    onCaptionsChanged: (Boolean, String) -> Unit = { _, _ -> },
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var localCaptionsEnabled by remember { mutableStateOf(captionsEnabled) }
    var currentCaptionLanguage by remember { mutableStateOf(captionLanguage.ifBlank { "es" }) }
    var activeSubtitles by remember(movie.id) { mutableStateOf(movie.subtitles) }
    var subtitleStatus by remember { mutableStateOf<String?>(null) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var autoSearched by remember(movie.id) { mutableStateOf(false) }
    var showOsd by remember(movie.id) { mutableStateOf(true) }
    var osdInteractionTick by remember(movie.id) { mutableStateOf(0) }

    // Auto-hide movie OSD after 4.5s of inactivity during playback
    LaunchedEffect(showOsd, osdInteractionTick, showSubtitleDialog) {
        if (showOsd && !showSubtitleDialog) {
            delay(4500L)
            showOsd = false
        }
    }

    // Load cached subtitles on mount
    LaunchedEffect(movie.id) {
        val cached = openSubtitlesRepository.getAllCachedSubtitles(context, movie.id)
        if (cached.isNotEmpty()) {
            activeSubtitles = (movie.subtitles + cached).distinctBy { "${it.language}_${it.uri}" }
        }
    }

    // Auto-search OpenSubtitles if captions enabled and not already cached for current language
    LaunchedEffect(movie.id, localCaptionsEnabled, currentCaptionLanguage) {
        if (!localCaptionsEnabled || autoSearched) return@LaunchedEffect
        val hasSubForLang = activeSubtitles.any { it.language.equals(currentCaptionLanguage, ignoreCase = true) }
        if (!hasSubForLang) {
            autoSearched = true
            subtitleStatus = "Searching subtitles (${currentCaptionLanguage.uppercase()})…"
            val results = openSubtitlesRepository.search(movie.title, movie.releaseYear, currentCaptionLanguage)
            if (results.isNotEmpty()) {
                val best = results.first()
                subtitleStatus = "Downloading subtitles…"
                val downloaded = openSubtitlesRepository.downloadSubtitle(context, movie.id, best)
                if (downloaded != null) {
                    val track = SubtitleTrack(
                        id = "os_${best.fileId}",
                        language = best.language.lowercase(),
                        label = best.label,
                        uri = Uri.fromFile(downloaded).toString()
                    )
                    activeSubtitles = (activeSubtitles + track).distinctBy { "${it.language}_${it.uri}" }
                    subtitleStatus = "Subtitles applied (${best.language.uppercase()})"
                    delay(3000)
                    subtitleStatus = null
                } else {
                    subtitleStatus = "Could not download subtitles"
                    delay(3000)
                    subtitleStatus = null
                }
            } else {
                subtitleStatus = "No subtitles found on OpenSubtitles"
                delay(3000)
                subtitleStatus = null
            }
        }
    }

    BackHandler(onBack = {
        when {
            showSubtitleDialog -> showSubtitleDialog = false
            showOsd -> showOsd = false
            else -> onExit()
        }
    })

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onPreviewKeyEvent { keyEvent ->
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_UP,
                        KeyEvent.KEYCODE_DPAD_DOWN,
                        KeyEvent.KEYCODE_DPAD_LEFT,
                        KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_MENU,
                        KeyEvent.KEYCODE_INFO,
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        KeyEvent.KEYCODE_MEDIA_PLAY,
                        KeyEvent.KEYCODE_MEDIA_PAUSE,
                        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
                        KeyEvent.KEYCODE_MEDIA_REWIND -> {
                            showOsd = true
                            osdInteractionTick++
                        }
                    }
                }
                false
            }
    ) {
        VideoPlayer(
            channel = movie.asChannel(),
            captionsEnabled = localCaptionsEnabled,
            captionLanguage = currentCaptionLanguage,
            extraSubtitles = activeSubtitles,
            showControls = true,
            initialResumePositionSec = initialResumePositionSec,
            onVodProgressUpdate = onVodProgressUpdate,
            modifier = Modifier.fillMaxSize()
        )
        AnimatedVisibility(
            visible = showOsd,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .82f), Color.Transparent)))
                    .padding(28.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(movie.title, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                    val details = listOfNotNull(
                        movie.releaseYear?.toString(),
                        movie.runtimeMinutes?.let { "$it min" },
                        movie.genres.takeIf { it.isNotEmpty() }?.joinToString(", ")
                    ).joinToString(", ")
                    if (details.isNotBlank()) {
                        Text(details, color = Color.White.copy(alpha = .8f), fontSize = 16.sp)
                    }
                }

                // Quick Actions: CC Toggle & Subtitles Menu
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MovieActionButton(
                        text = if (localCaptionsEnabled) "Captions on" else "Captions off",
                        icon = Icons.Default.ClosedCaption,
                        selected = localCaptionsEnabled,
                        onClick = {
                            osdInteractionTick++
                            val newEnabled = !localCaptionsEnabled
                            localCaptionsEnabled = newEnabled
                            onCaptionsChanged(newEnabled, currentCaptionLanguage)
                        }
                    )
                    MovieActionButton(
                        text = "Subtitles",
                        icon = Icons.Default.Search,
                        onClick = {
                            osdInteractionTick++
                            showSubtitleDialog = true
                        }
                    )
                }
            }
        }

        if (subtitleStatus != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = DtvOnVideo.osdPanel,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 36.dp)
            ) {
                Text(
                    text = subtitleStatus!!,
                    color = DtvOnVideo.ElectricBlueSoft,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }

        if (showSubtitleDialog) {
            MovieSubtitleDialog(
                movie = movie,
                captionsEnabled = localCaptionsEnabled,
                captionLanguage = currentCaptionLanguage,
                activeSubtitles = activeSubtitles,
                openSubtitlesRepository = openSubtitlesRepository,
                onToggleCaptions = { enabled ->
                    localCaptionsEnabled = enabled
                    onCaptionsChanged(enabled, currentCaptionLanguage)
                },
                onSelectLanguage = { lang ->
                    currentCaptionLanguage = lang
                    onCaptionsChanged(localCaptionsEnabled, lang)
                },
                onApplySubtitleTrack = { track ->
                    localCaptionsEnabled = true
                    currentCaptionLanguage = track.language
                    activeSubtitles = (activeSubtitles + track).distinctBy { "${it.language}_${it.uri}" }
                    onCaptionsChanged(true, track.language)
                },
                onDismiss = { showSubtitleDialog = false }
            )
        }
    }
}

@Composable
private fun MovieActionButton(text: String, icon: ImageVector, selected: Boolean = false, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val content = if (focused) DtvOnVideo.OnAccent else Color.White
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    focused -> DtvOnVideo.ElectricBlue
                    selected -> DtvOnVideo.FocusFill
                    else -> DtvOnVideo.CardFill
                }
            )
            .tvPressable(onFocus = { focused = it }, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
        Text(text, color = content, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}
