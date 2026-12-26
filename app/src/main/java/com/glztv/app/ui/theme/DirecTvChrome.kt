package com.glztv.app.ui.theme

import android.view.KeyEvent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.R
import com.glztv.app.ui.components.tvPressable
import com.glztv.app.model.WeatherInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shared DirecTV HD Broadcast Design System tokens & chrome used across
 * Home, EPG Guide, Movies On Demand, Radio, Weather, and Settings.
 */
object DtvChrome {
    // Every token reads the current look (GlzLook), so all screens follow Settings → Theme.
    // "ElectricBlue" is the look's focus color: put OnAccent text on it, never white.
    val ScreenBg: Color get() = GlzLooks.palette.ground
    val ElectricBlue: Color get() = GlzLooks.palette.accent
    val ElectricBlueSoft: Color get() = GlzLooks.palette.accentSoft
    val OnAccent: Color get() = GlzLooks.palette.onAccent
    val LiveRed: Color get() = GlzLooks.palette.liveRed
    val Danger: Color get() = GlzLooks.palette.danger
    val Success: Color get() = GlzLooks.palette.success
    val OnGold: Color get() = GlzLooks.palette.onGold
    val LogoFill: Color get() = GlzLooks.palette.logoFill
    val Gold: Color get() = GlzLooks.palette.gold
    val Divider: Color get() = GlzLooks.palette.divider
    val RowDivider: Color get() = GlzLooks.palette.rowDivider
    val CardBorder: Color get() = GlzLooks.palette.cardBorder
    val PrimaryText: Color get() = GlzLooks.palette.primaryText
    val SecondaryText: Color get() = GlzLooks.palette.secondaryText
    val MutedText: Color get() = GlzLooks.palette.mutedText

    /** The logo's blue, for things that stay blue in every look (ticker sections, flight status). */
    val BrandBlue = Color(0xFF1990FF)

    /** Cards, cells on cards, and the fill of a focused item that keeps light text (it also gets a focus ring). */
    val CardFill: Color get() = GlzLooks.palette.surfaceLater
    val CellFill: Color get() = GlzLooks.palette.surface
    val FocusFill: Color get() = GlzLooks.palette.surfaceFocus

    /** Panel over playing video. */
    val osdPanel: Color get() = GlzLooks.palette.bar.copy(alpha = 0.95f)

    val TopBarGradient: Brush get() = SolidColor(GlzLooks.palette.bar)
    val BannerGradient: Brush get() = SolidColor(GlzLooks.palette.bar)
    val StripGradient: Brush get() = SolidColor(GlzLooks.palette.bar)
    val CardGradient: Brush get() = SolidColor(GlzLooks.palette.surfaceLater)
    val PanelBgGradient: Brush get() = SolidColor(GlzLooks.palette.ground)
}

/** [DtvChrome] for the ticker, controls over a video and text over a picture, which stay dark in the light look. */
object DtvOnVideo {
    val ScreenBg: Color get() = GlzLooks.darkPalette.ground
    val Bar: Color get() = GlzLooks.darkPalette.bar
    val LiveRed: Color get() = GlzLooks.darkPalette.liveRed
    val CardFill: Color get() = GlzLooks.darkPalette.surfaceLater
    val CellFill: Color get() = GlzLooks.darkPalette.surface
    val FocusFill: Color get() = GlzLooks.darkPalette.surfaceFocus
    val ElectricBlue: Color get() = GlzLooks.darkPalette.accent
    val ElectricBlueSoft: Color get() = GlzLooks.darkPalette.accentSoft
    val OnAccent: Color get() = GlzLooks.darkPalette.onAccent
    val PrimaryText: Color get() = GlzLooks.darkPalette.primaryText
    val SecondaryText: Color get() = GlzLooks.darkPalette.secondaryText
    val MutedText: Color get() = GlzLooks.darkPalette.mutedText
    val Gold: Color get() = GlzLooks.darkPalette.gold
    val osdPanel: Color get() = Bar.copy(alpha = 0.95f)
}

/** The GlzTV wordmark: white letters, or dark ones on a light screen. */
object GlzLogo {
    val horizontal: Int get() = if (GlzLooks.palette.isLight) R.drawable.glztv_logo_horizontal_ink else R.drawable.glztv_logo_horizontal
    val stacked: Int get() = if (GlzLooks.palette.isLight) R.drawable.glztv_logo_stacked_ink else R.drawable.glztv_logo_stacked
    val bug: Int get() = if (GlzLooks.palette.isLight) R.drawable.glztv_logo_bug_ink else R.drawable.glztv_logo_bug
}

enum class DtvNavTab(val label: String) {
    Home("Home"),
    Guide("Guide"),
    Sports("Sports"),
    Apps("Apps"),
    Movies("Movies"),
    Radio("Radio"),
    Weather("Weather"),
    SportsBar("Sports Bar")
}

object GlzTimeZoneSync {
    @Volatile
    var siteTimeZoneId: String? = null

    fun activeTimeZone(): java.util.TimeZone {
        val id = siteTimeZoneId?.trim()
        if (!id.isNullOrEmpty()) {
            val tz = java.util.TimeZone.getTimeZone(id)
            if (tz.id == id) return tz
        }
        return java.util.TimeZone.getDefault()
    }
}

private val dtvHourMinFmt = SimpleDateFormat("h:mm", Locale.getDefault())
private val dtvAmPmFmt = SimpleDateFormat("a", Locale.getDefault())

fun formatDtvCompactTime(millis: Long): String {
    val date = Date(millis)
    val tz = GlzTimeZoneSync.activeTimeZone()
    val hm = synchronized(dtvHourMinFmt) {
        dtvHourMinFmt.timeZone = tz
        dtvHourMinFmt.format(date)
    }
    val suffix = synchronized(dtvAmPmFmt) {
        dtvAmPmFmt.timeZone = tz
        dtvAmPmFmt.format(date)
    }
        .lowercase(Locale.getDefault())
        .firstOrNull()
        ?.toString()
        .orEmpty()
    return "$hm$suffix"
}

/**
 * Exposes active floating live mini-player actions to DtvTopCommandBar across every section
 * so D-pad users always have a direct, one-click path to expand or focus the floating PiP window.
 */
data class LivePipNavState(
    val channelNumber: String,
    val channelName: String,
    val muted: Boolean,
    val onExpand: () -> Unit,
    val onFocusPip: () -> Unit,
    val onToggleMute: () -> Unit,
    val onClose: () -> Unit
)

val LocalLivePipNav = androidx.compose.runtime.compositionLocalOf<LivePipNavState?> { null }

/** Logo + title + the few things Home needs at the top. The sections themselves are Home's big tiles. */
@Composable
fun DtvHomeHeader(
    title: String,
    nowMillis: Long,
    hasUpdate: Boolean,
    updateReady: Boolean,
    sportsBarEnabled: Boolean,
    onOpenSportsBar: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val viewport = LocalTvViewport.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(DtvChrome.ScreenBg)
            .padding(start = viewport.safeHorizontal.coerceAtLeast(24.dp), end = viewport.safeHorizontal.coerceAtLeast(24.dp), top = 16.dp, bottom = 4.dp)
            .height(38.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        GlzWordmark(29.dp)
        Text(
            title, color = DtvChrome.PrimaryText, fontSize = 23.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 18.dp).weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (sportsBarEnabled) TopBarItem(DtvNavTab.SportsBar.label, false, onOpenSportsBar)
            if (hasUpdate) TopBarItem(if (updateReady) "Restart to update" else "Update", false, onOpenUpdate, filled = true)
            TopBarItem(null, false, onOpenSettings) { tint -> Icon(Icons.Default.Settings, "Settings", tint = tint, modifier = Modifier.size(20.dp)) }
            Text(
                formatDtvCompactTime(nowMillis), color = DtvChrome.PrimaryText, fontSize = 19.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

@Composable
internal fun GlzWordmark(height: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Image(
            painter = painterResource(id = com.glztv.app.ui.theme.GlzLogo.horizontal),
            contentDescription = "GlzTV",
            contentScale = ContentScale.Fit,
            modifier = Modifier.height(height)
        )
        if (com.glztv.app.ui.components.LocalHolidayThemeEnabled.current) {
            Text("❄", color = com.glztv.app.ui.components.HolidayThemePalette.Gold, fontSize = 13.sp)
        }
    }
}

/** Top bar of every screen except Home: plain section names, the current one underlined, sitting on the picture. */
@Composable
fun DtvTopCommandBar(
    activeTab: DtvNavTab,
    nowMillis: Long,
    weather: WeatherInfo?,
    hasUpdate: Boolean = false,
    /** The update is downloaded: the chip reads "Restart to update". */
    updateReady: Boolean = false,
    showMoviesTab: Boolean = true,
    sportsBarKioskEnabled: Boolean = false,
    onSelectTab: (DtvNavTab) -> Unit,
    onOpenUpdate: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    livePipPillFocusRequester: FocusRequester? = null,
    modifier: Modifier = Modifier
) {
    val viewport = LocalTvViewport.current
    val horizontalPad = viewport.safeHorizontal.coerceAtLeast(24.dp)
    val livePipNav = LocalLivePipNav.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(if (viewport.isCompactHeight) 48.dp else 58.dp)
            .padding(start = horizontalPad, end = horizontalPad, top = if (viewport.isCompactHeight) 6.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            GlzWordmark(if (viewport.isCompactHeight) 23.dp else 27.dp)
            Spacer(Modifier.width(12.dp))
            // Radio opens from Apps (and Home), Weather from the temperature on the right.
            buildList {
                add(DtvNavTab.Home)
                add(DtvNavTab.Guide)
                add(DtvNavTab.Sports)
                if (showMoviesTab) add(DtvNavTab.Movies)
                add(DtvNavTab.Apps)
                if (sportsBarKioskEnabled) add(DtvNavTab.SportsBar)
            }.forEach { tab ->
                TopBarItem(
                    tab.label,
                    active = tab == activeTab || (tab == DtvNavTab.Apps && activeTab == DtvNavTab.Radio),
                    onClick = { onSelectTab(tab) }
                )
            }
            // The floating live player: OK expands it, Down moves into it.
            if (livePipNav != null) {
                TopBarItem(
                    if (livePipNav.channelNumber.isNotBlank()) "Live ${livePipNav.channelNumber}" else "Live ${livePipNav.channelName.take(10)}",
                    active = false,
                    onClick = livePipNav.onExpand,
                    onDown = livePipNav.onFocusPip,
                    modifier = if (livePipPillFocusRequester != null) Modifier.focusRequester(livePipPillFocusRequester) else Modifier
                ) { Box(Modifier.size(7.dp).clip(CircleShape).background(DtvChrome.LiveRed)) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (hasUpdate) TopBarItem(if (updateReady) "Restart to update" else "Update", false, onOpenUpdate, filled = true)
            TopBarItem(
                weather?.let { "${it.temperature}°" } ?: DtvNavTab.Weather.label,
                active = activeTab == DtvNavTab.Weather,
                onClick = { onSelectTab(DtvNavTab.Weather) }
            )
            TopBarItem(null, false, onOpenSettings) { tint -> Icon(Icons.Default.Settings, "Settings", tint = tint, modifier = Modifier.size(18.dp)) }
            Text(
                formatDtvCompactTime(nowMillis), color = DtvChrome.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, modifier = Modifier.padding(start = 6.dp)
            )
        }
    }
}

@Composable
private fun TopBarItem(
    label: String?,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    onDown: (() -> Unit)? = null,
    icon: (@Composable (Color) -> Unit)? = null
) {
    var focused by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val fg = when {
        focused -> DtvChrome.OnAccent
        active || filled -> DtvChrome.PrimaryText
        else -> DtvChrome.SecondaryText
    }
    Row(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(GlzLooks.palette.radius))
            .background(if (focused) DtvChrome.ElectricBlue else if (filled) GlzLooks.palette.surface else Color.Transparent)
            .drawBehind {
                if (active && !focused) {
                    val inset = 10.dp.toPx()
                    val h = 2.dp.toPx()
                    drawRect(DtvChrome.ElectricBlue, Offset(inset, size.height - h - 2.dp.toPx()), Size(size.width - inset * 2, h))
                }
            }
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { e ->
                if (e.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                when (e.nativeKeyEvent.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> { onClick(); true }
                    KeyEvent.KEYCODE_DPAD_DOWN -> if (onDown != null) { onDown(); true } else false
                    else -> false
                }
            }
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = if (label == null) 7.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        icon?.invoke(fg)
        if (label != null) Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private val ACRONYMS = setOf(
    "NFL", "NBA", "MLB", "NHL", "MLS", "UFC", "MMA", "PPV", "NCAA", "NCAAF", "NCAAB", "WNBA", "EPL", "UCL", "MX", "F1", "NASCAR", "UEFA",
    "ESPN", "HBO", "CNN", "ABC", "CBS", "NBC", "HD", "UHD", "4K", "TV", "US", "USA", "UK", "PR", "GLZ", "FM", "AM", "R&B", "EDM", "UV", "DJ"
)

/** "ALL GAMES" → "All games"; names that aren't all capitals, and acronyms, stay as they are. */
fun String.sentenceCase(): String {
    val words = trim().split(" ")
    if (words.any { w -> w.any { it.isLowerCase() } }) return trim()
    val first = words.indexOfFirst { w -> w.any { it.isLetterOrDigit() } }
    return words.mapIndexed { i, w ->
        when {
            w.trim(',', '.', ':', '(', ')') in ACRONYMS -> w
            i == first -> w.lowercase().replaceFirstChar { it.titlecase() }
            else -> w.lowercase()
        }
    }.joinToString(" ")
}

/** Row of filter chips (movie genres, radio genres, leagues). */
@Composable
fun DtvSegmentedStripBar(
    items: List<String>,
    selectedItem: String,
    onSelect: (String) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val pad = LocalTvViewport.current.safeHorizontal.coerceAtLeast(28.dp)
    Row(modifier.fillMaxWidth().height(50.dp), verticalAlignment = Alignment.CenterVertically) {
        LazyRow(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(start = pad, end = 12.dp)
        ) {
            items(items, key = { "dtv-strip-$it" }) { item -> StripChip(item.sentenceCase(), item.equals(selectedItem, ignoreCase = true)) { onSelect(item) } }
        }
        if (trailing != null) Box(Modifier.padding(end = pad)) { trailing() }
    }
}

@Composable
private fun StripChip(label: String, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(GlzLooks.palette.radius))
            .background(if (focused) DtvChrome.ElectricBlue else if (selected) DtvChrome.FocusFill else DtvChrome.CardFill)
            .tvPressable({ focused = it }, onClick)
            .padding(horizontal = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            color = if (focused) DtvChrome.OnAccent else if (selected) DtvChrome.ElectricBlueSoft else DtvChrome.PrimaryText
        )
    }
}

@Composable
fun DtvSectionHeader(
    title: String,
    trailing: String? = null,
    showLiveDot: Boolean = false,
    horizontalPad: Dp = 28.dp
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = horizontalPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showLiveDot) Box(Modifier.size(7.dp).clip(CircleShape).background(DtvChrome.LiveRed))
        Text(
            title.sentenceCase(), color = DtvChrome.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold,
            maxLines = 1, modifier = Modifier.weight(1f)
        )
        if (!trailing.isNullOrBlank()) Text(trailing.sentenceCase(), color = DtvChrome.SecondaryText, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
fun DtvActionButton(
    label: String,
    primary: Boolean = false,
    showPlayIcon: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val fg = if (focused) DtvChrome.OnAccent else DtvChrome.PrimaryText
    Row(
        modifier
            .height(38.dp)
            .clip(RoundedCornerShape(GlzLooks.palette.radius))
            .background(if (focused) DtvChrome.ElectricBlue else if (primary) DtvChrome.FocusFill else DtvChrome.CellFill)
            .tvPressable({ focused = it }, onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showPlayIcon) Icon(Icons.Default.PlayArrow, null, tint = fg, modifier = Modifier.size(18.dp))
        Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun DtvProgressBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(3.dp)
            .background(DtvChrome.PrimaryText.copy(alpha = 0.14f))
    ) {
        if (progress > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .fillMaxHeight()
                    .background(DtvChrome.ElectricBlue)
            )
        }
    }
}

/** How a [DtvBadge] is drawn: solid color, a translucent tint of it, or an outline. */
enum class DtvBadgeStyle { Filled, Tint, Outline }

/**
 * Shared Bluebird broadcast badge (LIVE, FINAL, game clock, network, traffic severity/delay,
 * flight status, Guide metadata). Matches Ticker v2 geometry: 22 dp default height, 4 dp corners,
 * Barlow Condensed 14 sp ExtraBold.
 */
@Composable
fun DtvBadge(
    text: String,
    color: Color,
    style: DtvBadgeStyle = DtvBadgeStyle.Filled,
    textColor: Color? = null,
    dot: Boolean = false,
    height: Dp = 22.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(4.dp)
    val surface = when (style) {
        DtvBadgeStyle.Filled -> Modifier.clip(shape).background(color)
        DtvBadgeStyle.Tint -> Modifier.clip(shape).background(color.copy(alpha = 0.16f))
        DtvBadgeStyle.Outline -> Modifier.clip(shape).border(1.dp, color, shape)
    }
    val fg = textColor ?: when (style) {
        DtvBadgeStyle.Filled -> if (color.luminance() > 0.45f) Color(0xFF1A1300) else Color.White
        DtvBadgeStyle.Tint -> color
        DtvBadgeStyle.Outline -> if (GlzLooks.palette.isLight) DtvChrome.SecondaryText else Color(0xFFC9D1DC)
    }
    val fontSp = if (height < 21.dp) 12.sp else 14.sp
    Row(
        modifier = modifier
            .height(height)
            .then(surface)
            .padding(horizontal = if (height < 21.dp) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (dot) {
            Box(
                Modifier
                    .size(if (height < 21.dp) 6.dp else 7.dp)
                    .clip(CircleShape)
                    .background(fg)
            )
        }
        Text(
            text = text,
            color = fg,
            fontFamily = BarlowCondensedFontFamily,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
            style = TextStyle(
                fontSize = fontSp,
                lineHeight = fontSp,
                letterSpacing = 0.6.sp,
                platformStyle = PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both)
            )
        )
    }
}
