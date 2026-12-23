@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.glztv.app.ui.screens

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.withFrameNanos
import com.glztv.app.ui.components.keepDpadInside
import android.content.SharedPreferences
import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.glztv.app.BuildConfig
import com.glztv.app.Channel
import com.glztv.app.GlzHubManager
import com.glztv.app.RadioCatalogManager
import com.glztv.app.RadioStation
import com.glztv.app.SPORTS_BAR_KIOSK_CHANNEL_ID
import com.glztv.app.SPORTS_BAR_KIOSK_RADIO_CODE
import com.glztv.app.player.VideoPlayer
import com.glztv.app.ui.theme.DtvChrome
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

@Composable
private fun TvOptionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false
) {
    var isFocused by remember { mutableStateOf(false) }
    Surface(
        onClick = onClick,
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .padding(vertical = 2.dp),
        shape = RoundedCornerShape(10.dp),
        color = when {
            isFocused -> DtvChrome.ElectricBlue
            selected -> DtvChrome.FocusFill
            else -> DtvChrome.CellFill
        },
        contentColor = when {
            isFocused -> DtvChrome.OnAccent
            selected -> DtvChrome.ElectricBlueSoft
            else -> DtvChrome.PrimaryText
        },
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            fontWeight = FontWeight.SemiBold,
            fontSize = 16.sp
        )
    }
}

@Composable
internal fun SportsBarKioskScreen(
    channels: List<Channel>,
    prefs: SharedPreferences,
    client: OkHttpClient,
    captionLanguage: String,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    var selectedChannelId by remember {
        mutableStateOf(prefs.getString(SPORTS_BAR_KIOSK_CHANNEL_ID, null))
    }
    var stations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var selectedStationCode by remember {
        mutableStateOf(prefs.getString(SPORTS_BAR_KIOSK_RADIO_CODE, null))
    }
    var chooser by remember { mutableStateOf<String?>(null) }
    var radioStatus by remember { mutableStateOf("Loading GLZ Radio…") }
    val channel = channels.firstOrNull { it.id == selectedChannelId } ?: channels.firstOrNull()
    val station = stations.firstOrNull { it.code == selectedStationCode } ?: stations.firstOrNull()
    val radioFactory = remember {
        DefaultHttpDataSource.Factory().setUserAgent("GLZ-TV-SportsBar/${BuildConfig.VERSION_NAME}")
    }
    val radioPlayer = remember {
        ExoPlayer.Builder(context)
            .setMediaSourceFactory(DefaultMediaSourceFactory(radioFactory))
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder().setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .setUsage(C.USAGE_MEDIA).build(),
                    true
                )
                setHandleAudioBecomingNoisy(true)
                setWakeMode(C.WAKE_MODE_LOCAL)
            }
    }
    val chooserFocusRequester = remember { FocusRequester() }
    val controlsFocusRequester = remember { FocusRequester() }

    BackHandler(enabled = chooser == null) { onExit() }

    LaunchedEffect(Unit) {
        runCatching { withContext(Dispatchers.IO) { RadioCatalogManager.load(prefs, client) } }
            .onSuccess {
                stations = it.stations
                radioStatus = if (it.fromCache) "Saved GLZ Radio stations" else "GLZ Radio live"
            }
            .onFailure { radioStatus = "GLZ Radio is temporarily unavailable" }
    }
    LaunchedEffect(channels, selectedChannelId) {
        channel?.let {
            if (it.id != selectedChannelId) selectedChannelId = it.id
            prefs.edit().putString(SPORTS_BAR_KIOSK_CHANNEL_ID, it.id).apply()
            GlzHubManager.reportActivity(prefs, "sports_bar", it.name)
        }
    }
    LaunchedEffect(station?.code, station?.streamUrl) {
        val activeStation = station ?: return@LaunchedEffect
        if (activeStation.code != selectedStationCode) selectedStationCode = activeStation.code
        prefs.edit().putString(SPORTS_BAR_KIOSK_RADIO_CODE, activeStation.code).apply()
        radioPlayer.stop()
        radioFactory.setDefaultRequestProperties(activeStation.requestHeaders)
        radioPlayer.setMediaItem(
            MediaItem.Builder().setUri(activeStation.streamUrl)
                .setMediaMetadata(
                    MediaMetadata.Builder().setTitle(activeStation.name)
                        .setArtist(activeStation.genre).build()
                ).build()
        )
        radioPlayer.prepare()
        radioPlayer.play()
    }
    LaunchedEffect(chooser) {
        withFrameNanos { }
        runCatching {
            if (chooser != null) chooserFocusRequester.requestFocus() else controlsFocusRequester.requestFocus()
        }
    }
    DisposableEffect(radioPlayer) {
        onDispose {
            radioPlayer.release()
            GlzHubManager.reportActivity(prefs, "idle")
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_MENU -> { chooser = "channel"; true }
                    else -> false
                }
            }
    ) {
        channel?.let {
            VideoPlayer(
                channel = it,
                captionsEnabled = false,
                captionLanguage = captionLanguage,
                modifier = Modifier.fillMaxSize(),
                muted = true,
                createMediaSession = false,
                cropVideo = true
            )
        } ?: Surface(Modifier.align(Alignment.Center), color = Color.Black.copy(alpha = .72f)) {
            Text("No TV channels are available", Modifier.padding(24.dp), color = Color.White)
        }

        Surface(
            modifier = Modifier.align(Alignment.TopStart).padding(22.dp),
            color = DtvChrome.osdPanel,
            shape = RoundedCornerShape(14.dp)
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) {
                Text("Sports Bar", color = DtvChrome.ElectricBlueSoft, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Text("The TV is muted and GLZ Radio plays", color = DtvChrome.SecondaryText,
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        if (chooser == null) Row(
            Modifier.align(Alignment.BottomCenter).padding(24.dp).focusGroup(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            TvOptionButton(
                "TV: ${channel?.name ?: "Choose channel"}",
                modifier = Modifier.focusRequester(controlsFocusRequester),
                onClick = { chooser = "channel" }
            )
            TvOptionButton(
                "Radio: ${station?.name ?: radioStatus}",
                onClick = { chooser = "radio" }
            )
            TvOptionButton("Exit", onClick = onExit)
        }

        chooser?.let { type ->
            BackHandler { chooser = null }
            Surface(
                modifier = Modifier.align(Alignment.Center).fillMaxWidth(.6f).fillMaxHeight(.84f).keepDpadInside(),
                color = DtvChrome.ScreenBg, contentColor = DtvChrome.PrimaryText,
                shape = RoundedCornerShape(14.dp), tonalElevation = 0.dp
            ) {
                Column(Modifier.fillMaxSize().padding(22.dp)) {
                    Text(
                        if (type == "channel") "Choose a channel" else "Choose a radio station",
                        fontSize = 26.sp, fontWeight = FontWeight.SemiBold
                    )
                    Text("Changes stay on this TV", color = DtvChrome.SecondaryText,
                        modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                    val startIndex = remember(type) {
                        (if (type == "channel") channels.indexOfFirst { it.id == channel?.id }
                        else stations.indexOfFirst { it.code == station?.code }).coerceAtLeast(0)
                    }
                    LazyColumn(
                        Modifier.weight(1f),
                        state = rememberLazyListState(initialFirstVisibleItemIndex = (startIndex - 2).coerceAtLeast(0)),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (type == "channel") {
                            itemsIndexed(
                                channels,
                                key = { index, item -> "${item.id.ifBlank { "chan" }}_$index" }
                            ) { index, item ->
                                TvOptionButton(
                                    "${item.number.takeIf { it.isNotBlank() }?.plus("  ").orEmpty()}${item.name}",
                                    onClick = { selectedChannelId = item.id; chooser = null },
                                    selected = item.id == channel?.id,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (index == startIndex) Modifier.focusRequester(chooserFocusRequester) else Modifier)
                                )
                            }
                        } else {
                            itemsIndexed(
                                stations,
                                key = { index, item -> "${item.code.ifBlank { "stat" }}_$index" }
                            ) { index, item ->
                                TvOptionButton(
                                    item.name,
                                    onClick = { selectedStationCode = item.code; chooser = null },
                                    selected = item.code == station?.code,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .then(if (index == startIndex) Modifier.focusRequester(chooserFocusRequester) else Modifier)
                                )
                            }
                        }
                    }
                    TvOptionButton("Close", onClick = { chooser = null }, modifier = Modifier.align(Alignment.End))
                }
            }
        }
    }
}
