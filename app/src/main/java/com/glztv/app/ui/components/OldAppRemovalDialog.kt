package com.glztv.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.glztv.app.ui.i18n.LocalGlzStrings
import com.glztv.app.ui.theme.DtvChrome
import kotlinx.coroutines.delay

/** Codename relevo: the new app is set up, so the old one can go. Android asks once more after "Uninstall it". */
@Composable
fun OldAppRemovalDialog(onRemove: () -> Unit, onLater: () -> Unit) {
    val es = LocalGlzStrings.current.languageCode == "es"
    val firstFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(120L)
        runCatching { firstFocus.requestFocus() }
    }
    BackHandler(onBack = onLater)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.keepDpadInside().width(560.dp).clip(RoundedCornerShape(16.dp)).background(DtvChrome.CardFill).padding(horizontal = 32.dp, vertical = 30.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                if (es) "¿Quitar el GLZ TV viejo?" else "Remove the old GLZ TV?",
                color = DtvChrome.PrimaryText, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold
            )
            Text(
                if (es) "Este TV ya está configurado en la app nueva. La vieja sigue instalada y puede abrirse sola cuando el TV prende."
                else "This TV is set up on the new app. The old one is still installed, and it can open by itself when the TV starts.",
                color = DtvChrome.SecondaryText, fontSize = 17.sp, lineHeight = 25.sp
            )
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LookChip(if (es) "Desinstalarla" else "Uninstall it", onRemove, Modifier.focusRequester(firstFocus), height = 46.dp, fontSize = 17.sp)
                LookChip(if (es) "Más tarde" else "Later", onLater, height = 46.dp, fontSize = 17.sp)
            }
        }
    }
}
