package com.glztv.app.ui.screens

import android.view.KeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.launcher.LauncherAppItem
import com.glztv.app.launcher.toSafeImageBitmap
import com.glztv.app.model.EntertainmentApp
import com.glztv.app.ui.components.FocusWhenOpen
import com.glztv.app.ui.components.IndexMenu
import com.glztv.app.ui.components.PanelAction
import com.glztv.app.ui.components.focusRing
import com.glztv.app.ui.components.numberKey
import com.glztv.app.ui.components.tvHoldable
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.GlzModuleTheme
import com.glztv.app.ui.theme.LocalTvViewport
import kotlinx.coroutines.delay

internal val GlzRadioGreen = Color(0xFF14663A)

/** GLZ Radio, an app of this TV, or one that the Hub offers. */
internal data class AppTile(
    val key: String, val label: String, val color: Color, val favorite: Boolean = false, val hidden: Boolean = false,
    val installed: LauncherAppItem? = null, val managed: EntertainmentApp? = null
)

/** Favorites first, then GLZ Radio, then the rest in the order they came. The Dial numbers them like this. */
internal fun appTiles(installed: List<LauncherAppItem>, managed: List<EntertainmentApp>, showInstalled: Boolean): List<AppTile> {
    val apps = if (showInstalled) installed.map { AppTile(it.packageName, it.label, it.accent, it.isFavorite, it.isHidden, installed = it) }
    else managed.map { AppTile(it.packageName, it.name, it.accent, managed = it) }
    val (favorites, others) = apps.partition { it.favorite }
    return favorites + AppTile("glz-radio", "GLZ Radio", GlzRadioGreen) + others
}

internal class AppActions(
    val open: (AppTile) -> Unit, val menu: (LauncherAppItem) -> Unit, val favorite: (LauncherAppItem) -> Unit,
    val hide: (LauncherAppItem) -> Unit, val details: (LauncherAppItem) -> Unit, val uninstall: (LauncherAppItem) -> Unit
)

@Composable
internal fun ThemedApps(theme: GlzModuleTheme, tiles: List<AppTile>, actions: AppActions, topBar: (@Composable () -> Unit)?, menuOpen: Boolean = false) {
    val pad = LocalTvViewport.current.safeHorizontal.coerceAtLeast(28.dp)
    val shown = remember(tiles) { tiles.filterNot { it.hidden } }
    // The first app takes the focus, and later the one whose menu was open, if it is still there.
    val focus = remember { FocusRequester() }
    var menuFor by remember { mutableStateOf<String?>(null) }
    val focusKey = shown.firstOrNull { it.key == menuFor }?.key ?: shown.first().key
    FocusWhenOpen(focus)
    LaunchedEffect(menuOpen) {
        if (!menuOpen && menuFor != null) {
            delay(100L)
            runCatching { focus.requestFocus() }
        }
    }
    val withMenu = remember(actions) {
        AppActions(actions.open, { menuFor = it.packageName; actions.menu(it) }, actions.favorite, actions.hide, actions.details, actions.uninstall)
    }
    fun focusOn(tile: AppTile) = if (tile.key == focusKey) Modifier.focusRequester(focus) else Modifier
    Column(Modifier.fillMaxSize()) {
        topBar?.invoke()
        when (theme) {
            GlzModuleTheme.Index -> IndexApps(tiles, shown, actions, pad, ::focusOn)
            GlzModuleTheme.Dial -> DialApps(shown, withMenu, pad, ::focusOn)
            else -> StageApps(shown, withMenu, pad, ::focusOn)
        }
    }
}

/** The same cards as in Standard. The size comes from [modifier]. */
@Composable
private fun AppCard(tile: AppTile, actions: AppActions, modifier: Modifier, onHold: ((LauncherAppItem) -> Unit)? = null) = when {
    tile.installed != null -> DtvAppsInstalledCard(tile.installed, modifier, { actions.open(tile) }, { (onHold ?: actions.menu)(tile.installed) })
    tile.managed != null -> DtvAppsManagedCard(tile.managed, modifier) { actions.open(tile) }
    else -> GlzRadioCard(modifier) { actions.open(tile) }
}

private fun openHint(tile: AppTile) = if (tile.installed != null) "OK opens it  ·  Hold OK for favorites, hide and more" else "OK opens it"

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) =
    Text(text, color = DtvChrome.PrimaryText, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, modifier = modifier)

// Stage

@Composable
private fun StageApps(tiles: List<AppTile>, actions: AppActions, pad: Dp, focusOn: (AppTile) -> Modifier) {
    val favorites = tiles.count { it.favorite }
    // Without favorites the first row is just the first apps, still in big.
    val big = if (favorites > 0) favorites else 4.coerceAtMost(tiles.size)
    var shownKey by remember { mutableStateOf<String?>(null) }
    val shown = tiles.firstOrNull { it.key == shownKey } ?: tiles.first()
    val color by animateColorAsState(lerp(shown.color, Color.Black, 0.38f), label = "apps-stage")
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).height(if (LocalTvViewport.current.isCompactHeight) 84.dp else 118.dp).background(color).padding(horizontal = pad),
        verticalArrangement = Arrangement.Center
    ) {
        Text(shown.label, color = Color.White, fontSize = 42.sp, lineHeight = 46.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(openHint(shown), color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Medium, maxLines = 1)
    }
    LazyVerticalGrid(
        GridCells.Fixed(12), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = pad, end = pad, top = 14.dp, bottom = 26.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (favorites > 0) item(key = "label-favorites", span = { GridItemSpan(12) }) { Label("Favorites") }
        fun row(row: List<AppTile>, span: Int, height: Dp) = gridItems(row, key = { it.key }, span = { GridItemSpan(span) }) { tile ->
            AppCard(tile, actions, Modifier.height(height).onFocusChanged { if (it.isFocused) shownKey = tile.key }.then(focusOn(tile)))
        }
        row(tiles.take(big), 3, 118.dp)
        if (favorites > 0) item(key = "label-all", span = { GridItemSpan(12) }) { Label("All apps", Modifier.padding(top = 4.dp)) }
        row(tiles.drop(big), 2, 80.dp)
    }
}

// Index

private enum class AppGroup(val label: String) { All("All apps"), Favorites("Favorites"), Hidden("Hidden") }

@Composable
private fun IndexApps(all: List<AppTile>, shown: List<AppTile>, actions: AppActions, pad: Dp, focusOn: (AppTile) -> Modifier) {
    var wanted by remember { mutableStateOf(AppGroup.All) }
    fun of(group: AppGroup) = when (group) {
        AppGroup.All -> shown
        AppGroup.Favorites -> shown.filter { it.favorite }
        AppGroup.Hidden -> all.filter { it.hidden }
    }
    val groups = AppGroup.values().filter { of(it).isNotEmpty() }
    val group = wanted.takeIf { it in groups } ?: AppGroup.All
    val tiles = of(group)
    var itemKey by remember { mutableStateOf<String?>(null) }
    // Also one that has just left the group, so that its buttons stay until the focus moves on.
    val item = all.firstOrNull { it.key == itemKey } ?: tiles.first()
    val menuFocus = remember { FocusRequester() }
    val panelFocus = remember { FocusRequester() }
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = pad, end = pad, top = 10.dp)) {
        val narrow = maxWidth < 800.dp
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            if (groups.size > 1) IndexMenu(groups, group, { it.label }, { wanted = it; itemKey = null }, menuFocus, Modifier.width(if (narrow) 120.dp else 150.dp).fillMaxHeight())
            key(group) {
                LazyVerticalGrid(
                    GridCells.Adaptive(130.dp), Modifier.weight(1f).fillMaxHeight(), contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 24.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    gridItems(tiles, key = { it.key }) { tile ->
                        AppCard(
                            tile, actions,
                            Modifier.height(92.dp).onFocusChanged { if (it.isFocused) itemKey = tile.key }.then(focusOn(tile)),
                            // The way to the buttons that doesn't pass over the other apps, which would change what they are for.
                            onHold = { runCatching { panelFocus.requestFocus() } }
                        )
                    }
                }
            }
            Column(
                Modifier.width(if (narrow) 226.dp else 268.dp).fillMaxHeight().padding(top = 6.dp, bottom = 20.dp)
                    .clip(RoundedCornerShape(GlzLooks.palette.cardRadius)).background(DtvChrome.CardFill)
            ) {
                Column(
                    Modifier.fillMaxWidth().height(108.dp).background(lerp(item.color, Color.Black, 0.3f)).padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
                ) {
                    AppIcon(item, 46.dp)
                    Text(item.label, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    val app = item.installed
                    Text(
                        if (app != null) "OK opens it. Hold OK for these:" else "OK opens it.", color = DtvChrome.SecondaryText, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold, maxLines = 2, modifier = Modifier.padding(bottom = 2.dp)
                    )
                    if (app != null) {
                        PanelAction("Open", { actions.open(item) }, Modifier.focusRequester(panelFocus))
                        PanelAction(if (app.isFavorite) "Remove from favorites" else "Add to favorites", { actions.favorite(app) })
                        PanelAction(if (app.isHidden) "Show again" else "Hide", { actions.hide(app) })
                        PanelAction("App info", { actions.details(app) })
                        if (!app.isSystemApp) PanelAction("Uninstall", { actions.uninstall(app) })
                    }
                }
            }
        }
    }
}

// Dial

@Composable
private fun DialApps(tiles: List<AppTile>, actions: AppActions, pad: Dp, focusOn: (AppTile) -> Modifier) {
    val keys = tiles.take(9)
    val more = tiles.drop(9)
    Row(
        Modifier.fillMaxSize().padding(start = pad, end = pad, top = 12.dp).onPreviewKeyEvent { event ->
            val tile = numberKey(event.nativeKeyEvent.keyCode)?.let { keys.getOrNull(it - 1) } ?: return@onPreviewKeyEvent false
            if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && event.nativeKeyEvent.repeatCount == 0) actions.open(tile)
            true
        },
        horizontalArrangement = Arrangement.spacedBy(28.dp)
    ) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label("Press a number to open")
            for (row in 0 until 3) Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (column in 0 until 3) {
                    val i = row * 3 + column
                    val tile = keys.getOrNull(i)
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        if (tile != null) key(tile.key) {
                            AppCard(tile, actions, Modifier.fillMaxHeight().then(focusOn(tile)))
                            Box(Modifier.padding(8.dp).size(30.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.62f)), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.width(232.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Label(if (more.isEmpty()) "" else "More apps")
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 4.dp, end = 4.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(more, key = { it.key }) { tile -> AppRow(tile, actions) }
            }
            if (tiles.any { it.installed != null }) Text(
                "Favorites get the first numbers. Hold OK on an app to make it one.", color = DtvChrome.SecondaryText, fontSize = 14.sp, lineHeight = 19.sp,
                fontWeight = FontWeight.Medium, modifier = Modifier.padding(bottom = 24.dp)
            )
        }
    }
}

@Composable
private fun AppRow(tile: AppTile, actions: AppActions) {
    var focused by remember { mutableStateOf(false) }
    val radius = GlzLooks.palette.cardRadius
    Row(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .focusRing(focused, radius)
            .clip(RoundedCornerShape(radius))
            .background(if (focused) DtvChrome.FocusFill else DtvChrome.CardFill)
            .tvHoldable({ focused = it }, { actions.open(tile) }, tile.installed?.let { app -> { actions.menu(app) } })
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppIcon(tile, 34.dp)
        Text(tile.label, color = DtvChrome.PrimaryText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The app's icon, or its color. */
@Composable
private fun AppIcon(tile: AppTile, size: Dp) {
    val icon = remember(tile.key) { tile.installed?.icon?.toSafeImageBitmap(144, 144) }
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.24f)).background(if (icon == null) tile.color else Color.Transparent), contentAlignment = Alignment.Center) {
        if (icon != null) Image(icon, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        else if (tile.managed == null) Icon(Icons.Default.Radio, null, tint = Color.White, modifier = Modifier.size(size * 0.6f))
        else Text(tile.label.take(1), color = Color.White, fontSize = (size.value * 0.5f).sp, fontWeight = FontWeight.Bold)
    }
}
