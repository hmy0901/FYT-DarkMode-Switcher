package com.fyt.darkmode

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONArray
import java.io.BufferedInputStream
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * GitHub Releases update checker and dual-mode APK installer:
 * - Supports Stable (prerelease == false) and Beta (includes prerelease == true) channels
 * - Tier 1 (Non-Root): FileProvider + Intent.ACTION_VIEW
 * - Tier 2 (Root Silent): su -c "pm install -r <apk_path>"
 */
object UpdateManager {

    const val RELEASES_API_URL =
        "https://api.github.com/repos/hmy0901/FYT-DarkMode-Switcher/releases"

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 15_000

    data class ReleaseInfo(
        val tagName: String,
        val version: SemVer,
        val name: String,
        val body: String,
        val isPrerelease: Boolean,
        val apkDownloadUrl: String,
        val apkFileName: String,
        val apkSizeBytes: Long,
        val htmlUrl: String
    )

    sealed class CheckResult {
        data class UpdateAvailable(val currentVersion: SemVer, val release: ReleaseInfo) : CheckResult()
        data class UpToDate(val currentVersion: SemVer, val latestRelease: ReleaseInfo?) : CheckResult()
        data class Error(val message: String) : CheckResult()
    }

    enum class InstallTier(val displayName: String) {
        TIER_1_NON_ROOT("Tier 1 (Non-Root 系統安裝器)"),
        TIER_2_ROOT_SILENT("Tier 2 (Root 背景靜默安裝)"),
        FAILED("安裝失敗")
    }

    fun getInstalledVersionName(context: Context): String {
        return try {
            val pkgInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            pkgInfo.versionName ?: "0.0.0"
        } catch (_: Exception) {
            "0.0.0"
        }
    }

    fun isRootAvailable(): Boolean {
        return try {
            val process = ProcessBuilder("su", "-c", "id")
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(3L, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                false
            } else {
                process.exitValue() == 0
            }
        } catch (_: Exception) {
            false
        }
    }

    fun checkForUpdates(context: Context, includeBeta: Boolean): CheckResult {
        val appContext = context.applicationContext
        val prefs = PrefsManager(appContext)
        val currentVersionStr = getInstalledVersionName(appContext)
        val currentVer = SemVer.parse(currentVersionStr)
            ?: return CheckResult.Error("無法解析目前版本號：$currentVersionStr")

        val channelName = if (includeBeta) "測試版通道 (Beta)" else "穩定版通道 (Stable)"
        prefs.appendSingleLog("開始檢查 GitHub Releases 更新（目前 v$currentVer，通道：$channelName）")

        return try {
            val jsonText = fetchReleasesJson(currentVersionStr)
            val releasesArray = JSONArray(jsonText)
            val candidates = mutableListOf<ReleaseInfo>()

            for (i in 0 until releasesArray.length()) {
                val obj = releasesArray.getJSONObject(i)
                if (obj.optBoolean("draft", false)) continue
                val isPrerelease = obj.optBoolean("prerelease", false)
                if (!includeBeta && isPrerelease) continue

                val tagName = obj.optString("tag_name", "").trim()
                val semVer = SemVer.parse(tagName) ?: continue

                val assets = obj.optJSONArray("assets") ?: continue
                var apkUrl = ""
                var apkName = ""
                var apkSize = 0L
                for (j in 0 until assets.length()) {
                    val asset = assets.getJSONObject(j)
                    val assetName = asset.optString("name", "")
                    if (assetName.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        apkName = assetName
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
                if (apkUrl.isBlank()) continue

                candidates.add(
                    ReleaseInfo(
                        tagName = tagName,
                        version = semVer,
                        name = obj.optString("name", tagName),
                        body = obj.optString("body", "").trim(),
                        isPrerelease = isPrerelease,
                        apkDownloadUrl = apkUrl,
                        apkFileName = apkName,
                        apkSizeBytes = apkSize,
                        htmlUrl = obj.optString("html_url", "")
                    )
                )
            }

            val latest = candidates.maxByOrNull { it.version }
            if (latest == null) {
                prefs.appendSingleLog("檢查完成：目前無符合通道條件的可用版本。")
                CheckResult.UpToDate(currentVer, null)
            } else if (latest.version > currentVer) {
                val typeTag = if (latest.isPrerelease) "Beta" else "Stable"
                prefs.appendSingleLog("發現新版本：${latest.tagName} [$typeTag]")
                CheckResult.UpdateAvailable(currentVer, latest)
            } else {
                prefs.appendSingleLog("目前已是最新版本（遠端最新：${latest.tagName}）。")
                CheckResult.UpToDate(currentVer, latest)
            }
        } catch (e: Exception) {
            val msg = "檢查更新失敗：${e.javaClass.simpleName}: ${e.message}"
            prefs.appendSingleLog(msg)
            CheckResult.Error(msg)
        }
    }

    fun downloadApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: ((Int) -> Unit)? = null
    ): File {
        val appContext = context.applicationContext
        val prefs = PrefsManager(appContext)
        val updatesDir = File(appContext.cacheDir, "updates").apply {
            if (!exists()) mkdirs()
        }

        // Remove stale APK files before downloading
        updatesDir.listFiles()?.forEach { file ->
            if (file.name.endsWith(".apk", ignoreCase = true)) {
                file.delete()
            }
        }

        val safeName = release.apkFileName.ifBlank { "FYT-DarkMode-${release.tagName}.apk" }
        val targetFile = File(updatesDir, safeName)
        prefs.appendSingleLog("開始下載更新檔：$safeName")

        var connection: HttpURLConnection? = null
        try {
            val url = URL(release.apkDownloadUrl)
            connection = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "FYT-DarkMode-Switcher/${getInstalledVersionName(appContext)}")
            }
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                throw IllegalStateException("HTTP $responseCode")
            }

            val totalBytes = connection.contentLengthLong.takeIf { it > 0 } ?: release.apkSizeBytes
            var downloaded = 0L
            var lastPercent = -1

            BufferedInputStream(connection.inputStream).use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(8192)
                    var read = input.read(buffer)
                    while (read != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0) {
                            val percent = ((downloaded * 100) / totalBytes).toInt().coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                onProgress?.invoke(percent)
                            }
                        }
                        read = input.read(buffer)
                    }
                    output.flush()
                }
            }
            onProgress?.invoke(100)
            prefs.appendSingleLog("更新檔下載完成：${targetFile.name}（${downloaded / 1024} KB）")
            return targetFile
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Installs an APK using dual-mode strategy:
     * - When [preferSilentRoot] is true and Root is available, runs silent `pm install -r` first.
     * - Otherwise uses Tier 1 Non-Root `FileProvider` + `ACTION_VIEW` first, falling back to Root if needed.
     */
    fun installApk(
        context: Context,
        apkFile: File,
        releaseTag: String,
        preferSilentRoot: Boolean
    ): Pair<Boolean, InstallTier> {
        val appContext = context.applicationContext
        val prefs = PrefsManager(appContext)

        if (preferSilentRoot && isRootAvailable()) {
            if (tryRootSilentInstall(appContext, apkFile, releaseTag, prefs)) {
                return Pair(true, InstallTier.TIER_2_ROOT_SILENT)
            }
        }

        if (tryNonRootInstaller(appContext, apkFile, prefs)) {
            return Pair(true, InstallTier.TIER_1_NON_ROOT)
        }

        if (!preferSilentRoot && isRootAvailable()) {
            if (tryRootSilentInstall(appContext, apkFile, releaseTag, prefs)) {
                return Pair(true, InstallTier.TIER_2_ROOT_SILENT)
            }
        }

        return Pair(false, InstallTier.FAILED)
    }

    private fun tryNonRootInstaller(
        context: Context,
        apkFile: File,
        prefs: PrefsManager
    ): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(intent)
            prefs.appendSingleLog("安裝 Tier 1 (Non-Root)：已透過 FileProvider 喚起系統套件安裝器。")
            true
        } catch (e: Exception) {
            prefs.appendSingleLog("安裝 Tier 1 失敗：${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    private fun tryRootSilentInstall(
        context: Context,
        apkFile: File,
        releaseTag: String,
        prefs: PrefsManager
    ): Boolean {
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(
                context,
                "正在背景靜默更新至 $releaseTag...",
                Toast.LENGTH_SHORT
            ).show()
        }

        return try {
            val safeTmp = "/data/local/tmp/fyt_darkmode_update.apk"
            val escapedSrc = apkFile.absolutePath.replace("'", "'\\''")
            val cmd = "cp '$escapedSrc' $safeTmp && pm install -r $safeTmp; ret=\$?; rm -f $safeTmp; exit \$ret"
            prefs.appendSingleLog("安裝 Tier 2 (Root 靜默安裝)：執行 su -c pm install -r")

            val process = ProcessBuilder("su", "-c", cmd)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(process.inputStream)).use { it.readText().trim() }
            val finished = process.waitFor(60L, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                prefs.appendSingleLog("安裝 Tier 2 逾時（60 秒）。")
                return false
            }
            val exitCode = process.exitValue()
            if (exitCode == 0) {
                prefs.appendSingleLog("安裝 Tier 2 成功：$output")
                true
            } else {
                prefs.appendSingleLog("安裝 Tier 2 失敗 (exit=$exitCode)：$output")
                false
            }
        } catch (e: Exception) {
            prefs.appendSingleLog("安裝 Tier 2 例外：${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    private fun fetchReleasesJson(currentVersion: String): String {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(RELEASES_API_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "FYT-DarkMode-Switcher/$currentVersion")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("GitHub API 回傳 HTTP $code")
            }
            return BufferedReader(InputStreamReader(connection.inputStream, Charsets.UTF_8)).use {
                it.readText()
            }
        } finally {
            connection?.disconnect()
        }
    }
}
