package com.glztv.app.ui.components

import com.glztv.app.ui.theme.DtvChrome
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * High-contrast Material 3 Google TV focusable action pill shared across TV, Weather, Radio, and Settings.
 */
@Composable
fun GlzSectionActionButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = false,
    enabled: Boolean = true,
    accent: Color = MaterialTheme.colorScheme.primary,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val bg = when {
        !enabled -> DtvChrome.CellFill.copy(alpha = 0.45f)
        focused -> DtvChrome.ElectricBlue
        primary -> DtvChrome.FocusFill
        else -> DtvChrome.CellFill
    }
    val fg = when {
        !enabled -> Color(0xFF9AA0A6).copy(alpha = 0.5f)
        focused -> DtvChrome.OnAccent
        else -> DtvChrome.PrimaryText
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.tvFocusableWithPhysics(
            shape = shape,
            focusedScale = 1.05f,
            glowColor = accent,
            onFocusChange = { focused = it }
        ),
        shape = shape,
        color = bg,
        contentColor = fg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}
