package com.glztv.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.Channel
import com.glztv.app.EpgCategoryBucket
import com.glztv.app.Programme
import com.glztv.app.model.WeatherInfo
import com.glztv.app.resolveEpgCategoryBucket
import com.glztv.app.ui.screens.HomeLiveState
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLayout
import com.glztv.app.ui.theme.GlzLayouts
import com.glztv.app.ui.theme.GlzWordmark
import com.glztv.app.ui.theme.formatDtvCompactTime
import kotlinx.coroutines.delay

/** What the themes other than Caribe share: colors per kind of show, the page header, mute and stop, first focus. */
enum class ShowKind(val label: String, val color: Color) {
    Sports("Sports", Color(0xFF2FAE63)),
    Shows("Shows", Color(0xFF6FB0FF)),
    Movies("Movies", Color(0xFFB48CF0)),
    Home("Home and food", Color(0xFFE8964A)),
    News("News", Color(0xFFF0716B))
}

private val HOME_WORDS = Regex("\\b(home|house|garden|hgtv|food|cook\\w*|kitchen|recipe|cocina|hogar|baking|diy)\\b", RegexOption.IGNORE_CASE)

fun showKind(programme: Programme, channel: Channel): ShowKind {
    fun of(category: String, group: String) = when (resolveEpgCategoryBucket(category, group)) {
        EpgCategoryBucket.SPORTS -> ShowKind.Sports
        EpgCategoryBucket.MOVIES -> ShowKind.Movies
        EpgCategoryBucket.NEWS -> ShowKind.News
        else -> null
    }
    // What the listing says comes first, then the title for news, then the kind of channel.
    return of(programme.category, "")
        ?: ShowKind.Home.takeIf { HOME_WORDS.containsMatchIn(programme.category) }
        ?: ShowKind.News.takeIf { Regex("\\b(news|noticias|noticiero)\\b", RegexOption.IGNORE_CASE).containsMatchIn(programme.title) }
        ?: of("", channel.group) ?: of("", channel.name)
        ?: ShowKind.Home.takeIf { HOME_WORDS.containsMatchIn("${channel.group} ${channel.name}") }
        ?: ShowKind.Shows
}

/** What a channel shows, or "No listing": without one the resolved title is only the name of its group. */
fun listedTitle(title: String, programme: Programme?, channel: Channel): String =
    title.takeUnless { it.isBlank() || (programme == null && (it == channel.group || it == "Live Broadcast")) } ?: "No listing"

/** True while Settings or another window covers the screen, which then must not take the focus. */
val LocalScreenCovered = compositionLocalOf { false }

/** Focus for a screen that just opened (or changed its layout, [key]): at once, or when what covers it closes. */
@Composable
fun FocusWhenOpen(target: FocusRequester, ready: Boolean = true, key: Any? = Unit, waitMillis: Long = 100L) {
    val covered = LocalScreenCovered.current
    var due by remember(key) { mutableStateOf(true) }
    LaunchedEffect(key, covered, ready) {
        if (due && !covered && ready) {
            delay(waitMillis)
            if (runCatching { target.requestFocus() }.isSuccess) due = false
        }
    }
}

/** Mute and stop for the channel that goes on playing on Home. */
@Composable
fun LivePlayingChips(state: HomeLiveState, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LookChip(
            null, state.onToggleMute, height = 28.dp, contentDescription = if (state.muted) "Unmute" else "Mute",
            icon = if (state.muted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp
        )
        LookChip(null, state.onStop, height = 28.dp, contentDescription = "Stop", icon = Icons.Default.Close)
    }
}

/** Title, weather and clock on top of a page whose menu stands at the side. */
@Composable
fun SideMenuHeader(title: String, now: Long, weather: WeatherInfo?, modifier: Modifier = Modifier, extra: @Composable () -> Unit = {}) {
    Row(modifier.height(33.dp), verticalAlignment = Alignment.CenterVertically) {
        // Coqui's menu has no room for the logo.
        if (GlzLayouts.current == GlzLayout.Coqui) {
            GlzWordmark(25.dp)
            Spacer(Modifier.width(15.dp))
        }
        Text(
            title, color = DtvChrome.PrimaryText, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        extra()
        if (weather != null) {
            val (icon, tint) = resolveDtvWeatherVisual(weather.weatherCode, isLocalNight())
            Icon(icon, null, tint = weatherTintForLook(tint), modifier = Modifier.padding(start = 16.dp).size(19.dp))
            Text("${weather.temperature}°", color = DtvChrome.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
        }
        Text(formatDtvCompactTime(now), color = DtvChrome.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp))
    }
}
