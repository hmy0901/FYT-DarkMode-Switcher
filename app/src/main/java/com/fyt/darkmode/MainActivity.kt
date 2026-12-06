package com.fyt.darkmode

import android.app.TimePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.materialswitch.MaterialSwitch
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager
    private val executor = Executors.newSingleThreadExecutor()
    private val updateExecutor = Executors.newSingleThreadExecutor()

    private lateinit var tvCurrentMode: TextView
    private lateinit var tvLastTier: TextView
    private lateinit var tvPermissionStatus: TextView
    private lateinit var cardAdbGuide: MaterialCardView
    private lateinit var tvAdbCommand: TextView
    private lateinit var btnCopyAdb: MaterialButton
    private lateinit var btnSwitchDark: MaterialButton
    private lateinit var btnSwitchLight: MaterialButton
    private lateinit var btnToggleMode: MaterialButton
    private lateinit var switchSchedule: MaterialSwitch
    private lateinit var btnDayTime: MaterialButton
    private lateinit var btnNightTime: MaterialButton
    private lateinit var switchAntiOverride: MaterialSwitch
    private lateinit var btnPinShortcut: MaterialButton

    private lateinit var tvUpdateVersionChannel: TextView
    private lateinit var tvUpdateStatus: TextView
    private lateinit var tvReleaseNotes: TextView
    private lateinit var btnCheckUpdate: MaterialButton
    private lateinit var btnDownloadUpdate: MaterialButton
    private lateinit var btnSilentUpdate: MaterialButton
    private lateinit var switchAutoCheckUpdate: MaterialSwitch
    private lateinit var switchAutoDownloadInstall: MaterialSwitch
    private lateinit var switchBetaChannel: MaterialSwitch

    private lateinit var btnClearLogs: MaterialButton
    private lateinit var tvLogs: TextView
    private lateinit var scrollLogs: ScrollView

    private var isSwitching = false
    private var isCheckingOrDownloading = false
    private var suppressSwitchCallbacks = false
    private var availableRelease: UpdateManager.ReleaseInfo? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = PrefsManager(this)
        bindViews()
        setupListeners()
        refreshUi()
        DarkModeGuardService.syncServiceState(this)

        if (prefs.isAutoCheckUpdateEnabled) {
            checkForUpdates(isUserTriggered = false)
        }
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
        DarkModeGuardService.syncServiceState(this)
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
        updateExecutor.shutdown()
    }

    private fun bindViews() {
        tvCurrentMode = findViewById(R.id.tvCurrentMode)
        tvLastTier = findViewById(R.id.tvLastTier)
        tvPermissionStatus = findViewById(R.id.tvPermissionStatus)
        cardAdbGuide = findViewById(R.id.cardAdbGuide)
        tvAdbCommand = findViewById(R.id.tvAdbCommand)
        btnCopyAdb = findViewById(R.id.btnCopyAdb)
        btnSwitchDark = findViewById(R.id.btnSwitchDark)
        btnSwitchLight = findViewById(R.id.btnSwitchLight)
        btnToggleMode = findViewById(R.id.btnToggleMode)
        switchSchedule = findViewById(R.id.switchSchedule)
        btnDayTime = findViewById(R.id.btnDayTime)
        btnNightTime = findViewById(R.id.btnNightTime)
        switchAntiOverride = findViewById(R.id.switchAntiOverride)
        btnPinShortcut = findViewById(R.id.btnPinShortcut)

        tvUpdateVersionChannel = findViewById(R.id.tvUpdateVersionChannel)
        tvUpdateStatus = findViewById(R.id.tvUpdateStatus)
        tvReleaseNotes = findViewById(R.id.tvReleaseNotes)
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate)
        btnDownloadUpdate = findViewById(R.id.btnDownloadUpdate)
        btnSilentUpdate = findViewById(R.id.btnSilentUpdate)
        switchAutoCheckUpdate = findViewById(R.id.switchAutoCheckUpdate)
        switchAutoDownloadInstall = findViewById(R.id.switchAutoDownloadInstall)
        switchBetaChannel = findViewById(R.id.switchBetaChannel)

        btnClearLogs = findViewById(R.id.btnClearLogs)
        tvLogs = findViewById(R.id.tvLogs)
        scrollLogs = findViewById(R.id.scrollLogs)
    }

    private fun setupListeners() {
        btnSwitchDark.setOnClickListener {
            executeSwitch(targetDark = true, isToggle = false)
        }
        btnSwitchLight.setOnClickListener {
            executeSwitch(targetDark = false, isToggle = false)
        }
        btnToggleMode.setOnClickListener {
            executeSwitch(targetDark = !DarkModeEngine.isNightModeActive(this), isToggle = true)
        }
        btnCopyAdb.setOnClickListener {
            copyAdbCommand()
        }
        btnClearLogs.setOnClickListener {
            prefs.clearLogs()
            refreshLogsOnly()
            Toast.makeText(this, "已清除診斷日誌", Toast.LENGTH_SHORT).show()
        }

        switchSchedule.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.isScheduleEnabled = isChecked
            prefs.lastScheduledDark = PrefsManager.MODE_UNSET
            DarkModeGuardService.syncServiceState(this)
            refreshAutomationControls()
        }

        btnDayTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, hour, minute ->
                    prefs.dayStartHour = hour
                    prefs.dayStartMinute = minute
                    prefs.lastScheduledDark = PrefsManager.MODE_UNSET
                    refreshAutomationControls()
                    DarkModeGuardService.syncServiceState(this)
                },
                prefs.dayStartHour,
                prefs.dayStartMinute,
                true
            ).show()
        }

        btnNightTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, hour, minute ->
                    prefs.nightStartHour = hour
                    prefs.nightStartMinute = minute
                    prefs.lastScheduledDark = PrefsManager.MODE_UNSET
                    refreshAutomationControls()
                    DarkModeGuardService.syncServiceState(this)
                },
                prefs.nightStartHour,
                prefs.nightStartMinute,
                true
            ).show()
        }

        switchAntiOverride.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.isAntiOverrideEnabled = isChecked
            if (isChecked && prefs.desiredDarkMode == PrefsManager.MODE_UNSET) {
                prefs.setDesiredDark(DarkModeEngine.isNightModeActive(this))
            }
            DarkModeGuardService.syncServiceState(this)
            val statusMsg = if (isChecked) {
                "已啟用防覆寫守護（每 30 秒檢查一次）"
            } else {
                "已關閉防覆寫守護"
            }
            Toast.makeText(this, statusMsg, Toast.LENGTH_SHORT).show()
        }

        btnPinShortcut.setOnClickListener {
            pinToggleShortcut()
        }

        btnCheckUpdate.setOnClickListener {
            checkForUpdates(isUserTriggered = true)
        }
        btnDownloadUpdate.setOnClickListener {
            availableRelease?.let { release ->
                downloadAndInstall(release, preferSilentRoot = prefs.isAutoDownloadInstallEnabled)
            }
        }
        btnSilentUpdate.setOnClickListener {
            availableRelease?.let { release ->
                downloadAndInstall(release, preferSilentRoot = true)
            }
        }

        switchAutoCheckUpdate.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.isAutoCheckUpdateEnabled = isChecked
        }

        switchAutoDownloadInstall.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.isAutoDownloadInstallEnabled = isChecked
        }

        switchBetaChannel.setOnCheckedChangeListener { _, isChecked ->
            if (suppressSwitchCallbacks) return@setOnCheckedChangeListener
            prefs.isBetaChannelEnabled = isChecked
            availableRelease = null
            refreshUpdateHeader()
            checkForUpdates(isUserTriggered = true)
        }
    }

    private fun checkForUpdates(isUserTriggered: Boolean) {
        if (isCheckingOrDownloading) return
        setUpdateBusy(true)
        tvUpdateStatus.text = getString(R.string.update_status_checking)
        btnDownloadUpdate.visibility = View.GONE
        btnSilentUpdate.visibility = View.GONE
        tvReleaseNotes.visibility = View.GONE

        val includeBeta = prefs.isBetaChannelEnabled
        updateExecutor.execute {
            val result = UpdateManager.checkForUpdates(applicationContext, includeBeta)
            runOnUiThread {
                setUpdateBusy(false)
                refreshLogsOnly()
                when (result) {
                    is UpdateManager.CheckResult.UpdateAvailable -> {
                        val release = result.release
                        availableRelease = release
                        val typeLabel = if (release.isPrerelease) "Beta 測試版" else "Stable 正式版"
                        tvUpdateStatus.text =
                            "發現新版本：${release.tagName}（$typeLabel）｜目前為 v${result.currentVersion}"
                        if (release.body.isNotBlank()) {
                            tvReleaseNotes.text = release.body
                            tvReleaseNotes.visibility = View.VISIBLE
                        }
                        btnDownloadUpdate.visibility = View.VISIBLE
                        btnSilentUpdate.visibility = View.VISIBLE

                        if (prefs.isAutoDownloadInstallEnabled) {
                            downloadAndInstall(release, preferSilentRoot = true)
                        }
                    }

                    is UpdateManager.CheckResult.UpToDate -> {
                        availableRelease = null
                        val latestStr = result.latestRelease?.tagName ?: "無"
                        tvUpdateStatus.text =
                            "目前已是最新版本（本機 v${result.currentVersion}，遠端最新 $latestStr）"
                        if (isUserTriggered) {
                            Toast.makeText(this, "目前已是最新版本", Toast.LENGTH_SHORT).show()
                        }
                    }

                    is UpdateManager.CheckResult.Error -> {
                        availableRelease = null
                        tvUpdateStatus.text = result.message
                        if (isUserTriggered) {
                            Toast.makeText(this, "檢查更新失敗", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
        }
    }

    private fun downloadAndInstall(
        release: UpdateManager.ReleaseInfo,
        preferSilentRoot: Boolean
    ) {
        if (isCheckingOrDownloading) return
        setUpdateBusy(true)
        tvUpdateStatus.text = "正在下載 ${release.tagName}（0%）..."

        updateExecutor.execute {
            try {
                val apkFile = UpdateManager.downloadApk(applicationContext, release) { percent ->
                    runOnUiThread {
                        tvUpdateStatus.text = "正在下載 ${release.tagName}（$percent%）..."
                    }
                }
                val (ok, tier) = UpdateManager.installApk(
                    applicationContext,
                    apkFile,
                    release.tagName,
                    preferSilentRoot = preferSilentRoot
                )
                runOnUiThread {
                    setUpdateBusy(false)
                    refreshLogsOnly()
                    tvUpdateStatus.text = if (ok) {
                        "已觸發安裝 ${release.tagName}（${tier.displayName}）"
                    } else {
                        "下載完成，但安裝失敗（${tier.displayName}）"
                    }
                }
            } catch (e: Exception) {
                prefs.appendSingleLog("下載或安裝失敗：${e.javaClass.simpleName}: ${e.message}")
                runOnUiThread {
                    setUpdateBusy(false)
                    refreshLogsOnly()
                    tvUpdateStatus.text = "下載或安裝失敗：${e.message}"
                    Toast.makeText(this, "更新失敗：${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun setUpdateBusy(busy: Boolean) {
        isCheckingOrDownloading = busy
        btnCheckUpdate.isEnabled = !busy
        btnDownloadUpdate.isEnabled = !busy
        btnSilentUpdate.isEnabled = !busy
        switchBetaChannel.isEnabled = !busy
    }

    private fun executeSwitch(targetDark: Boolean, isToggle: Boolean) {
        if (isSwitching) return
        setButtonsEnabled(false)

        executor.execute {
            val source = if (isToggle) "一鍵反轉" else "手動按鈕"
            val result = DarkModeEngine.setDarkMode(applicationContext, targetDark, source)
            if (result.success) {
                prefs.setDesiredDark(result.targetDark)
            }
            runOnUiThread {
                setButtonsEnabled(true)
                refreshUi()
                val modeText = if (result.targetDark) "深色模式" else "淺色模式"
                val message = if (result.success) {
                    "已切換為$modeText（${result.tier.shortName}）"
                } else {
                    "切換$modeText 失敗，請查看診斷日誌"
                }
                Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun pinToggleShortcut() {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(this)) {
            Toast.makeText(
                this,
                "目前車機桌面不支援直接釘選，請於應用列表或方向盤按鍵綁定「一鍵切換深淺」",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val shortcutIntent = Intent(this, ToggleShortcutActivity::class.java).apply {
            action = ToggleShortcutActivity.ACTION_TOGGLE
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val shortcutInfo = ShortcutInfoCompat.Builder(this, "fyt_toggle_shortcut")
            .setShortLabel(getString(R.string.shortcut_toggle_short))
            .setLongLabel(getString(R.string.shortcut_toggle_long))
            .setIcon(IconCompat.createWithResource(this, R.drawable.ic_toggle_mode))
            .setIntent(shortcutIntent)
            .build()
        val requested = ShortcutManagerCompat.requestPinShortcut(this, shortcutInfo, null)
        val toastText = if (requested) {
            "已送出桌面捷徑釘選請求"
        } else {
            "無法建立捷徑，請直接於應用列表使用「一鍵切換深淺」"
        }
        Toast.makeText(this, toastText, Toast.LENGTH_SHORT).show()
    }

    private fun setButtonsEnabled(enabled: Boolean) {
        isSwitching = !enabled
        btnSwitchDark.isEnabled = enabled
        btnSwitchLight.isEnabled = enabled
        btnToggleMode.isEnabled = enabled
    }

    private fun copyAdbCommand() {
        val cmd = getString(R.string.adb_grant_command)
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("ADB Command", cmd))
        Toast.makeText(this, "已複製 ADB 授權指令", Toast.LENGTH_SHORT).show()
    }

    private fun refreshUi() {
        val isDark = DarkModeEngine.isNightModeActive(this)
        tvCurrentMode.text = if (isDark) {
            getString(R.string.status_mode_dark)
        } else {
            getString(R.string.status_mode_light)
        }

        val lastTier = prefs.getLastTierLabel()
        val lastTime = prefs.getLastSwitchTime()
        tvLastTier.text = if (lastTime.isNotEmpty()) {
            getString(R.string.status_tier_format_with_time, lastTier, lastTime)
        } else {
            getString(R.string.status_tier_format, lastTier)
        }

        val hasSecurePerm = DarkModeEngine.hasWriteSecureSettingsPermission(this)
        if (hasSecurePerm) {
            tvPermissionStatus.text = getString(R.string.permission_granted)
            cardAdbGuide.visibility = View.GONE
        } else {
            tvPermissionStatus.text = getString(R.string.permission_not_granted)
            cardAdbGuide.visibility = View.VISIBLE
            tvAdbCommand.text = getString(R.string.adb_grant_command)
        }

        refreshAutomationControls()
        refreshUpdateControls()
        refreshLogsOnly()
    }

    private fun refreshAutomationControls() {
        suppressSwitchCallbacks = true
        switchSchedule.isChecked = prefs.isScheduleEnabled
        switchAntiOverride.isChecked = prefs.isAntiOverrideEnabled
        suppressSwitchCallbacks = false

        btnDayTime.text = getString(
            R.string.btn_day_time_format,
            prefs.dayStartHour,
            prefs.dayStartMinute
        )
        btnNightTime.text = getString(
            R.string.btn_night_time_format,
            prefs.nightStartHour,
            prefs.nightStartMinute
        )
        btnDayTime.isEnabled = prefs.isScheduleEnabled
        btnNightTime.isEnabled = prefs.isScheduleEnabled
    }

    private fun refreshUpdateControls() {
        suppressSwitchCallbacks = true
        switchAutoCheckUpdate.isChecked = prefs.isAutoCheckUpdateEnabled
        switchAutoDownloadInstall.isChecked = prefs.isAutoDownloadInstallEnabled
        switchBetaChannel.isChecked = prefs.isBetaChannelEnabled
        suppressSwitchCallbacks = false
        refreshUpdateHeader()
    }

    private fun refreshUpdateHeader() {
        val currentVersion = UpdateManager.getInstalledVersionName(this)
        val channelLabel = if (prefs.isBetaChannelEnabled) {
            getString(R.string.update_channel_beta)
        } else {
            getString(R.string.update_channel_stable)
        }
        tvUpdateVersionChannel.text = "目前版本：v$currentVersion • 追蹤通道：$channelLabel"
    }

    private fun refreshLogsOnly() {
        val logs = prefs.getLogs()
        tvLogs.text = if (logs.isBlank()) {
            getString(R.string.logs_empty_placeholder)
        } else {
            logs
        }
        scrollLogs.post {
            scrollLogs.fullScroll(View.FOCUS_DOWN)
        }
    }
}
