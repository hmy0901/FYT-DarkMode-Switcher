package com.fyt.darkmode

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Restores scheduled auto-switching and anti-override guard after car head-unit boot.
 */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Intent.ACTION_BOOT_COMPLETED) {
            DarkModeGuardService.syncServiceState(context)
        }
    }
}
