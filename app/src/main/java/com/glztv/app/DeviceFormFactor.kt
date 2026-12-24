package com.glztv.app

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import com.glztv.app.data.PreferencesRepository

/**
 * Runtime form-factor guard ensuring Android TV / Google TV / Fire TV hardware
 * always uses the TV interface and regular ATV update channel, even if a Mobile
 * APK were accidentally sideloaded or pushed onto a TV box. Elsewhere the choice
 * made in setup or GLZ Hub picks the layout.
 */
object DeviceFormFactor {
    fun isTelevision(context: Context): Boolean {
        val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
        if (uiMode == Configuration.UI_MODE_TYPE_TELEVISION) return true
        val pm = context.packageManager
        return pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            pm.hasSystemFeature("amazon.hardware.fire_tv")
    }

    /** The layout on screen now. Set when the activity starts, so a new choice can't change half the screens. */
    @Volatile
    private var phoneLayout: Boolean? = null

    /** Whether this shows the phone layout. Both the TV and the phone file contain both layouts. */
    fun isMobileExperience(context: Context): Boolean = phoneLayout ?: chosenLayoutIsPhone(context)

    /** Settles the layout before the activity draws. A new device starts with the one that suits it. */
    fun startLayout(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PreferencesRepository.FILE_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(GlzHubManager.APP_TYPE, null) == null && !GlzHubManager.isEnrolled(prefs) &&
            !prefs.getBoolean("first_run_completed", false)
        ) {
            prefs.edit().putString(GlzHubManager.APP_TYPE, suggestedAppType(context)).apply()
        }
        return chosenLayoutIsPhone(context).also { phoneLayout = it }
    }

    /** What the last choice (in setup or GLZ Hub) asks for, which can differ from what is on screen until a restart. */
    fun chosenLayoutIsPhone(context: Context): Boolean = showsPhoneLayout(
        context.getSharedPreferences(PreferencesRepository.FILE_NAME, Context.MODE_PRIVATE).getString(GlzHubManager.APP_TYPE, null),
        BuildConfig.IS_MOBILE,
        isTelevision(context)
    )

    /** What setup suggests before anyone chose: "mobile" on a phone, even one that got the TV file. */
    private fun suggestedAppType(context: Context): String {
        val phone = !isTelevision(context) &&
            (BuildConfig.IS_MOBILE || context.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY))
        return if (phone) "mobile" else "tv"
    }

    /** Updates keep the file a device has; only TV hardware is moved back to the TV file. */
    fun updatesWithPhoneFile(context: Context): Boolean = BuildConfig.IS_MOBILE && !isTelevision(context)

    /** TV hardware always gets the TV layout, whatever was chosen. Otherwise the choice decides, then the file installed. */
    internal fun showsPhoneLayout(appType: String?, installedIsPhoneApp: Boolean, isTelevision: Boolean): Boolean = when {
        isTelevision -> false
        appType == "mobile" -> true
        appType == "tv" -> false
        else -> installedIsPhoneApp
    }
}
