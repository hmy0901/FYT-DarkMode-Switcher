# v1.0.0 - 基礎核心版 (2026-12-06)

專為方易通 FYT（L6315 / UIS7862，Android 10）車機設計的深色／淺色模式切換 App 基礎核心版本。

## 主要功能
- **嚴格 Non-Root 優先 → Root 自動降級四層切換引擎（`DarkModeEngine`）**：
  1. **Tier 1（Non-Root 原生 API）**：呼叫 `UiModeManager.setNightMode()`，延遲 300ms 驗證 `resources.configuration.uiMode`。
  2. **Tier 2（Non-Root 系統設定寫入）**：檢查 `WRITE_SECURE_SETTINGS` 權限後寫入 `Settings.Secure`（`ui_night_mode` 1=淺色 / 2=深色）並驗證 `uiMode`。
  3. **Tier 3（Non-Root 一般 Shell）**：以一般權限執行 `cmd uimode night yes/no` 並驗證結果。
  4. **Tier 4（Root 強制降級層）**：僅於前三層 Non-Root 方式皆失敗時，呼叫 `su -c` 依序執行 `settings put secure ui_night_mode <1|2>` 與 `cmd uimode night <yes|no>`。
- **車機觸控優先介面**：提供大型觸控按鈕（「切換深色」、「切換淺色」、「一鍵反轉」）。
- **即時狀態與診斷回報**：顯示目前系統深淺狀態、上次切換生效層級（如 `Tier 1 (Non-Root API)` / `Tier 4 (Root Fallback)`）與詳細時間戳記診斷 Log。
- **ADB 權限引導**：若未授予 `WRITE_SECURE_SETTINGS` 權限，主畫面自動顯示 ADB 授權指令並提供一鍵複製按鈕。
