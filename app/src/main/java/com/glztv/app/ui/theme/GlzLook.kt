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
    val cardRadius: Dp,
    val danger: Color = Color(0xFFFFBDB2),
    val success: Color = Color(0xFF7ED9A0),
    val onGold: Color = Color(0xFF1C1604),
    /** Behind channel logos. Most are made for dark backgrounds, so this stays dark in a light look. */
    val logoFill: Color = Color.White.copy(alpha = 0.12f),
    val isLight: Boolean = false
)

/**
 * The app's colors, on TVs and phones: [Caribe] (teal, the default), [Coral], [Aqua], [Deep], [Flor], [Cafe],
 * [Night] (near black), [Oled] (true black), [Light] and [Arena] (light too). Picked in Settings → Accent. How the screens are laid out is [GlzLayout].
 */
enum class GlzLook(val id: String, val label: String, val labelEs: String, val palette: GlzPalette) {
    Night(
        "night", "Night", "Noche",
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
        "caribe", "Teal", "Turquesa",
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
    /** Night with the ground and bars switched off. Cards keep enough gray to show where they end. */
    Oled(
        "oled", "OLED", "OLED",
        Night.palette.copy(
            ground = Color.Black,
            surface = Color(0xFF242428),
            surfaceLater = Color(0xFF141416),
            surfaceFocus = Color(0xFF3B3B43),
            bar = Color.Black,
            rowDivider = Color(0xFF1C1C1F)
        )
    ),
    Light(
        "light", "Light", "Claro",
        GlzPalette(
            ground = Color(0xFFE9F0EF),
            surface = Color(0xFFFFFFFF),
            surfaceLater = Color(0xFFF4F8F7),
            surfaceFocus = Color(0xFFCFE2DF),
            bar = Color(0xFFFFFFFF),
            accent = Color(0xFF0F5C5C),
            accentSoft = Color(0xFF0F5C5C),
            onAccent = Color(0xFFFFFFFF),
            primaryText = Color(0xFF10292A),
            secondaryText = Color(0xFF35504F),
            mutedText = Color(0xFF4D6766),
            divider = Color(0xFFC9D8D5),
            rowDivider = Color(0xFFDCE6E4),
            cardBorder = Color(0xFFC9D8D5),
            liveRed = Color(0xFFB3261E),
            gold = Color(0xFF8A5A00),
            radius = 10.dp,
            cardRadius = 14.dp,
            danger = Color(0xFFB3261E),
            success = Color(0xFF12804A),
            onGold = Color.White,
            logoFill = Color(0xFF35504F),
            isLight = true
        )
    ),
    /** Night blue with the coral of the flame tree: made for the Flamboyan theme. */
    Coral(
        "coral", "Coral", "Coral",
        GlzPalette(
            ground = Color(0xFF12326E),
            surface = Color(0xFF1D468F),
            surfaceLater = Color(0xFF0D2657),
            surfaceFocus = Color(0xFF2A58AB),
            bar = Color(0xFF0A1C42),
            accent = Color(0xFFFF7F5C),
            accentSoft = Color(0xFFFFB59F),
            onAccent = Color(0xFF2A0F06),
            primaryText = Color(0xFFFFFFFF),
            secondaryText = Color(0xFFC3D1EE),
            mutedText = Color(0xFFA3B5DC),
            divider = Color(0xFF2B4F92),
            rowDivider = Color(0xFF183B7C),
            cardBorder = Color(0xFF2B4F92),
            liveRed = Color(0xFFC9302B),
            gold = Color(0xFFFFD27A),
            radius = 6.dp,
            cardRadius = 7.dp
        )
    ),
    /** Deep water and warm cream: made for the Tide theme. */
    Deep(
        "deep", "Deep", "Profundo",
        GlzPalette(
            ground = Color(0xFF071A22),
            surface = Color(0xFF17404D),
            surfaceLater = Color(0xFF0F323D),
            surfaceFocus = Color(0xFF215566),
            bar = Color(0xFF06151B),
            accent = Color(0xFFFFE9B8),
            accentSoft = Color(0xFFFFD27A),
            onAccent = Color(0xFF1C1604),
            primaryText = Color(0xFFFFFFFF),
            secondaryText = Color(0xFFB7CDD3),
            mutedText = Color(0xFF91ACB4),
            divider = Color(0xFF1E4A58),
            rowDivider = Color(0xFF0F323D),
            cardBorder = Color(0xFF1E4A58),
            liveRed = Color(0xFFC9302B),
            gold = Color(0xFFFFD27A),
            radius = 8.dp,
            cardRadius = 10.dp
        )
    ),
    /** Plum with the pink of the maga flower: made for the Paseo theme. */
    Flor(
        "flor", "Flor", "Flor",
        GlzPalette(
            ground = Color(0xFF3B1539),
            surface = Color(0xFF5A2657),
            surfaceLater = Color(0xFF481C46),
            surfaceFocus = Color(0xFF74366F),
            bar = Color(0xFF270D27),
            accent = Color(0xFFFF9DC6),
            accentSoft = Color(0xFFFF9DC6),
            onAccent = Color(0xFF330A1E),
            primaryText = Color(0xFFFFFFFF),
            secondaryText = Color(0xFFE3C6DF),
            mutedText = Color(0xFFCBA8C6),
            divider = Color(0xFF6B3367),
            rowDivider = Color(0xFF481C46),
            cardBorder = Color(0xFF6B3367),
            liveRed = Color(0xFFC9302B),
            gold = Color(0xFFFFD27A),
            radius = 10.dp,
            cardRadius = 14.dp
        )
    ),
    /** Roast brown and amber: made for the Malecon theme. */
    Cafe(
        "cafe", "Café", "Café",
        GlzPalette(
            ground = Color(0xFF2E1F17),
            surface = Color(0xFF4A3428),
            surfaceLater = Color(0xFF3A281E),
            surfaceFocus = Color(0xFF62473A),
            bar = Color(0xFF1F140E),
            accent = Color(0xFFFFB870),
            accentSoft = Color(0xFFFFB870),
            onAccent = Color(0xFF2A1503),
            primaryText = Color(0xFFFFFFFF),
            secondaryText = Color(0xFFDCC9BB),
            mutedText = Color(0xFFC0A897),
            divider = Color(0xFF5D4435),
            rowDivider = Color(0xFF3A281E),
            cardBorder = Color(0xFF5D4435),
            liveRed = Color(0xFFC9302B),
            gold = Color(0xFFFFD27A),
            radius = 8.dp,
            cardRadius = 12.dp
        )
    ),
    /** The second light one: sand and sea blue. */
    Arena(
        "arena", "Arena", "Arena",
        GlzPalette(
            ground = Color(0xFFF1E5D0),
            surface = Color(0xFFFFFDF8),
            surfaceLater = Color(0xFFF8F0E0),
            surfaceFocus = Color(0xFFE3D3B4),
            bar = Color(0xFFFFFDF8),
            accent = Color(0xFF1B4F8A),
            accentSoft = Color(0xFF1B4F8A),
            onAccent = Color(0xFFFFFFFF),
            primaryText = Color(0xFF2B2118),
            secondaryText = Color(0xFF56483A),
            mutedText = Color(0xFF68574A),
            divider = Color(0xFFDCCBAE),
            rowDivider = Color(0xFFE8DAC0),
            cardBorder = Color(0xFFDCCBAE),
            liveRed = Color(0xFFB3261E),
            gold = Color(0xFF8A5A00),
            radius = 10.dp,
            cardRadius = 14.dp,
            danger = Color(0xFFB3261E),
            success = Color(0xFF0F7040),
            onGold = Color.White,
            logoFill = Color(0xFF56483A),
            isLight = true
        )
    ),
    /** Near black with aqua: made for the Ceiba theme. */
    Aqua(
        "aqua", "Aqua", "Agua",
        GlzPalette(
            ground = Color(0xFF131516),
            surface = Color(0xFF1F2324),
            surfaceLater = Color(0xFF191C1D),
            surfaceFocus = Color(0xFF2B3132),
            bar = Color(0xFF0B0C0D),
            accent = Color(0xFF5FE0CF),
            accentSoft = Color(0xFF5FE0CF),
            onAccent = Color(0xFF04231F),
            primaryText = Color(0xFFF3F5F4),
            secondaryText = Color(0xFFB1BAB8),
            mutedText = Color(0xFF929C9A),
            divider = Color(0xFF2B3132),
            rowDivider = Color(0xFF1F2324),
            cardBorder = Color(0xFF2B3132),
            liveRed = Color(0xFFC9302B),
            gold = Color(0xFFFFD27A),
            radius = 9.dp,
            cardRadius = 11.dp
        )
    );

    companion object {
        /** What Settings → Accent offers, default first. */
        val choices = listOf(Caribe, Coral, Aqua, Deep, Flor, Cafe, Night, Oled, Light, Arena)

        fun fromId(savedId: String?): GlzLook = choices.firstOrNull { it.id == savedId } ?: Caribe
    }
}

/** Current look. Backed by Compose state, so changing it in Settings repaints every screen live. */
object GlzLooks {
    const val PREF_KEY = "app_look"
    var current by mutableStateOf(GlzLook.Caribe)
        private set

    val palette: GlzPalette get() = current.palette

    /** For what is always dark: the ticker and anything on top of a video or picture. The light ones borrow Caribe there. */
    val darkPalette: GlzPalette get() = if (palette.isLight) GlzLook.Caribe.palette else palette

    fun load(prefs: SharedPreferences) {
        current = GlzLook.fromId(prefs.getString(PREF_KEY, null))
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
