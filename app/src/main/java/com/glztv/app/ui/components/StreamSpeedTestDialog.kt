package com.glztv.app.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.glztv.app.player.SpeedTestResult
import com.glztv.app.player.StreamSpeedTester
import com.glztv.app.ui.theme.BarlowCondensedFontFamily
import com.glztv.app.ui.theme.DtvChrome
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * DirecTV HD sharp-edged (2dp) Stream & Network Speed Test modal.
 * Reports live throughput, ping, jitter, and stream quality rating.
 */
@Composable
fun StreamSpeedTestDialog(
    client: OkHttpClient,
    targetUrl: String? = null,
    onResult: ((SpeedTestResult) -> Unit)? = null,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var testing by remember { mutableStateOf(false) }
    var currentSpeed by remember { mutableDoubleStateOf(0.0) }
    var result by remember { mutableStateOf<SpeedTestResult?>(null) }
    val scope = rememberCoroutineScope()
    val testAgainFocus = remember { FocusRequester() }

    fun startTest() {
        testing = true
        result = null
        currentSpeed = 0.0
        scope.launch {
            val res = StreamSpeedTester.runTest(
                client = client,
                targetStreamUrl = targetUrl,
                onProgress = { currentSpeed = it }
            )
            result = res
            currentSpeed = res.speedMbps
            testing = false
            if (res.isSuccess) onResult?.invoke(res)
            runCatching { testAgainFocus.requestFocus() }
        }
    }

    LaunchedEffect(Unit) {
        startTest()
    }

    val meterFraction by animateFloatAsState(
        targetValue = (currentSpeed / 100.0).toFloat().coerceIn(0f, 1f),
        animationSpec = tween(220, easing = FastOutSlowInEasing),
        label = "speed_meter"
    )

    val statusColor = when {
        testing -> DtvChrome.ElectricBlueSoft
        result?.isSuccess == false -> Color(0xFFFF6B6B)
        currentSpeed >= 25.0 -> Color(0xFF4ADE80)
        currentSpeed >= 12.0 -> Color(0xFFFFD43B)
        else -> Color(0xFFF97316)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val shape = RoundedCornerShape(2.dp)
        Column(
            modifier = modifier
                .widthIn(min = 500.dp, max = 560.dp)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF131924), Color(0xFF0A0E15))
                    )
                )
                .border(1.dp, DtvChrome.Divider, shape)
        ) {
            // Sharp 2dp DirecTV Electric-Blue Top Bar
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(DtvChrome.ElectricBlue)
            )

            // Flush Broadcast Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0D121B))
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = null,
                        tint = DtvChrome.ElectricBlueSoft,
                        modifier = Modifier.size(20.dp)
                    )
                    Column {
                        Text(
                            text = "DIAGNOSTICS",
                            color = DtvChrome.ElectricBlueSoft,
                            fontSize = 10.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Black,
                            letterSpacing = 1.1.sp
                        )
                        Text(
                            text = "Stream & Network Speed Test",
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    text = if (testing) "MEASURING…" else if (result?.isSuccess == true) "COMPLETE" else "ERROR",
                    color = statusColor,
                    fontSize = 11.sp,
                    fontFamily = BarlowCondensedFontFamily,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 0.9.sp
                )
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(DtvChrome.Divider))

            // Main Speed Readout + Horizontal Broadcast Meter
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = String.format("%.1f", currentSpeed),
                            color = Color.White,
                            fontSize = 52.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Black
                        )
                        Text(
                            text = "Mbps",
                            color = DtvChrome.ElectricBlueSoft,
                            fontSize = 18.sp,
                            fontFamily = BarlowCondensedFontFamily,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    Text(
                        text = when {
                            testing -> "Testing download throughput…"
                            result?.isSuccess == false -> result?.errorMessage ?: "Connection error"
                            else -> result?.rating.orEmpty()
                        },
                        color = statusColor,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(bottom = 10.dp)
                    )
                }

                // Crisp horizontal bar meter (0..100+ Mbps)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .background(Color(0xFF1A2230))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(meterFraction)
                            .fillMaxHeight()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(DtvChrome.ElectricBlue, statusColor)
                                )
                            )
                    )
                }

                // 3-Column Metrics Strip (Ping | Jitter | Quality)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0D121B))
                        .border(1.dp, Color.White.copy(alpha = 0.08f))
                        .padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DtvMetricCell(
                        label = "PING",
                        value = result?.let { "${it.pingMs} ms" } ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                    Box(Modifier.width(1.dp).height(28.dp).background(Color.White.copy(alpha = 0.10f)))
                    DtvMetricCell(
                        label = "JITTER",
                        value = result?.let { "${it.jitterMs} ms" } ?: "—",
                        modifier = Modifier.weight(1f)
                    )
                    Box(Modifier.width(1.dp).height(28.dp).background(Color.White.copy(alpha = 0.10f)))
                    DtvMetricCell(
                        label = "TARGET",
                        value = if (!targetUrl.isNullOrBlank()) "Stream Server" else "Global CDN",
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(DtvChrome.Divider))

            // Footer Actions (DirecTV HD sharp buttons)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0C1017))
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                DtvDialogActionButton(
                    label = if (testing) "Testing…" else "Test Again",
                    icon = Icons.Default.Refresh,
                    primary = true,
                    enabled = !testing,
                    onClick = { startTest() },
                    modifier = Modifier.focusRequester(testAgainFocus)
                )
                Spacer(Modifier.width(12.dp))
                DtvDialogActionButton(
                    label = "Close",
                    icon = Icons.Default.Close,
                    primary = false,
                    enabled = true,
                    onClick = onDismiss
                )
            }
        }
    }
}

@Composable
private fun DtvMetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = label,
            color = DtvChrome.MutedText,
            fontSize = 10.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.9.sp
        )
        Text(
            text = value,
            color = Color.White,
            fontSize = 15.sp,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DtvDialogActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    primary: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val bg = when {
        !enabled -> Color(0xFF1A202B)
        focused -> DtvChrome.ElectricBlue
        primary -> DtvChrome.ElectricBlue.copy(alpha = 0.25f)
        else -> Color(0xFF161D29)
    }
    val border = when {
        focused -> Color.White
        primary -> DtvChrome.ElectricBlue
        else -> DtvChrome.Divider
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
            .background(bg)
            .border(if (focused) 2.dp else 1.dp, border, RoundedCornerShape(2.dp))
            .onFocusChanged { focused = it.isFocused }
            .focusable(enabled)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (enabled) Color.White else DtvChrome.MutedText,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            color = if (enabled) Color.White else DtvChrome.MutedText,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
