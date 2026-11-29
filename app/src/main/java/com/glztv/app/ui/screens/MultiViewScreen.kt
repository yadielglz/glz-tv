package com.glztv.app.ui.screens

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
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
import com.glztv.app.ui.components.GoogleTvChannelLogo
import com.glztv.app.ui.theme.DtvChrome
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * DirecTV HD Equal 50/50 Multi-View Split Screen with GLZ TV Bottom Bar.
 * Extracted cleanly from MainActivity.kt for modularity and minimal recomposition scope.
 */
@Composable
fun MultiViewScreen(
    primary: Channel,
    secondary: Channel,
    guide: EpgGuide,
    onExpand: (Channel) -> Unit,
    onExit: () -> Unit,
    tickerBar: (@Composable () -> Unit)? = null,
    videoPaneSlot: @Composable (channel: Channel, isFocused: Boolean, modifier: Modifier) -> Unit
) {
    var activePane by remember { mutableStateOf(0) }
    val focusRequester = remember { FocusRequester() }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val clockFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000L)
            now = System.currentTimeMillis()
        }
    }
    BackHandler(onBack = onExit)
    LaunchedEffect(Unit) {
        delay(60)
        runCatching { focusRequester.requestFocus() }
    }

    val panes = remember(primary, secondary) { listOf(primary, secondary) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color(0xFF07090D))
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { activePane = 0; true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { activePane = 1; true }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
                    KeyEvent.KEYCODE_NUMPAD_ENTER -> {
                        onExpand(if (activePane == 0) primary else secondary)
                        true
                    }
                    KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> {
                        onExit()
                        true
                    }
                    else -> false
                }
            }
    ) {
        // Optional top ticker bar (takes real estate from top so 50/50 16:9 aspect ratios remain intact)
        tickerBar?.invoke()

        // Equal 50/50 DirecTV Multi-View Split
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            panes.forEachIndexed { index, paneChannel ->
                val isFocused = activePane == index
                androidx.compose.runtime.key(paneChannel.id) {
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color.Black)
                            .border(
                                width = if (isFocused) 2.5.dp else 1.dp,
                                color = if (isFocused) DtvChrome.ElectricBlue else DtvChrome.Divider,
                                shape = RoundedCornerShape(4.dp)
                            )
                            .clickable {
                                if (activePane == index) onExpand(paneChannel) else activePane = index
                            }
                    ) {
                        videoPaneSlot(paneChannel, isFocused, Modifier.fillMaxSize())
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(Color(0xCC0A0D13))
                            .border(
                                1.dp,
                                if (isFocused) DtvChrome.ElectricBlue.copy(alpha = 0.85f) else DtvChrome.Divider,
                                RoundedCornerShape(3.dp)
                            )
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (isFocused) DtvChrome.ElectricBlue else DtvChrome.MutedText)
                        )
                        if (paneChannel.number.isNotBlank()) {
                            Text(
                                text = paneChannel.number,
                                color = DtvChrome.ElectricBlueSoft,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = paneChannel.name,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (isFocused) "AUDIO" else "MUTED",
                            color = if (isFocused) DtvChrome.ElectricBlueSoft else DtvChrome.MutedText,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp
                        )
                    }
                }
                }
            }
        }

        // GLZ TV DirecTV-style Bottom Bar
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(DtvChrome.ElectricBlue)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF151A22), Color(0xFF0A0D12))
                    )
                )
                .padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.glztv_logo_horizontal),
                    contentDescription = "GLZ TV",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(24.dp)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(DtvChrome.ElectricBlue.copy(alpha = 0.22f))
                        .border(1.dp, DtvChrome.ElectricBlue.copy(alpha = 0.65f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "MULTI-VIEW",
                        color = DtvChrome.ElectricBlueSoft,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }
            }

            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                panes.forEachIndexed { index, paneChannel ->
                    val isFocused = activePane == index
                    val prog = remember(paneChannel.id, guide, now) {
                        guide.nowProgrammeForChannel(paneChannel, now)
                    }
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isFocused) Color(0xFF142132) else Color(0xFF11151C))
                            .border(
                                1.dp,
                                if (isFocused) DtvChrome.ElectricBlue else DtvChrome.Divider,
                                RoundedCornerShape(4.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GoogleTvChannelLogo(
                            channel = paneChannel,
                            size = 30.dp,
                            guide = guide,
                            shape = RoundedCornerShape(3.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                if (paneChannel.number.isNotBlank()) {
                                    Text(
                                        text = paneChannel.number,
                                        color = DtvChrome.ElectricBlueSoft,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Text(
                                    text = paneChannel.name,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = prog?.title?.takeIf { it.isNotBlank() }
                                    ?: paneChannel.eventTitle?.takeIf { it.isNotBlank() }
                                    ?: "Live Broadcast",
                                color = DtvChrome.SecondaryText,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = clockFmt.format(Date(now)),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "◀▶ Audio  ·  OK Fullscreen  ·  BACK Exit",
                    color = DtvChrome.MutedText,
                    fontSize = 10.sp
                )
            }
        }
    }
}
