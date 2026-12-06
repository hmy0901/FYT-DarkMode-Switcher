package com.fyt.darkmode

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager
    private val executor = Executors.newSingleThreadExecutor()

    private lateinit var tvCurrentMode: TextView
    private lateinit var tvLastTier: TextView
    private lateinit var tvPermissionStatus: TextView
    private lateinit var cardAdbGuide: MaterialCardView
    private lateinit var tvAdbCommand: TextView
    private lateinit var btnCopyAdb: MaterialButton
    private lateinit var btnSwitchDark: MaterialButton
    private lateinit var btnSwitchLight: MaterialButton
    private lateinit var btnToggleMode: MaterialButton
    private lateinit var btnClearLogs: MaterialButton
    private lateinit var tvLogs: TextView
    private lateinit var scrollLogs: ScrollView

    private var isSwitching = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = PrefsManager(this)
        bindViews()
        setupListeners()
        refreshUi()
    }

    override fun onResume() {
        super.onResume()
        refreshUi()
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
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
            refreshUi()
            Toast.makeText(this, "已清除診斷日誌", Toast.LENGTH_SHORT).show()
        }
    }

    private fun executeSwitch(targetDark: Boolean, isToggle: Boolean) {
        if (isSwitching) return
        setButtonsEnabled(false)

        executor.execute {
            val source = if (isToggle) "一鍵反轉" else "手動按鈕"
            val result = DarkModeEngine.setDarkMode(applicationContext, targetDark, source)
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
