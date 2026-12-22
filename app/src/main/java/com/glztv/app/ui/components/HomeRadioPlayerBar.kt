package com.glztv.app.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glztv.app.RadioStation
import com.glztv.app.player.RadioPlaybackState
import com.glztv.app.ui.screens.AudioSpectrumVisualizer
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.LocalTvViewport

/**
 * What the radio is playing, along the bottom of Home.
 */
@Composable
fun HomeRadioPlayerBar(
    station: RadioStation?,
    isPlaying: Boolean,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    playbackState: RadioPlaybackState? = null,
    focusRequester: FocusRequester? = null,
    onFocusUp: (() -> Unit)? = null,
    onFocusDown: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    if (station == null) return

    val viewport = LocalTvViewport.current
    val horizontalPad = viewport.safeHorizontal.coerceAtLeast(24.dp)
    val isBuffering = playbackState?.isBuffering == true
    val icyLine = listOfNotNull(
        playbackState?.icyArtist?.takeIf { it.isNotBlank() },
        playbackState?.icyTitle?.takeIf { it.isNotBlank() }
    ).joinToString(" — ").takeIf { it.isNotBlank() }

    Row(
        modifier.fillMaxWidth().height(56.dp).background(DtvChrome.CardFill).padding(horizontal = horizontalPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        com.glztv.app.ui.screens.RadioArt(station.logoUrl, station.name, 38.dp)
        Column(Modifier.weight(1f)) {
            Text(
                station.name, color = DtvChrome.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            Text(
                when {
                    isBuffering -> "Connecting"
                    !isPlaying -> "Paused"
                    else -> icyLine ?: station.genre.ifBlank { "GLZ Radio" }
                },
                color = DtvChrome.SecondaryText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        AnimatedEqualizerBars(active = isPlaying, color = DtvChrome.ElectricBlueSoft, height = 16.dp)
        DtvRadioBarControl(
            icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
            label = if (isPlaying) "Pause" else "Play",
            modifier = if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier,
            onFocusUp = onFocusUp,
            onFocusDown = onFocusDown,
            onClick = onTogglePlayPause
        )
        DtvRadioBarControl(icon = Icons.Default.Stop, label = "Stop", onFocusUp = onFocusUp, onFocusDown = onFocusDown, onClick = onStop)
    }
}

@Composable
private fun DtvRadioBarControl(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onFocusUp: (() -> Unit)? = null,
    onFocusDown: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    LookChip(
        label = label, onClick = onClick, icon = icon, height = 36.dp, fontSize = 14.sp,
        modifier = modifier.onKeyEvent { keyEvent ->
            if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                when (keyEvent.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> { onFocusUp?.invoke(); onFocusUp != null }
                    KeyEvent.KEYCODE_DPAD_DOWN -> { onFocusDown?.invoke(); onFocusDown != null }
                    else -> false
                }
            } else false
        }
    )
}
