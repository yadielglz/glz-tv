package com.glztv.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.glztv.app.R

private val BarlowBody = FontFamily(
    Font(R.font.barlow_light, FontWeight.Light),
    Font(R.font.barlow_regular, FontWeight.Normal),
    Font(R.font.barlow_medium, FontWeight.Medium),
    Font(R.font.barlow_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_bold, FontWeight.Bold),
    Font(R.font.barlow_bold, FontWeight.ExtraBold),
    Font(R.font.barlow_bold, FontWeight.Black)
)

private val BarlowCondensed = FontFamily(
    Font(R.font.barlow_condensed_medium, FontWeight.Normal),
    Font(R.font.barlow_condensed_medium, FontWeight.Medium),
    Font(R.font.barlow_condensed_semibold, FontWeight.SemiBold),
    Font(R.font.barlow_condensed_bold, FontWeight.Bold),
    Font(R.font.barlow_condensed_bold, FontWeight.ExtraBold)
)

/** Body family from static cuts named <prefix>_light/_regular/_medium/_semibold/_bold. */
private fun bodyFamily(light: Int, regular: Int, medium: Int, semibold: Int, bold: Int) = FontFamily(
    Font(light, FontWeight.Light),
    Font(regular, FontWeight.Normal),
    Font(medium, FontWeight.Medium),
    Font(semibold, FontWeight.SemiBold),
    Font(bold, FontWeight.Bold),
    Font(bold, FontWeight.ExtraBold),
    Font(bold, FontWeight.Black)
)

/** Condensed family (numbers, cells, labels) from _condensed_medium/_semibold/_bold. */
private fun condensedFamily(medium: Int, semibold: Int, bold: Int) = FontFamily(
    Font(medium, FontWeight.Normal),
    Font(medium, FontWeight.Medium),
    Font(semibold, FontWeight.SemiBold),
    Font(bold, FontWeight.Bold),
    Font(bold, FontWeight.ExtraBold)
)

/**
 * 1.52.1.70: app-wide font, picked in Settings → Appearance. Each choice pairs a body family
 * with a condensed family for numbers, cells and labels. All are SIL OFL (see assets/licenses).
 */
enum class GlzFontChoice(val id: String, val label: String, body: () -> FontFamily, condensed: () -> FontFamily) {
    Barlow("barlow", "Barlow", { BarlowBody }, { BarlowCondensed }),
    Archivo(
        "archivo", "Archivo",
        { bodyFamily(R.font.archivo_light, R.font.archivo_regular, R.font.archivo_medium, R.font.archivo_semibold, R.font.archivo_bold) },
        { condensedFamily(R.font.archivo_condensed_medium, R.font.archivo_condensed_semibold, R.font.archivo_condensed_bold) }
    ),
    Saira(
        "saira", "Saira",
        { bodyFamily(R.font.saira_light, R.font.saira_regular, R.font.saira_medium, R.font.saira_semibold, R.font.saira_bold) },
        { condensedFamily(R.font.saira_condensed_medium, R.font.saira_condensed_semibold, R.font.saira_condensed_bold) }
    ),
    RobotoFlex(
        "robotoflex", "Roboto Flex",
        { bodyFamily(R.font.robotoflex_light, R.font.robotoflex_regular, R.font.robotoflex_medium, R.font.robotoflex_semibold, R.font.robotoflex_bold) },
        { condensedFamily(R.font.robotoflex_condensed_medium, R.font.robotoflex_condensed_semibold, R.font.robotoflex_condensed_bold) }
    ),
    RedHat(
        "redhat", "Red Hat Display",
        { bodyFamily(R.font.redhat_light, R.font.redhat_regular, R.font.redhat_medium, R.font.redhat_semibold, R.font.redhat_bold) },
        { condensedFamily(R.font.redhat_condensed_medium, R.font.redhat_condensed_semibold, R.font.redhat_condensed_bold) }
    );

    val bodyFamily: FontFamily by lazy(body)
    val condensedFamily: FontFamily by lazy(condensed)

    companion object {
        fun fromId(id: String?): GlzFontChoice = entries.firstOrNull { it.id == id } ?: Default

        /** What a device uses until someone picks a font. */
        val Default get() = if (GlzLooks.current == GlzLook.Classic) Barlow else RedHat
    }
}

/** Current app font. Backed by Compose state, so changing it recomposes every screen live. */
object GlzFonts {
    const val PREF_KEY = "app_font"
    var choice by mutableStateOf(GlzFontChoice.RedHat)

    fun load(prefs: android.content.SharedPreferences) {
        choice = GlzFontChoice.fromId(prefs.getString(PREF_KEY, null))
    }

    fun set(prefs: android.content.SharedPreferences, next: GlzFontChoice) {
        choice = next
        prefs.edit().putString(PREF_KEY, next.id).apply()
    }
}

// Names kept from before the picker so the ~160 call sites don't change: "Barlow" now means
// "the app's body font" and "Barlow Condensed" means "the app's condensed font".
val BarlowFontFamily: FontFamily get() = GlzFonts.choice.bodyFamily
val BarlowCondensedFontFamily: FontFamily get() = GlzFonts.choice.condensedFamily

// Backwards-compatible alias so any legacy reference resolves to Barlow globally.

private fun glzTypography() = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = BarlowFontFamily),
        displayMedium = displayMedium.copy(fontFamily = BarlowFontFamily),
        displaySmall = displaySmall.copy(fontFamily = BarlowFontFamily),
        headlineLarge = headlineLarge.copy(fontFamily = BarlowFontFamily),
        headlineMedium = headlineMedium.copy(fontFamily = BarlowFontFamily),
        headlineSmall = headlineSmall.copy(fontFamily = BarlowFontFamily),
        titleLarge = titleLarge.copy(fontFamily = BarlowFontFamily),
        titleMedium = titleMedium.copy(fontFamily = BarlowFontFamily),
        titleSmall = titleSmall.copy(fontFamily = BarlowFontFamily),
        bodyLarge = bodyLarge.copy(fontFamily = BarlowFontFamily),
        bodyMedium = bodyMedium.copy(fontFamily = BarlowFontFamily),
        bodySmall = bodySmall.copy(fontFamily = BarlowFontFamily),
        labelLarge = labelLarge.copy(fontFamily = BarlowCondensedFontFamily),
        labelMedium = labelMedium.copy(fontFamily = BarlowCondensedFontFamily),
        labelSmall = labelSmall.copy(fontFamily = BarlowCondensedFontFamily)
    )
}

private val defaultDark = darkColorScheme(
    primary = Color(0xFF00F0FF), onPrimary = Color(0xFF00363A),
    primaryContainer = Color(0xFF004F55), secondary = Color(0xFF7000FF),
    onSecondary = Color(0xFFFFFFFF), background = Color(0xFF090C15),
    surface = Color(0xFF101524), surfaceVariant = Color(0xFF1A2136),
    onSurface = Color(0xFFF0F4FC), onSurfaceVariant = Color(0xFFA0ACCE)
)
private val ocean = darkColorScheme(
    primary = Color(0xFF00E5FF), onPrimary = Color(0xFF00363D), primaryContainer = Color(0xFF004D57),
    secondary = Color(0xFF00FFB2), onSecondary = Color(0xFF003827), background = Color(0xFF040D14),
    surface = Color(0xFF0A1926), surfaceVariant = Color(0xFF12283A), onSurface = Color(0xFFE8FAFF),
    onSurfaceVariant = Color(0xFF9EC4D4)
)
private val sunset = darkColorScheme(
    primary = Color(0xFFFF6B35), onPrimary = Color(0xFF4D1700), primaryContainer = Color(0xFF7A2A00),
    secondary = Color(0xFFFF2E93), onSecondary = Color(0xFF500028), background = Color(0xFF120714),
    surface = Color(0xFF200F24), surfaceVariant = Color(0xFF331A3A), onSurface = Color(0xFFFFF0F7),
    onSurfaceVariant = Color(0xFFE3B3D2)
)
private val emerald = darkColorScheme(
    primary = Color(0xFF00FF9D), onPrimary = Color(0xFF003820), primaryContainer = Color(0xFF005230),
    secondary = Color(0xFFCCFF00), onSecondary = Color(0xFF384500), background = Color(0xFF03140E),
    surface = Color(0xFF08241A), surfaceVariant = Color(0xFF10382A), onSurface = Color(0xFFE6FFF5),
    onSurfaceVariant = Color(0xFF9EDBC5)
)
private val cyberpunk = darkColorScheme(
    primary = Color(0xFFFF007F), onPrimary = Color(0xFF4A0022), primaryContainer = Color(0xFF7A003D),
    secondary = Color(0xFF00F0FF), onSecondary = Color(0xFF00363D), background = Color(0xFF0A0216),
    surface = Color(0xFF16062B), surfaceVariant = Color(0xFF260A44), onSurface = Color(0xFFFDE8FF),
    onSurfaceVariant = Color(0xFFD4B3E6)
)
private val midnight = darkColorScheme(
    primary = Color(0xFFFFD700), onPrimary = Color(0xFF423700), primaryContainer = Color(0xFF6B5800),
    secondary = Color(0xFFFF9100), onSecondary = Color(0xFF472400), background = Color(0xFF050508),
    surface = Color(0xFF0E0E14), surfaceVariant = Color(0xFF181824), onSurface = Color(0xFFF5F5FA),
    onSurfaceVariant = Color(0xFFCCCCCC)
)
private val arctic = darkColorScheme(
    primary = Color(0xFF38E1FF), onPrimary = Color(0xFF003543), primaryContainer = Color(0xFF004E63),
    secondary = Color(0xFF8A99FF), onSecondary = Color(0xFF101B55), background = Color(0xFF060913),
    surface = Color(0xFF0C1322), surfaceVariant = Color(0xFF162035), onSurface = Color(0xFFF0F5FF),
    onSurfaceVariant = Color(0xFFA5B7D8)
)
private val crimson = darkColorScheme(
    primary = Color(0xFFFF1744), onPrimary = Color(0xFF45000C), primaryContainer = Color(0xFF680016),
    secondary = Color(0xFFFF8A00), onSecondary = Color(0xFF421E00), background = Color(0xFF110305),
    surface = Color(0xFF1C070B), surfaceVariant = Color(0xFF2C0F15), onSurface = Color(0xFFFFF0F1),
    onSurfaceVariant = Color(0xFFE2B0B6)
)
private val amethyst = darkColorScheme(
    primary = Color(0xFFB347FF), onPrimary = Color(0xFF2C004F), primaryContainer = Color(0xFF48007E),
    secondary = Color(0xFFFF33A1), onSecondary = Color(0xFF450024), background = Color(0xFF0C0416),
    surface = Color(0xFF160924), surfaceVariant = Color(0xFF24133A), onSurface = Color(0xFFFBF2FF),
    onSurfaceVariant = Color(0xFFD4BEE6)
)
private val synthwave = darkColorScheme(
    primary = Color(0xFF00F5D4), onPrimary = Color(0xFF00372F), primaryContainer = Color(0xFF005549),
    secondary = Color(0xFFF72585), onSecondary = Color(0xFF450020), background = Color(0xFF0C061C),
    surface = Color(0xFF160E2C), surfaceVariant = Color(0xFF251A44), onSurface = Color(0xFFF5EEFF),
    onSurfaceVariant = Color(0xFFC7B6E2)
)
private val solar = darkColorScheme(
    primary = Color(0xFFFFB703), onPrimary = Color(0xFF402B00), primaryContainer = Color(0xFF664500),
    secondary = Color(0xFFFB8500), onSecondary = Color(0xFF421F00), background = Color(0xFF100904),
    surface = Color(0xFF1D1209), surfaceVariant = Color(0xFF2E1F14), onSurface = Color(0xFFFFF7ED),
    onSurfaceVariant = Color(0xFFDFC6B2)
)
private val stealth = darkColorScheme(
    primary = Color(0xFFE2E8F0), onPrimary = Color(0xFF1E293B), primaryContainer = Color(0xFF334155),
    secondary = Color(0xFF38BDF8), onSecondary = Color(0xFF002B3D), background = Color(0xFF040507),
    surface = Color(0xFF0B0D12), surfaceVariant = Color(0xFF161A22), onSurface = Color(0xFFF8FAFC),
    onSurfaceVariant = Color(0xFF94A3B8)
)

@Composable
fun GlzTheme(mode: String, content: @Composable () -> Unit) {
    // GLZ TV is a dark-only experience: the cinematic gradients, glow focus states, and
    // neon accents are designed for a dark canvas. Legacy "light"/"adaptive"/"dark"
    // preferences all resolve to the default dark palette; the named variants below are
    // all dark schemes as well.
    val colors = when (mode) {
        "ocean" -> ocean
        "sunset" -> sunset
        "emerald" -> emerald
        "cyberpunk" -> cyberpunk
        "midnight" -> midnight
        "arctic" -> arctic
        "crimson" -> crimson
        "amethyst" -> amethyst
        "synthwave" -> synthwave
        "solar" -> solar
        "stealth" -> stealth
        else -> if (GlzLooks.current == GlzLook.Classic) defaultDark else GlzLooks.palette.let { p ->
            darkColorScheme(
                primary = p.accent, onPrimary = p.onAccent, primaryContainer = p.surface, onPrimaryContainer = p.primaryText,
                secondary = p.accentSoft, onSecondary = p.onAccent, background = p.ground, onBackground = p.primaryText,
                surface = p.surfaceLater, surfaceVariant = p.surface, onSurface = p.primaryText,
                onSurfaceVariant = p.secondaryText, outline = p.divider
            )
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = remember(GlzFonts.choice) { glzTypography() },
        shapes = MaterialTheme.shapes.copy(
            small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(24.dp),
            large = RoundedCornerShape(32.dp)
        ),
        content = content
    )
}

@Composable
fun AmbientBackground(
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    backgroundColor: Color = MaterialTheme.colorScheme.background,
    content: @Composable () -> Unit
) {
    val secondaryColor = MaterialTheme.colorScheme.secondary
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor)
            .drawBehind {
                val primaryRadius = (size.maxDimension * 0.85f).coerceAtLeast(1f)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = 0.20f),
                            secondaryColor.copy(alpha = 0.09f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.85f, size.height * 0.15f),
                        radius = primaryRadius
                    )
                )
                val secondaryRadius = (size.maxDimension * 0.70f).coerceAtLeast(1f)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF7000FF).copy(alpha = 0.11f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.12f, size.height * 0.88f),
                        radius = secondaryRadius
                    )
                )
            }
    ) {
        content()
    }
}

