package com.glztv.app.ui.components

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.glztv.app.player.HomeBackExitAction
import com.glztv.app.ui.theme.DtvChrome

/**
 * DirecTV-style exit confirmation banner shown when pressing Back from the Home tab
 * while Live TV video or Radio is actively playing.
 *
 * A bottom banner with a selector instead of a centered modal: playback stays
 * visible above a soft bottom scrim, the safe option holds default focus, and
 * D-pad focus is contained inside the selector until the user chooses or backs out.
 * Dismissing hands focus back to [restoreFocusRequester] when one is supplied.
 */
@Composable
fun ExitAppConfirmationDialog(
    action: HomeBackExitAction,
    activeMediaLabel: String? = null,
    isMobile: Boolean = false,
    restoreFocusRequester: FocusRequester? = null,
    onDismiss: () -> Unit,
    onKeepRadio: () -> Unit,
    onCloseApp: () -> Unit
) {
    val isRadioMode = action == HomeBackExitAction.ConfirmKeepRadioOrClose

    fun dismiss() {
        // Hand focus back before leaving composition so it is never dropped.
        restoreFocusRequester?.let { runCatching { it.requestFocus() } }
        onDismiss()
    }

    val options = if (isRadioMode) {
        listOf(
            ExitOption(
                label = if (isMobile) "Keep Radio Playing" else "Keep Radio",
                variant = ExitButtonVariant.Primary,
                onSelect = onKeepRadio
            ),
            ExitOption("Close App", ExitButtonVariant.Danger, onCloseApp),
            ExitOption("Cancel", ExitButtonVariant.Secondary) { dismiss() }
        )
    } else {
        listOf(
            ExitOption("Keep Watching", ExitButtonVariant.Primary) { dismiss() },
            ExitOption("Close App", ExitButtonVariant.Danger, onCloseApp)
        )
    }
    val optionFocusRequesters = remember(action, isMobile) {
        List(options.size) { FocusRequester() }
    }

    var entered by remember { mutableStateOf(false) }
    val slideOffset by animateDpAsState(
        targetValue = if (entered) 0.dp else 140.dp,
        animationSpec = tween(220),
        label = "ExitBannerSlide"
    )
    val bannerAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(180),
        label = "ExitBannerFade"
    )
    LaunchedEffect(action) {
        entered = true
        // Default focus is always the safe option (first in the selector).
        runCatching { optionFocusRequesters.first().requestFocus() }
    }
    BackHandler { dismiss() }

    val title = if (isRadioMode) "Radio Is Playing" else "Close GLZ TV?"
    val message = if (isRadioMode) {
        "Would you like to keep radio playing in the background or stop radio and close GLZ TV?"
    } else {
        "Live video is currently playing. Stop playback and close GLZ TV?"
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(20f)
    ) {
        // Soft bottom scrim only — the picture stays visible above the banner.
        // Tapping outside the banner dismisses (touch); it is not focusable, so
        // D-pad focus can never land on it.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1f to Color(0xB304060A)
                    )
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismiss() }
                )
        )

        val bannerShape = RoundedCornerShape(16.dp)
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(
                    horizontal = if (isMobile) 12.dp else 24.dp,
                    vertical = if (isMobile) 12.dp else 22.dp
                )
                .offset(y = slideOffset)
                .alpha(bannerAlpha)
                .clip(bannerShape)
                .background(Color(0xF2101520))
                .border(1.25.dp, DtvChrome.ElectricBlueSoft.copy(alpha = 0.45f), bannerShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            if (isMobile) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    ExitBannerHeader(
                        isRadioMode = isRadioMode,
                        title = title,
                        activeMediaLabel = activeMediaLabel
                    )
                    Text(
                        text = message,
                        color = DtvChrome.PrimaryText.copy(alpha = 0.88f),
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    )
                    ExitSelectorTrack(
                        options = options,
                        focusRequesters = optionFocusRequesters,
                        vertical = true
                    )
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    ExitBannerHeader(
                        isRadioMode = isRadioMode,
                        title = title,
                        activeMediaLabel = activeMediaLabel,
                        message = message,
                        modifier = Modifier.weight(1f)
                    )
                    ExitSelectorTrack(
                        options = options,
                        focusRequesters = optionFocusRequesters,
                        vertical = false
                    )
                }
            }
        }
    }
}

@Composable
private fun ExitBannerHeader(
    isRadioMode: Boolean,
    title: String,
    activeMediaLabel: String?,
    message: String? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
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
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 18.sp,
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
            if (message != null) {
                Text(
                    text = message,
                    color = DtvChrome.PrimaryText.copy(alpha = 0.88f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "◀ ▶ Select  ·  OK Confirm  ·  Back to stay",
                    color = DtvChrome.MutedText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Segmented selector track. Focus moves only between options; every edge is
 * explicitly cancelled so D-pad presses can never escape into the UI behind
 * the banner.
 */
@Composable
private fun ExitSelectorTrack(
    options: List<ExitOption>,
    focusRequesters: List<FocusRequester>,
    vertical: Boolean
) {
    val trackShape = RoundedCornerShape(14.dp)
    val trackModifier = Modifier
        .clip(trackShape)
        .background(Color.White.copy(alpha = 0.06f))
        .border(1.dp, Color.White.copy(alpha = 0.10f), trackShape)
        .padding(6.dp)

    if (vertical) {
        Column(
            modifier = trackModifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEachIndexed { index, option ->
                ExitSelectorOption(
                    option = option,
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectorFocus(index, options.size, focusRequesters, vertical = true)
                )
            }
        }
    } else {
        Row(
            modifier = trackModifier,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { index, option ->
                ExitSelectorOption(
                    option = option,
                    modifier = Modifier
                        .widthIn(min = 124.dp)
                        .selectorFocus(index, options.size, focusRequesters, vertical = false)
                )
            }
        }
    }
}

private fun Modifier.selectorFocus(
    index: Int,
    count: Int,
    focusRequesters: List<FocusRequester>,
    vertical: Boolean
): Modifier = this
    .focusRequester(focusRequesters[index])
    .focusProperties {
        if (vertical) {
            up = if (index > 0) focusRequesters[index - 1] else FocusRequester.Cancel
            down = if (index < count - 1) focusRequesters[index + 1] else FocusRequester.Cancel
            left = FocusRequester.Cancel
            right = FocusRequester.Cancel
        } else {
            left = if (index > 0) focusRequesters[index - 1] else FocusRequester.Cancel
            right = if (index < count - 1) focusRequesters[index + 1] else FocusRequester.Cancel
            up = FocusRequester.Cancel
            down = FocusRequester.Cancel
        }
    }

private enum class ExitButtonVariant { Primary, Danger, Secondary }

private data class ExitOption(
    val label: String,
    val variant: ExitButtonVariant,
    val onSelect: () -> Unit
)

@Composable
private fun ExitSelectorOption(
    option: ExitOption,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.03f else 1f,
        animationSpec = tween(120),
        label = "ExitOptionScale"
    )
    val bg = when {
        !focused -> Color.Transparent
        option.variant == ExitButtonVariant.Primary -> DtvChrome.ElectricBlue
        option.variant == ExitButtonVariant.Danger -> Color(0xFFEF4444)
        else -> Color(0xFF334155)
    }
    val labelColor = when {
        focused -> Color.White
        option.variant == ExitButtonVariant.Danger -> Color(0xFFF87171)
        else -> DtvChrome.PrimaryText.copy(alpha = 0.78f)
    }
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(bg)
            // Constant border width so focus never shifts the layout.
            .border(
                width = 1.5.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = shape
            )
            .onFocusChanged { focused = it.isFocused }
            .onKeyEvent { event ->
                if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (event.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_CENTER,
                        KeyEvent.KEYCODE_ENTER,
                        KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                            option.onSelect()
                            return@onKeyEvent true
                        }
                    }
                }
                false
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = option.onSelect
            )
            .padding(horizontal = 18.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = option.label,
            color = labelColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
