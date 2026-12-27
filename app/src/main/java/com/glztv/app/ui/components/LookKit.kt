package com.glztv.app.ui.components

import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.foundation.focusGroup
import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.data.SportsGame
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks

/** Focus + OK handling shared by everything that can be selected with a remote (or touched). */
fun Modifier.tvPressable(onFocus: (Boolean) -> Unit, onClick: () -> Unit): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    this
        .onFocusChanged { onFocus(it.isFocused) }
        .onKeyEvent { event ->
            val native = event.nativeKeyEvent
            if (native.action == KeyEvent.ACTION_DOWN && native.keyCode in OK_KEYS) {
                onClick()
                true
            } else false
        }
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
}

private val OK_KEYS = setOf(
    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER
)

/** Focus ring drawn just outside the shape, so focusing never moves or covers what's inside. Apply before clip. */
fun Modifier.focusRing(focused: Boolean, radius: Dp, width: Dp = 3.dp): Modifier = drawWithContent {
    drawContent()
    if (focused) {
        val w = width.toPx()
        val r = radius.toPx() + w / 2
        drawRoundRect(
            color = DtvChrome.ElectricBlue,
            topLeft = Offset(-w / 2, -w / 2),
            size = Size(size.width + w, size.height + w),
            cornerRadius = CornerRadius(r, r),
            style = Stroke(w)
        )
    }
}

/** Small solid tag: "Live", "New". */
@Composable
fun LookTag(text: String, color: Color = DtvChrome.LiveRed, textColor: Color = Color.White, fontSize: TextUnit = 11.sp) {
    Text(
        text = text,
        color = textColor,
        fontSize = fontSize,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        style = androidx.compose.ui.text.TextStyle(
            lineHeight = fontSize * 1.25f,
            platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false)
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(color)
            .padding(horizontal = 6.dp, vertical = 1.dp)
    )
}

/** Compact button: filled with the focus color when focused. */
@Composable
fun LookChip(
    label: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    height: Dp = 30.dp,
    fontSize: TextUnit = 13.sp,
    contentDescription: String? = label
) {
    var focused by remember { mutableStateOf(false) }
    val fg = when {
        focused -> DtvChrome.OnAccent
        selected -> DtvChrome.ElectricBlueSoft
        else -> DtvChrome.PrimaryText
    }
    Row(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(GlzLooks.palette.radius))
            .background(if (focused) DtvChrome.ElectricBlue else GlzLooks.palette.surface)
            .tvPressable({ focused = it }, onClick)
            .padding(PaddingValues(horizontal = if (label == null) 8.dp else 12.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (icon != null) Icon(icon, contentDescription, tint = fg, modifier = Modifier.size(16.dp))
        if (label != null) Text(label, color = fg, fontSize = fontSize, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Slim progress bar; [onLight] is for bars on top of the focus fill. */
@Composable
fun LookProgress(progress: Float, modifier: Modifier = Modifier, height: Dp = 4.dp, onLight: Boolean = false, onVideo: Boolean = false) {
    val shape = RoundedCornerShape(height / 2)
    // Over a picture the bar keeps its light colors, in the Light accent too.
    val palette = if (onVideo) GlzLooks.darkPalette else GlzLooks.palette
    val track = if (onLight) DtvChrome.OnAccent.copy(alpha = 0.22f) else palette.primaryText.copy(alpha = 0.28f)
    Box(modifier.height(height).clip(shape).background(track)) {
        Box(
            Modifier
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(shape)
                .background(if (onLight) DtvChrome.OnAccent else palette.accentSoft)
        )
    }
}

/**
 * Deep, distinct backgrounds for shows without a picture. A channel always gets the same one, so a
 * row of them reads as designed cards rather than missing images.
 */
private val ART_COLORS = listOf(
    Color(0xFF1C5F8A) to Color(0xFF0E3350),
    Color(0xFFA83A26) to Color(0xFF5A1B12),
    Color(0xFF5B3A86) to Color(0xFF2E1B49),
    Color(0xFF2D6B4A) to Color(0xFF143725),
    Color(0xFF8A5A10) to Color(0xFF472D06),
    Color(0xFF97305C) to Color(0xFF4C142D),
    Color(0xFF3A4F9A) to Color(0xFF1B2650),
    Color(0xFF17706F) to Color(0xFF0A3838)
)

/** The same background as one color, dark enough for white text. */
fun artColor(key: String): Color = ART_COLORS[artColorIndex(key)].first

internal fun artColorIndex(key: String): Int = Math.floorMod(key.trim().lowercase().hashCode(), ART_COLORS.size)

/**
 * 16:9 picture for what's on a channel: the guide's own artwork, else the two teams of the game,
 * else the channel's logo on its color.
 */
@Composable
fun ShowArt(
    channel: Channel,
    iconUrl: String?,
    guide: EpgGuide?,
    modifier: Modifier = Modifier,
    game: SportsGame? = null,
    logoFraction: Float = 0.46f,
    logoAlignment: Alignment = Alignment.Center
) {
    val (top, bottom) = ART_COLORS[artColorIndex(channel.name.ifBlank { channel.id })]
    val art = iconUrl?.trim()?.takeIf { it.isNotBlank() }
    var artLoaded by remember(art) { mutableStateOf(false) }
    Box(modifier.background(Brush.linearGradient(listOf(top, bottom)))) {
        if (!artLoaded) {
            Box(Modifier.fillMaxSize(), contentAlignment = logoAlignment) {
                when {
                    game != null && game.awayTeam.logoUrl.isNotBlank() && game.homeTeam.logoUrl.isNotBlank() -> Row(
                        Modifier.fillMaxWidth(logoFraction * 1.5f).fillMaxHeight(logoFraction * 1.2f),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AsyncImage(game.awayTeam.logoUrl, game.awayTeam.shortName, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Fit)
                        AsyncImage(game.homeTeam.logoUrl, game.homeTeam.shortName, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Fit)
                    }
                    channel.isLiveEvent() -> Image(
                        painterResource(resolveLiveEventSportDrawable(channel)), null,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
                    )
                    else -> ChannelMark(channel, guide, Modifier.fillMaxWidth(logoFraction).fillMaxHeight(logoFraction * 1.1f))
                }
            }
        }
        if (art != null) {
            AsyncImage(
                model = art,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onSuccess = { artLoaded = true },
                onError = { artLoaded = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

/** Channel logo with no box around it, or the channel's name in its place. */
@Composable
fun ChannelMark(channel: Channel, guide: EpgGuide?, modifier: Modifier = Modifier, textSize: TextUnit = 20.sp) {
    val context = LocalContext.current
    val logoUrl = remember(channel.id, channel.logoUrl, guide) {
        channel.logoUrl.takeIf { it.isNotBlank() } ?: guide?.logoForChannel(channel)
    }
    val model = remember(logoUrl, channel.headers) {
        if (logoUrl.isNullOrBlank()) null else ImageRequest.Builder(context).data(logoUrl).apply {
            if (channel.headers.isNotEmpty()) {
                val headers = NetworkHeaders.Builder()
                channel.headers.forEach { (k, v) -> headers.set(k, v) }
                httpHeaders(headers.build())
            }
        }.build()
    }
    var loaded by remember(model) { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (!loaded) {
            Text(
                channel.monogram.ifBlank { channel.name.take(4) },
                color = Color.White, fontSize = textSize, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Clip
            )
        }
        if (model != null) {
            AsyncImage(
                model = model, contentDescription = channel.name, contentScale = ContentScale.Fit,
                onSuccess = { loaded = true }, onError = { loaded = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun GapW(width: Dp) = Spacer(Modifier.width(width))

/** Keeps the D-pad inside a dialog or panel drawn over another screen. Moving focus from code still works. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun Modifier.keepDpadInside(): Modifier = this
    .focusProperties {
        onExit = {
            when (requestedFocusDirection) {
                FocusDirection.Up, FocusDirection.Down, FocusDirection.Left, FocusDirection.Right -> cancelFocusChange()
                else -> Unit
            }
        }
    }
    .focusGroup()
