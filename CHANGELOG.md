# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Fixed
- 修正築巢房貸撥款起始日尚未到達（例如設定在下個月或同月較晚日期）時，本月夢想投入、銀行帳單彙整、築巢本月添磚金及圓夢小精靈月繳負擔與近期扣款提醒仍提前計入首期金額的問題；改為達撥款起始日當天起才開始列入本月投入，並於築巢卡片顯示「尚未撥款」狀態徽章與首期預估月付提示。

## [1.0.4.4] - 2026-12-08

### Fixed
- 更換 `firebase_applet_config.xml` 的 Android reCAPTCHA Enterprise Site Key 為支援非 Google Play 商店發佈（側載 APK）的新金鑰，修正 GitHub Actions 產出之 APK 呼叫 AI 時發生 `403 App attestation failed.` 的問題。

## [1.0.4.3] - 2026-12-08

### Added
- 工具箱「圓夢提醒與行事曆」新增統一多選提醒時機設定（`前 3 天`／`前 1 天`／`當天`，預設勾選「前 1 天 + 當天」並至少保留一項），同步套用於 WorkManager 每日 09:00 本機通知與 `.ics` 行事曆 `VALARM` 匯出；同時抽出 `ReminderScheduleEngine` 精準處理跨月、閏年、跨年與月底收斂並補齊單元與 UI 測試。
- 新增 `DreamBarApplication` 並於 `Application.onCreate()` 初始化 `CrashReporter`（搭配單次執行保護），確保背景 `PaymentReminderWorker` 冷啟動時亦帶齊版本與建置診斷欄位；同時於 `AppCheckConfig` 與 `DreamSpriteViewModel` 補齊 reCAPTCHA / Gemini 非致命異常上報（`recordNonFatal`）。
- 夢想清單卡片有筆記內容時，支援點擊整張卡片平滑展開／收合完整多行註解，並於註解超出兩行時顯示展開箭頭提示。
- 新增夢想計畫時，改依入手日期、總期數與該銀行設定的結帳日／繳款日即時自動試算已完成期數與剩餘期數，並於試算預覽區同步顯示目前進度。
- 新增 `AutoSettlementEngineTest` 單元測試，涵蓋銀行週期自動試算、跨月繳款日、舊資料更改結帳日不誤歸零及 App Check 限流冷卻防護。

### Changed
- 精簡表單欄位文案：`field_billing_day` 改為「繳款日 (1–31)」（英：`Payment Due Day (1–31)`），`field_purchase_date` 改為「入手日期」（英：`Purchase Date`）。
- `ExpressiveTextField` 預設改採 Material 3 穩定 `TextFieldLabelPosition.Above()` 並為並排輸入列對齊底部，修正「丟大招還本」、「更新利率風向」及「帳單捉蟲雷達」兩行以上標題遭截斷問題。
- 夢想清單項目移除獨立手填的「剩餘期數」與「每月繳款／帳單日」欄位，改為即時跟隨所選銀行的結帳日／繳款日設定，並統一以「繳款日 (`paymentDueDay`)」作為期數完成與到期扣減基準（卡片仍保留 `-1 / +1` 手動微調）。
- 夢想清單與築巢房貸表單（`InstallmentFormDialog`、`MortgageFormDialog`、`MortgagePrepaymentDialog`、`MortgageReconcileDialog`）加入預先產生的草稿 ID 與儲存中按鈕鎖定（`isSaving`），防止連點造成重複新增兩筆。
- 強化 Firebase App Check / reCAPTCHA 前後端防禦：`configureAppCheck` 改為單次行程初始化、`verifyAppCheckBeforeAiCall` 移除失敗後立即 `getAppCheckToken(true)` 觸發 `Too many attempts.` 鎖死的邏輯，並加入 60 秒限流冷卻提示。
- 升級 SDK 37.2 軌至 `androidx.compose.material3:material3` `1.6.0-alpha02` 與 Compose BOM `2026.12.00`，並同步 `navigation-compose` (`2.10.2`) 與 `camera-*` (`1.7.0`)；同時保留 SDK 36.1（AI Studio）軌使用 Compose BOM `2026.06.01` + Material 3 `1.5.0-alpha17`。
- 透過 `m3Sdk37` / `m3Legacy` 雙 sourceSet 轉接層（`Material3VersionCompat.kt`），於 SDK 37.2 啟用跨視窗背景模糊（`rememberExpressiveDialogProperties`）、`CompatCapturedAnimatedVisibility`（`CapturedAnimatedVisibility`）與 `compatFadeThroughTransition`（`FadeThroughNavigationTransitions`），於 SDK 36.1 自動對等降級。
- 啟用 Gradle 平行同步（`org.gradle.tooling.parallel=true`）並新增 `gradle/gradle-daemon-jvm.properties`，鎖定 Gradle Daemon JVM Toolchain 版本為 21。

### Fixed
- 修正更改分期或銀行結帳日後，下次重開 App 因 `lastAutoSettledCycle` 為空而從購買日整段倒扣，導致分期誤判為「已圓夢」的問題。
- 修正新增分期計畫時初始進度未即時依購買日計算、需重開 App 才補扣進度的問題。
- 修正本機未指定 `-PuseSdk37` 時預設回落至 `android-36.1` 導致的 AAR metadata 檢查失敗：改為優先吃 `-PuseSdk37`，未指定時自動偵測 `platforms/android-37.2`，確保本機／CI（SDK 37.2）與 AI Studio（SDK 36.1）皆可無錯編譯與測試。

### Security
- 強化根目錄 `.gitignore`，補齊 `app/google-services.json`、`keystore.properties`、`secrets.properties`、`*.jks`、`*.keystore`、`*.pem`、`*.p12`、`*.key` 忽略規則，避免金鑰與 Firebase 設定檔誤提交至版控。
- 將 `/.idea/` 納入根目錄 `.gitignore`，避免本機 Android Studio IDE 設定檔（含 Firebase App Insights 連線設定）誤提交至版控。
