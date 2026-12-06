package com.fyt.darkmode

import android.content.Context
import android.content.SharedPreferences
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Manages persisted state, last effective tier, rolling diagnostic logs,
 * scheduled auto-switch settings, anti-override guard, and update preferences.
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
    fun appendSingleLog(message: String) {
        val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
        appendLogs(listOf("[$time] $message"))
    }

    @Synchronized
    fun getLogs(): String {
        return prefs.getString(KEY_LOGS, "") ?: ""
    }

    @Synchronized
    fun clearLogs() {
        prefs.edit().remove(KEY_LOGS).apply()
    }

    var isScheduleEnabled: Boolean
        get() = prefs.getBoolean(KEY_SCHEDULE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_SCHEDULE_ENABLED, value).apply()

    var dayStartHour: Int
        get() = prefs.getInt(KEY_DAY_HOUR, 6)
        set(value) = prefs.edit().putInt(KEY_DAY_HOUR, value).apply()

    var dayStartMinute: Int
        get() = prefs.getInt(KEY_DAY_MINUTE, 30)
        set(value) = prefs.edit().putInt(KEY_DAY_MINUTE, value).apply()

    var nightStartHour: Int
        get() = prefs.getInt(KEY_NIGHT_HOUR, 18)
        set(value) = prefs.edit().putInt(KEY_NIGHT_HOUR, value).apply()

    var nightStartMinute: Int
        get() = prefs.getInt(KEY_NIGHT_MINUTE, 30)
        set(value) = prefs.edit().putInt(KEY_NIGHT_MINUTE, value).apply()

    var isAntiOverrideEnabled: Boolean
        get() = prefs.getBoolean(KEY_ANTI_OVERRIDE_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ANTI_OVERRIDE_ENABLED, value).apply()

    /**
     * -1 = unset, 0 = light, 1 = dark
     */
    var desiredDarkMode: Int
        get() = prefs.getInt(KEY_DESIRED_DARK_MODE, MODE_UNSET)
        set(value) = prefs.edit().putInt(KEY_DESIRED_DARK_MODE, value).apply()

    /**
     * -1 = unset, 0 = light, 1 = dark
     */
    var lastScheduledDark: Int
        get() = prefs.getInt(KEY_LAST_SCHEDULED_DARK, MODE_UNSET)
        set(value) = prefs.edit().putInt(KEY_LAST_SCHEDULED_DARK, value).apply()

    var isAutoCheckUpdateEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CHECK_UPDATE, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CHECK_UPDATE, value).apply()

    var isAutoDownloadInstallEnabled: Boolean
        get() = prefs.getBoolean(KEY_AUTO_DOWNLOAD_INSTALL, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_DOWNLOAD_INSTALL, value).apply()

    var isBetaChannelEnabled: Boolean
        get() = prefs.getBoolean(KEY_BETA_CHANNEL, false)
        set(value) = prefs.edit().putBoolean(KEY_BETA_CHANNEL, value).apply()

    fun setDesiredDark(isDark: Boolean) {
        desiredDarkMode = if (isDark) MODE_DARK else MODE_LIGHT
    }

    fun isCurrentlyNightSchedule(calendar: Calendar = Calendar.getInstance()): Boolean {
        val nowMinutes = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        val dayMinutes = dayStartHour * 60 + dayStartMinute
        val nightMinutes = nightStartHour * 60 + nightStartMinute

        return if (dayMinutes < nightMinutes) {
            nowMinutes < dayMinutes || nowMinutes >= nightMinutes
        } else if (dayMinutes > nightMinutes) {
            nowMinutes in nightMinutes until dayMinutes
        } else {
            false
        }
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
        private const val KEY_SCHEDULE_ENABLED = "schedule_enabled"
        private const val KEY_DAY_HOUR = "day_start_hour"
        private const val KEY_DAY_MINUTE = "day_start_minute"
        private const val KEY_NIGHT_HOUR = "night_start_hour"
        private const val KEY_NIGHT_MINUTE = "night_start_minute"
        private const val KEY_ANTI_OVERRIDE_ENABLED = "anti_override_enabled"
        private const val KEY_DESIRED_DARK_MODE = "desired_dark_mode"
        private const val KEY_LAST_SCHEDULED_DARK = "last_scheduled_dark"
        private const val KEY_AUTO_CHECK_UPDATE = "auto_check_update"
        private const val KEY_AUTO_DOWNLOAD_INSTALL = "auto_download_install"
        private const val KEY_BETA_CHANNEL = "beta_channel_enabled"
        private const val MAX_LOG_LINES = 80

        const val DEFAULT_TIER_LABEL = "尚未切換"
        const val MODE_UNSET = -1
        const val MODE_LIGHT = 0
        const val MODE_DARK = 1
    }
}
