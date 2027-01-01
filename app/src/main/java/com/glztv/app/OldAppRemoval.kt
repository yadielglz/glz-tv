package com.glztv.app

import android.content.Context
import android.content.SharedPreferences
import com.glztv.app.data.DataMigrationManager

/** When Home asks to uninstall the app this one took the place of (`com.glztv.app`, until October 2026). */
object OldAppRemoval {
    private const val ASKED_AT = "old_app_removal_asked_at"
    private const val DAY = 24 * 60 * 60_000L

    /** Not before this app works by itself: paired, and with its settings. After an answer it waits a day. */
    internal fun isDue(installed: Boolean, paired: Boolean, hasSettings: Boolean, askedAt: Long, now: Long): Boolean =
        installed && paired && hasSettings && (now - askedAt >= DAY || now < askedAt)

    fun isDue(context: Context, prefs: SharedPreferences): Boolean = isDue(
        installed = context.packageName != DataMigrationManager.LEGACY_PACKAGE && DataMigrationManager.isLegacyAppInstalled(context),
        paired = GlzHubManager.isEnrolled(prefs),
        hasSettings = prefs.contains(GlzHubManager.CONFIG_VERSION),
        askedAt = prefs.getLong(ASKED_AT, 0L),
        now = System.currentTimeMillis()
    )

    fun asked(prefs: SharedPreferences) = prefs.edit().putLong(ASKED_AT, System.currentTimeMillis()).apply()
}
