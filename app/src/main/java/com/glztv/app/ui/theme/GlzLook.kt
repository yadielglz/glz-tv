package com.glztv.app.ui.theme

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Colors and corner sizes of one look. [accent] is the focus color; text on top of it uses [onAccent]. */
data class GlzPalette(
    val ground: Color,
    val surface: Color,
    val surfaceLater: Color,
    val surfaceFocus: Color,
    val bar: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val mutedText: Color,
    val divider: Color,
    val rowDivider: Color,
    val cardBorder: Color,
    val liveRed: Color,
    val gold: Color,
    val radius: Dp,
    val cardRadius: Dp
)

/**
 * The app's looks. [Caribe] (teal, the default) and [Night] (near black) are for the TV and can be picked in Settings;
 * [Classic] is what phones use and isn't offered.
 */
enum class GlzLook(val id: String, val label: String, val palette: GlzPalette) {
    Night(
        "night", "Night",
        GlzPalette(
            ground = Color(0xFF101012),
            surface = Color(0xFF33333A),
            surfaceLater = Color(0xFF212126),
            surfaceFocus = Color(0xFF45454E),
            bar = Color(0xFF17171A),
            accent = Color(0xFFFFE9B8),
            accentSoft = Color(0xFFFFD27A),
            onAccent = Color(0xFF1C1604),
            primaryText = Color(0xFFF4F1EA),
            secondaryText = Color(0xFFC4BFB5),
            mutedText = Color(0xFF969188),
            divider = Color(0xFF2C2C31),
            rowDivider = Color(0xFF212126),
            cardBorder = Color(0xFF2C2C31),
            liveRed = Color(0xFFD92626),
            gold = Color(0xFFF5C451),
            radius = 10.dp,
            cardRadius = 14.dp
        )
    ),
    Caribe(
        "caribe", "Caribe",
        GlzPalette(
            ground = Color(0xFF0F3D3E),
            surface = Color(0xFF1D5E5E),
            surfaceLater = Color(0xFF134546),
            surfaceFocus = Color(0xFF2B7675),
            bar = Color(0xFF0A2C2F),
            accent = Color(0xFFFFE9B8),
            accentSoft = Color(0xFFFFD27A),
            onAccent = Color(0xFF1C1604),
            primaryText = Color(0xFFFFFFFF),
            secondaryText = Color(0xFFC3DBD8),
            mutedText = Color(0xFF9CC0BC),
            divider = Color(0xFF26605F),
            rowDivider = Color(0xFF174F50),
            cardBorder = Color(0xFF26605F),
            liveRed = Color(0xFFC9362B),
            gold = Color(0xFFFFD27A),
            radius = 10.dp,
            cardRadius = 14.dp
        )
    ),
    Classic(
        "classic", "Classic",
        GlzPalette(
            ground = Color(0xFF06080B),
            surface = Color(0xFF171C24),
            surfaceLater = Color(0xFF0E1116),
            surfaceFocus = Color(0xFF000000),
            bar = Color(0xFF0B0F16),
            accent = Color(0xFF1990FF),
            accentSoft = Color(0xFF4DA8FF),
            onAccent = Color(0xFFFFFFFF),
            primaryText = Color(0xFFE4E8EE),
            secondaryText = Color(0xFF8A929E),
            mutedText = Color(0xFF636B77),
            divider = Color(0xFF2B3038),
            rowDivider = Color(0xFF1E232B),
            cardBorder = Color(0xFF282E38),
            liveRed = Color(0xFFEF4444),
            gold = Color(0xFFF5B724),
            radius = 3.dp,
            cardRadius = 4.dp
        )
    );

    companion object {
        /** What Settings offers, default first. */
        val choices = listOf(Caribe, Night)

        fun forDevice(savedId: String?, isPhone: Boolean): GlzLook =
            if (isPhone) Classic else choices.firstOrNull { it.id == savedId } ?: Caribe
    }
}

/** Current look. Backed by Compose state, so changing it in Settings repaints every screen live. */
object GlzLooks {
    const val PREF_KEY = "app_look"
    var current by mutableStateOf(GlzLook.Caribe)
        private set

    val palette: GlzPalette get() = current.palette

    fun load(prefs: SharedPreferences, isPhone: Boolean) {
        current = GlzLook.forDevice(prefs.getString(PREF_KEY, null), isPhone)
    }

    fun set(prefs: SharedPreferences, next: GlzLook) {
        current = next
        prefs.edit().putString(PREF_KEY, next.id).apply()
    }

    /** For previews and tests. */
    fun use(look: GlzLook) {
        current = look
    }
}
