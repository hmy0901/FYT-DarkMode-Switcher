package com.fyt.darkmode

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import java.util.concurrent.Executors

/**
 * Transparent no-UI activity for desktop shortcuts and FYT steering-wheel button bindings.
 * Performs a dark/light toggle immediately, shows a short Toast with the effective tier, and finishes.
 */
class ToggleShortcutActivity : Activity() {

    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (intent?.action == Intent.ACTION_CREATE_SHORTCUT) {
            val shortcutIntent = Intent(this, ToggleShortcutActivity::class.java).apply {
                action = ACTION_TOGGLE
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val shortcutInfo = ShortcutInfoCompat.Builder(this, "fyt_toggle_shortcut")
                .setShortLabel(getString(R.string.shortcut_toggle_short))
                .setLongLabel(getString(R.string.shortcut_toggle_long))
                .setIcon(IconCompat.createWithResource(this, R.drawable.ic_toggle_mode))
                .setIntent(shortcutIntent)
                .build()
            setResult(RESULT_OK, ShortcutManagerCompat.createShortcutResultIntent(this, shortcutInfo))
            finish()
            return
        }

        val appContext = applicationContext
        executor.execute {
            val result = DarkModeEngine.toggle(appContext, "捷徑／方向盤按鍵")
            if (result.success) {
                PrefsManager(appContext).setDesiredDark(result.targetDark)
            }
            val modeText = if (result.targetDark) "深色" else "淺色"
            val message = if (result.success) {
                "已切換為${modeText}模式（${result.tier.shortName}）"
            } else {
                "切換${modeText}模式失敗"
            }
            runOnUiThread {
                Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
                finish()
                overridePendingTransition(0, 0)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }

    companion object {
        const val ACTION_TOGGLE = "com.fyt.darkmode.ACTION_TOGGLE"
    }
}
