package com.glztv.app.ui.theme

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The TV's themes (Settings → Theme): each has its own Home, Guide and watching panel. Colors are a separate choice
 * ([GlzLook], Settings → Accent), and any theme works with any of them. Phones have one layout.
 */
enum class GlzLayout(val id: String, val label: String, val accent: GlzLook) {
    /** One big card for what's on, four tiles, the menu on top. The default. */
    Caribe("caribe", "Caribe", GlzLook.Caribe),

    /** Home is today: now, next and tonight side by side. */
    Flamboyan("flamboyan", "Flamboyan", GlzLook.Coral),

    /** Big channel numbers: a list of what's on and what's next, and a narrow menu of icons. Still pictures only. */
    Coqui("coqui", "Coqui", GlzLook.Aqua),

    /** The menu at the side and your channels first. Still pictures only, for weak boxes. */
    Ceiba("ceiba", "Ceiba", GlzLook.Aqua),

    /** The channel you're watching stays on behind Home and the guide. The heaviest one. */
    Tide("tide", "Tide", GlzLook.Deep);

    /** The menu stands at the left, instead of a bar on top: icons in Coqui, with names in Ceiba. */
    val hasSideMenu: Boolean get() = this == Ceiba || this == Coqui

    /** The guide is a full page of half hours with a color per kind of show, without a picture above it. */
    val hasColorGuide: Boolean get() = this == Flamboyan || this == Ceiba || this == Coqui

    companion object {
        fun fromId(savedId: String?): GlzLayout = values().firstOrNull { it.id == savedId } ?: Caribe

        /** A new theme brings its own colors, unless the viewer had picked others. */
        internal fun accentAfter(from: GlzLayout, to: GlzLayout, accent: GlzLook): GlzLook =
            if (accent == from.accent) to.accent else accent
    }
}

/** Current theme. Backed by Compose state, like [GlzLooks]. */
object GlzLayouts {
    const val PREF_KEY = "app_layout"
    var current by mutableStateOf(GlzLayout.Caribe)
        private set

    fun load(prefs: SharedPreferences) {
        current = GlzLayout.fromId(prefs.getString(PREF_KEY, null))
    }

    fun set(prefs: SharedPreferences, next: GlzLayout) {
        val accent = GlzLayout.accentAfter(current, next, GlzLooks.current)
        current = next
        prefs.edit().putString(PREF_KEY, next.id).apply()
        if (accent != GlzLooks.current) GlzLooks.set(prefs, accent)
    }

    /** For previews and tests. */
    fun use(layout: GlzLayout) {
        current = layout
    }
}
