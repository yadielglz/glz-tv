package com.glztv.app.ui.screens

import com.glztv.app.ui.theme.GlzLooks
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.glztv.app.GuestExperience
import com.glztv.app.GuestService
import com.glztv.app.R
import com.glztv.app.ui.theme.DtvActionButton
import com.glztv.app.ui.theme.DtvChrome
import com.glztv.app.ui.theme.LocalTvViewport
import kotlinx.coroutines.delay

/**
 * Non-Scrollable DirecTV HD Viewer Profile Screen.
 *
 * - Flush DirecTV top header bar with Back/Close action.
 * - Broadcast Hero Banner with optional background bleed, viewer greeting,
 *   and inline borderless metadata (Unit, Start, End, Hours).
 * - Strong DirecTV divider separating the 2-column non-scrollable dashboard:
 *   - Left Column (46%): Wi-Fi & Connectivity + Network Notice / Support.
 *   - Right Column (54%): Info & Support quick links.
 */
@Composable
fun GuestProfileScreen(
    guestName: String,
    experience: GuestExperience,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewport = LocalTvViewport.current
    val horizontalPad = viewport.safeHorizontal.coerceAtLeast(28.dp)
    val closeFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        delay(80)
        runCatching { closeFocus.requestFocus() }
    }

    val services = remember(experience) {
        buildList {
            experience.frontDesk?.takeIf { it.isNotBlank() }?.let {
                add(GuestService("Support", it, null))
            }
            addAll(experience.services)
        }
    }

    val displayGuest = guestName.trim()
        .takeIf { it.isNotEmpty() && !it.equals("Guest", ignoreCase = true) }
        ?: "Viewer"
    val propertyTitle = experience.propertyName.ifBlank { "GLZ TV" }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(DtvChrome.ScreenBg)
    ) {
        // ── 1. Flush DirecTV Top Bar ─────────────────────────────────────────────
        val barHeight = 64.dp
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                
                .padding(horizontal = horizontalPad),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(id = com.glztv.app.ui.theme.GlzLogo.horizontal),
                    contentDescription = "GlzTV",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.height(if (viewport.isCompactHeight) 22.dp else 25.dp)
                )
                Text(
                    text = "Profile",
                    color = DtvChrome.ElectricBlueSoft,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            DtvActionButton(
                label = "Close",
                primary = false,
                modifier = Modifier.focusRequester(closeFocus),
                onClick = onClose
            )
        }

        // ── 2. DirecTV Broadcast Guest Hero Banner ───────────────────────────────
        val heroHeight = if (viewport.isCompactHeight) 156.dp else 178.dp
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(heroHeight)
                .clipToBounds()
                .background(DtvChrome.ScreenBg)
        ) {
            val heroImg = experience.heroImageUrl?.takeIf { it.isNotBlank() }
            if (heroImg != null) {
                AsyncImage(
                    model = heroImg,
                    contentDescription = propertyTitle,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                colorStops = arrayOf(
                                    0.00f to DtvChrome.ScreenBg.copy(alpha = 0.91f),
                                    0.55f to DtvChrome.CardFill.copy(alpha = 0.80f),
                                    1.00f to DtvChrome.ScreenBg.copy(alpha = 0.90f)
                                )
                            )
                        )
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = horizontalPad, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                // Left: Guest Greeting & Property Identity
                Row(
                    modifier = Modifier.weight(1.1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    val logoUrl = experience.logoUrl?.takeIf { it.isNotBlank() }
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(GlzLooks.palette.cardRadius))
                            .background(DtvChrome.CellFill.copy(alpha = 0.80f))
                             ,
                        contentAlignment = Alignment.Center
                    ) {
                        if (logoUrl != null) {
                            AsyncImage(
                                model = logoUrl,
                                contentDescription = propertyTitle,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(6.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = DtvChrome.ElectricBlueSoft,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = propertyTitle,
                            color = DtvChrome.ElectricBlueSoft,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Welcome, $displayGuest",
                            color = DtvChrome.PrimaryText,
                            fontSize = if (viewport.isCompactHeight) 28.sp else 32.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = experience.welcomeMessage,
                            color = DtvChrome.SecondaryText,
                            fontSize = 15.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Right: Borderless Inline Subscriber Telemetry
                val stayMeta = buildList {
                    experience.roomNumber?.takeIf { it.isNotBlank() }?.let { add("Unit" to it) }
                    experience.arrivalDate?.takeIf { it.isNotBlank() }?.let { add("Start" to it) }
                    experience.departureDate?.takeIf { it.isNotBlank() }?.let { add("End" to it) }
                    experience.checkoutTime?.takeIf { it.isNotBlank() }?.let { add("Support hours" to it) }
                }
                if (stayMeta.isNotEmpty()) {
                    Row(
                        modifier = Modifier.weight(0.9f),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        stayMeta.forEachIndexed { idx, (label, value) ->
                            if (idx > 0) {
                                Box(
                                    Modifier
                                        .padding(horizontal = 14.dp)
                                        .width(1.dp)
                                        .height(34.dp)
                                        .background(DtvChrome.Divider.copy(alpha = 0.7f))
                                )
                            }
                            Column(
                                horizontalAlignment = Alignment.End,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = label,
                                    color = DtvChrome.MutedText,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = value,
                                    color = DtvChrome.PrimaryText,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Strong DirecTV Divider

        // ── 3. Non-Scrollable 2-Column Viewer Information Dashboard ──────────────
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = horizontalPad, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // LEFT COLUMN (46%): Wi-Fi Access + Network Notice
            Column(
                modifier = Modifier
                    .weight(0.46f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Wi-Fi Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(GlzLooks.palette.cardRadius))
                        .background(DtvChrome.CardGradient)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Wifi,
                            contentDescription = null,
                            tint = DtvChrome.ElectricBlueSoft,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Wi-Fi",
                            color = DtvChrome.PrimaryText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = experience.wifiName?.takeIf { it.isNotBlank() } ?: "Network Wi-Fi",
                        color = DtvChrome.PrimaryText,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = experience.wifiInstructions?.takeIf { it.isNotBlank() }
                            ?: "Connect to your network or contact support for access details.",
                        color = DtvChrome.SecondaryText,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Network Notice Card (fills remaining left column cleanly)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(GlzLooks.palette.cardRadius))
                        .background(DtvChrome.CardFill)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = DtvChrome.ElectricBlueSoft,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = (experience.noticeTitle?.takeIf { it.isNotBlank() } ?: "Good to know"),
                            color = DtvChrome.PrimaryText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = experience.noticeBody?.takeIf { it.isNotBlank() }
                            ?: "Press Back on the remote at any time to return to Home.",
                        color = DtvChrome.SecondaryText,
                        fontSize = 15.sp,
                        lineHeight = 21.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }


            // RIGHT COLUMN (54%): Info & Support
            Column(
                modifier = Modifier
                    .weight(0.54f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Info and support",
                        color = DtvChrome.PrimaryText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (services.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(GlzLooks.palette.cardRadius))
                            .background(DtvChrome.CardFill)
                            .padding(20.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "All set to watch",
                                color = DtvChrome.PrimaryText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Support contacts and helpful quick links configured in GLZ Hub will appear here.",
                                color = DtvChrome.SecondaryText,
                                fontSize = 15.sp,
                                lineHeight = 21.sp
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(GlzLooks.palette.cardRadius))
                            .background(DtvChrome.CardFill)
                    ) {
                        val visibleServices = services.take(5)
                        visibleServices.forEachIndexed { idx, svc ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = svc.title,
                                        color = DtvChrome.PrimaryText,
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    svc.subtitle?.takeIf { it.isNotBlank() }?.let { sub ->
                                        Text(
                                            text = sub,
                                            color = DtvChrome.SecondaryText,
                                            fontSize = 15.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                svc.actionUrl?.takeIf { it.isNotBlank() }?.let { url ->
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        text = url.removePrefix("https://").removePrefix("http://"),
                                        color = DtvChrome.ElectricBlueSoft,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (idx < visibleServices.lastIndex) {
                            }
                        }
                    }
                }
            }
        }
    }
}
