# Firebase AI Logic — Server Prompt Templates 建置指南

本資料夾收錄 **夢想進度條（Dream Bar）** 對應的 4 份 Firebase Console Server Prompt Templates（Dotprompt 格式），僅供開發者複製貼上至 Firebase Console 使用，**不會**再打包進 Android APK 內。

---

## 1. 需要建立的 4 組 Template ID

前往 **Firebase Console → AI Logic → Prompt templates → Create template**，依下表逐一建立並貼上對應 `.prompt` 檔案的完整內容：

| 功能 | 角色 | Template ID（須完全一致） | 對應檔案 |
| :--- | :--- | :--- | :--- |
| 圓夢小精靈 | 主模板 | `dream-sprite-structured-v1` | `dream-sprite-structured-v1.prompt` |
| 圓夢小精靈 | 備援模板 | `dream-sprite-structured-fallback-v1` | `dream-sprite-structured-fallback-v1.prompt` |
| AI 帳單 PDF 解析 | 主模板 | `statement-parser-v1` | `statement-parser-v1.prompt` |
| AI 帳單 PDF 解析 | 備援模板 | `statement-parser-fallback-v1` | `statement-parser-fallback-v1.prompt` |

> **模型名稱提醒**：若你的 Firebase 專案尚未開放 `gemini-helium` 或 `gemini-3.5-flash-lite`，可在貼上後於 YAML Frontmatter 的 `model:` 改選 Firebase Console 支援的 Gemini 模型（例如 `gemini-2.5-flash` / `gemini-2.5-flash-lite`），Android 端無須改任何程式碼。

---

## 2. 測試與鎖定（Lock）正式版模板

1. 貼上各模板後，可使用 Firebase Console 內建的測試輸入（Test inputs）先試跑確認回傳合法 JSON。
2. 確認無誤後，建議點擊 **Lock template** 鎖定正式版模板，避免誤改影響線上使用者。

---

## 3. 搭配 Firebase Remote Config 免發版切換新版本（選用）

App 內建預設就會對應上述 4 組 `v1` Template ID；若日後你想建立新版模板（例如 `dream-sprite-structured-v2`）並零發版切換，只需在 **Firebase Console → Remote Config** 建立以下參數並發佈即可：

| Remote Config Key | 預設值 | 說明 |
| :--- | :--- | :--- |
| `ai_sprite_primary_template_id` | `dream-sprite-structured-v1` | 圓夢小精靈主模板 ID |
| `ai_sprite_fallback_template_id` | `dream-sprite-structured-fallback-v1` | 圓夢小精靈備援模板 ID |
| `ai_statement_primary_template_id` | `statement-parser-v1` | AI 帳單解析主模板 ID |
| `ai_statement_fallback_template_id` | `statement-parser-fallback-v1` | AI 帳單解析備援模板 ID |
| `ai_primary_timeout_ms` | `25000` | 主模板逾時切換毫秒數（5000–120000） |
| `ai_fallback_timeout_ms` | `35000` | 備援模板逾時上限毫秒數（5000–120000） |
