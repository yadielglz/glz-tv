package com.glztv.app.ui.mobile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glztv.app.Channel
import com.glztv.app.EpgGuide
import com.glztv.app.Programme
import com.glztv.app.RadioStation
import com.glztv.app.data.SportsChannelMatcher
import com.glztv.app.data.SportsGame
import com.glztv.app.ui.components.ChannelMark
import com.glztv.app.ui.components.LookProgress
import com.glztv.app.ui.i18n.LocalGlzStrings
import com.glztv.app.ui.theme.BarlowFontFamily
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvOnVideo
import com.glztv.app.ui.theme.sentenceCase

/** The phone app's shared pieces. Colors always come from the current look, so Caribe and Night both work. */

internal val isSpanish: Boolean
    @Composable get() = LocalGlzStrings.current.languageCode == "es"

/** The phone screens' words, in the app's language. */
@Composable
internal fun tr(en: String, es: String): String = if (isSpanish) es else en

internal val MobCard = RoundedCornerShape(14.dp)
internal val MobControl = RoundedCornerShape(12.dp)
internal val MobGutter = 16.dp

/** Lets a sideways list inside padded content run to the screen's edges; give the list [MobGutter] of its own padding. */
internal fun Modifier.bleed(): Modifier = layout { measurable, constraints ->
    val extra = (MobGutter * 2).roundToPx()
    val wide = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
    layout(constraints.maxWidth, wide.height) { wide.place(-extra / 2, 0) }
}

/** Square button with an icon or a few characters, such as search, back or the temperature. */
@Composable
internal fun MobSquareButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    label: String? = null,
    description: String? = label,
    tint: Color = DtvChrome.PrimaryText
) {
    Box(
        modifier
            .height(44.dp)
            .clip(MobControl)
            .background(DtvChrome.CellFill)
            .clickable(onClickLabel = description, onClick = onClick)
            .padding(horizontal = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        if (icon != null) Icon(icon, description, tint = tint, modifier = Modifier.size(22.dp))
        if (label != null) Text(label, color = tint, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

/** Screen title with an optional way back and buttons at the end. */
@Composable
internal fun MobHeader(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = MobGutter, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (onBack != null) MobSquareButton(onBack, icon = Icons.AutoMirrored.Filled.ArrowBack, description = tr("Back", "Atrás"))
        Text(
            title, color = DtvChrome.PrimaryText, fontSize = 25.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
        )
        actions()
    }
}

@Composable
internal fun MobSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = DtvChrome.PrimaryText, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = modifier)
}

@Composable
internal fun MobNote(text: String, modifier: Modifier = Modifier) {
    Text(text, color = DtvChrome.SecondaryText, fontSize = 15.sp, lineHeight = 21.sp, modifier = modifier)
}

@Composable
internal fun MobChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .height(40.dp)
            .clip(MobControl)
            .background(if (selected) DtvChrome.ElectricBlue else DtvChrome.CellFill)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label, color = if (selected) DtvChrome.OnAccent else DtvChrome.SecondaryText,
            fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1
        )
    }
}

/** One scrolling row of chips; [label] turns an item into its text. */
@Composable
internal fun <T : Any> MobChipRow(
    items: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    onSelect: (T) -> Unit
) {
    LazyRow(
        modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = MobGutter),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(items) { item -> MobChip(label(item), item == selected) { onSelect(item) } }
    }
}

@Composable
internal fun categoryLabel(id: String): String = when (id) {
    FILTER_ALL -> tr("All", "Todos")
    FILTER_FAVORITES -> tr("Favorites", "Favoritos")
    FILTER_EVENTS -> tr("Live events", "Eventos en vivo")
    else -> id.sentenceCase()
}

/** Full button. [primary] is the one main action on a card. */
@Composable
internal fun MobButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    enabled: Boolean = true
) {
    val fg = if (primary) DtvChrome.OnAccent else DtvChrome.PrimaryText
    Row(
        modifier
            .heightIn(min = 46.dp)
            .clip(MobControl)
            .background(if (primary) DtvChrome.ElectricBlue else DtvChrome.FocusFill)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        val alpha = if (enabled) 1f else 0.5f
        if (icon != null) Icon(icon, null, tint = fg.copy(alpha = alpha), modifier = Modifier.size(20.dp))
        Text(label, color = fg.copy(alpha = alpha), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Rounded card. */
@Composable
internal fun MobCardBox(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(MobCard)
            .background(DtvChrome.CellFill)
            .then(if (selected) Modifier.border(2.dp, DtvChrome.ElectricBlue, MobCard) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        content = content
    )
}

@Composable
internal fun MobSearchField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(MobControl)
            .background(DtvChrome.CellFill)
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(Icons.Default.Search, null, tint = DtvChrome.SecondaryText, modifier = Modifier.size(20.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text(hint, color = DtvChrome.SecondaryText, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = DtvChrome.PrimaryText, fontSize = 16.sp, fontFamily = BarlowFontFamily),
                cursorBrush = SolidColor(DtvChrome.ElectricBlue),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (value.isNotEmpty()) {
            IconButton(onClick = { onChange("") }) {
                Icon(Icons.Default.Close, tr("Clear", "Borrar"), tint = DtvChrome.SecondaryText, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun ChannelBox(channel: Channel, guide: EpgGuide?, size: Dp = 46.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(DtvChrome.LogoFill).padding(5.dp),
        contentAlignment = Alignment.Center
    ) { ChannelMark(channel, guide, Modifier.fillMaxSize(), textSize = 13.sp) }
}

@Composable
internal fun StationBox(station: RadioStation, size: Dp = 46.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(DtvChrome.LogoFill),
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.Default.Radio, null, tint = DtvOnVideo.SecondaryText, modifier = Modifier.size(size * 0.45f))
        if (!station.logoUrl.isNullOrBlank()) {
            AsyncImage(station.logoUrl, station.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
    }
}

@Composable
internal fun FavoriteStar(on: Boolean, offTint: Color = DtvChrome.MutedText, onTint: Color = DtvChrome.Gold, onToggle: () -> Unit) {
    IconButton(onClick = onToggle, modifier = Modifier.size(44.dp)) {
        Icon(
            if (on) Icons.Default.Star else Icons.Default.StarBorder,
            if (on) tr("Remove favorite", "Quitar favorito") else tr("Add favorite", "Añadir favorito"),
            tint = if (on) onTint else offTint,
            modifier = Modifier.size(22.dp)
        )
    }
}

/** "1203 TNT" */
internal fun channelLine(channel: Channel): String =
    listOf(channel.number.trim(), channel.name.trim()).filter { it.isNotEmpty() }.joinToString(" ")

internal fun progressOf(programme: Programme?, now: Long): Float? = programme?.let {
    ((now - it.startMillis).toFloat() / (it.endMillis - it.startMillis).coerceAtLeast(1L)).coerceIn(0f, 1f)
}

/** What a channel row says for the moment [at]: the show, its progress, and what follows. */
internal data class ChannelNow(val title: String, val programme: Programme?, val next: Programme?)

@Composable
internal fun rememberChannelNow(channel: Channel, guide: EpgGuide, games: List<SportsGame>, at: Long): ChannelNow {
    val noInfo = tr("No guide information", "Sin información de guía")
    return remember(channel, guide, games, at, noInfo) {
        val on = guide.nowProgrammeForChannel(channel, at)
        val named = SportsChannelMatcher.resolveChannelShowTitle(channel, guide, games, at)
        // Without a listing the matcher answers with the category's name, which says nothing about the show.
        val title = if (on == null && (named == channel.group || named == "Live Broadcast")) noInfo else named
        ChannelNow(title, on, guide.nextProgrammeForChannel(channel, on?.endMillis ?: at))
    }
}

/** A channel with its show, used by Home, search and the player's list. */
@Composable
internal fun ChannelRow(
    channel: Channel,
    guide: EpgGuide,
    games: List<SportsGame>,
    now: Long,
    detail: String,
    favorite: Boolean,
    selected: Boolean = false,
    onToggleFavorite: (() -> Unit)?,
    onClick: () -> Unit
) {
    val on = rememberChannelNow(channel, guide, games, now)
    MobCardBox(selected = selected, onClick = onClick) {
        Row(
            Modifier.fillMaxWidth().padding(start = 13.dp, top = 11.dp, bottom = 11.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ChannelBox(channel, guide)
            Column(Modifier.weight(1f)) {
                Text(on.title, color = DtvChrome.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(detail, color = DtvChrome.SecondaryText, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                progressOf(on.programme, now)?.let { LookProgress(it, Modifier.padding(top = 7.dp).fillMaxWidth()) }
            }
            if (onToggleFavorite != null) FavoriteStar(favorite, onToggle = onToggleFavorite)
            else Box(Modifier.size(7.dp))
        }
    }
}
