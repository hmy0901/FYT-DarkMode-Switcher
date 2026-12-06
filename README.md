# FYT DarkMode Switcher（方易通深淺模式切換器）

專為 **方易通 FYT（L6315 / UIS7862，Android 10）** 車機打造的深色／淺色模式切換工具（Kotlin）。針對 FYT 車機常見的系統權限限制與原廠大燈訊號覆寫問題，內建 **Non-Root 優先 → Root 自動降級** 的四層切換引擎、方向盤快捷切換、下拉狀態欄磁貼、背景防覆寫守護，以及 **GitHub Releases 應用程式內檢查更新與自動安裝**。

---

## 核心切換引擎（Non-Root 優先 → Root 自動降級）

每次切換深色（`YES`）或淺色（`NO`）時，系統嚴格依序執行以下四層管線；**任一層級驗證生效即刻停止並記錄結果**，絕不跳級直接呼叫 Root：

| 層級 | 類型 | 執行方式 | 驗證機制 |
| :--- | :--- | :--- | :--- |
| **Tier 1** | Non-Root 原生 API | 呼叫 `UiModeManager.setNightMode()` | 延遲 `300ms` 後檢查 `resources.configuration.uiMode` |
| **Tier 2** | Non-Root 系統設定 | 若具備 `WRITE_SECURE_SETTINGS` 權限，寫入 `Settings.Secure`（`ui_night_mode`：`1`=淺色、`2`=深色） | 延遲 `300ms` 後檢查 `uiMode` |
| **Tier 3** | Non-Root 一般 Shell | 以一般 App 權限執行 `cmd uimode night yes/no` | 延遲 `300ms` 後檢查 `uiMode` |
| **Tier 4** | Root 強制降級層 | 僅於前三層 Non-Root 皆失敗時，呼叫 `su -c` 依序執行 `settings put secure ui_night_mode <1\|2>` 與 `cmd uimode night <yes\|no>` | 延遲驗證並記錄 Root 執行結果 |

---

## 應用程式內檢查更新與自動安裝（v1.2.0+）

### 1. 更新來源與雙通道（Stable vs Beta）
透過 GitHub REST API（`https://api.github.com/repos/hmy0901/FYT-DarkMode-Switcher/releases`）取得公開版本清單，並依語意化版本（SemVer）比對：
- **穩定版通道（Stable，預設）**：未開啟「接收 Beta 測試版更新」時，僅比對 `prerelease == false` 的最新正式版。
- **測試版通道（Beta）**：開啟「接收 Beta 測試版更新」後，將同時比對 `prerelease == true` 的測試版（例如 `v1.2.1-beta.1`），切換後立即重新評估目標通道。

### 2. 主畫面更新設定項目
- **立即檢查更新**：手動向 GitHub 檢查最新版本並顯示更新日誌（Release Body）。
- **啟動時自動檢查更新**（預設開啟）：開啟主畫面或車機開機完成連線後（`UpdateCheckService`）於背景檢查一次。
- **發現新版本時自動下載並安裝**（預設關閉）：開啟後若偵測到新版本，會自動下載 APK 至 `cacheDir/updates/` 並直接觸發安裝；關閉時則僅顯示新版本提示或通知。
- **接收 Beta 測試版更新**（預設關閉）：可隨時切換是否參與測試版更新。

### 3. 雙模式 APK 安裝引擎
- **Tier 1（Non-Root 標準安裝）**：透過 `FileProvider` 發送 `Intent.ACTION_VIEW`（`application/vnd.android.package-archive`）喚起系統套件安裝器。
- **Tier 2（Root 靜默全自動安裝）**：當開啟「發現新版本時自動下載並安裝」或手動點擊「Root 靜默更新」且裝置具備 Root 權限時，會先顯示 Toast「`正在背景靜默更新至 vX.X.X...`」，再透過 `su -c "pm install -r <apk_path>"` 於背景直接覆蓋安裝，無需車機觸控螢幕手動確認。

---

## ADB 授權指令（建議執行以啟用 Non-Root Tier 2）

若車機韌體攔截了 Tier 1 原生 API，且車機未取得 Root，建議透過電腦或本機 ADB 授予 `WRITE_SECURE_SETTINGS` 權限（僅需執行一次，重開機後仍保留）：

```bash
adb shell pm grant com.fyt.darkmode android.permission.WRITE_SECURE_SETTINGS
```

> 若尚未授權，App 主畫面會自動顯示提示卡片並提供「**複製 ADB 授權指令**」按鈕。

---

## 安裝與使用方式

### 1. 下載與安裝
1. 前往本專案的 [GitHub Releases](https://github.com/hmy0901/FYT-DarkMode-Switcher/releases) 或本機 `releases/` 目錄取得最新 APK（例如 `FYT-DarkMode-v1.2.0.apk`）。
2. 將 APK 透過 USB 隨身碟或 ADB 安裝至 FYT 車機：
   ```bash
   adb install -r FYT-DarkMode-v1.2.0.apk
   ```

### 2. 方向盤按鍵綁定與桌面捷徑（`ToggleShortcutActivity`）
- 安裝後系統會多出一個名為「**一鍵切換深淺**」的透明快捷入口（也可從主畫面點擊「釘選桌面一鍵反轉捷徑」）。
- 於 FYT 車機「方控學習／按鍵綁定」設定中將任一實體按鍵指定啟動「一鍵切換深淺」，按下時**不會彈出主視窗**，會直接反轉深淺模式、顯示簡短 Toast（`已切換為深色／淺色模式（Tier X）`）後自動結束。

### 3. 下拉狀態欄快捷磁貼（Quick Settings Tile）
- 下拉車機狀態欄進入編輯模式，將「**一鍵切換深淺**」磁貼拖曳至常用快捷區，即可隨時點擊切換。

### 4. 定時自動切換與防覆寫守護
- **定時自動切換**：可自行設定「白天（淺色）」與「夜晚（深色）」切換時間。
- **防原廠大燈覆寫守護**：開啟後背景前景服務將每 **30 秒**檢查一次系統狀態，若偵測到被 FYT 原廠大燈訊號（`com.syu.ms`）洗回預設值，將自動套用使用者設定的目標模式並記錄至診斷日誌。

---

## 版本歸檔目錄（`releases/`）

### 正式版（`releases/stable/`）
| 版本 | 說明 | APK 路徑 | 變更紀錄 |
| :--- | :--- | :--- | :--- |
| **v1.0.0** | 基礎核心版（四層引擎、觸控 UI、ADB 引導、診斷 Log） | `releases/stable/v1.0.0/FYT-DarkMode-v1.0.0.apk` | [CHANGELOG](releases/stable/v1.0.0/CHANGELOG.md) |
| **v1.1.0** | 車機快捷與自動化完整版（透明快捷鍵、下拉磁貼、定時與 30s 防覆寫守護） | `releases/stable/v1.1.0/FYT-DarkMode-v1.1.0.apk` | [CHANGELOG](releases/stable/v1.1.0/CHANGELOG.md) |
| **v1.2.0** | 應用程式內 GitHub Releases 檢查更新、雙通道切換與 Root 靜默自動安裝 | `releases/stable/v1.2.0/FYT-DarkMode-v1.2.0.apk` | [CHANGELOG](releases/stable/v1.2.0/CHANGELOG.md) |

### 測試版（`releases/beta/`，位於 `beta` 分支與 Pre-release）
| 版本 | 說明 | APK 路徑 | 變更紀錄 |
| :--- | :--- | :--- | :--- |
| **v1.2.1-beta.1** | Beta 測試通道驗證版（僅於開啟「接收 Beta 測試版更新」時偵測） | `releases/beta/v1.2.1-beta.1/FYT-DarkMode-v1.2.1-beta.1.apk` | `releases/beta/v1.2.1-beta.1/CHANGELOG.md` |

---

## 自行編譯（Android Studio / Gradle）

1. 於專案根目錄建立 `local.properties` 並指定 Android SDK 路徑（此檔案已列入 `.gitignore`）：
   ```properties
   sdk.dir=YOUR_ANDROID_SDK_PATH
   ```
2. 執行編譯指令：
   ```bash
   ./gradlew assembleDebug
   ```
   產出 APK 位於 `app/build/outputs/apk/debug/app-debug.apk`。
