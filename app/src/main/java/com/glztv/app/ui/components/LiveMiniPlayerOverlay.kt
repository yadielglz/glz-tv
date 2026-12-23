@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.glztv.app.ui.components

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvOnVideo

@Composable
internal fun LiveMiniPlayerOverlay(
    channel: Channel,
    muted: Boolean,
    expandFocusRequester: FocusRequester,
    onFocusChanged: (Boolean) -> Unit,
    onExpand: () -> Unit,
    onToggleMute: () -> Unit,
    onClose: () -> Unit
) {
    val muteFocusRequester = remember { FocusRequester() }
    val closeFocusRequester = remember { FocusRequester() }
    var expandFocused by remember { mutableStateOf(false) }
    var muteFocused by remember { mutableStateOf(false) }
    var closeFocused by remember { mutableStateOf(false) }
    val anyFocused = expandFocused || muteFocused || closeFocused
    LaunchedEffect(anyFocused) { onFocusChanged(anyFocused) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(onExpand) {
                detectTapGestures(onTap = { onExpand() })
            }
    ) {
        // Subtle top gradient + LIVE badge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(DtvOnVideo.ScreenBg.copy(alpha = 0.72f), Color.Transparent)
                    )
                )
        )
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(DtvOnVideo.CardFill.copy(alpha = 0.85f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(DtvOnVideo.LiveRed)
                )
                Text(
                    text = "Live",
                    color = DtvOnVideo.PrimaryText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (channel.number.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(DtvOnVideo.CardFill.copy(alpha = 0.80f))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = channel.number,
                        color = DtvOnVideo.ElectricBlueSoft,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Bottom overlay bar: Channel title + clear Expand / Mute / Close controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, DtvOnVideo.ScreenBg.copy(alpha = 0.93f))
                    )
                )
                .padding(start = 8.dp, end = 6.dp, top = 14.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = channel.name,
                    color = DtvOnVideo.PrimaryText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        expandFocused -> "Full screen"
                        muteFocused -> if (muted) "Turn sound on" else "Mute"
                        closeFocused -> "Stop"
                        muted -> "Muted"
                        else -> "Menu for controls"
                    },
                    color = if (anyFocused) DtvOnVideo.PrimaryText.copy(alpha = 0.92f) else DtvOnVideo.ElectricBlueSoft.copy(alpha = 0.90f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            PipActionIconButton(
                icon = Icons.Default.Fullscreen,
                contentDescription = "Expand to fullscreen",
                focused = expandFocused,
                modifier = Modifier
                    .focusRequester(expandFocusRequester)
                    .focusProperties {
                        right = muteFocusRequester
                        // Contained: focus leaves the PiP only via Up/Back
                        // (root key handler), never by geometric escape.
                        left = FocusRequester.Cancel
                        up = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                    },
                onFocusChanged = { expandFocused = it },
                onClick = onExpand
            )
            PipActionIconButton(
                icon = if (muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                contentDescription = if (muted) "Unmute" else "Mute",
                focused = muteFocused,
                active = muted,
                modifier = Modifier
                    .focusRequester(muteFocusRequester)
                    .focusProperties {
                        left = expandFocusRequester
                        right = closeFocusRequester
                        up = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                    },
                onFocusChanged = { muteFocused = it },
                onClick = onToggleMute
            )
            PipActionIconButton(
                icon = Icons.Default.Close,
                contentDescription = "Close live mini-player",
                focused = closeFocused,
                modifier = Modifier
                    .focusRequester(closeFocusRequester)
                    .focusProperties {
                        left = muteFocusRequester
                        right = FocusRequester.Cancel
                        up = FocusRequester.Cancel
                        down = FocusRequester.Cancel
                    },
                onFocusChanged = { closeFocused = it },
                onClick = onClose
            )
        }
    }
}

@Composable
private fun PipActionIconButton(
    icon: ImageVector,
    contentDescription: String,
    focused: Boolean,
    active: Boolean = false,
    modifier: Modifier = Modifier,
    onFocusChanged: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(
                when {
                    focused -> DtvOnVideo.ElectricBlue
                    active -> DtvOnVideo.FocusFill.copy(alpha = 0.80f)
                    else -> DtvOnVideo.CellFill.copy(alpha = 0.80f)
                }
            )
            .border(
                width = 1.dp,
                color = if (focused) DtvOnVideo.ElectricBlue else Color.Transparent,
                shape = CircleShape
            )
            .onFocusChanged { onFocusChanged(it.isFocused) }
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
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = DtvOnVideo.PrimaryText,
            modifier = Modifier.size(16.dp)
        )
    }
}
