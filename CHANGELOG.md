# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- 新增 `DreamBarApplication` 並於 `Application.onCreate()` 初始化 `CrashReporter`（搭配單次執行保護），確保背景 `PaymentReminderWorker` 冷啟動時亦帶齊版本與建置診斷欄位；同時於 `AppCheckConfig` 與 `DreamSpriteViewModel` 補齊 reCAPTCHA / Gemini 非致命異常上報（`recordNonFatal`）。
- 夢想清單卡片有筆記內容時，支援點擊整張卡片平滑展開／收合完整多行註解，並於註解超出兩行時顯示展開箭頭提示。
- 新增夢想計畫時，改依入手日期、總期數與該銀行設定的結帳日／繳款日即時自動試算已完成期數與剩餘期數，並於試算預覽區同步顯示目前進度。
- 新增 `AutoSettlementEngineTest` 單元測試，涵蓋銀行週期自動試算、跨月繳款日、舊資料更改結帳日不誤歸零及 App Check 限流冷卻防護。

### Changed
- `ExpressiveTextField` 預設改採 Material 3 穩定 `TextFieldLabelPosition.Above()` 並為並排輸入列對齊底部，修正「丟大招還本」、「更新利率風向」及「帳單捉蟲雷達」兩行以上標題遭截斷問題。
- 夢想清單項目移除獨立手填的「剩餘期數」與「每月繳款／帳單日」欄位，改為即時跟隨所選銀行的結帳日／繳款日設定，並統一以「繳款日 (`paymentDueDay`)」作為期數完成與到期扣減基準（卡片仍保留 `-1 / +1` 手動微調）。
- 夢想清單與築巢房貸表單（`InstallmentFormDialog`、`MortgageFormDialog`、`MortgagePrepaymentDialog`、`MortgageReconcileDialog`）加入預先產生的草稿 ID 與儲存中按鈕鎖定（`isSaving`），防止連點造成重複新增兩筆。
- 強化 Firebase App Check / reCAPTCHA 前後端防禦：`configureAppCheck` 改為單次行程初始化、`verifyAppCheckBeforeAiCall` 移除失敗後立即 `getAppCheckToken(true)` 觸發 `Too many attempts.` 鎖死的邏輯，並加入 60 秒限流冷卻提示。

### Fixed
- 修正更改分期或銀行結帳日後，下次重開 App 因 `lastAutoSettledCycle` 為空而從購買日整段倒扣，導致分期誤判為「已圓夢」的問題。
- 修正新增分期計畫時初始進度未即時依購買日計算、需重開 App 才補扣進度的問題。

### Changed
- 統一 `androidx.compose.material3:material3` 至 `1.6.0-alpha02`，搭配 Compose BOM `2026.12.00`（Compose `1.13.1`），並同步 `navigation-compose` (`2.10.2`) 與 `camera-*` (`1.7.0`)。
- 浮動彈窗（`AppUpdateDialog`、`PayoffCelebrationModal`、`InstallmentModals`、`MortgageModals`）改用 `rememberExpressiveDialogProperties`，啟用 Compose 1.13 原生跨視窗背景模糊（`blurBehindRadius`）並透過 `LocalWindowInfo.current.isCrossWindowBlurEnabled` 在不支援或省電模式自動降級遮罩透明度。
- 小精靈覆蓋層與條件展開區塊（`DreamSpriteOverlay`、`DashboardScreen`、`LedgerScreen`、`InstallmentModals`）改用 Compose 1.13 `CapturedAnimatedVisibility`，退場時立即釋放子樹並以最後一幀快照播完退場動畫。
- 主頁籤切換動畫（`MainActivity`）改用 Material 3 `1.6.0-alpha01` 標準 `FadeThroughNavigationTransitions.transform()`。

### Removed
- 移除舊版 `m3Legacy` / `m3Sdk37` 雙 sourceSet 的 `Material3VersionCompat.kt` 相容轉接層與 `libs.versions.toml` 冗餘的 `androidx-compose-material3-sdk37` 項目，改為直接呼叫 M3 1.5+ `ListItem(..., content = ...)` 與 `rememberBottomSheetState(...)`。
