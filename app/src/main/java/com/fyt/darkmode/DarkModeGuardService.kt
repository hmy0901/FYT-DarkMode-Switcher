package com.fyt.darkmode

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Background foreground service running every 30 seconds to handle:
 * 1) Scheduled day/night automatic dark mode switching
 * 2) Anti-override guard against FYT stock headlight service (com.syu.ms)
 */
class DarkModeGuardService : Service() {

    private var scheduler: ScheduledExecutorService? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
        startForeground(NOTIFICATION_ID, buildNotification())
        startPeriodicCheck()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = PrefsManager(this)
        if (!prefs.isScheduleEnabled && !prefs.isAntiOverrideEnabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scheduler?.shutdownNow()
        scheduler = null
        super.onDestroy()
    }

    private fun startPeriodicCheck() {
        if (scheduler != null) return
        val executor = Executors.newSingleThreadScheduledExecutor()
        scheduler = executor
        executor.scheduleWithFixedDelay(
            { runCatching { evaluateAndEnforce() } },
            0L,
            CHECK_INTERVAL_SECONDS,
            TimeUnit.SECONDS
        )
    }

    private fun evaluateAndEnforce() {
        val prefs = PrefsManager(this)
        val scheduleEnabled = prefs.isScheduleEnabled
        val antiOverrideEnabled = prefs.isAntiOverrideEnabled

        if (!scheduleEnabled && !antiOverrideEnabled) {
            stopSelf()
            return
        }

        val currentDark = DarkModeEngine.isNightModeActive(this)

        if (scheduleEnabled) {
            val scheduledDark = prefs.isCurrentlyNightSchedule()
            val scheduledInt = if (scheduledDark) PrefsManager.MODE_DARK else PrefsManager.MODE_LIGHT
            val periodChanged = prefs.lastScheduledDark != scheduledInt

            if (periodChanged) {
                prefs.lastScheduledDark = scheduledInt
                prefs.setDesiredDark(scheduledDark)
                if (currentDark != scheduledDark) {
                    val label = if (scheduledDark) "夜晚深色" else "白天淺色"
                    prefs.appendSingleLog("定時切換觸發：進入${label}時段")
                    DarkModeEngine.setDarkMode(this, scheduledDark, "定時自動切換")
                    return
                }
            }
        }

        if (antiOverrideEnabled) {
            val desiredInt = prefs.desiredDarkMode
            val expectedDark = when {
                desiredInt == PrefsManager.MODE_DARK -> true
                desiredInt == PrefsManager.MODE_LIGHT -> false
                scheduleEnabled -> prefs.isCurrentlyNightSchedule()
                else -> return
            }

            if (currentDark != expectedDark) {
                val targetName = if (expectedDark) "深色" else "淺色"
                prefs.appendSingleLog("偵測到系統模式遭外部服務（如 com.syu.ms）覆寫，自動恢復為${targetName}模式")
                DarkModeEngine.setDarkMode(this, expectedDark, "防覆寫守護")
            }
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.guard_channel_name),
                    NotificationManager.IMPORTANCE_MIN
                ).apply {
                    description = getString(R.string.guard_channel_desc)
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(): Notification {
        val openIntent = Intent(this, MainActivity::class.java)
        val pendingFlags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pendingIntent = PendingIntent.getActivity(this, 0, openIntent, pendingFlags)

        val prefs = PrefsManager(this)
        val statusParts = mutableListOf<String>()
        if (prefs.isScheduleEnabled) statusParts.add("定時切換")
        if (prefs.isAntiOverrideEnabled) statusParts.add("防覆寫守護 (30s)")
        val contentText = if (statusParts.isEmpty()) {
            getString(R.string.guard_notif_idle)
        } else {
            "運作中：${statusParts.joinToString(" + ")}"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_toggle_mode)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(contentText)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "darkmode_guard_channel"
        private const val NOTIFICATION_ID = 1001
        private const val CHECK_INTERVAL_SECONDS = 30L

        fun syncServiceState(context: Context) {
            val appContext = context.applicationContext
            val prefs = PrefsManager(appContext)
            val shouldRun = prefs.isScheduleEnabled || prefs.isAntiOverrideEnabled
            val serviceIntent = Intent(appContext, DarkModeGuardService::class.java)
            if (shouldRun) {
                ContextCompat.startForegroundService(appContext, serviceIntent)
            } else {
                appContext.stopService(serviceIntent)
            }
        }
    }
}
