package com.fyt.darkmode

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import java.util.concurrent.Executors

/**
 * Quick Settings Tile for one-tap dark/light mode switching from the notification shade.
 */
class DarkModeTileService : TileService() {

    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onStartListening() {
        super.onStartListening()
        updateTileAppearance()
    }

    override fun onClick() {
        super.onClick()
        val appContext = applicationContext
        executor.execute {
            val result = DarkModeEngine.toggle(appContext, "下拉狀態欄磁貼")
            if (result.success) {
                PrefsManager(appContext).setDesiredDark(result.targetDark)
            }
            mainHandler.post {
                updateTileAppearance()
                val modeText = if (result.targetDark) "深色" else "淺色"
                val message = if (result.success) {
                    "已切換為${modeText}模式（${result.tier.shortName}）"
                } else {
                    "切換${modeText}模式失敗"
                }
                Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        executor.shutdown()
    }

    private fun updateTileAppearance() {
        val tile = qsTile ?: return
        val isDark = DarkModeEngine.isNightModeActive(applicationContext)
        tile.state = if (isDark) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = if (isDark) {
            getString(R.string.tile_label_dark)
        } else {
            getString(R.string.tile_label_light)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = PrefsManager(applicationContext).getLastTierLabel()
        }
        tile.updateTile()
    }
}
