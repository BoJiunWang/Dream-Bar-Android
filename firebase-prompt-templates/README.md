# Firebase AI Logic — Server Prompt Templates 建置指南

本資料夾收錄 **夢想進度條（Dream Bar）** 對應的 8 份 Firebase Console Server Prompt Templates（Dotprompt 格式），僅供開發者複製貼上至 Firebase Console 使用，**不會**再打包進 Android APK 內。

---

## 1. 需要建立的 Template ID 清單（圓夢小精靈 4 支 + 帳單解析 4 支）

前往 **Firebase Console → AI Logic → Prompt templates → Create template**，依下表逐一建立並貼上對應 `.prompt` 檔案的完整內容：

| 功能 | 角色 | Template ID（須完全一致） | 對應檔案 |
| :--- | :--- | :--- | :--- |
| 圓夢小精靈（範圍分析） | 主模板 | `dream-sprite-scoped-v2` | `dream-sprite-scoped-v2.prompt` |
| 圓夢小精靈（範圍分析） | 備援模板 | `dream-sprite-scoped-fallback-v2` | `dream-sprite-scoped-fallback-v2.prompt` |
| 圓夢小精靈（多輪追問） | 主模板 | `dream-sprite-followup-v1` | `dream-sprite-followup-v1.prompt` |
| 圓夢小精靈（多輪追問） | 備援模板 | `dream-sprite-followup-fallback-v1` | `dream-sprite-followup-fallback-v1.prompt` |
| AI 帳單 PDF 解析（v1 兩合一） | 主模板 | `statement-parser-v1` | `statement-parser-v1.prompt` |
| AI 帳單 PDF 解析（v1 兩合一） | 備援模板 | `statement-parser-fallback-v1` | `statement-parser-fallback-v1.prompt` |
| AI 帳單與房貸通知單解析（v2 四合一） | 主模板 | `statement-parser-v2` | `statement-parser-v2.prompt` |
| AI 帳單與房貸通知單解析（v2 四合一） | 備援模板 | `statement-parser-fallback-v2` | `statement-parser-fallback-v2.prompt` |

> **模型名稱提醒**：若你的 Firebase 專案尚未開放 `gemini-helium` 或 `gemini-3.5-flash-lite`，可在貼上後於 YAML Frontmatter 的 `model:` 改選 Firebase Console 支援的 Gemini 模型（例如 `gemini-2.5-flash` / `gemini-2.5-flash-lite`），Android 端無須改任何程式碼。

---

## 2. 測試與鎖定（Lock）正式版模板

1. 貼上各模板後，可使用 Firebase Console 內建的測試輸入（Test inputs）先試跑確認回傳合法 JSON。
2. 確認無誤後，建議點擊 **Lock template** 鎖定正式版模板，避免誤改影響線上使用者。

---

## 3. 搭配 Firebase Remote Config 免發版切換新版本與緊急開關

App 內建預設值已完整對應上述新版 Template ID、分段逾時、每日額度與啟用開關，並支援 **Remote Config 即時推送（Realtime ConfigUpdateListener）**。日後想零發版切換至新版模板（例如 `dream-sprite-scoped-v3`）、調整小精靈每日點按額度，或於異常時暫停 AI 服務，皆可透過本資料夾附帶的 **`remoteconfig.template.json`** 一鍵匯入 Firebase Console。

### 3.1 完整 Remote Config 參數清單（共 11 組）

| 群組 | Remote Config Key | 型別 | 預設值 | 說明 |
| :--- | :--- | :--- | :--- | :--- |
| AI Prompt Templates | `ai_sprite_scoped_primary_template_id` | String | `dream-sprite-scoped-v2` | 圓夢小精靈首輪範圍分析主模板 ID |
| AI Prompt Templates | `ai_sprite_scoped_fallback_template_id` | String | `dream-sprite-scoped-fallback-v2` | 圓夢小精靈首輪範圍分析備援模板 ID |
| AI Prompt Templates | `ai_sprite_followup_primary_template_id` | String | `dream-sprite-followup-v1` | 圓夢小精靈多輪追問主模板 ID |
| AI Prompt Templates | `ai_sprite_followup_fallback_template_id` | String | `dream-sprite-followup-fallback-v1` | 圓夢小精靈多輪追問備援模板 ID |
| AI Prompt Templates | `ai_statement_primary_template_id` | String | `statement-parser-v1` | AI 帳單解析主模板 ID |
| AI Prompt Templates | `ai_statement_fallback_template_id` | String | `statement-parser-fallback-v1` | AI 帳單解析備援模板 ID |
| AI Timeouts & Quota | `ai_primary_timeout_ms` | Number | `25000` | 主模板逾時切換毫秒數（安全範圍 `5000`–`120000`） |
| AI Timeouts & Quota | `ai_fallback_timeout_ms` | Number | `35000` | 備援與降級模板逾時毫秒數（安全範圍 `5000`–`120000`） |
| AI Timeouts & Quota | `ai_sprite_max_daily_whispers` | Number | `10` | 圓夢小精靈每日雲端對話額度（首輪分析與多輪追問共用，安全範圍 `1`–`50`） |
| AI Emergency Switches | `ai_sprite_enabled` | Boolean | `true` | 圓夢小精靈雲端 AI 緊急開關（設為 `false` 時顯示保養提示並保留快取與試算沙盒） |
| AI Emergency Switches | `ai_statement_parser_enabled` | Boolean | `true` | AI 帳單 PDF 解析緊急開關（設為 `false` 時顯示保養提示並不執行雲端呼叫） |

### 3.2 匯入 `remoteconfig.template.json` 至 Firebase Console

**方式 A：透過 Firebase Console 網頁匯入（最簡單）**
1. 開啟 **Firebase Console → Run → Remote Config**。
2. 點擊右上角 **⋮（更多動作）→ Import（或 Edit JSON）**，上傳或貼上 `firebase-prompt-templates/remoteconfig.template.json`。
3. 檢視 3 組 Parameter Groups（共 11 個參數）無誤後，點擊 **Publish changes（發佈變更）**。

**方式 B：透過 Firebase CLI 部署（適合自動化版控）**
1. 確認本機已登入並選取對應專案：`firebase use <your-project-id>`。
2. 在專案根目錄的 `firebase.json` 中指向模板檔：
   ```json
   {
     "remoteconfig": {
       "template": "firebase-prompt-templates/remoteconfig.template.json"
     }
   }
   ```
3. 執行 `firebase deploy --only remoteconfig` 即完成雲端發佈。

### 3.3 免發版安全升級 `v2` 模板與 404 自動降級防護

1. **先建並上鎖新模板**：在 **AI Logic → Prompt templates** 建立新版（例如 `dream-sprite-scoped-v3`），試跑確認回傳合法 JSON 後點擊 **Lock template**。
2. **更新 Remote Config 並發佈**：將 `ai_sprite_scoped_primary_template_id` 改為 `dream-sprite-scoped-v3` 後點擊 **Publish changes**。
3. **在 App 內即時驗收**：開啟 App 的 **設定 → 雲端 AI 模板設定**，點擊 **立即同步雲端模板**，即可看到目前生效版本已更新為 `v3`。
4. **家族內 404 自動降級**：首輪範圍分析與多輪追問各自只在本家族內依序降級（`遠端主模板 → 遠端備援模板 → 內建預設主模板 → 內建預設備援模板`，自動去重），絕不跨家族降級。

### 3.4 1.2.0 基準版本參數規範

自 **1.2.0 基準版本**起，`model` 與 `thinkingLevel` 已全面託管於 Firebase AI Logic Server Prompt Templates，Firebase Console 僅需維護上方清單所列的 **11 組參數**：
- **已完全退役（請直接從 Console 刪除）**：`ai_primary_model`、`ai_fallback_model`、`ai_primary_thinking_level`、`ai_fallback_thinking_level`、`ai_sprite_primary_template_id`、`ai_sprite_fallback_template_id`。
- **持續使用（共 11 組）**：6 組 Template ID、`ai_primary_timeout_ms`、`ai_fallback_timeout_ms`、`ai_sprite_max_daily_whispers`、`ai_sprite_enabled`、`ai_statement_parser_enabled`。



