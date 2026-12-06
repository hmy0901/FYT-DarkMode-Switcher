package com.fyt.darkmode

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Manages persisted state, last effective tier, and rolling diagnostic logs.
 */
class PrefsManager(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun saveLastResult(tierDisplayName: String, targetDark: Boolean) {
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        prefs.edit()
            .putString(KEY_LAST_TIER, tierDisplayName)
            .putBoolean(KEY_LAST_TARGET_DARK, targetDark)
            .putString(KEY_LAST_TIME, timestamp)
            .apply()
    }

    fun getLastTierLabel(): String {
        return prefs.getString(KEY_LAST_TIER, DEFAULT_TIER_LABEL) ?: DEFAULT_TIER_LABEL
    }

    fun getLastSwitchTime(): String {
        return prefs.getString(KEY_LAST_TIME, "") ?: ""
    }

    @Synchronized
    fun appendLogs(newLines: List<String>) {
        if (newLines.isEmpty()) return
        val existing = getLogLines().toMutableList()
        existing.addAll(newLines)
        val trimmed = if (existing.size > MAX_LOG_LINES) {
            existing.takeLast(MAX_LOG_LINES)
        } else {
            existing
        }
        prefs.edit().putString(KEY_LOGS, trimmed.joinToString("\n")).apply()
    }

    @Synchronized
    fun getLogs(): String {
        return prefs.getString(KEY_LOGS, "") ?: ""
    }

    @Synchronized
    fun clearLogs() {
        prefs.edit().remove(KEY_LOGS).apply()
    }

    private fun getLogLines(): List<String> {
        val raw = prefs.getString(KEY_LOGS, "") ?: ""
        return if (raw.isEmpty()) emptyList() else raw.split("\n")
    }

    companion object {
        private const val PREFS_NAME = "fyt_darkmode_prefs"
        private const val KEY_LAST_TIER = "last_tier"
        private const val KEY_LAST_TARGET_DARK = "last_target_dark"
        private const val KEY_LAST_TIME = "last_time"
        private const val KEY_LOGS = "diagnostic_logs"
        private const val MAX_LOG_LINES = 80
        const val DEFAULT_TIER_LABEL = "尚未切換"
    }
}
