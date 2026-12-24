package com.glztv.app

import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

/**
 * Runtime form-factor guard ensuring Android TV / Google TV / Fire TV hardware
 * always uses the TV interface and regular ATV update channel, even if a Mobile
 * APK were accidentally sideloaded or pushed onto a TV box.
 */
object DeviceFormFactor {
    fun isTelevision(context: Context): Boolean {
        val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_TYPE_MASK
        if (uiMode == Configuration.UI_MODE_TYPE_TELEVISION) return true
        val pm = context.packageManager
        return pm.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            pm.hasSystemFeature("amazon.hardware.fire_tv")
    }

    fun isMobileExperience(context: Context): Boolean =
        BuildConfig.IS_MOBILE && !isTelevision(context)

    /** What setup suggests before anyone chose: "mobile" on a phone, even one that got the TV app. */
    fun suggestedAppType(context: Context, chosen: String?): String {
        if (chosen == "mobile" || chosen == "tv") return chosen
        val pm = context.packageManager
        val phone = !isTelevision(context) && (BuildConfig.IS_MOBILE || pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY))
        return if (phone) "mobile" else "tv"
    }

    /** Whether updates should bring the phone app: a phone that got the TV app is moved over from GLZ Hub. */
    fun wantsPhoneApp(context: Context, hubAppType: String?): Boolean =
        wantsPhoneApp(hubAppType, BuildConfig.IS_MOBILE, isTelevision(context))

    /** TV hardware always gets the TV app, whatever the Hub says. Otherwise the Hub decides, then what is installed. */
    internal fun wantsPhoneApp(hubAppType: String?, installedIsPhoneApp: Boolean, isTelevision: Boolean): Boolean = when {
        isTelevision -> false
        hubAppType == "mobile" -> true
        hubAppType == "tv" -> false
        else -> installedIsPhoneApp
    }
}
