package com.glztv.app.ui.theme

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * How VOD, Radio and Apps are laid out on a TV, each on its own (Settings → Advanced theme). Colors still come from
 * [GlzLook] and the menu from [GlzLayout]; any of them works with any of these.
 */
enum class GlzModuleTheme(val id: String, val label: String) {
    /** The screens as they were before these themes. */
    Standard("standard", "Standard"),

    /** What has the focus fills the screen, with rows under it. The heaviest one: big pictures. */
    Stage("stage", "Stage"),

    /** Categories, a list or grid, and details side by side. */
    Index("index", "Index"),

    /** A tuner in the middle, and numbers to jump. */
    Dial("dial", "Dial");

    fun step(delta: Int): GlzModuleTheme = values()[Math.floorMod(ordinal + delta, values().size)]

    companion object {
        fun fromId(savedId: String?, module: GlzModule): GlzModuleTheme = values().firstOrNull { it.id == savedId } ?: module.default
    }
}

/** The screens that have a theme of their own. [default] is what a TV shows until someone picks another. */
enum class GlzModule(val prefKey: String, val label: String, val labelEs: String, val default: GlzModuleTheme) {
    Apps("apps_theme", "Apps theme", "Tema de Apps", GlzModuleTheme.Stage),
    Radio("radio_theme", "Radio theme", "Tema de Radio", GlzModuleTheme.Dial),
    Movies("movies_theme", "VOD theme", "Tema de VOD", GlzModuleTheme.Index)
}

/** Current theme of each module. Backed by Compose state, like [GlzLayouts]. */
object GlzModuleThemes {
    private var chosen by mutableStateOf(emptyMap<GlzModule, GlzModuleTheme>())

    operator fun get(module: GlzModule): GlzModuleTheme = chosen[module] ?: module.default

    fun load(prefs: SharedPreferences) {
        chosen = GlzModule.values().associateWith { GlzModuleTheme.fromId(prefs.getString(it.prefKey, null), it) }
    }

    fun set(prefs: SharedPreferences, module: GlzModule, next: GlzModuleTheme) {
        use(module, next)
        prefs.edit().putString(module.prefKey, next.id).apply()
    }

    /** For previews and tests. */
    fun use(module: GlzModule, next: GlzModuleTheme) {
        chosen = chosen + (module to next)
    }
}
