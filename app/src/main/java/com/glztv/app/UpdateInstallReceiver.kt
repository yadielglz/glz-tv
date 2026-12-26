package com.glztv.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

/** Result of a self-update committed by [GithubUpdateManager.installUpdate]. */
class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("glz_tv", Context.MODE_PRIVATE)
        val updating = intent.getStringExtra(GithubUpdateManager.EXTRA_VERSION).orEmpty()
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                // Android 11 and older, or the system wants confirmation: show the normal install prompt.
                val confirm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                }
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    GithubUpdateManager.noteState(prefs, GithubUpdateManager.UpdateState.WAITING_OK, updating)
                    if (GithubUpdateManager.appOnScreen) runCatching { context.startActivity(confirm) }
                    else GithubUpdateManager.pendingConfirm = confirm // MainActivity asks as soon as it is back.
                }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit // The new version is in; BootReceiver reopens the app.
            else -> {
                val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "Update could not be installed"
                prefs.edit()
                    .putBoolean(GithubUpdateManager.PREF_RELAUNCH_AFTER_UPDATE, false)
                    .apply()
                GithubUpdateManager.noteState(prefs, GithubUpdateManager.UpdateState.FAILED, updating, message)
            }
        }
    }
}
