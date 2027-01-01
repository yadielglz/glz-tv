package com.glztv.app.ui.theme

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject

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
    Tide("tide", "Tide", GlzLook.Deep),

    /** Home and guide in one: your channels' next three hours under the live picture. */
    Malecon("malecon", "Malecón", GlzLook.Cafe),

    /** One street of large cards: left and right are all there is. */
    Paseo("paseo", "Paseo", GlzLook.Flor);

    /** The menu stands at the left, instead of a bar on top: icons in Coqui, with names in Ceiba. */
    val hasSideMenu: Boolean get() = this == Ceiba || this == Coqui

    /** The guide is a full page of half hours with a color per kind of show, without a picture above it. */
    val hasColorGuide: Boolean get() = this == Flamboyan || this == Ceiba || this == Coqui

    /** In the watching panel "More" takes the place of the buttons, instead of a second row above them. */
    val swapsMore: Boolean get() = this == Coqui || this == Malecon || this == Paseo

    companion object {
        /** What Settings → Theme and the Hub offer, default first. */
        val choices = values().toList()

        fun fromId(savedId: String?): GlzLayout = choices.firstOrNull { it.id == savedId } ?: Caribe

        /** A new theme brings its own colors, unless the viewer had picked others. */
        internal fun accentAfter(from: GlzLayout, to: GlzLayout, accent: GlzLook): GlzLook =
            if (accent == from.accent) to.accent else accent

        /** A choice made in the Hub. Ids this version doesn't know (a newer theme) leave things as they are. */
        internal fun afterHubChoice(theme: String?, accent: String?, layout: GlzLayout, look: GlzLook): Pair<GlzLayout, GlzLook> {
            val next = choices.firstOrNull { it.id == theme } ?: layout
            return next to (GlzLook.choices.firstOrNull { it.id == accent } ?: accentAfter(layout, next, look))
        }
    }
}

/** Current theme. Backed by Compose state, like [GlzLooks]. */
object GlzLayouts {
    const val PREF_KEY = "app_layout"
    private const val HUB_CHOICE_AT = "hub_look_at"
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

    /**
     * Takes a choice made in the Hub, once: whoever changes it at the TV afterwards keeps theirs. Runs off the main
     * thread, so it only saves; [com.glztv.app.MainActivity] listens and repaints.
     */
    fun takeHubChoice(prefs: SharedPreferences, theme: String?, accent: String?, at: String) {
        if (at.isBlank() || at == prefs.getString(HUB_CHOICE_AT, null)) return
        val (layout, look) = GlzLayout.afterHubChoice(
            theme, accent, GlzLayout.fromId(prefs.getString(PREF_KEY, null)), GlzLook.fromId(prefs.getString(GlzLooks.PREF_KEY, null))
        )
        prefs.edit().putString(PREF_KEY, layout.id).putString(GlzLooks.PREF_KEY, look.id).putString(HUB_CHOICE_AT, at).apply()
    }

    /** For the heartbeat, so the Hub shows what this TV has. */
    fun report(prefs: SharedPreferences): JSONObject = JSONObject()
        .put("theme", GlzLayout.fromId(prefs.getString(PREF_KEY, null)).id)
        .put("accent", GlzLook.fromId(prefs.getString(GlzLooks.PREF_KEY, null)).id)
        .put("at", prefs.getString(HUB_CHOICE_AT, "").orEmpty())

    /** For previews and tests. */
    fun use(layout: GlzLayout) {
        current = layout
    }
}
