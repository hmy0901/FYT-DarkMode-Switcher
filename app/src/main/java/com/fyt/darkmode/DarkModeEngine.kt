package com.fyt.darkmode

import android.Manifest
import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 4-tier dark/light mode switching engine:
 * Strictly executes Non-Root tiers (Tier 1 -> Tier 2 -> Tier 3) before falling back to Root (Tier 4).
 */
object DarkModeEngine {

    private const val VERIFY_DELAY_MS = 300L
    private const val SHELL_TIMEOUT_SEC = 4L

    enum class SwitchTier(val shortName: String, val displayName: String) {
        TIER_1_API("Tier 1", "Tier 1 (Non-Root API)"),
        TIER_2_SECURE_SETTINGS("Tier 2", "Tier 2 (Non-Root Settings.Secure)"),
        TIER_3_SHELL("Tier 3", "Tier 3 (Non-Root Shell)"),
        TIER_4_ROOT("Tier 4", "Tier 4 (Root Fallback)"),
        FAILED("失敗", "全部層級失敗")
    }

    data class SwitchResult(
        val success: Boolean,
        val tier: SwitchTier,
        val targetDark: Boolean,
        val verified: Boolean,
        val logs: List<String>
    )

    private data class CommandOutput(
        val executed: Boolean,
        val exitCode: Int,
        val output: String
    )

    fun isNightModeActive(context: Context): Boolean {
        val uiMode = context.applicationContext.resources.configuration.uiMode
        return (uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    }

    fun hasWriteSecureSettingsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.WRITE_SECURE_SETTINGS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun toggle(context: Context, triggerSource: String = "手動"): SwitchResult {
        val targetDark = !isNightModeActive(context)
        return setDarkMode(context, targetDark, triggerSource)
    }

    @Synchronized
    fun setDarkMode(
        context: Context,
        targetDark: Boolean,
        triggerSource: String = "手動"
    ): SwitchResult {
        val appContext = context.applicationContext
        val prefs = PrefsManager(appContext)
        val logs = mutableListOf<String>()
        val targetLabel = if (targetDark) "深色 (YES)" else "淺色 (NO)"

        fun log(msg: String) {
            val time = SimpleDateFormat("HH:mm:ss.SSS", Locale.getDefault()).format(Date())
            logs.add("[$time] $msg")
        }

        log("開始切換 -> $targetLabel（來源：$triggerSource）")

        // Tier 1: Non-Root Native API (UiModeManager.setNightMode)
        if (tryTier1Api(appContext, targetDark, ::log)) {
            return finishSuccess(prefs, SwitchTier.TIER_1_API, targetDark, verified = true, logs)
        }

        // Tier 2: Non-Root Settings.Secure (requires WRITE_SECURE_SETTINGS)
        if (tryTier2SecureSettings(appContext, targetDark, ::log)) {
            return finishSuccess(prefs, SwitchTier.TIER_2_SECURE_SETTINGS, targetDark, verified = true, logs)
        }

        // Tier 3: Non-Root Shell (cmd uimode night yes/no)
        if (tryTier3Shell(appContext, targetDark, ::log)) {
            return finishSuccess(prefs, SwitchTier.TIER_3_SHELL, targetDark, verified = true, logs)
        }

        // Tier 4: Root Fallback (su -c settings put secure + cmd uimode night)
        val tier4Outcome = tryTier4Root(appContext, targetDark, ::log)
        if (tier4Outcome.first) {
            return finishSuccess(
                prefs,
                SwitchTier.TIER_4_ROOT,
                targetDark,
                verified = tier4Outcome.second,
                logs
            )
        }

        log("全部 4 個切換層級皆失敗，請檢查裝置權限或 Root 狀態。")
        prefs.saveLastResult(SwitchTier.FAILED.displayName, targetDark)
        prefs.appendLogs(logs)
        return SwitchResult(
            success = false,
            tier = SwitchTier.FAILED,
            targetDark = targetDark,
            verified = false,
            logs = logs
        )
    }

    private fun tryTier1Api(
        context: Context,
        targetDark: Boolean,
        log: (String) -> Unit
    ): Boolean {
        return try {
            val uiModeManager = context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager
            val mode = if (targetDark) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO
            uiModeManager.nightMode = mode
            log("Tier 1: 已呼叫 UiModeManager.setNightMode($mode)，等待 ${VERIFY_DELAY_MS}ms 驗證...")
            val verified = verifyAfterDelay(context, targetDark, VERIFY_DELAY_MS)
            if (verified) {
                log("Tier 1 驗證成功：uiMode 已符合目標狀態。")
            } else {
                log("Tier 1 未生效：uiMode 尚未變更（${describeCurrentUiMode(context)}）。")
            }
            verified
        } catch (e: Exception) {
            log("Tier 1 例外：${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    private fun tryTier2SecureSettings(
        context: Context,
        targetDark: Boolean,
        log: (String) -> Unit
    ): Boolean {
        if (!hasWriteSecureSettingsPermission(context)) {
            log("Tier 2 略過：未取得 WRITE_SECURE_SETTINGS 權限。")
            return false
        }
        return try {
            val modeVal = if (targetDark) 2 else 1
            val wrote = Settings.Secure.putInt(context.contentResolver, "ui_night_mode", modeVal)
            log("Tier 2: Settings.Secure.putInt(ui_night_mode=$modeVal) 回傳 $wrote，等待 ${VERIFY_DELAY_MS}ms 驗證...")
            val verified = verifyAfterDelay(context, targetDark, VERIFY_DELAY_MS)
            if (verified) {
                log("Tier 2 驗證成功：uiMode 已符合目標狀態。")
            } else {
                log("Tier 2 未生效：uiMode 尚未變更（${describeCurrentUiMode(context)}）。")
            }
            verified
        } catch (e: Exception) {
            log("Tier 2 例外：${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    private fun tryTier3Shell(
        context: Context,
        targetDark: Boolean,
        log: (String) -> Unit
    ): Boolean {
        val nightArg = if (targetDark) "yes" else "no"
        val result = runShellCommand(arrayOf("cmd", "uimode", "night", nightArg))
        if (!result.executed) {
            log("Tier 3 執行失敗：${result.output}")
            return false
        }
        log("Tier 3: cmd uimode night $nightArg (exit=${result.exitCode}) ${formatOutput(result.output)}，等待 ${VERIFY_DELAY_MS}ms 驗證...")
        val verified = verifyAfterDelay(context, targetDark, VERIFY_DELAY_MS)
        if (verified) {
            log("Tier 3 驗證成功：uiMode 已符合目標狀態。")
        } else {
            log("Tier 3 未生效：uiMode 尚未變更（${describeCurrentUiMode(context)}）。")
        }
        return verified
    }

    /**
     * Returns Pair(success, verified).
     */
    private fun tryTier4Root(
        context: Context,
        targetDark: Boolean,
        log: (String) -> Unit
    ): Pair<Boolean, Boolean> {
        val modeVal = if (targetDark) 2 else 1
        val nightArg = if (targetDark) "yes" else "no"
        val rootCmd = "settings put secure ui_night_mode $modeVal && cmd uimode night $nightArg"
        log("Tier 4 (Root Fallback): 嘗試 su -c \"$rootCmd\"")

        val result = runShellCommand(arrayOf("su", "-c", rootCmd))
        if (!result.executed) {
            log("Tier 4 執行失敗（裝置可能未 Root）：${result.output}")
            return Pair(false, false)
        }

        log("Tier 4 指令回傳 exit=${result.exitCode} ${formatOutput(result.output)}，等待 ${VERIFY_DELAY_MS}ms 驗證...")
        var verified = verifyAfterDelay(context, targetDark, VERIFY_DELAY_MS)
        if (!verified && result.exitCode == 0) {
            // Give FYT framework slightly more time if su returned 0
            verified = verifyAfterDelay(context, targetDark, VERIFY_DELAY_MS)
        }

        if (verified) {
            log("Tier 4 驗證成功：Root 降級切換已完成。")
            return Pair(true, true)
        }

        if (result.exitCode == 0) {
            log("Tier 4 指令回傳 exit=0，但 uiMode 尚未即時反映（${describeCurrentUiMode(context)}），記錄為 Root 已執行。")
            return Pair(true, false)
        }

        log("Tier 4 失敗：su 回傳 exit=${result.exitCode}。")
        return Pair(false, false)
    }

    private fun finishSuccess(
        prefs: PrefsManager,
        tier: SwitchTier,
        targetDark: Boolean,
        verified: Boolean,
        logs: List<String>
    ): SwitchResult {
        prefs.saveLastResult(tier.displayName, targetDark)
        prefs.appendLogs(logs)
        return SwitchResult(
            success = true,
            tier = tier,
            targetDark = targetDark,
            verified = verified,
            logs = logs
        )
    }

    private fun verifyAfterDelay(context: Context, targetDark: Boolean, delayMs: Long): Boolean {
        try {
            Thread.sleep(delayMs)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        return isNightModeActive(context) == targetDark
    }

    private fun runShellCommand(command: Array<String>): CommandOutput {
        return try {
            val process = ProcessBuilder(*command)
                .redirectErrorStream(true)
                .start()
            val outputBuilder = StringBuilder()
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    if (outputBuilder.isNotEmpty()) outputBuilder.append(" | ")
                    outputBuilder.append(line.trim())
                    line = reader.readLine()
                }
            }
            val finished = process.waitFor(SHELL_TIMEOUT_SEC, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return CommandOutput(executed = true, exitCode = -1, output = "指令逾時")
            }
            CommandOutput(
                executed = true,
                exitCode = process.exitValue(),
                output = outputBuilder.toString()
            )
        } catch (e: Exception) {
            CommandOutput(
                executed = false,
                exitCode = -1,
                output = "${e.javaClass.simpleName}: ${e.message}"
            )
        }
    }

    private fun describeCurrentUiMode(context: Context): String {
        return if (isNightModeActive(context)) "目前為深色" else "目前為淺色"
    }

    private fun formatOutput(raw: String): String {
        return if (raw.isBlank()) "" else "[$raw]"
    }
}
