package com.fyt.darkmode

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Restores scheduled auto-switching / anti-override guard and runs boot update check if enabled.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            DarkModeGuardService.syncServiceState(context)
            if (PrefsManager(context).isAutoCheckUpdateEnabled) {
                runCatching {
                    context.startService(Intent(context, UpdateCheckService::class.java))
                }
            }
        }
    }
}
