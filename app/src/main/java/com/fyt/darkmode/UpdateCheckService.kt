package com.fyt.darkmode

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.util.concurrent.Executors

/**
 * One-shot background service triggered after boot to check GitHub Releases once
 * connectivity is established.
 */
class UpdateCheckService : Service() {

    private val executor = Executors.newSingleThreadExecutor()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        executor.execute {
            try {
                runCheck()
            } finally {
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdownNow()
    }

    private fun runCheck() {
        val prefs = PrefsManager(this)
        if (!prefs.isAutoCheckUpdateEnabled) return

        // Wait up to 25s for car head-unit Wi-Fi/LTE connection after boot
        var connected = false
        for (attempt in 0 until 5) {
            if (isNetworkConnected()) {
                connected = true
                break
            }
            try {
                Thread.sleep(5_000L)
            } catch (_: InterruptedException) {
                return
            }
        }
        if (!connected) {
            prefs.appendSingleLog("開機自動檢查更新略過：尚未偵測到網路連線。")
            return
        }

        val result = UpdateManager.checkForUpdates(this, prefs.isBetaChannelEnabled)
        if (result is UpdateManager.CheckResult.UpdateAvailable) {
            val release = result.release
            if (prefs.isAutoDownloadInstallEnabled) {
                runCatching {
                    val apkFile = UpdateManager.downloadApk(this, release)
                    UpdateManager.installApk(
                        this,
                        apkFile,
                        release.tagName,
                        preferSilentRoot = true
                    )
                }.onFailure { err ->
                    prefs.appendSingleLog("開機自動更新失敗：${err.message}")
                    postUpdateNotification(release)
                }
            } else {
                postUpdateNotification(release)
            }
        }
    }

    private fun isNetworkConnected(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun postUpdateNotification(release: UpdateManager.ReleaseInfo) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            manager.getNotificationChannel(CHANNEL_ID) == null
        ) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.update_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = getString(R.string.update_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            2001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val typeLabel = if (release.isPrerelease) "Beta 版" else "正式版"
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_toggle_mode)
            .setContentTitle("發現新版本 ${release.tagName}（$typeLabel）")
            .setContentText("點擊開啟 FYT 深淺切換進行下載與安裝")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        manager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val CHANNEL_ID = "update_notify_channel"
        private const val NOTIFICATION_ID = 2001
    }
}
