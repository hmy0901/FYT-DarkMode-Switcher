# v1.2.0 - 應用程式內檢查更新與自動安裝正式版 (2026-12-06)

新增 GitHub Releases 應用程式內檢查更新、Stable／Beta 雙通道分離追蹤與雙模式 APK 安裝引擎。

## 新增功能
- **GitHub Releases 自動檢查更新（`UpdateManager` + `SemVer`）**：
  - 透過 `https://api.github.com/repos/hmy0901/FYT-DarkMode-Switcher/releases` 取得版本列表，使用語意化版本（SemVer）自動比對目前版本與遠端最新版本。
  - **通道區分**：
    - 未開啟「接收 Beta 測試版更新」：僅追蹤 `prerelease == false` 的最新正式版（`穩定版通道 (Stable)`）。
    - 開啟「接收 Beta 測試版更新」：追蹤所有最新版本，包含 `prerelease == true` 的測試版（`測試版通道 (Beta)`）。
- **主畫面更新設定卡片（持久化儲存於 `PrefsManager`）**：
  - **「立即檢查更新」按鈕**：顯示目前版本、遠端最新版本號、Release 更新日誌，以及「立即下載並更新」／「Root 靜默更新」按鈕。
  - **「啟動時自動檢查更新」開關**（預設開啟）：開啟主畫面或車機開機完成連線後（`UpdateCheckService`）自動於背景檢查一次。
  - **「發現新版本時自動下載並安裝」開關**（預設關閉）：開啟後偵測到新版本將自動下載至 `cacheDir/updates/` 並觸發安裝。
  - **「接收 Beta 測試版更新」開關**（預設關閉）：切換時即時重新評估目標更新通道。
- **雙模式 APK 安裝引擎（Non-Root 優先 → Root 靜默安裝降級）**：
  - **Tier 1（Non-Root 標準安裝）**：透過 `FileProvider` 發送 `Intent.ACTION_VIEW`（`application/vnd.android.package-archive`）呼叫系統安裝器。
  - **Tier 2（Root 靜默全自動安裝）**：當開啟自動更新或手動點擊靜默更新且裝置具備 Root 權限時，顯示 Toast「`正在背景靜默更新至 vX.X.X...`」並透過 `su -c "pm install -r ..."` 在背景直接覆蓋安裝。
- **版本歸檔結構整理**：將所有正式版統一整理至 `releases/stable/vX.X.X/`，測試版將歸檔於 `releases/beta/vX.X.X-beta.N/`。
