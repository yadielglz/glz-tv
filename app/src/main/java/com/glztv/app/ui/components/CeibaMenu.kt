package com.glztv.app.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsFootball
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.ViewList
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.DtvNavTab
import com.glztv.app.ui.theme.GlzLooks
import com.glztv.app.ui.theme.GlzWordmark

/** `ceiba`'s menu: always open, with names. Sections that aren't in use on this TV are left out. */
@Composable
fun CeibaMenu(
    active: DtvNavTab,
    showMovies: Boolean,
    sportsBarEnabled: Boolean,
    /** "Restart to update" or "Update"; null when there's nothing new. */
    updateLabel: String?,
    onSelect: (DtvNavTab) -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier
            .width(153.dp)
            .fillMaxHeight()
            .background(GlzLooks.palette.bar)
            .padding(start = 14.dp, end = 12.dp, top = 21.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(Modifier.height(33.dp).padding(start = 10.dp), contentAlignment = Alignment.CenterStart) { GlzWordmark(27.dp) }
        Spacer(Modifier.height(10.dp))
        ceibaMenuTabs(showMovies, sportsBarEnabled).forEach { tab ->
            MenuItem(tab.label, tab.menuIcon(), tab == active) { onSelect(tab) }
        }
        MenuItem("Settings", Icons.Outlined.Settings, false, onOpenSettings)
        if (updateLabel != null) {
            Spacer(Modifier.weight(1f))
            MenuItem(updateLabel, Icons.Outlined.SystemUpdate, false, onOpenUpdate)
        }
    }
}

internal fun ceibaMenuTabs(showMovies: Boolean, sportsBarEnabled: Boolean): List<DtvNavTab> = listOfNotNull(
    DtvNavTab.Home, DtvNavTab.Guide, DtvNavTab.Sports,
    DtvNavTab.Movies.takeIf { showMovies },
    DtvNavTab.Apps,
    DtvNavTab.SportsBar.takeIf { sportsBarEnabled }
)

private fun DtvNavTab.menuIcon(): ImageVector = when (this) {
    DtvNavTab.Home -> Icons.Outlined.Home
    DtvNavTab.Guide -> Icons.Outlined.ViewList
    DtvNavTab.Sports -> Icons.Outlined.SportsFootball
    DtvNavTab.Movies -> Icons.Outlined.Movie
    DtvNavTab.SportsBar -> Icons.Outlined.LiveTv
    else -> Icons.Outlined.Apps
}

@Composable
private fun MenuItem(label: String, icon: ImageVector, selected: Boolean, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val palette = GlzLooks.palette
    val text = when {
        focused -> palette.onAccent
        selected -> palette.accent
        else -> palette.primaryText
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(palette.radius))
            .background(if (focused) palette.accent else if (selected) palette.surfaceFocus else Color.Transparent)
            .tvPressable({ focused = it }, onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, null, tint = text, modifier = Modifier.size(20.dp))
        Text(
            label, color = text, fontSize = if (label.length > 10) 13.sp else 16.sp, lineHeight = 15.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}
