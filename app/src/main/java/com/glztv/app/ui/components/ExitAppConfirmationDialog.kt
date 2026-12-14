package com.glztv.app.ui.components

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Radio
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.glztv.app.player.HomeBackExitAction
import com.glztv.app.ui.theme.DtvChrome

/**
 * DirecTV HD / Glass exit confirmation dialog displayed when pressing Back from the Home tab
 * while Live TV video or Radio is actively playing.
 */
@Composable
fun ExitAppConfirmationDialog(
    action: HomeBackExitAction,
    activeMediaLabel: String? = null,
    isMobile: Boolean = false,
    onDismiss: () -> Unit,
    onKeepRadio: () -> Unit,
    onCloseApp: () -> Unit
) {
    val isRadioMode = action == HomeBackExitAction.ConfirmKeepRadioOrClose
    val primaryFocusRequester = remember { FocusRequester() }
    LaunchedEffect(action) {
        runCatching { primaryFocusRequester.requestFocus() }
    }
    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(20f)
            .background(Color(0xC804060A))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.Center
    ) {
        val cardShape = RoundedCornerShape(16.dp)
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 300.dp, max = if (isMobile) 420.dp else 520.dp)
                .clip(cardShape)
                .background(Color(0xFF101520))
                .border(1.25.dp, DtvChrome.ElectricBlueSoft.copy(alpha = 0.45f), cardShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(DtvChrome.ElectricBlue.copy(alpha = 0.18f))
                        .border(1.dp, DtvChrome.ElectricBlueSoft.copy(alpha = 0.55f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isRadioMode) Icons.Default.Radio else Icons.Default.LiveTv,
                        contentDescription = null,
                        tint = DtvChrome.ElectricBlueSoft,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = if (isRadioMode) "Radio Is Playing" else "Close GLZ TV?",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!activeMediaLabel.isNullOrBlank()) {
                        Text(
                            text = activeMediaLabel,
                            color = DtvChrome.ElectricBlueSoft,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Text(
                text = if (isRadioMode) {
                    "Would you like to keep radio playing in the background or stop radio and close GLZ TV?"
                } else {
                    "Live video is currently playing. Stop playback and close GLZ TV?"
                },
                color = DtvChrome.PrimaryText.copy(alpha = 0.88f),
                fontSize = 14.sp,
                lineHeight = 20.sp
            )

            if (isMobile) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isRadioMode) {
                        ExitDialogButton(
                            label = "Keep Radio Playing",
                            variant = ExitButtonVariant.Primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(primaryFocusRequester),
                            onClick = onKeepRadio
                        )
                        ExitDialogButton(
                            label = "Close App",
                            variant = ExitButtonVariant.Danger,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onCloseApp
                        )
                        ExitDialogButton(
                            label = "Cancel",
                            variant = ExitButtonVariant.Secondary,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onDismiss
                        )
                    } else {
                        ExitDialogButton(
                            label = "Close App",
                            variant = ExitButtonVariant.Danger,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(primaryFocusRequester),
                            onClick = onCloseApp
                        )
                        ExitDialogButton(
                            label = "Keep Watching",
                            variant = ExitButtonVariant.Secondary,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = onDismiss
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isRadioMode) {
                        ExitDialogButton(
                            label = "Keep Radio",
                            variant = ExitButtonVariant.Primary,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(primaryFocusRequester),
                            onClick = onKeepRadio
                        )
                        ExitDialogButton(
                            label = "Close App",
                            variant = ExitButtonVariant.Danger,
                            modifier = Modifier.weight(1f),
                            onClick = onCloseApp
                        )
                        ExitDialogButton(
                            label = "Cancel",
                            variant = ExitButtonVariant.Secondary,
                            modifier = Modifier.weight(0.85f),
                            onClick = onDismiss
                        )
                    } else {
                        ExitDialogButton(
                            label = "Keep Watching",
                            variant = ExitButtonVariant.Primary,
                            modifier = Modifier
                                .weight(1f)
                                .focusRequester(primaryFocusRequester),
                            onClick = onDismiss
                        )
                        ExitDialogButton(
                            label = "Close App",
                            variant = ExitButtonVariant.Danger,
                            modifier = Modifier.weight(1f),
                            onClick = onCloseApp
                        )
                    }
                }
            }
        }
    }
}

private enum class ExitButtonVariant { Primary, Danger, Secondary }

@Composable
private fun ExitDialogButton(
    label: String,
    variant: ExitButtonVariant,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val bg = when (variant) {
        ExitButtonVariant.Primary -> if (focused) DtvChrome.ElectricBlue else DtvChrome.ElectricBlue.copy(alpha = 0.80f)
        ExitButtonVariant.Danger -> if (focused) Color(0xFFEF4444) else Color(0xFF991B1B)
        ExitButtonVariant.Secondary -> if (focused) Color(0xFF283244) else Color(0xFF1A212E)
    }
    val borderColor = when {
        focused -> Color.White
        variant == ExitButtonVariant.Danger -> Color(0xFFF87171).copy(alpha = 0.45f)
        variant == ExitButtonVariant.Primary -> DtvChrome.ElectricBlueSoft.copy(alpha = 0.65f)
        else -> Color.White.copy(alpha = 0.16f)
    }
    Box(
        modifier = modifier
            .clip(shape)
            .background(bg)
            .border(width = if (focused) 2.dp else 1.dp, color = borderColor, shape = shape)
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (event.nativeKeyEvent.keyCode) {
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
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
