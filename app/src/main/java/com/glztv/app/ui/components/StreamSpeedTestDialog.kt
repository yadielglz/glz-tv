package com.glztv.app.ui.components

import androidx.compose.ui.text.style.TextOverflow
import com.glztv.app.ui.theme.DtvActionButton
import com.glztv.app.ui.theme.GlzLooks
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
    val es = com.glztv.app.ui.i18n.LocalGlzStrings.current.languageCode == "es"
    val onPhone = com.glztv.app.DeviceFormFactor.isMobileExperience(androidx.compose.ui.platform.LocalContext.current)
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

    val light = com.glztv.app.ui.theme.GlzLooks.palette.isLight
    val statusColor = when {
        testing -> DtvChrome.ElectricBlueSoft
        result?.isSuccess == false -> if (light) DtvChrome.Danger else Color(0xFFFF6B6B)
        currentSpeed >= 25.0 -> if (light) DtvChrome.Success else Color(0xFF4ADE80)
        currentSpeed >= 12.0 -> if (light) DtvChrome.Gold else Color(0xFFFFD43B)
        else -> if (light) Color(0xFFB84A00) else Color(0xFFF97316)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = modifier
                .then(if (onPhone) Modifier.fillMaxWidth().padding(horizontal = 16.dp) else Modifier.widthIn(min = 500.dp, max = 580.dp))
                .clip(RoundedCornerShape(GlzLooks.palette.cardRadius))
                .background(DtvChrome.CardFill)
                .padding(if (onPhone) 20.dp else 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (es) "Prueba de velocidad" else "Speed test", color = DtvChrome.PrimaryText, fontSize = 24.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    when {
                        testing -> if (es) "Probando" else "Testing"
                        result?.isSuccess == false -> result?.errorMessage ?: if (es) "No se pudo terminar" else "Couldn't finish the test"
                        else -> result?.rating.orEmpty()
                    },
                    color = statusColor, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(String.format("%.1f", currentSpeed), color = DtvChrome.PrimaryText, fontSize = 64.sp, fontWeight = FontWeight.SemiBold)
                Text("Mbps", color = DtvChrome.SecondaryText, fontSize = 20.sp, modifier = Modifier.padding(bottom = 14.dp))
            }
            LookProgress(meterFraction, Modifier.fillMaxWidth(), height = 8.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SpeedFact("Ping", result?.let { "${it.pingMs} ms" } ?: "…", Modifier.weight(1f))
                SpeedFact("Jitter", result?.let { "${it.jitterMs} ms" } ?: "…", Modifier.weight(1f))
                SpeedFact(if (es) "Probado con" else "Tested against", if (targetUrl.isNullOrBlank()) "Internet" else if (es) "Este canal" else "This channel", Modifier.weight(1.3f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DtvActionButton(
                    if (testing) (if (es) "Probando" else "Testing") else if (es) "Repetir" else "Test again", primary = true,
                    modifier = Modifier.focusRequester(testAgainFocus), onClick = { if (!testing) startTest() }
                )
                DtvActionButton(if (es) "Cerrar" else "Close", onClick = onDismiss)
            }
        }
    }
}

@Composable
private fun SpeedFact(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.clip(RoundedCornerShape(GlzLooks.palette.radius)).background(DtvChrome.CellFill).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Text(label, color = DtvChrome.SecondaryText, fontSize = 13.sp, maxLines = 1)
        Text(value, color = DtvChrome.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
