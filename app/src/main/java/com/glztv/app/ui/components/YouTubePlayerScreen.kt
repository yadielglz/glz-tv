package com.glztv.app.ui.components

import com.glztv.app.ui.theme.DtvOnVideo
import com.glztv.app.ui.theme.DtvChrome
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.glztv.app.Movie
import kotlinx.coroutines.delay
import org.json.JSONObject

/**
 * Plays a YouTube title in YouTube's own IFrame player inside a WebView. YouTube doesn't allow pulling
 * the video stream, so this is the in-app option; anything the embed refuses opens in the YouTube app.
 *
 * Remote: OK / Play-Pause toggles, Left / Right seek 10 s (not on live), Channel Up / Down or
 * Next / Previous move through a playlist, Back closes.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YouTubePlayerScreen(
    movie: Movie,
    initialResumePositionSec: Int,
    onVodProgressUpdate: (movieId: String, positionSec: Int, durationSec: Int, title: String, posterUrl: String) -> Unit,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val focusRequester = remember { FocusRequester() }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var message by remember(movie.id) { mutableStateOf<String?>(null) }
    var offerYouTubeApp by remember(movie.id) { mutableStateOf(false) }
    var chromeTick by remember { mutableIntStateOf(0) }
    var chromeVisible by remember { mutableStateOf(true) }
    val startSec = if (movie.youtubeLive) 0 else initialResumePositionSec.coerceAtLeast(0)

    fun js(code: String) {
        webView?.evaluateJavascript(code, null)
        chromeTick++
    }

    BackHandler { onExit() }

    LaunchedEffect(chromeTick) {
        chromeVisible = true
        delay(3_500)
        chromeVisible = false
    }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }

    DisposableEffect(movie.id) {
        onDispose {
            webView?.let { view ->
                view.evaluateJavascript("glzReportProgress && glzReportProgress()", null)
                view.stopLoading()
                view.loadUrl("about:blank")
                (view.parent as? ViewGroup)?.removeView(view)
                view.destroy()
            }
            webView = null
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focusRequester)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                if (message != null) return@onPreviewKeyEvent false // let the message's buttons take focus
                when (event.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
                    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> { js("glzToggle()"); true }
                    KeyEvent.KEYCODE_MEDIA_PLAY -> { js("player && player.playVideo()"); true }
                    KeyEvent.KEYCODE_MEDIA_PAUSE -> { js("player && player.pauseVideo()"); true }
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND ->
                        { if (!movie.youtubeLive) js("glzSeek(-10)") else chromeTick++; true }
                    KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ->
                        { if (!movie.youtubeLive) js("glzSeek(10)") else chromeTick++; true }
                    KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> { js("player && player.nextVideo && player.nextVideo()"); true }
                    KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { js("player && player.previousVideo && player.previousVideo()"); true }
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_INFO -> { chromeTick++; true }
                    else -> false
                }
            }
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                runCatching {
                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                        // Keys stay with Compose (see onPreviewKeyEvent); the page is driven through JS.
                        isFocusable = false
                        isFocusableInTouchMode = false
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        // Keep the player's renderer at full priority while it's on screen.
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                            setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false)
                        }
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            // Taps on YouTube links (logo, title) open the YouTube app instead of leaving the player.
                            override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
                                val url = request.url.toString()
                                if (url.startsWith(EMBED_ORIGIN) || url.startsWith("about:")) return false
                                if (request.isForMainFrame) {
                                    openInYouTubeApp(ctx, url)
                                    return true
                                }
                                return false
                            }
                        }
                        addJavascriptInterface(YouTubeBridge(
                            onProgress = { pos, dur -> if (!movie.youtubeLive) onVodProgressUpdate(movie.id, pos, dur, movie.title, movie.posterUrl) },
                            onError = { code ->
                                val blocked = code == 101 || code == 150 || code == 153
                                message = if (blocked) "This video can only be watched in the YouTube app." else "This video isn't available."
                                offerYouTubeApp = true
                            }
                        ), "GlzYT")
                        loadDataWithBaseURL("$EMBED_ORIGIN/", playerHtml(movie, startSec), "text/html", "utf-8", null)
                        webView = this
                    }
                }.getOrElse {
                    // No WebView on this device: hand off to the YouTube app.
                    message = "This TV can't show the YouTube player here."
                    offerYouTubeApp = true
                    android.view.View(ctx)
                }
            }
        )

        AnimatedVisibility(
            visible = chromeVisible && message == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopStart)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.75f), Color.Transparent)))
                    .padding(horizontal = 32.dp, vertical = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(movie.title, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                if (movie.youtubeLive) Text("LIVE", color = Color(0xFFFF3B30), fontSize = 16.sp, fontWeight = FontWeight.Black)
                Text(
                    if (movie.youtubeLive) "OK pause · Back close" else "OK pause · ◀ ▶ 10 s · Back close",
                    color = Color.White.copy(alpha = 0.6f), fontSize = 14.sp
                )
            }
        }

        message?.let { text ->
            val buttonFocus = remember { FocusRequester() }
            LaunchedEffect(text) { runCatching { buttonFocus.requestFocus() } }
            Column(
                Modifier
                    .align(Alignment.Center)
                    .background(DtvOnVideo.CellFill.copy(alpha = 0.90f), RoundedCornerShape(16.dp))
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(text, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (offerYouTubeApp) {
                        Button(
                            onClick = { openInYouTubeApp(context, movie.youtubeWatchUrl()); onExit() },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC4302B)),
                            modifier = Modifier.focusRequester(buttonFocus)
                        ) { Text("Open in YouTube") }
                    }
                    Button(onClick = onExit, modifier = if (offerYouTubeApp) Modifier else Modifier.focusRequester(buttonFocus)) { Text("Close") }
                }
            }
        }
    }
}

private const val EMBED_ORIGIN = "https://tv.glztech.com"

private class YouTubeBridge(
    private val onProgress: (Int, Int) -> Unit,
    private val onError: (Int) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun progress(positionSec: Double, durationSec: Double) {
        main.post { onProgress(positionSec.toInt(), durationSec.toInt()) }
    }

    @JavascriptInterface
    fun error(code: Int) {
        main.post { onError(code) }
    }
}

/** Opens a YouTube link in the YouTube app (or the browser when it isn't installed). */
fun openInYouTubeApp(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent.setPackage("com.google.android.youtube.tv"))
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage("com.google.android.youtube").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }
}

private fun playerHtml(movie: Movie, startSec: Int): String {
    val vars = JSONObject()
        .put("autoplay", 1).put("playsinline", 1).put("rel", 0).put("modestbranding", 1)
        .put("fs", 0).put("iv_load_policy", 3).put("origin", EMBED_ORIGIN).put("vq", "hd1080")
    if (startSec >= 10) vars.put("start", startSec)
    val videoId = movie.youtubeId.orEmpty()
    if (videoId.isBlank() && !movie.youtubePlaylistId.isNullOrBlank()) {
        vars.put("listType", "playlist").put("list", movie.youtubePlaylistId)
    }
    val videoIdJs = JSONObject.quote(videoId)
    return """
<!DOCTYPE html>
<html><head><meta name="viewport" content="width=device-width, initial-scale=1">
<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}#wrap{position:absolute;left:0;top:0;transform-origin:0 0}#wrap,#p{width:100%;height:100%}</style>
</head><body><div id="wrap"><div id="p"></div></div>
<script>
var player = null;
// YouTube picks the quality from the player's size times the screen density, so on a 4K TV it goes for
// 2160p, which TV chips often can't decode smoothly in a WebView (dropped frames). Laying the player out
// at 1080p size and scaling it up keeps it at 1080p or lower; it still fills the screen.
(function fitTo1080p(){
  var dpr = window.devicePixelRatio || 1;
  var w = window.innerWidth, h = window.innerHeight;
  var s = Math.max(1, (w * dpr) / 1920);
  var wrap = document.getElementById("wrap");
  wrap.style.width = (w / s) + "px";
  wrap.style.height = (h / s) + "px";
  wrap.style.transform = "scale(" + s + ")";
})();
function glzReportProgress(){ try { if (player && player.getCurrentTime) GlzYT.progress(player.getCurrentTime(), player.getDuration() || 0); } catch (e) {} }
function glzToggle(){ if (!player || !player.getPlayerState) return; if (player.getPlayerState() === 1) player.pauseVideo(); else player.playVideo(); }
function glzSeek(d){ if (!player || !player.getCurrentTime) return; player.seekTo(Math.max(0, player.getCurrentTime() + d), true); }
function onYouTubeIframeAPIReady(){
  var opts = { width: "100%", height: "100%", host: "https://www.youtube-nocookie.com", playerVars: $vars,
    events: {
      onReady: function(e){ e.target.playVideo(); },
      onStateChange: function(e){ if (e.data === 0 || e.data === 2) glzReportProgress(); },
      onError: function(e){ GlzYT.error(e.data); }
    } };
  var id = $videoIdJs;
  if (id) opts.videoId = id;
  player = new YT.Player("p", opts);
  setInterval(glzReportProgress, 30000); // each save redraws the app, so keep it occasional
}
</script>
<script src="https://www.youtube.com/iframe_api" onerror="GlzYT.error(-1)"></script>
</body></html>
""".trimIndent()
}
