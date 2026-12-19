package com.glztv.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED &&
            intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val preferences = context.getSharedPreferences("glz_tv", Context.MODE_PRIVATE)
        // After a "Restart to update" self-update, always reopen the app, even without auto-start.
        val reopenAfterUpdate = intent.action == Intent.ACTION_MY_PACKAGE_REPLACED &&
            preferences.getBoolean(GithubUpdateManager.PREF_RELAUNCH_AFTER_UPDATE, false)
        if (reopenAfterUpdate) {
            preferences.edit().putBoolean(GithubUpdateManager.PREF_RELAUNCH_AFTER_UPDATE, false).apply()
        }
        if (!reopenAfterUpdate && !preferences.getBoolean("auto_start", false)) return

        runCatching {
            context.startActivity(
                Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    putExtra("boot_launch", true)
                }
            )
        }
    }
}
