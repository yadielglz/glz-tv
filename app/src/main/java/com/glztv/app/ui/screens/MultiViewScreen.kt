package com.glztv.app.ui.screens

import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.components.focusRing
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.R
import com.glztv.app.ui.components.AnimatedEqualizerBars
import com.glztv.app.ui.components.GoogleTvChannelLogo
import com.glztv.app.ui.theme.DtvChrome
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MULTI_SURF_TIMEOUT_MS = 9_000L

/**
 * DirecTV HD Equal 50/50 Multi-View Split Screen with GLZ TV Bottom Bar,
 * optional top ticker bar, animated audio equalizer bars, and UP/DOWN channel swap on the focused pane.
 */
@Composable
fun MultiViewScreen(
    primary: Channel,
    secondary: Channel,
    guide: EpgGuide,
    channels: List<Channel> = emptyList(),
    onChangePrimary: ((Channel) -> Unit)? = null,
    onChangeSecondary: ((Channel) -> Unit)? = null,
    onExpand: (Channel) -> Unit,
    onExit: () -> Unit,
    tickerBar: (@Composable () -> Unit)? = null,
    videoPaneSlot: @Composable (channel: Channel, isFocused: Boolean, modifier: Modifier) -> Unit
) {
    var activePane by remember { mutableIntStateOf(0) }
    val focusRequester = remember { FocusRequester() }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val clockFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    // Focused-pane UP/DOWN channel surfer (starts on current pane channel, 9s auto-tune)
    var surfIndex by remember { mutableStateOf<Int?>(null) }
    var surfRevision by remember { mutableIntStateOf(0) }
    val surfChannel = surfIndex?.let { channels.getOrNull(it) }
    val surfCountdown = remember { Animatable(1f) }

    fun currentPaneChannel(): Channel = if (activePane == 0) primary else secondary

    fun applyPaneSwap(target: Channel) {
        val current = currentPaneChannel()
        if (target.id == current.id && target.streamUrl == current.streamUrl) return
        if (activePane == 0) onChangePrimary?.invoke(target) else onChangeSecondary?.invoke(target)
    }

    fun stepPaneSurf(direction: Int) {
        if (channels.isEmpty()) return
        val existingIdx = surfIndex
        val nextIdx = if (existingIdx == null) {
            // Start on the focused pane's current channel on first UP/DOWN press
            val cur = currentPaneChannel()
            channels.indexOfFirst { it.id == cur.id && it.streamUrl == cur.streamUrl }
                .takeIf { it >= 0 }
                ?: channels.indexOfFirst { it.id == cur.id }.coerceAtLeast(0)
        } else {
            ((existingIdx + direction) % channels.size + channels.size) % channels.size
        }
        surfIndex = nextIdx
        surfRevision++
    }

    LaunchedEffect(surfIndex, surfRevision) {
        val target = surfChannel ?: return@LaunchedEffect
        surfCountdown.snapTo(1f)
        surfCountdown.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = MULTI_SURF_TIMEOUT_MS.toInt(), easing = LinearEasing)
        )
        surfIndex = null
        applyPaneSwap(target)
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000L)
            now = System.currentTimeMillis()
        }
    }
    BackHandler {
        if (surfIndex != null) {
            surfIndex = null
        } else {
            onExit()
        }
    }
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { focusRequester.requestFocus() }
    }

    val panes = remember(primary, secondary) { listOf(primary, secondary) }

    Box(
        Modifier
            .fillMaxSize()
            .background(DtvChrome.ScreenBg)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_BUTTON_L1 -> {
                        surfIndex = null
                        activePane = 0
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_BUTTON_R1 -> {
                        surfIndex = null
                        activePane = 1
                        true
                    }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> {
                        if (channels.isNotEmpty() && (onChangePrimary != null || onChangeSecondary != null)) {
                            stepPaneSurf(1)
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> {
                        if (channels.isNotEmpty() && (onChangePrimary != null || onChangeSecondary != null)) {
                            stepPaneSurf(-1)
                            true
                        } else false
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_BUTTON_A -> {
                        val pending = surfChannel
                        if (pending != null) {
                            surfIndex = null
                            applyPaneSwap(pending)
                        } else {
                            onExpand(if (activePane == 0) primary else secondary)
                        }
                        true
                    }
                    KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_BUTTON_B -> {
                        if (surfIndex != null) {
                            surfIndex = null
                        } else {
                            onExit()
                        }
                        true
                    }
                    else -> false
                }
            }
    ) {
        Column(Modifier.fillMaxSize()) {
            // Optional top ticker bar (takes real estate from top so 50/50 16:9 aspect ratios remain intact)
            tickerBar?.invoke()

            // Equal 50/50 DirecTV Multi-View Split
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                panes.forEachIndexed { index, paneChannel ->
                    val isFocused = activePane == index
                    key(paneChannel.id) {
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .focusRing(isFocused, GlzLooks.palette.radius)
                                .clip(RoundedCornerShape(GlzLooks.palette.radius))
                                .background(Color.Black)
                                .clickable {
                                    if (activePane == index) onExpand(paneChannel) else activePane = index
                                }
                        ) {
                            videoPaneSlot(paneChannel, isFocused, Modifier.fillMaxSize())

                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(12.dp)
                                    .clip(RoundedCornerShape(GlzLooks.palette.radius))
                                    .background(DtvChrome.osdPanel)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isFocused) AnimatedEqualizerBars(active = true, color = DtvChrome.ElectricBlueSoft, height = 12.dp)
                                Text(
                                    if (isFocused) "Sound on" else "Muted",
                                    color = if (isFocused) DtvChrome.ElectricBlueSoft else DtvChrome.SecondaryText,
                                    fontSize = 14.sp, fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                panes.forEachIndexed { index, paneChannel ->
                    val isFocused = activePane == index
                    val prog = remember(paneChannel.id, guide, now) { guide.nowProgrammeForChannel(paneChannel, now) }
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(GlzLooks.palette.cardRadius))
                            .background(if (isFocused) DtvChrome.CellFill else DtvChrome.CardFill)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    ) {
                        Text(
                            prog?.title?.takeIf { it.isNotBlank() } ?: paneChannel.eventTitle?.takeIf { it.isNotBlank() } ?: paneChannel.name,
                            color = DtvChrome.PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            listOf(paneChannel.number, paneChannel.name).filter { it.isNotBlank() }.joinToString(" "),
                            color = if (isFocused) DtvChrome.ElectricBlueSoft else DtvChrome.SecondaryText,
                            fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp).padding(top = 4.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Left or right moves the sound. Up or down changes the channel. OK opens it full screen.",
                    color = DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1, modifier = Modifier.weight(1f)
                )
                Text(clockFmt.format(Date(now)), color = DtvChrome.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Focused-pane UP/DOWN Swap Channel Surfer Overlay (9s countdown)
        AnimatedVisibility(
            visible = surfChannel != null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 116.dp, start = 28.dp, end = 28.dp),
            enter = fadeIn(tween(150)) + slideInVertically(tween(150)) { it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 }
        ) {
            val preview = surfChannel ?: return@AnimatedVisibility
            val prog = remember(preview.id, guide, now) { guide.nowProgrammeForChannel(preview, now) }
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(GlzLooks.palette.cardRadius))
                    .background(DtvChrome.CellFill)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (activePane == 0) "Left side" else "Right side",
                        color = DtvChrome.ElectricBlueSoft,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    GoogleTvChannelLogo(preview, 32.dp, guide, shape = RoundedCornerShape(4.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${preview.number.ifBlank { "" }}  ${preview.name}",
                            color = DtvChrome.PrimaryText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = prog?.title?.takeIf { it.isNotBlank() } ?: "Live Broadcast",
                            color = DtvChrome.SecondaryText,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "OK to switch, Back to cancel",
                        color = DtvChrome.SecondaryText,
                        fontSize = 14.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(surfCountdown.value.coerceIn(0f, 1f))
                        .height(2.5.dp)
                        .background(DtvChrome.ElectricBlue)
                )
            }
        }
    }
}
