# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Fixed
- **修正圓夢小精靈鎖定範圍顯示與過期更新提示條 M3 Expressive 按鈕對比度**（`ExpressiveComponents.kt`、`DreamSpriteInteractiveSections.kt`、`DreamSpriteOverlay.kt`、`DreamSpriteUiTest.kt`）：
  - 移除 `SpriteScopeManifestBar` 第二行原始 `Scope=...` 英文技術聲明（AI Prompt 仍保留 `scopeManifest`）。
  - 新增 `formatLockedScopeLabel`，將繁中環境下鎖定範圍條與今日紀錄選單中的 `ALL` 在地化為「全部（含現金）」。
  - `ExpressiveButton` 新增選配 `colors: ButtonColors?` 參數；`SpriteStaleLedgerBanner` 的「更新分析」改為 `FILLED` 並搭配 `onTertiaryContainer` / `tertiaryContainer` 反相成對 Token，確保深淺色與 Android Dynamic Color 皆達高對比度。

## [1.2.0] - 2027-01-02

### Added
- **圓夢小精靈支援自訂月份區間／單一銀行分析與自由打字多輪追問**（`SpriteScopeAggregationEngine.kt`、`SpriteFollowUpGuard.kt`、`RoomSpriteDailySessionStore.kt`、`LedgerDatabase.kt` v15、`DreamSpriteScopePickerPanel.kt`、`ExpressiveYearMonthScrollPickerDialog`、`dream-sprite-scoped-v2*.prompt`、`dream-sprite-followup-v1*.prompt`）：
  - 預設維持「當月＋全帳（含現金與未綁定項目）」，並可透過單一 `ExpressiveAdaptiveFormSheet` 內子面板設定 1–12 個月起迄區間與單選正規化銀行，排除內部轉帳與繳卡費轉帳。
  - 新增本機 Room 單表 `sprite_daily_sessions`（`MIGRATION_14_15`，僅存本機、依 `ownerScope` 隔離、跨午夜重置）保存當日討論串、`aliasLookup` 與共享對話額度。
  - 新增獨立 Remote Config 鍵 `ai_sprite_scoped_primary_template_id` / `ai_sprite_scoped_fallback_template_id` 與 `ai_sprite_followup_primary_template_id` / `ai_sprite_followup_fallback_template_id`（總數由 9 組增為 11 組）。
  - 新增跨模組共用 `ExpressiveYearMonthScrollPickerDialog`（含動態月份夾限與雙語 `@Preview`）。
  - 擴充 `ExpressiveTextField.enabled`、`ExpressiveModalHeader` 選配 `leadingContent`/`trailingActions` 與寬螢幕 `ExpressiveAdaptiveFormSheet` `imePadding()`。
- **新增跨層文字封裝模型 `UiText` 並接回全部 9 個未接線多語系錯誤與預覽字串**（`UiText.kt`、`DreamSpriteViewModel.kt`、`DreamSpriteOverlay.kt`、`LedgerViewModel.kt`、`MainActivity.kt`、`InAppUpdateManager.kt`、`AppUpdateDialog.kt`、`PayoffCelebrationModal.kt`）：
  - 接回 `sprite_err_incomplete`、`sprite_err_timeout`、`sprite_err_connection`、`sprite_err_recaptcha_limit`（支援 `%1$d` 冷卻秒數）、`sprite_err_recaptcha_failed`、`sync_err_cloud_generic`、`sync_err_migration_generic`、`update_err_launch_installer` 與 `celebrate_preview_default_bank`，不再將原始 `e.localizedMessage` 曝露給使用者。
- **新增 4 個共用 M3 Expressive UI 元件（金水形狀規範：正圓圖示容器＋膠囊按鈕）**（`ExpressiveSurfaces.kt`）：
  - `ExpressiveModalHeader`、`ExpressiveFormFooter`（固定 `liveRegion` 錯誤槽）、`ExpressiveConfirmDialog`（含 `ExpressiveConfirmDialogContent`）與 `ExpressiveEmptyStateCard`。
- **建立全專案設計、色彩、UI/UX 與雙語規範文件**（`docs/DESIGN_AND_UX_GUIDELINES.md`、`AGENTS.md`）：完整收錄 Pixel 8 Pro（`412dp`）基準、官方 MCU「金白水清」色系（Light `#1953D6`／Dark `#B6C8FF`）、共用 M3 Expressive 元件庫清冊、表單／刪除／空狀態 UX、無障礙／`reducedMotion`、雙語詞彙表與同版號重打包 APK 更新規格，並由 `AGENTS.md` 統一指向。
- **支援偵測同版號 GitHub 重新打包 APK 更新與下載 SHA-256 完整性校驗**（`release-apk.yml`、`InAppUpdateManager.kt`、`GitHubReleaseUpdateChecker.kt`、`LedgerViewModel.kt`、`AppUpdateDialog.kt`、`ToolsSettingsScreen.kt`、`MainActivity.kt`、`values*/strings.xml`、`GitHubReleaseUpdateCheckerTest.kt`）：
  - GitHub Actions `workflow_dispatch` 新增 `force_republish` 選項可覆蓋發布同 tag APK 與 `latest.json`，並於 `latest.json` 寫入 `apk_sha256`、`signing_cert_sha256` 與 `published_at_utc`。
  - App 端透過 `applicationInfo.sourceDir` 串流計算已安裝 APK 的 SHA-256 與簽章憑證指紋（進程內快取），同版號且內容不同、簽章相符時觸發友善的「重新打包更新」提示（顯示前 8 碼 SHA-256），同時對下載完成檔進行完整性校驗。
  - `AppUpdateDialog` 抽離 `AppUpdateDialogContent` 並補齊 Pixel 8 Pro（`412dp`）雙語 `@Preview`。
- **總覽頁「各銀行本期帳單」新增 M3 Expressive 排序功能（扣款日／結帳日／金額）**（`Models.kt`、`FinancialSummaryCalculator.kt`、`LedgerViewModel.kt`、`DashboardScreen.kt`、`MainActivity.kt`、`values*/strings.xml`、`BankSummarySortTest.kt`）：
  - 新增 `BankSummarySortOption` 與純函式 `FinancialSummaryCalculator.sortBankSummaryRows`，支援依**本期金額（由高到低／由低到高）**、**扣款日（由早到晚）**、**結帳日（由早到晚）**與**待解鎖金額（由高到低）**即時重排，未設定結帳日或扣款日的銀行自動排至清單尾端。
  - 複用全站一致的共用元件 `ExpressiveSortIconButton` 與三態視覺回饋（預設外框、非預設 Tonal＋雙環原點、展開填滿＋官方 `SelectableDropdownMenuItem`），搭配獨立排序狀態列避免窄螢幕擠壓標題。
- **新增小帳全模式（支出／收入／轉帳）備註欄，並統一全站四大表單底部工作表與防誤滑／防誤關保護**（`ExpressiveSurfaces.kt`、`DailyQuickEntrySheet.kt`、`InstallmentModals.kt`、`CharityModals.kt`、`MortgageModals.kt`、`values*/strings.xml`、`UnifiedFormSheetAndNotesTest.kt`）：
  - 在日常記帳快速輸入面板表單下方為支出、收入與轉帳三種模式全面開放「備註（選填）」輸入欄（自動保留支出單筆折抵明細合併邏輯，並同步顯示於明細與月曆卡片）。
  - 抽離跨模組共用元件 `ExpressiveAdaptiveFormSheet` 與 `DiscardFormChangesDialog`，統一承載**新增／編輯小帳、夢想分期、愛心公益與築巢房貸**四張表單（手機皆為 M3 Expressive 底部工作表、寬螢幕為自適應對話框）。
  - 全四表單支援完整欄位異動偵測（`isDirty`）：尚無輸入時可自由下滑與單擊關閉；一旦有未儲存資料即自動停用下滑手勢並隱藏拖曳手把，按下系統返回、點外部遮罩或按「×／取消」時改彈出正向的「還沒儲存這筆紀錄喔（繼續編輯／放棄離開）」確認框。

### Changed
- **應用程式版號升級至 `1.2.0`（`versionCode = 24`）**（`app/build.gradle.kts`、`ToolsSettingsGroupingAndCopyTest.kt`）。
- **重構 `DreamSpriteOverlay` 與 `DreamSpriteWhatIfSandbox`**（`DreamSpriteOverlay.kt`、`DreamSpriteInteractiveSections.kt`、`DreamSpriteWhatIfSandbox.kt`、`ToolsSettingsScreen.kt`）：
  - 移除固定 `height(320.dp)` 泡泡、常駐 4 維度列與微決策卡；改採 `ExpressiveAdaptiveFormSheet` + `AnimatedContent` 單一工作表與收折式語氣／紀錄下拉選單。
  - 預設當月全帳保留單一本地 What-If 試算入口（支援模式切換與 `canAskAi` 控制，按「請小精靈解讀」改以一般追問送出）。
  - `ToolsSettingsScreen` 新增 `ai_model_config_followup_summary` 顯示追問模板路由，額度文案統一對齊「分析與追問共用」。
- **六個次要表單全面遷移至共用 `ExpressiveAdaptiveFormSheet`（統一防誤關與 `ExpressiveModalHeader`）**（`IncomeManagementSheet.kt`、`BookkeepingAccountModals.kt`、`InstallmentModals.kt`、`ScheduledBillOverrideSheet.kt`、`MortgageModals.kt`、`DailyExpenseModals.kt`、`docs/DESIGN_AND_UX_GUIDELINES.md`）：
  - 涵蓋 `IncomeRecordFormDialog`、`BookkeepingAccountFormDialog`、`BankSettingsDialog`（以 baseline snapshot 避免預設帶入銀行時誤判 dirty）、`ScheduledBillOverrideSheet`、`MortgagePrepaymentDialog` 與 `RecurringExpenseFormDialog`。
  - 抽離 `IncomeRecordFormContent` 與 `MortgagePrepaymentContent` 並補齊 Pixel 8 Pro `412dp` 雙語 `@Preview`。
- **依官方 Material Color Utilities（MCU）「金白水清」原則重算 Light/Dark 色系並手動鎖定 Tertiary 安全區**（`Color.kt`、`ShareCardRenderer.kt`、`ShareCardDialog.kt`、`DailyQuickEntrySheet.kt`、`ExpressiveComponents.kt`、`ColorSchemeMcuAuditTest.kt`）：
  - 以使用者指定品牌主色 **Light `#1953D6`** 與 **Dark `#B6C8FF`**，避開 `SchemeExpressive` 預設色相漂移（防飄出綠／紫紅），改以官方 `@material/material-color-utilities@0.3.0` 之 `TonalPalette` + `Hct` 精算單調 5 階 Surface Ladder（修復 `surfaceDim > surfaceContainerHighest` 與 `Lowest == Low`）並將 `Tertiary` 與圖表補充色鎖定於「金、水、微冷土」安全區。
  - 弱化紅綠語意色：成功／已圓夢狀態改採高明度冰藍／銀白水色替代鮮綠，警告紅壓低彩度（C=44）克制面積；所有文字與容器對比達 WCAG AA/AAA（6.46:1～12.74:1），圖表補充色對比 ≥ 5.3:1。
  - 強化 `OUTLINED` 按鈕與 `ExpressiveSelectChip` 邊框對比（改用 `outline`）；`ShareCardRenderer` 支援接收 `CardPalette` 消除硬寫 hex；`DailyQuickEntrySheet` 分類晶片改用線性 `luminance()`。
  - 新增 `ColorSchemeMcuAuditTest` 守護主色鎖定值、5 階 Surface 單調性、`inversePrimary` 對稱性與 WCAG 對比度。
- **補齊 `reducedMotion` 與 `MotionScheme.expressive()` 一致性並收斂裸 `FilterChip`**（`DreamSpriteMascot.kt`、`FinancialCharts.kt`、`ExpressiveSurfaces.kt`、`InvoiceScanIntroDialog.kt`、`DreamSpriteInteractiveSections.kt`、`DailyExpenseChartsCard.kt`、`MortgageScreen.kt`、`PayoffCelebrationModal.kt`、`DreamSpriteOverlay.kt`）：
  - `DreamSpriteMascot` 在系統啟用減少動態時略過 5 組無限迴圈動畫並改讀 `LocalIsDarkTheme.current`。
  - `ExpressiveDonutChartContent`、`ExpressiveMonthlyBarChart` 與新增之 `ExpressiveIndeterminateProgressBar` 皆遵守 `MaterialTheme.reducedMotion`。
  - `CoachPersonaSwitcherRow` 改用共用 `ExpressiveSelectChip`（新增 `enabled`／色票可選參數）。
- **全站 UI/UX 響應式、防誤觸、無障礙與預覽一致化**（`ExpressiveSurfaces.kt`、`DashboardScreen.kt`、`LedgerScreen.kt`、`MortgageScreen.kt`、`CharityScreen.kt`、`DailyQuickEntrySheet.kt`、`DailyExpenseLedgerSection.kt`、`MainActivity.kt`、`BankReminderChecklistDialog.kt`）：
  - `ExpressiveDialogSurface` 新增預設 `maxWidth = 560.dp`，解決平板／摺疊機彈窗全寬爆版；`ExpressiveSectionHeader` 有 `trailing` 時允許標題 2 行避免 360dp 英文截斷。
  - `DashboardScreen`、`LedgerScreen`、`MortgageScreen` 底部留白統一提升為 `88.dp` 避免 FAB 遮擋；`DashboardScreen` 公益徽章改用 `FlowRow`、`CharityHeroCard` 左側補齊 `weight(1f)`。
  - `DailyQuickEntrySheet` 編輯模式刪除鈕移至頂部左側、改用 `DANGER_TONAL` 並加上 `ExpressiveConfirmDialog` 二次確認。
  - 導覽列圖示 `contentDescription = null` 消除 TalkBack 重複播報；負擔比與預算徽章補上色弱友善語意圖示；子分類選單改用 `Icons.Default.AccountTree`。
  - `BankReminderChecklistDialog` 抽離 `BankReminderChecklistContent` 修復靜態預覽黑圖，並對齊 Pixel 8 Pro（`412dp`）雙語預覽基準。
- **全站雙語正向趣味文案打磨與名詞統一**（`values/strings.xml`、`values-zh-rTW/strings.xml`、`values-en/strings.xml`、`DailyExpenseModels.kt`、`BankSummarySortTest.kt`）：
  - 信用卡日期統一為「結帳日／繳款日」（房貸與愛心自動扣款保留「扣款日」）；日常預算統一「安心額度／Cozy Target」與「自由節奏／Free Pace」；`E-Wallet` 統一為 `Mobile Pay`。
  - 精簡 14+ 組 360dp 易截斷英文文案（如 `Bank Statements` → `Bank Bills`、`Billing Dates` → `Bill Dates`），並將約 28 處偏冷硬或焦慮之驗證／錯誤提示改寫為溫暖正向語氣；確保 `values` 與 `values-zh-rTW` 100% 位元組同步。
- **優化「各銀行本期帳單」剩餘金額副標文案**（`DashboardScreen.kt`、`values*/strings.xml`）：將銀行帳單卡片的「還差 NT$...」調整為更符合夢想進度語境、不與本期未繳卡費混淆的「離圓夢還差 NT$...」（英文：`NT$... to unlock`），並於 `remainingTotal == 0L`（純日常刷卡無分期夢想）時自動隱藏副標避免顯示「離圓夢還差 NT$0」。

### Fixed
- **修復圓夢小精靈多帳號隔離、切語系繞過配額、What-If 繞過配額、銀行別名分裂與歷史房貸倒填問題**（`ScheduledBillProjectionEngine.kt`、`StatementReconciliationEngine.kt`、`LedgerViewModel.kt`、`MainActivity.kt`、`PreferencesRepository.kt`）：
  - `ScheduledBillProjectionEngine.canonicalBankName` 於無 `BankSetting` 時改退回 26 組別名群組標準名，並修正歷史房貸不倒填今日 `bankActualMonthlyPayment`。
  - 登出／切換帳號時顯式呼叫 `onAccountSwitching()`；啟動時一次性清除遺留 `SPRITE_DAILY_POOL_JSON`。
- **全專案選項群組與雙欄操作按鈕改採「完整文案優先」最多 2 行置中顯示，消除 `...` 截斷**（`ExpressiveComponents.kt`、`MortgageModals.kt`、`DreamSpriteWhatIfSandbox.kt`、`CharityScreen.kt`、`CreditCardAccountDetailSheet.kt`、`BankReminderChecklistDialog.kt`、`InstallmentModals.kt`、`InvoiceScanIntroDialog.kt`、`StatementImportIntroDialog.kt`、`StatementImportSheet.kt`、`StatementReviewSection.kt`、`ToolsSettingsScreen.kt`、`values*/strings.xml`、`docs/DESIGN_AND_UX_GUIDELINES.md`）：
  - `ExpressiveConnectedButtonGroup` 與 `ExpressiveMultiSelectButtonGroup` 在 `equalWeights = true` 時放寬水平內距、啟用 `maxLines = 2` 置中換行並透過 `IntrinsicSize.Max`＋`fillMaxHeight()` 齊平同排按鈕高度（保留 `equalWeights = false` 橫向捲動列原行為）。
  - 保留 `mortgage_strategy_shorten`／`mortgage_strategy_reduce` 完整說明文案並於分段按鈕中依 `・` 自然換行（如 `暴擊縮期\n提早拿權狀 🚀` / `減壓護盾\n每月更輕鬆 🛡️`）。
  - 將全專案 9 處雙欄／長文案操作按鈕從 `maxLines = 1` 調整為 `maxLines = 2, textAlign = TextAlign.Center`，避免窄螢幕與英文模式出現省略號。
  - 對齊詞彙表將銀行設定彈窗 `bank_field_due` 從 `扣款日 (1–31)` 修正為 `繳款日 (1–31)`。
- **修復 `values-en/strings.xml` 10 處未跳脫雙引號 `"`**：全面改為 `\"` 避免 AAPT2 編譯時靜默吃掉引號。
- **消除 `BankSummarySortTest` 棄用警告**：改用 `androidx.compose.ui.test.junit4.v2.createComposeRule`（`StandardTestDispatcher`）。
- **補齊轉帳備註於明細與月曆卡片顯示**（`DailyExpenseLedgerSection.kt`、`DailyExpenseCalendarView.kt`）：同步於記帳明細列與月曆日卡片呈現 `AccountTransfer.notes`。
- **統一夢想分期表單標題列關閉鈕並修正卡片快選 `isDirty` 誤判**（`InstallmentModals.kt`、`ExpressiveSurfaces.kt`）：補齊與愛心／房貸表單一致的右上角關閉鈕（`installment_form_close_btn`）、移除不會持久化之 `selectedCreditCardId != null` 髒表單條件，並將 `DiscardFormChangesDialog` 改以 `BasicAlertDialog` + `ExpressiveDialogSurface` 拆分共用內容以支援雙語 `@Preview`。

### Removed
- **移除舊版 `dream-sprite-structured-v1` / `-fallback-v1` 模板、舊 Remote Config 鍵與遺留 `v1` 領域型別**（`AiModelConfig.kt`、`FirebaseAiModelConfigProvider.kt`、`DreamSpriteModels.kt`、`InteractiveAiModels.kt`、`remoteconfig.template.json`、`remote_config_defaults.xml`）。
- **移除孤立的 `DailyExpenseFormDialog` 與全部 50 個未使用字串資源**（`DailyExpenseModals.kt`、`DailyExpenseUiTest.kt`、`values*/strings.xml`）：
  - 移除舊版未使用之 `DailyExpenseFormDialog`（已統一由 `DailyQuickEntrySheet` 承擔）及對應過時測試案例。
  - 同步自 `values`、`values-zh-rTW`、`values-en` 清理 38 個歷史未使用 key 與 12 個因移除 `DailyExpenseFormDialog` 而孤立的 `daily_form_*` key（三檔 key 集合一致、`values` 與 `values-zh-rTW` 維持位元組同步、未使用 key 歸零）。

## [1.1.7.3] - 2027-01-01

### Added
- **總覽頁右下角「+」升級為官方 M3 Expressive 展開式快速新增選單（FAB Menu）**（`ExpressiveComponents.kt`、`MainActivity.kt`、`values*/strings.xml`、`DashboardFabMenuTest.kt`）：
  - 新增共用元件 `ExpressiveFabMenu` 與 `@Immutable` 模型 `ExpressiveFabMenuAction`，封裝官方 `FloatingActionButtonMenu`、`ToggleFloatingActionButton`、`FloatingActionButtonMenuItem`、物理形變動畫（`+` ↔ `×`、圓角方塊 ↔ 圓形）、無障礙遍歷順序（`traversalIndex = -1f`、`isTraversalGroup` 與自訂關閉動作）、觸覺回饋與系統返回鍵收合。
  - 總覽頁點擊「+」原地展開 2 顆膠囊選項：**上方「記一筆小帳」**、**最下方（最靠近大拇指）「新增分期」**，背景遮罩使用 M3 Expressive `fastEffectsSpec` 淡入淡出，並支援點擊遮罩、按系統返回鍵、切換頁籤／開啟工具箱或點擊圓夢小精靈時自動收合。
  - 補齊 360dp 繁中淺色／深色與英文淺色 3 組 `@Preview` 及 `DashboardFabMenuTest` 互動與對齊驗證。

### Changed
- **應用程式版號升級至 `1.1.7.3`（`versionCode = 23`）**（`app/build.gradle.kts`、`ToolsSettingsGroupingAndCopyTest.kt`）。

## [1.1.7.2] - 2027-01-01

### Changed
- **應用程式版號升級至 `1.1.7.2`（`versionCode = 22`）**（`app/build.gradle.kts`、`ToolsSettingsGroupingAndCopyTest.kt`）。
- **精簡快速記帳頁支出分類為單列橫滑彩色圖示晶片、品項輸入上移並補齊自動捲動與預覽**（`ExpressiveComponents.kt`、`DailyQuickEntrySheet.kt`、`BankAccountLinkingTest.kt`）：
  - 擴充共用 `ExpressiveSelectChip` 支援選配 `leadingIcon`、`leadingIconTint` 與自訂選中配色，並補齊 KDoc 參數說明；將支出主分類由 4 欄多列網格精簡為單列橫滑彩色圖示晶片，釋放首屏空間並保留各分類辨識度。
  - 將支出模式「品項名稱輸入框＋歷史常用建議」與收入模式「品項名稱輸入框」同步上移至分類正下方、帳戶列上方，免捲動即可完成分類與品項填寫。
  - 編輯既有紀錄或掃發票自動帶入後段分類時，水平分類晶片列自動平滑捲動至選中分類；並補齊支出歷史建議範例與收入模式中／英文 360dp `@Preview`。
- **重新排序設定頁（工具箱）六大分組、依功能拆分 AI 卡片並整合桌面小工具至系統更新區**（`ToolsSettingsScreen.kt`、`values*/strings.xml`、`ToolsSettingsGroupingAndCopyTest.kt`）：
  - 頂部分類篩選列與全部視圖同步調整為「帳務設定 → 提醒與行事曆 → AI 功能 → 個人化 → 帳號與資料 → 小工具與系統」。
  - 將「AI 智慧功能」依職責拆分為 3 張獨立 M3 Expressive 卡片：「圓夢小精靈（含說話風格與陪跑學習）」「AI 帳單記憶規則」與獨立抽出的「雲端 AI 引擎與模板」（並將長句說明自 `ExpressiveSectionHeader.subtitle` 移至卡片全寬 `Text`，消除 360dp 窄螢幕雙語截斷）。
  - 將「夢想儀表板桌面小工具」與「日常記帳快手桌面小工具」自個人化區塊移至「小工具與系統（桌面小工具與系統更新）」並排於版本更新卡片上方，更新個人化群組標題為「外觀、語言、字體與動畫」及對應雙語文案與測試，同時修正 `app_update_card` 縮排並補齊 AI 與小工具／系統分組中英文 360dp `@Preview`。

## [1.1.7.1] - 2026-12-31

### Added
- **記帳本自動帶入房貸、信用卡分期、愛心定期扣款與銀行信用卡帳單扣款，並支援單月覆寫編輯**（`ScheduledBillModels.kt`、`ScheduledBillProjectionEngine.kt`、`DailyExpenseEngine.kt`、`AccountBalanceEngine.kt`、`FinancialSummaryCalculator.kt`、`PreferencesRepository.kt`、`ExportImportCodec.kt`、`ScheduledBillOverrideSheet.kt`、`DailyExpenseLedgerSection.kt`、`DailyExpenseCalendarView.kt`、`LedgerViewModel.kt`、`ToolsSettingsScreen.kt`、`MainActivity.kt`、`values*/strings.xml`、`ScheduledBillProjectionEngineTest.kt`、`ScheduledBillLedgerUiTest.kt`）：
  - 比照固定月收入投影機制，自動將每月房貸月付金、信用卡分期當月期款、愛心定期扣款與銀行信用卡帳單扣款帶入記帳明細與月曆（停用左滑誤刪），免手動重複記帳。
  - **會計防重複精算**：房貸、分期與愛心定期扣款計入記帳「本月支出」，銀行信用卡帳單扣款僅作「活存 → 信用卡」繳卡費轉帳而絕不重複計入支出；同時於扣款日連動扣減活存餘額、沖銷信用卡待繳，並自動扣除當月手動繳卡費轉帳，總淨值分毫不差；首次啟用自動鎖定起始基準月，避免歷史舊房貸回溯影響現有餘額。
  - 點擊任一自動帶入帳單即可開啟 M3 Expressive `ScheduledBillOverrideSheet`，針對該單月個別調整實際扣款日（含假日跨月順延／提前）、實扣金額、扣款活存帳戶、備註或「本月略過」，並可一鍵直達原房貸／分期／愛心／銀行設定；所有單月覆寫同步納入 DataStore 持久化與 JSON v6 備份匯出還原。

### Changed
- **應用程式版號升級至 `1.1.7.1`（`versionCode = 21`）**（`app/build.gradle.kts`、`ToolsSettingsGroupingAndCopyTest.kt`）。
- **優化夢想儀表板「各銀行本期帳單」為雙層 M3 Expressive 卡片並將本期區間獨立換行**（`DashboardScreen.kt`、`values*/strings.xml`）：
  - 抽離 `DashboardBankStatementCard`（複用 `ExpressiveCard`、`12.dp` 同心圓角），將銀行主識別／金額移至全寬第一層，結帳／扣款日與次行「（本期 mm/dd–mm/dd）」及右側 `ExpressiveInlineDeleteAction` 移至第二層，消除 360dp 窄螢幕兩位數日期折出孤字與刪除確認擠壓文字的問題。
  - `bank_col_closing_due_cycle` 同步於結帳／扣款日後加入換行（同步改善 `BankStatementDetailSheet` 標頭可讀性），並新增 `bank_col_cycle_only` 與 360dp 雙語 `@Preview`。
- **`ScheduledBillOverrideSheet` 對齊 M3 Expressive 共用元件與 Edge-to-Edge 規範，並調整正向文案**：
  - `ModalBottomSheet` 改用 `contentWindowInsets = { WindowInsets(0) }` 消除雙重底距；金額與備註欄位改用共用 `ExpressiveTextField`（上方標籤、即時 0 元檢核錯誤提示並停用儲存按鈕）；`DatePickerDialog` 按鈕改用 `ExpressiveButton`。
  - 移除「負債／Debt」字眼，改為正向清晰的「活存繳卡費・不重複計支出／Card bill transfer · Not counted twice」，並補齊深色模式、房貸與清單列中／英 `@Preview`。

### Fixed
- **修正銀行設定對話框儲存後未自動關閉**（`InstallmentModals.kt`、`BankAccountLinkingTest.kt`）：按下「更新銀行設定」或「新增銀行設定」後自動關閉彈窗並顯示完成提示。
- **修正自動帶入帳單跨行錯誤配對他行信用卡與誤扣現金錢包**（`StatementReconciliationEngine.kt`、`ScheduledBillProjectionEngine.kt`、`ScheduledBillOverrideSheet.kt`、`DailyExpenseLedgerSection.kt`、`DailyExpenseCalendarView.kt`、`ScheduledBillProjectionEngineTest.kt`）：
  - 新增 `StatementReconciliationEngine.mentionsDifferentKnownBank()`，嚴格禁止 `resolveTargetCreditCardAccountId()` 跨行回退到已綁定或改名為他行的信用卡（如上海銀行、台北富邦誤配台新信用卡）。
  - `resolveDefaultPaymentAccountId()` 非現金情境僅從 `BANK` 活存帳戶查找且禁止回退至現金錢包或他行活存。
  - 無對應銀行信用卡之刷卡分期／愛心副標統一顯示「銀行-未關聯信用卡」，卡費扣款無對應活存時顯示「未綁定扣款活存」。
- **修正自動帶入帳單造成日常預算、標籤佔比、總覽日常小帳卡與圓夢小精靈重複計算問題**（`DailyExpenseModels.kt`、`DailyExpenseEngine.kt`、`DashboardScreen.kt`、`DreamSpriteModels.kt`、`DebtInsightTriggerEngine.kt`、`SpriteLedgerContextBuilder.kt`）：
  - 新增 `monthDailyExpenseCount` 與 `hasDailyExpensesInMonth`；每月日常安心額度與標籤佔比統一以純日常消費 `monthDailyExpenseTotal` 計算，避免月初即被房貸／分期／愛心灌爆。
  - 總覽「日常小帳」獨立摘要卡、圓夢小精靈 `totalMonthlyOutflowWithDaily`、洞察觸發與上下文同步改用純日常支出，杜絕房貸／分期／愛心被雙重計算。
- **修正刷卡分期與刷卡愛心列誤顯活存帳戶名、月曆缺少調整徽章與 0 元覆寫驗證不一致**（`ScheduledBillOverrideSheet.kt`、`DailyExpenseLedgerSection.kt`、`DailyExpenseCalendarView.kt`、`PreferencesRepository.kt`、`ExportImportCodec.kt`）：
  - 抽出共用 `formatScheduledBillAccountLabel`，刷卡類項目優先顯示「銀行-卡名」；月曆補齊 `已改扣款日`／`本月已調整` 徽章並統一清單列最小觸控高度為 `48.dp`。
  - 將 `PreferencesRepository` 與 `ExportImportCodec` 金額覆寫範圍統一收緊為 `1L..MAX_AMOUNT`，與投影引擎一致。

## [1.1.7] - 2026-12-31

### Added
- **新增電子發票 QR 掃描前置說明對話框 `InvoiceScanIntroDialog`**（`InvoiceScanIntroDialog.kt`、`StatementImportIntroDialog.kt`、`MainActivity.kt`、`values*/strings.xml`、`InvoiceScanIntroAndScannerTest.kt`）：
  - 與「AI 智慧讀帳單」保持一致的操作體驗：點擊任何掃發票 QR 入口（總覽、記帳頁、快記表單、桌面小工具捷徑）皆先顯示說明對話框，介紹左側 QR Code 解析欄位、零相機權限隱私保護與首次動態下載機制，確認後才啟動掃碼器。
  - 支援三種狀態回饋：`Ready`（預設說明）、`PreparingModule`（首次下載 Google Play 服務掃碼元件之即時波浪進度條）與 `Error`（分類說明原因、提供「再試一次」與「改用手動 3 秒快記」退路）；複用 `IntroHighlightRow` 與 `IntroTipLine`。
- **快速記帳支援正數單筆折抵金額輸入與未關聯信用卡一鍵建卡**（`DailyExpenseEngine.kt`、`DailyQuickEntrySheet.kt`、`MainActivity.kt`、`values*/strings.xml`）：
  - 在「折抵／退款（負數）」獨立開關下方新增「設定本筆折抵」展開輸入區，輸入折抵金額後即時預覽「原額 − 折抵 ＝ 實付」，並以與 PDF 帳單相同的 `原額 NT$X · 折抵 -NT$Y` 格式寫入備註（零 DB/Firestore schema 變更），重新編輯時自動還原原額與折抵。
  - 若帳號尚未建立該銀行的專屬信用卡，帳戶列保留「刷卡（其他銀行）」選項，並提供柔和提示面板與一鍵建立「XX 信用卡」按鈕，建卡完成後自動綁定。
- **固定收入（`FIXED_MONTHLY`）投影至帳冊清單與月曆，並支援逐月個別修改匯款日期**（`Models.kt`、`PreferencesRepository.kt`、`ExportImportCodec.kt`、`DailyExpenseModels.kt`、`DailyExpenseEngine.kt`、`LedgerViewModel.kt`、`IncomeManagementSheet.kt`、`DailyExpenseLedgerSection.kt`、`DailyExpenseCalendarView.kt`、`DailyQuickEntrySheet.kt`、`MainActivity.kt`）：
  - 每月固定收入會自動依預設入帳日顯示於帳冊明細與月曆（標示「固定收入」徽章，停用左滑誤刪）；點擊可修改該月份的實際入帳日（支援跨月提早／順延，例如元旦提早至年底入帳），僅覆寫該月且不影響其他月份，並支援一鍵「恢復預設日」。
  - `IncomeRecordFormDialog` 同步開放設定固定收入的預設入帳日，並於收入清單卡顯示「每月 X 日入帳」；逐月覆寫同步納入 JSON v6 備份匯出與還原。
- **愛心公益清單新增 5 種排序模式與 M3 Expressive 排序選單**（`CharityDonationModels.kt`、`CharityDonationEngine.kt`、`LedgerViewModel.kt`、`CharityScreen.kt`、`MainActivity.kt`、`values*/strings.xml`、`CharityDonationEngineTest.kt`、`CharityScreenSortUiTest.kt`）：
  - 新增 `CharitySortOption`（預設排序進行中優先、下次扣款日最近、單次金額由高到低、累積行善由高到低、捐款日期由新到舊），除預設排序保留狀態分組外，其餘模式皆跨狀態全局排序並具備穩定次要排序鍵。
  - 採用官方 M3 Expressive `ExpressiveButton`＋`DropdownMenuPopup`／`DropdownMenuGroup`／`MenuDefaults.DropdownMenuGroupLabel`／`SelectableDropdownMenuItem`（具備原生形狀變形與 `selected` 無障礙語意），搭配 `LazyColumn` `Modifier.animateItem()` 物理重排動畫。
  - 空清單時自動收合排序列；非預設排序收合時按鈕切換為 `TONAL` 並於右側顯示目前排序提示，排序狀態保留於工作階段記憶體中（重開回復預設）。
  - 優化英文排序提示文案，移除雙冒號並精簡長度避免窄螢幕截斷。

### Changed
- **柔化動態配色下篩選與排序按鈕外框視覺重量**（`ExpressiveComponents.kt`）：
  - `ExpressiveIconButton(OUTLINED)`（含 `ExpressiveSortIconButton` 與 `ExpressiveFilterSortBar` 右側排序鈕）改為顯式套用 `outlineVariant` 依深淺色調整透明度（淺色 `0.65f`、深色 `0.80f`、停用 `0.30f`）與 `surfaceContainerLow` 柔和底色，取代 M3 預設接近純黑的 `LocalContentColor` 外框。
  - `ExpressiveSelectChip` 未選取外框同步收斂透明度（淺色 `0.58f`、深色 `0.78f`），在淺色動態配色下更輕盈、深色模式仍維持清楚邊界。
- **應用程式版號升級至 `1.1.7`（`versionCode = 20`）**（`app/build.gradle.kts`、`ToolsSettingsGroupingAndCopyTest.kt`）。
- **全專案選項（`FilterChip`／`FlowRow`）垂直行距統一瘦身**（`ExpressiveComponents.kt`、`DreamSpriteInteractiveSections.kt`、`BookkeepingAccountModals.kt`、`DailyExpenseModals.kt`、`DailyQuickEntrySheet.kt`、`IncomeManagementSheet.kt`、`InstallmentModals.kt`、`StatementReviewSection.kt`、`LedgerScreen.kt`）：
  - 將 `ExpressiveSelectChip`、`ExpressiveButton(EXTRA_SMALL)` 與 `DreamSpriteInteractiveSections` 原生 `FilterChip` 的最小觸控高度由預設 `48.dp` 收斂至 `36.dp`，並將全專案多行選項 `FlowRow` 的 `verticalArrangement` 統一為 `4.dp`，消除過度留白。
- **抽離共用單列篩選與排序操作列 `ExpressiveFilterSortBar` 與 `ExpressiveSortIconButton`**（`ExpressiveComponents.kt`、`CharityScreen.kt`、`LedgerScreen.kt`、`LedgerScreenSortUiTest.kt`）：
  - 將排序圖示鈕（固定 40dp 視覺／48dp 觸控區）整合至狀態篩選列右側，預設排序下省下約 52dp 垂直空間；左側 `ExpressiveConnectedButtonGroup(equalWeights = false)` 支援窄螢幕橫向滑動，右側排序鈕永遠可見，空清單時平滑水平收合。
  - `CharityScreen` 狀態篩選統一升級為 `ExpressiveConnectedButtonGroup`，`LedgerScreen` 移除頂部獨立排序列改以搜尋列置頂，並同步升級為官方 `SelectableDropdownMenuItem`、三態回饋（`OUTLINED` / `TONAL`＋右上雙色圓點 / `FILLED`）與非預設排序提示列；補齊 `LedgerScreenSortUiTest` 回歸測試。

### Fixed
- **修正側載 APK 與 Release 建置無法啟動台灣電子發票 QR 掃碼器（誤報「叫不出系統掃碼器」）**（`AndroidManifest.xml`、`proguard-rules.pro`、`InvoiceQrScanner.kt`、`MainActivity.kt`、`values*/strings.xml`）：
  - 於 `AndroidManifest.xml` 補齊 `<queries>` 套件可見性宣告（`com.google.android.gms` 與 `com.google.android.gms.mlkit.ACTION_SCAN_BARCODE`），確保內部 `resolveActivity()` 正確解析。
  - 於 `proguard-rules.pro` 補上 `com.google.mlkit.vision.codescanner.**` 與 `com.google.android.gms.internal.mlkit_code_scanner.**` keep 規則，避免 R8 Full Mode 誤刪無內附 consumer 規則的類別。
  - `InvoiceQrScanner` 改用 `ModuleInstall` 在啟動前檢查並主動觸發 `mlkit.barcode.ui` 與 `vision.barcode` 動態模組下載與進度回報（支援取消句柄），並依 `MlKitException` 錯誤碼細分「Play 服務過舊／模組下載失敗／相機不可用／詳細原因」。
- **修正 GitHub Actions Android SDK 37.2 快取覆寫預裝目錄導致 `tar` exit code 2 警告**（`.github/workflows/release-apk.yml`、`.github/workflows/dependabot-ci.yml`）：
  - 在 `Resolve Android SDK path` 預先檢查 `${SDK_ROOT}/platforms/android-37.2` 是否已存在；若 runner 已預裝則跳過 `actions/cache` 與 `sdkmanager` 安裝步驟，避免覆寫 `root` 擁有之目錄產生 `Operation not permitted`。
  - 快取路徑移除 `licenses`（僅快取 `platforms/android-37.2`）並將快取鍵升級為 `v2`。
- **移除 `DailyExpenseModals.kt` 中被成員函式遮蔽的重複擴充函式**（`DailyExpenseModals.kt`）：
  - 刪除已無作用的 `private fun DailyPaymentMethod.supportsBankAssociation()`，消除 Kotlin 編譯器 `EXTENSION_SHADOWED_BY_MEMBER` 警告。
- **修正信用卡跨行錯配與明細付款來源未顯示卡名問題**（`AccountBalanceEngine.kt`、`StatementReconciliationEngine.kt`、`LedgerViewModel.kt`、`DailyExpenseChartsCard.kt`、`DailyExpenseLedgerSection.kt`、`DailyExpenseCalendarView.kt`、`DailyQuickEntrySheet.kt`）：
  - 新增 `AccountBalanceEngine.isBankMismatchedCreditCard()`，禁止已綁定銀行的信用卡（如中信信用卡）被關聯至他行消費（如台新／玉山），儲存層與 `resolveAccountIdForExpense()` 一律攔截或解除跨行錯配。
  - 明細與月曆付款來源統一更新為「銀行-卡名」（例：`中國信託-中信信用卡`、`玉山銀行-U Bear`；卡名已含銀行名時不重複），跨行錯配或未綁卡則顯示「銀行-未關聯信用卡」。
  - 將快速記帳「折抵／退款（負數）」由日期橫向捲動列右側改為顯眼獨立開關 `ExpressiveSwitchRow`，解決窄螢幕被裁切找不到折抵設定的問題。

## [1.1.6] - 2026-12-30

### Added
- **夢想城堡 2.0 真正 6 階段建築動畫與日夜天色系統**（`ProgressiveCastleBackground.kt`、`DashboardScreen.kt`、`MainActivity.kt`）：
  - 捨棄舊版水平 `clipRect` 硬切「水塔式」裁切，改為地基石台＆迎賓步道 → 外城牆／交錯砌磚紋與鐵閘拱門 → 左右立體圓柱雙衛塔 → 中央主堡／玫瑰窗與受光尖塔 → 暖琥珀光暈窗戶 → 飄揚旗幟與金色星芒的 6 階段彈簧生長。
  - 新增 `LocalIsDarkTheme` 日夜天色（淺色晨曦柔光雲層／深色星夜彎月與暖金發光窗火），徹底修復深色模式黑窗與烏雲 Bug；進度上升時觸發 1.1 秒金色築磚閃光回饋。
  - 全面改用 `drawWithCache` 零配置渲染與條件式無限迴圈；總覽迷你城堡新增點擊直達「築巢進度」分頁，並補齊淺／深色階段預覽。
- **新增全域減少動態權杖 `LocalReducedMotion` 與數字滾動元件 `ExpressiveAnimatedAmount`**（`Theme.kt`、`ExpressiveComponents.kt`、`ExpressiveSurfaces.kt`）：
  - 觀察系統 `ValueAnimator.areAnimatorsEnabled()`，統一控制波浪進度條振幅、慶祝編排、城堡無限迴圈與圖表進場動畫。
  - `ExpressiveLinearProgressBar` 於 `0%`／`100%` 或減少動態時自動收平波浪振幅，並新增 `animate` 參數消除雙重動畫延遲。
- **升級慶祝彈窗 `PayoffCelebrationModal` 與分期／圖表微互動**（`PayoffCelebrationModal.kt`、`Models.kt`、`LedgerViewModel.kt`、`LedgerScreen.kt`、`FinancialCharts.kt`、`MortgageDetailSheet.kt`）：
  - `PayoffCelebrationModal` 拆出無 Window 內層 `PayoffCelebrationModalContent`（補齊中／英／深／淺 `@Preview`），支援點擊任意處快轉、節奏式觸覺回饋（`SegmentFrequentTick`／`Confirm`）、大於 16 期自動切換 M3E `CircularWavyProgressIndicator`＋波浪進度條、築巢房貸專屬城堡生長慶祝標頭，以及深淺色高對比煙火粒子。
  - 分期卡 `-1`／`+1` 打卡加入 `motionScheme` 色彩過渡、`ExpressiveAnimatedAmount` 金額與期數滾動、`AnimatedContent` 按鈕→「已圓夢」徽章形變與高亮邊框圓角對齊 `ExpressiveCardShape`。
  - 修復 `RemainingBalanceAreaChartCard` 逐點跳動揭露（改平滑 `clipRect` 掃繪且僅於有里程碑時啟動呼吸動畫）；為 `MortgageAmortizationChart` 補上 `drawWithCache`＋`clipRect` 進場動畫。
- 記帳支援「對外轉帳（轉給他人／他人轉入）」：
  - 新增 `TransferDirection` 三向意圖分流（自己帳戶／轉給他人／他人轉入），轉給他人導向 `DailyExpense`（計入本月支出與各分類安心額度，扣除本金與選填手續費）、他人轉入導向 `IncomeRecord(ONE_TIME_BONUS)`（計入本月收入與帳戶餘額）。
  - 在支出與收入模式選定銀行活存或行動支付帳戶時，可選填收款對象／匯款來源、對方銀行與跨行手續費（`$0/$15/$30` 快捷）；快速記一筆的對外轉帳／收入分類晶片收斂為單列橫向捲動並加上前置「分類」標籤，節省表單篇幅。
  - `DailyLedgerEntry` 新增 `IncomeEntry`，讓單筆收入／他人轉入完整顯示於明細與月曆並支援點擊編輯與左滑刪除復原。
  - Room 升級至 `v14`（`MIGRATION_13_14`）、`firestore.rules` 擴充選填欄位（維持既有文件相容）、JSON v6 備份匯入與 CSV 匯出（含公式注入防護）。
- **統一全專案（含小工具）正向有趣語氣與術語一致性**（`values*/strings.xml`、`DebtInsightTriggerEngine.kt`、`DreamSpriteViewModel.kt`、`AccountBalanceEngine.kt`、`DailyQuickEntrySheet.kt`）：統一 `投入佔比`、`每月安心額度`、`自由節奏`、`夢想計畫`、`日常小帳`、`圓夢小精靈`、`AI 智慧讀帳單`、`帳戶總淨值`、`已繳清`、`Mobile Pay` 與 Google `帳號`／記帳 `帳戶` 用語，並升級版號至 `1.1.6`（`versionCode = 19`）。
- **支援信用卡帳單單筆折抵自動合併、獨立現金折抵（負數扣減）與排除上期帳單自動扣繳**（`StatementImportModels.kt`、`StatementReconciliationEngine.kt`、`StatementLearningEngine.kt`、`StatementImportViewModel.kt`、`DailyExpenseModels.kt`、`DailyExpenseEngine.kt`、`FinancialSummaryCalculator.kt`、`AccountBalanceEngine.kt`、`LedgerEntities.kt`、`FirestoreModels.kt`、`ExportImportCodec.kt`、`firestore.rules`、`firestore.test.js`、`StatementReviewSection.kt`、`BankStatementDetailSheet.kt`、`DashboardScreen.kt`、`DailyExpenseLedgerSection.kt`、`DailyExpenseCalendarView.kt`、`DailyExpenseStatsView.kt`、`CreditCardAccountDetailSheet.kt`、`BookkeepingAccountsView.kt`、`FinancialCharts.kt`、`DailyQuickEntrySheet.kt`、`DailyExpenseModals.kt`、`DebtInsightTriggerEngine.kt`、`SpriteLedgerContextBuilder.kt`、`firebase-prompt-templates/`）：
  - **排除上期帳單繳款／自動扣繳**：於 AI Prompt 模板與 `StatementReconciliationEngine.isPreviousStatementPaymentLine` 雙重排除上期帳單自動轉帳扣繳卡款、繳款入帳等紀錄。
  - **單筆消費折抵 1 對 1 自動合併**：針對同日同商戶消費折抵（含全形字元 NFKC 正規化與 `信用卡消費折抵_` 前綴剝離），自動合併為淨額並於備註保留 `原額 NT$30 · 折抵 -NT$9`；全額折抵淨額為 `0` 時自動略過。
  - **獨立現金折抵負數入帳**：無同日正數消費可配對之獨立折抵／現金回饋／刷退自動保留為負數日常刷卡支出，同步扣減總覽本期銀行帳單應繳、日常月支出、分類淨支出與信用卡未繳餘額；內建 PDF 原生文字負數補撈機制並修正同行外幣欄位時優先擷取最右側新台幣金額。
  - **全介面負數安全顯示與編輯**：統一使用 `DailyExpenseEngine.formatSignedTwd` 與綠色「折抵／回饋」徽章（涵蓋總覽 KPI、銀行明細抽屜、AI 審核合計、統計排行／標籤／預算、信用卡明細、帳戶總覽、月曆明細與 AI 上下文，並於智慧洞察排除負數回饋進入前 5 大消費），並保留 PR #95 的智慧 `cycleBadge` 判斷與中／英雙語拆分預覽。

### Changed
- **統一總覽、愛心公益與築巢進度 M3 Expressive 卡片視覺語言**（`ExpressiveSurfaces.kt`、`DashboardScreen.kt`、`CharityScreen.kt`、`MortgageScreen.kt`、`values*/strings.xml`）：
  - 新增共用 `ExpressiveHeroCard`、`ExpressiveHeroBadge`、`ExpressiveCardShape`（`20.dp`）、`expressiveHeroSubPanelColor()` 與 `expressiveHeroBadgeColor()`，消除三頁各自手寫 Hero 容器、徽章透明度與子面板圓角的分歧。
  - 建立同心圓角層級：Hero `28.dp` → 子面板 `16.dp`；主內容卡 `20.dp` → 內層 `ExpressiveSurfacePanel`／`ExpressiveListRow`／`ExpressiveSwitchRow` `12.dp` → 徽章 `8.dp`，並修正 `MortgageLoanCard` 高亮邊框圓角與 `ExpressiveCardShape` 對齊。
  - 將總覽 Hero 內的「把築巢進度也算進來 🏡」由 `ExpressiveSelectChip` 收斂為統一霜白／暗霜 `ExpressiveSwitchRow`，與愛心、日常併入開關互動語彙一致。
  - 補齊 `MortgagePortfolioHeroCard` 與 `MortgageLoanCard` 的 `Emphasized` 數值字級，並統一愛心與築巢清單卡之標題列 Squircle 圖示、內嵌資訊面板、分隔線與底部操作列結構；補齊總覽與築巢雙語 `@Preview`。
- **快速記帳內建計算機改為預設收合雙態停駐列**（`DailyQuickCalculatorKeypad.kt`、`DailyQuickEntrySheet.kt`、`values*/strings.xml`、`BankAccountLinkingTest.kt`）：
  - 預設收合僅顯示可點擊金額輸入條（`quick_calc_amount_bar`）與常駐「再記一筆／完成儲存」按鈕，將 70% 以上高度留給分類、帳戶、銀行、日期與品項表單。
  - 點擊金額條以 `MotionScheme.expressive()` 彈簧動畫展開 4×4 四則鍵盤，並與系統軟鍵盤互斥自動收合；編輯舊紀錄、掃發票回填或一鍵繳卡費時無需展開即可直接儲存。

## [1.1.5.1] - 2026-12-29

### Added
- **總覽「各銀行本期帳單」新增關聯項目明細抽屜（`BankStatementDetailSheet`）**（`Models.kt`、`FinancialSummaryCalculator.kt`、`DashboardScreen.kt`、`BankStatementDetailSheet.kt`、`MainActivity.kt`、`values*/strings.xml`、`DailyExpenseEngineTest.kt`、`StatementImportUiTest.kt`）：
  - `BankSummaryRow` 直接暴露與總覽合計 100% 同源的 4 類關聯項目（信用卡分期、本期日常刷卡消費、築巢房貸、愛心公益定期扣款），點擊總覽銀行列即可開啟 `ModalBottomSheet` 檢視明細並直接點選編輯或跳轉分頁。
  - 審查優化：`cycleBadge` 改為比對自然落點期別，僅於實際跨結帳日／手動覆寫時顯示「指定期別」徽章，避免 AI 匯入統一期別造成每列重複洗版；並拆分真實中／英雙語 `@Preview`。

### Changed
- **應用程式版號升級至 `1.1.5.1`（`versionCode = 18`）**（`app/build.gradle.kts`、`ToolsSettingsGroupingAndCopyTest.kt`）。
- **新增多字體光學視覺大小正規化補償**（`Type.kt`、`FontOpticalScaleTest.kt`）：以基準組合 `Inter`（`0.563f`）+ `思源黑體 Noto Sans TC`（`0.757f`）與 200px 實測光學字面大小（`opticalSizeOf` 窮舉 `when`）計算複合倍率（繁中 `0.70*cjk + 0.30*latin`、英文 `0.85*latin + 0.15*cjk`，安全夾限 `0.94f–1.08f`），等比套用於 `Typography` 全部 15 階的 `fontSize` 與 `lineHeight`，讓 9 組字體切換時體感大小一致；同步將 `FontCompositeMatrixPreview` 擴充為全部 9 組並標示各組補償倍率。
- **補上繁體中文介面 `Noto Sans TC` 中文名稱**（`values/strings.xml`、`values-zh-rTW/strings.xml`）：更新為「思源黑體 Noto Sans TC」，與「粉圓體 Huninn」、「芫荽體 Iansui」命名風格一致（英文語系維持 `Noto Sans TC`）。
- **寫入多字體視覺大小正規化與新字體接入規範**（`AGENTS.md`）：明訂基準字體、200px 量測口徑、補償公式、命名格式與新字體接入必檢清單，確保後續新增字體同步納入計算。

### Fixed
- **強化外部 PDF 分享與 `singleTask` 啟動防護**（`AndroidManifest.xml`、`MainActivity.kt`、`StatementImportUiTest.kt`）：`MainActivity` 改為 `singleTask` 避免 Gmail／檔案總管開啟 PDF 產生雙重 App 實例；補上 `isLaunchIntentConsumed` 與 `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` 過濾防止螢幕轉向／近期紀錄還原時重複載入 PDF，並支援 `ACTION_VIEW` `clipData` `content://` URI 備援。
- 修復 AI 匯入信用卡帳單時，跨結帳日明細（如前一期晚請款或假日順延）或同月扣款未扣款帳單被誤拆至前後期的問題（`StatementReconciliationEngine.kt`、`StatementImportModels.kt`、`StatementImportViewModel.kt`、`StatementReviewSection.kt`、`StatementImportSheet.kt`、`MainActivity.kt`、`StatementImportEngineTest.kt`）：
  - 新增 `StatementReconciliationEngine.resolveStatementBillingCycle(...)`，統一收斂整批信用卡消費之歸屬結帳年月（`closingYearMonth`），支援表頭缺漏時依交易日多數決推算，並於跨月扣款銀行表頭誤印「繳款月」且多數明細明顯落在前一期時自動校正。
  - 修正 `buildCommitRequest(...)` 中信用卡 `DailyExpense.billingCycle` 誤用分期自動結算基準 `alignedCycle` 的問題，改為統一寫入整批 `statementBillingCycle`（分期 `lastAutoSettledCycle` 維持原有邏輯不受影響）。
  - 於 AI 帳單核對頁新增「整批歸屬帳單期別」三選一晶片列（上期／本期／下期，複用 `ExpressiveSelectChip`），讓使用者在匯入前清楚確認或一鍵覆寫整批歸屬期別。
- 修復 Crashlytics `OutOfMemoryError`（Issue `747269676765722d747970652d6f6f6d`）於頻繁切換字體組合時耗盡 256 MB Java Heap 的問題（`Type.kt`、`LedgerViewModel.kt`、`DailyExpenseModels.kt`、`FontOomPreventionTest.kt`）：
  - 新增 `BundledFontFileCache`，首次需要時以 64 KB 串流緩衝將 APK 內壓縮的 `.ttf` 原子寫入 `cacheDir/fonts_mmap/<version>/`（自動清理舊版目錄），改以 `Font.Builder(File)` 走 OS `mmap`（`FileChannel.map(READ_ONLY)`），避免 AOSP `Font.Builder(Resources, resId)` 對壓縮字體退回 `ByteBuffer.allocateDirect()` 而在 Java Heap 長期釘住不可移動 `byte[]`。
  - 重構 `BundledCompositeTypefaceLoader` 新增 `fontFamilyCache`，讓全 App 最多 7 份字體資源（含 24.17 MiB `noto_color_emoji.ttf`）跨 9 組複合字體共享單一 native `FontFamily`；可變字型優先採用 API 35 `FontFamily.Builder.buildVariableFamily()`（若環境回傳 `null` 則退回 `Font.Builder(baseFont)` 走 `nClone` 共用底層 buffer）。
  - 隔離 `LedgerViewModel.uiState` 的偏好相依（新增 `LedgerCalculationPreferences` 投影與 `distinctUntilChanged()`），切換字體／主題等純 UI 偏好不再觸發全帳務財務引擎重算。
  - 優化 `DailyExpenseCategory.findPresetOrNull` 為預建 `Map` 快路徑查表，減少大量明細彙總時的 `Regex`／`Matcher`／`StringBuilder` 短命配置。

## [1.1.5] - 2026-12-29

### Added
- **導入本地字體 `Iansui`（芫荽體）與可變字重 `Quicksand`（`wght` 300–700）**（`res/font/iansui.ttf`、`res/font/quicksand.ttf`、`Type.kt`、`Models.kt`、`ToolsSettingsScreen`、`FontBundleVerificationTest`）：擴充英數與金額字體選項（`Inter` / `Varela Round` / `Quicksand`）及繁體中文字體選項（`Noto Sans TC` / `粉圓體 Huninn` / `芫荽體 Iansui`），完整支援 9 組雙語複合字體與本地 Noto Color Emoji 回退鏈；啟用 Quicksand 真實可變字重軸（最高夾限至 700）與 `FontCompositeMatrixPreview` 對照預覽，並調整設定頁字體按鈕組為自適應捲動寬度避免窄螢幕截字。
- **新增信用卡單筆「歸屬帳單期別」覆寫機制**（`DailyExpense.billingCycle`、Room v13 `MIGRATION_12_13`、`firestore.rules`、`ExportImportCodec`、`StatementReconciliationEngine`、`DailyQuickEntrySheet`、`DailyExpenseModals`）：針對「結帳日 21 日但 20 日消費因店家晚請款或假日提前結帳而被歸入當期／下期帳單」的實務情境，於快速記一筆與日常編輯表單提供一鍵切換「自動／延入下期／提前上期」歸屬帳單晶片（並修正等於自動推算期別時重複顯示「指定」晶片的問題）；AI PDF 帳單匯入與對帳亦自動帶入實際帳單期別（`statementMonth`），總覽與桌面小工具優先依歸屬帳單期別彙總。
- 升級 **銀行與帳單日設定（`BankSettingsDialog`）關聯帳戶管理能力**：複用共用 M3 Expressive `ExpressiveBadge(..., onClick = ...)` 取代裸 `AssistChip`，點擊已關聯帳戶晶片即可開啟帳戶表單進行改名、改綁銀行或刪除；同時新增「綁定既有帳戶」快選列，可將帳本中未綁定或歸屬他行的信用卡、行動支付與活存帳戶一鍵關聯至目前銀行。
- 新增 **AI 智慧讀帳單入口前置說明對話框**（`StatementImportIntroDialog`）：每次點擊頂部「AI 讀帳單」按鈕或桌面小工具捷徑時，先以 M3 Expressive 跨視窗模糊對話框（複用 `BasicAlertDialog`、`rememberExpressiveDialogProperties`、`ExpressiveDialogSurface`、`ExpressiveSurfacePanel`、`ExpressiveCard`）清楚說明支援檔案（信用卡帳單與房貸通知單 PDF）、四大帳本分流、跨期自動記憶、本機解鎖加密 PDF 隱私承諾與外部信箱／銀行 App 分享匯入小技巧；內嵌「已記憶規則數」一鍵直達規則管理面板（支援中英文 `plurals` 單複數文法與窄螢幕 `FlowRow` 按鈕自動換行），並抽離無 Window `StatementImportIntroDialogContent` 供 `android preview render` 靜態預覽。外部直接分享 PDF 時會自動關閉說明與規則彈窗，維持直通匯入不重複攔截。
- 升級 **1 銀行：多帳戶（信用卡／行動支付／活存）全鏈路關聯與快速建檔**：
  - **銀行設定 1:N 總覽與一鍵新增**（`BankSettingsDialog`、`ToolsSettingsScreen`、`AccountBalanceEngine`）：點選工具箱銀行列、設定彈窗整列或別名快選晶片皆即時自動帶入該銀行結帳日與繳款日（支援銀行全稱／簡稱別名比對），並列顯示該銀行所有關聯信用卡、行動支付與銀行活存帳戶，並內建「＋信用卡／＋行動支付／＋活存」快捷入口自動預帶類型與銀行名稱；同時抽離無外層 Window 的 `BankSettingsDialogContent` 並新增中英文 `@Preview`。
  - **行動支付與活存銀行綁定**（`BookkeepingAccountModals`、`BookkeepingAccountsView`、`LedgerViewModel`）：開放 `E_WALLET` 行動支付與 `BANK` 活存設定歸屬銀行（搭配共用台灣銀行快選晶片），並於帳戶總覽卡片以 `FlowRow` 顯示類型與關聯銀行徽章。
  - **單筆分期、記一筆與日常表單銀行連動**（`InstallmentModals`、`DailyQuickEntrySheet`、`DailyExpenseModals`）：單筆分期新增「信用卡快選（自動帶入發卡銀行）」列；快速記一筆與日常支出／週期模板在選用信用卡、行動支付或銀行活存轉帳時皆支援自動帶入與快選覆寫歸屬銀行並完整保存。
  - **AI PDF 帳單「銀行信用卡關聯」雙向連動**（`StatementReconciliationEngine`、`StatementImportViewModel`、`StatementReviewSection`）：審核頁帳戶綁定區嚴格只列信用卡並將同銀行多張卡片置頂（同銀行 2 張以上自動顯示合併帳單提示），點選信用卡即時同步發卡銀行與結帳／繳款日、支援為既有銀行新增第 2 張信用卡帳戶，並於確認匯入時自動回補未綁定銀行之自訂信用卡 `linkedBankName`。

### Fixed
- 修復總覽與桌面小工具「各銀行本期帳單」在跨月結帳週期下遺漏上月底刷卡小帳的問題（`FinancialSummaryCalculator.resolveActiveBillingCycle`、`LedgerViewModel`、`DreamWidgetDataProvider`、`DashboardScreen`）：改依各銀行結帳日與扣款日推算當期未過期帳單區間（例如 21 日結帳、次月 6 日扣款於 12 月計算 `11/22–12/21`，完整納入 `11/30` 刷卡小帳並排除已繳清卡費與跨出週期之消費），同步支援銀行別名合併與信用卡帳戶 `linkedBankName` 繼承；另放寬總覽「日常記帳併入總覽」開關顯示條件，當本月尚無記帳但上月底仍有未結清小帳時也能順利開啟。
- 修復快速記帳（`DailyQuickEntrySheet`）點擊銀行快選晶片時，所選銀行會立即跳移至第一位且缺少勾號的問題：維持銀行快選列固定排序，並啟用 `ExpressiveSelectChip` 選中勾號（`showCheckmark = true`），與上方帳戶列操作回饋一致；切換帳戶時同步重設歸屬帳單覆寫以免跨卡殘留。
- 修復刪除銀行設定後仍會重新出現在「尚待設定結帳日」區域的問題（`LedgerViewModel.computeUnconfiguredCycleBanks`、`PreferencesRepository`）：改為僅納入「進行中分期（`remainingPeriods > 0`）」與「啟用中信用卡帳戶」作為候選銀行，透過 `isSameBank` 別名群組去重，並於刪除銀行時記錄正規化鍵值（`dismissedUnconfiguredBankKeys`）持久排除；使用者主動重新新增同銀行（含別名）時會自動解除隱藏。
- 修復快速記一筆工作表（`DailyQuickEntrySheet`）全高展開時，頂部掃描發票 QR Code 與關閉按鈕落在系統狀態列後方不易點擊的問題：保留 `WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)` 頂部安全邊距，同時維持底部計算機鍵盤零雙重留白。
- 修復多帳戶卡片（`BookkeepingAccountsView`）標題列在窄螢幕／英文語系下擠壓帳戶名稱的問題：將帳戶類型與關聯銀行徽章移至第二行 `FlowRow` 自適應換行。
- 修復 AI PDF 帳單新建同名信用卡時，目標帳戶可能回退至不相關卡片的邊界問題（`StatementReconciliationEngine.buildCommitRequest`）。
- 修復單筆分期信用卡快選可能顯示無銀行通用預設「信用卡」晶片，以及同銀行多卡同時高亮的 UX 問題（`InstallmentFormDialog`）。
- 修復銀行關聯帳戶摘要在英文語系下混用中文頓號 `"、"` 與超過 2 個帳戶時未顯示 `+N` 提示的問題（`AccountBalanceEngine.formatLinkedAccountsSummaryNames`）。
- 修復快速記一筆點擊已選中銀行晶片時可能導致 UI 與儲存邏輯不一致的互動細節，並統一共用 `AccountBalanceEngine.DEFAULT_TW_BANKS`。

### Changed
- **將總覽與桌面小工具「各銀行進度一覽」更名為「各銀行本期帳單」（`Bank Statements`）**，並於已設定結帳與扣款日的銀行列副標清楚顯示本期帳單區間（例如 `結帳 21 日 · 扣款 6 日（本期 11/22–12/21）`），讓帳單歸屬範圍一目了然。
- **統一記帳明細支付來源顯示格式為「銀行名稱-支付方式」**（`AccountBalanceEngine.formatPaymentSourceLabel`、`dailyExpensePaymentSourceLabel`、`DailyExpenseLedgerSection`、`DailyExpenseCalendarView`、`DailyExpenseModals`）：支援銀行關聯的信用卡、行動支付與銀行轉帳項目統一顯示如 `玉山銀行-信用卡`、`國泰世華-行動支付`（單筆未填時自動補齊關聯帳戶所屬銀行），現金或未綁定銀行項目則顯示支付方式名稱。
- **優化銀行與帳單日設定彈窗底部操作列**（`BankSettingsDialogContent`）：移除表單中段的「取消編輯」與「更新銀行設定」按鈕，將「新增／更新銀行設定」常駐移至底部與「關閉」並列，儲存後保留彈窗與目前銀行選取狀態並提示已儲存，方便連續設定多間銀行與管理關聯帳戶。
- 應用程式版號為 `1.1.5`（維持 `versionCode = 17`，`app/build.gradle.kts`）。
- 移除快速記一筆工作表（`DailyQuickEntrySheet`）上方較少立即重複使用的歷史常用項目列（`quick_templates_row`），讓版面更精簡清爽，一開啟即直達消費分類與金額輸入。

## [1.1.4] - 2026-12-29

### Added
- 新增第二種獨立桌面小工具「**日常記帳快手**」（`DailyBookkeepingGlanceWidget`、`DailyBookkeepingWidgetReceiver`），保留原「夢想進度儀表板」純粹追蹤分期／圓夢與小精靈互動，並將高頻日常記帳功能完整搬上主畫面：
  - **2×2／4×2／4×4 三尺寸自適應**：即時量測縮放尺寸、支援「跟隨 App 主題（純粹霜白／深邃夜霜）」或系統 Material You 動態配色，並共用零閃爍進度條、4×4 獨立四鍵快捷膠囊列、2×2 超支色階、進度條滿寬不擠壓百分比、單／多張與已結清待繳卡費文案及大額字級自適應。
  - **四大核心指標**：今日花費／本月支出與剩餘日均預算、本月收入／支出與淨結餘、多帳戶總淨資產與各銀行未繳卡費（自動排除已標記結清之歷史帳單）、超支與 80% 預警分類提醒及近期消費明細，並全面對齊專案正向語氣（`自由節奏中`、`小小超速`、`安心額度剛好達標`）。
  - **五大一鍵快捷操作**：快速記一筆（直開計算機面板）、掃描台灣紙本發票 QR Code、一鍵記轉帳或繳卡費、AI 讀取信用卡 PDF 帳單，以及免開 App 的「常用消費快捷模板一鍵入帳」與 8 秒內即時桌面「復原」撤銷機制（同步寫入本地 Room 與雲端 Firestore 並雙小工具即時更新，移除小工具時自動取消殘留排程）。
  - **獨立設定與工具箱整合**：新增 `DailyBookkeepingWidgetConfigActivity`（長按小工具單張客製＋工具箱預設模板＋2×2／4×2／4×4 即時預覽與防連點一鍵釘選至桌面），並於「工具與設定」並列提供兩種小工具管理卡片（含中英文 `@Preview`）。
- 全面升級 AI PDF 帳單解析為「**四向帳本歸屬**」（日常小帳／圓夢分期／愛心公益／築巢房貸）並支援銀行房貸扣款通知單本息解析：
  - **AI＋本地混合四向分類與本息備援拆解**：新增 `statement-parser-v2.prompt` 與備援模板，並於 `StatementReconciliationEngine` 結合台灣慈善機構／房貸關鍵字與既有帳本名稱雙重預判（相容線上 `v1` 與新 `v2` 模板），以及正則備援拆出房貸本期本金、利息與剩餘本金。
  - **愛心公益自動核對與單筆／常態切換**：自動比對既有 `CharityDonation`（同額預設略過防重複；常態捐款調額則安全追加 `CharityAmountChange` 並保留歷史起始基準與 `pauseIntervals`）；新項目可於行內自由切換常態定額（月／季／年）或單筆捐款與扣款方式。
  - **築巢房貸雙模式連動（核對實繳＋新建房貸）**：自動比對既有房貸與對應期數並即時顯示公式月付差額，匯入即合併 `MortgagePaymentOverride` 並同步 `bankActualMonthlyPayment`（同額同筆自動略過）；無既有房貸或選擇「建立新房貸」時提供 20／30／40 年期快捷與本金／期數／利率完整檢核防呆（清空或超範圍立即顯示紅字提示並阻擋匯入），且純房貸通知單不誤建信用卡帳戶。
  - **四向審核介面（`StatementCharityMortgageEditors`、`StatementReviewSection`）**：每筆明細提供四向歸屬切換晶片與專屬愛心／房貸行內編輯區（含中英文 `@Preview`），並於 `LedgerViewModel.commitStatementImport` 一次原子寫入四大模組（同步 Room 與 Firestore）。
- 新增 **AI PDF 帳單自動學習記憶系統**（`StatementImportRule`、`StatementLearningEngine`、`StatementImportRulesSheet`），解決跨期同筆分期與常態商戶每次匯入皆須重複判斷的痛點：
  - **跨期商戶指紋與多分期消歧**：自動剝離期數、日期與末四碼雜訊建立穩定商戶指紋，並結合分期總期數與每期金額簽章精準區分同商戶同時進行的多筆分期；第二期起自動連動既有分期／愛心／房貸紀錄並安全更新期數，絕不重複新建，亦保留失效關聯自癒與同日重複消費防呆。
  - **全方位偏好記憶與單筆／全域管理**：確認匯入後自動學習四向歸屬、自訂改名、主／子分類、標籤、指定記帳帳戶、關聯項目與明確略過偏好；審核卡片顯示「已記憶」徽章與來源提示並支援一鍵「忘記」即時還原 AI 預設；工具箱新增「AI 帳單記憶規則」管理面板（複用 `ExpressiveSearchBar` 搜尋、篩選、單筆刪除與兩段式 `DANGER` 全部清除）並支援 JSON 備份還原。
  - **自主選擇雙軌雲端同步（預設本機優先）**：將登入 Google 帳號與雲端同步解耦，於工具箱帳號卡提供獨立的「**主帳本雲端同步**」與「**AI 帳單記憶規則雲端同步**」開關（預設皆關閉）及「立即同步本機資料至雲端」按鈕；關閉時所有帳本與記憶寫入僅存本機 Room（`v12` 無損遷移 `MIGRATION_11_12`），開啟時先無損補傳本機紀錄（若補傳失敗則阻擋啟動具覆蓋性的遠端監聽以保護本機資料），並受完整零信任安全規則保護。

### Changed
- 應用程式版號調整為 `1.1.4`（維持 `versionCode = 17`，`app/build.gradle.kts`）。
- 完成專案 Firebase CLI 初始化設定：新增 `.firebaserc`（綁定預設專案 `gen-lang-client-0016377335`）與 `firestore.indexes.json`，並於 `firebase.json` 補齊 Firestore indexes 及 Remote Config 模板（`firebase-prompt-templates/remoteconfig.template.json`）設定，保留既有命名資料庫、安全規則與本地模擬器埠號。
- **統一 App 內 AI 讀帳單入口為單一全域按鈕**：於 `MainActivity` 頂欄（`MediumFlexibleTopAppBar`）新增唯一的全域 `global_ai_import_pdf_button`（跨總覽／記帳／夢想清單／愛心／築巢 5 大分頁與平板佈局皆隨手可達），移除分散在夢想清單頁、記帳頁「更多」選單、帳戶頁與信用卡明細工作表的重複入口，同時完整保留系統分享 PDF 與桌面小工具快捷入口。

## [1.1.3] - 2026-12-28

### Fixed
- 修復覆蓋升級時因 Room Schema Identity Hash 不符導致的 `IllegalStateException: Room cannot verify the data integrity` 閃退（`LedgerDatabase`）：
  - 將資料庫版本由 `v10` 升至 **`v11`**，新增無損重建表遷移 `MIGRATION_10_11`（將 `bookkeeping_accounts` 收斂為 `(id, ownerScope)` 複合主鍵、`account_transfers` 收斂為單欄 `id` 主鍵並完整保留所有既有帳戶與轉帳資料）。
  - 修正 `MIGRATION_8_9` 中 `account_transfers` 建表 SQL 誤設複合主鍵的問題，確保所有 `v8 (1.1.0/1.1.1)`、AI Studio `v10`（hash `52a2f62a...`）與 `v1.1.2/v1.1.3` 裝置升級至 `v11` 皆 100% 通過 Room schema 驗證且零資料遺失。
  - 新增 `BookkeepingUpgradeTest.roomV10SinglePkToV11_migratesLosslesslyAndPassesRoomValidation` 真實 Room `onValidateSchema` 端對端遷移測試。

### Changed
- 應用程式版號調整為 `1.1.3`（維持 `versionCode = 17`，`app/build.gradle.kts`），以發布納入記帳月曆花費辨識度升級的 APK。
- 升級「記帳 → 月曆」檢視（`DailyExpenseCalendarView`）的花費辨識度與色弱友善呈現：
  - 單日花費加上明確支出貨幣前綴 **`-$`**（如 `-$450`、`-$1250`、`-$12.5k`、`-$120k`），並包入 M3 膠囊容器（一般花費 `secondaryContainer`、高於日均節奏 `errorContainer`、選中當天 `surfaceContainerLowest`）。
  - 套用 `TextAutoSize.StepBased(minFontSize = 7.5.sp, maxFontSize = 10.sp)` 搭配 `maxLines = 1, softWrap = false`，確保 360dp 七欄網格內完整顯示零截斷。
  - 新增底部極簡圖例列（`每日花費／高於日均節奏／有收入／有轉帳`，三語系同步）、每格合併無障礙 `contentDescription`，並將單日明細列統一為 `NT$` 與 `48dp` 最小觸控高度。

## [1.1.2] - 2026-12-28

### Added
- 全面升級「日常小帳」為獨立一級主分頁「記帳」（`AppDestination.BOOKKEEPING`），保留既有圓夢四大模組並提供主流記帳體驗：
  - **5 主分頁＋頂欄工具箱**：底部保留 `總覽／記帳／夢想清單／愛心／築巢進度`（平板側欄同步並列），工具箱移至頂欄設定圖示（含 M3 `BadgedBox` 更新提示與系統 `BackHandler`）。
  - **3 秒計算機快速記帳（`DailyQuickEntrySheet`、`DailyQuickCalculatorKeypad`、`QuickCalculatorEngine`）**：支出／收入／轉帳三合一、M3 Expressive 形變分類網格、兩層主分類＋子分類、常用快捷模板、記憶上次帳戶、四則運算鍵盤與「再記一筆／完成儲存」。
  - **零權限台灣電子發票 QR Code 掃描（`TaiwanInvoiceQrParser`、`InvoiceQrScanner`）**：整合 Google Play Services Code Scanner（`16.1.0`，免 `CAMERA` 權限），支援民國日期、字軌金額與財政部 `encoding=2`（Base64 UTF-8）品項解碼。
  - **四合一視圖（明細／月曆／帳戶／統計）**：支援多帳戶即時餘額、帳戶間轉帳與手續費、各分類安心額度與 `#旅遊／#公司報帳` 專案標籤結算。
  - **深化信用卡 PDF 帳單 × 多帳戶整合**：記帳頁與帳戶頁同步開放 AI 讀帳單入口，自動配對或建立專屬銀行信用卡帳戶（支援同銀行多張卡片）、行內補填子分類與 `#標籤`、支援 `cardBillSettled` 排除已繳款卡費餘額，並提供 `CreditCardAccountDetailSheet` 一鍵「繳卡費」。
  - **資料與雲端同步**：Room v8 → v9 → v10 非破壞性顯式遷移（`bookkeeping_accounts` 採 `(id, ownerScope)` 複合主鍵防止訪客與登入帳號預設 ID 衝突）、Firestore 同步與安全規則、JSON v6 備份還原。

### Fixed
- 修復 `firestore.rules` 未允許 `AiInteractionLog.targetRecordType = "DAILY_EXPENSE"` 造成生產環境 `PERMISSION_DENIED` 的問題，並於 `firestore.test.js` 補上驗證測試。
- 修復新裝置登入或訪客遷移時 `seedDefaultBookkeepingAccountsOnce()` 搶在雲端快照抵達前覆寫預設帳戶餘額的競態（改為雲端首次空快照確認＋`createBookkeepingAccountIfAbsent` 保護），並移除遠端空帳戶快照被忽略的守衛。
- 修復 `FirestoreModels.kt` 無法清空 `accountId`、`subcategory`、`invoiceNumber` 的問題，以及 `DailyTagNormalizer.encodeTagsJson` 安全的 512 字元 JSON 長度控管。
- 修復 `StatementReconciliationEngine.isSameBank` 短英文代碼誤判（如 `UBOT`≠`台灣銀行`、`SCSB`≠`渣打銀行`、`台灣企銀`≠`台灣銀行`）、跨年 `MM/DD` 消費年份回推、以及 `StatementReviewSection` `canCommit` 0 筆無效 CTA 按鈕。
- 修復 `AccountBalanceEngine` 信用卡溢繳淨資產守恆、`FIXED_MONTHLY` 收入誤計與同帳戶轉帳防呆；修復 `QuickCalculatorEngine` 開頭負號與 `dailyCategoryAccentColor` `Math.floorMod` 安全索引。
- 修復 `DailyExpenseLedgerSection` 滑動刪除缺少 `key(entry.id)` 導致殘留紅底與 Undo 失效、表頭 360dp 爆版與 4 視圖按鈕截斷，並恢復全 App 統一空狀態規格與 `CustomAccessibilityAction`。
- 修復 `DailyQuickEntrySheet` / `DailyQuickCalculatorKeypad` 雙重 `navigationBarsPadding`、選中分類對比度、手寫開關列 TalkBack 雙焦點（改用共用 `ExpressiveSwitchRow`）與 360dp 第五列截斷，並將 `values-en/strings.xml` 中 `celebrate_single_sub` / `celebrate_paidoff_sub` 的 `100%` 跳脫為 `100%%` 消除英文語系崩潰。
- 修復 `MainActivity` 通知清單未關閉設定頁、平板重複設定入口、Undo Snackbar 空白標題與預填殘留，以及 `ToolsSettingsScreen` JSON 匯入遺漏設定計數。
- 潤飾新増記帳文案為正向鼓勵語氣（`每月安心總預算`、`自由節奏`、`小小超速`、`unpaid card balance`），統一金額符號為 `NT$` 與日期單位為 `日`。

### Changed
- 應用程式版號調整為 `1.1.2`（維持 `versionCode = 17`，`app/build.gradle.kts`），並完整保留 `1.1.1` 已發布紀錄。

## [1.1.1] - 2026-12-24

### Added
- 升級圓夢小精靈 2.0（`SpriteLedgerSnapshot`、`InteractiveAiModels`、`DebtInsightTriggerEngine`、`SpriteLedgerContextBuilder`、`DreamSpriteViewModel`、`DreamSpriteInteractiveSections`、`DreamSpriteOverlay`、`LedgerViewModel`、`MainActivity`）全面納管「日常小帳」深度分析與全帳現金流指標：
  - 補齊 5 大日常小帳 AI 分析維度：月預算超支／80% 預警與剩餘日均零用金、月對月增減趨勢與前月均值及固定開銷佔比、本月前 5 大單筆消費（`D1`–`D5` 短別名白名單與長數字 PII 脫敏）與高頻重複拿鐵因子熱點、各銀行一次付清信用卡日常刷卡歸戶（同步併入逐銀行帳單預估總額 `estCardMonthlyBill`），以及全帳現金流淨結餘與儲蓄率。
  - 導入雙指標月負擔比（保留「固定負擔比」並新增「含日常總支出負擔比」），同步於 `DebtInsightTriggerEngine` 新增 4 項確定性觸發器（`DAILY_BUDGET_EXCEEDED`、`DAILY_BUDGET_WARNING`、`DAILY_SPEND_SURGE`、`TOTAL_CASHFLOW_DEFICIT`）並將日常小帳與預算納入帳本指紋（`computeLedgerFingerprint`）精準驅動快取更新。
  - 新增 `TargetRecordType.DAILY_EXPENSE` 與 `FollowUpActionType.OPEN_DAILY_EXPENSES` 互動晶片／焦點導航卡（含三語系 `sprite_highlight_daily_expense_tag`），點擊即可關閉小精靈泡泡並直達「帳本 → 日常小帳」當月視圖。
  - 同步更新 Firebase AI Logic 雲端模板（`firebase-prompt-templates/dream-sprite-structured-v1.prompt` 與 `dream-sprite-structured-fallback-v1.prompt`）擴充 4 大分析視角的日常小帳與雙指標現金流規則，並補齊對應單元測試。

### Fixed
- 修正「雲端 AI 模板設定」主／備援模板摘要（`ai_model_config_active_summary`）因括號接在主模板後方導致備援文案斷行截斷的問題，中英文改為四行獨立呈現（`小精靈`／`備援`／`帳單解析`／`備援`）並包入 `ExpressiveSurfacePanel` 統一層級。
- 修正「愛心公益」Hero 右側 KPI 子卡副標截斷（`常態定額行善、累積微...` / `Recurring kindness, st...`），新增精簡雙語副標 `charity_hero_active_caption` 並移除 `maxLines = 1` 省略號截斷。
- 修正「多元收入與類別管理」工作表（`IncomeManagementSheet.kt`）在窄螢幕下右側「單筆收入」篩選晶片被新增按鈕擠壓截斷的問題，改為 `FlowRow` 自然換行，並維持按鈕與晶片高度齊平及工作表零跳動。
- 修正 `ToolsSettingsScreen.kt` 銀行設定、通知管道與測試通知中過時寫死的 `09:00` 文案（三語系同步），改為符合可自訂每日提醒時間的敘述。
- 修正 `ToolsSettingsScreen.kt` 自訂夢想分類輸入框 placeholder 與上方標籤重複問題，新增雙語範例提示 `custom_category_input_placeholder`。

### Changed
- 應用程式版號調整為 `1.1.1`（維持 `versionCode = 17`，`app/build.gradle.kts`）。
- 移除懸浮圓夢小精靈（`DreamSpriteOverlay`）的實心圓底、硬裁切與 8dp 圓環陰影，改以無硬邊柔焦放射光暈搭配無界水波紋自然浮動於畫面上方，並同步柔化展開對話泡泡的邊框與陰影層級。
- 統一全 App 空狀態卡片視覺規格（`LedgerScreen`、`CharityScreen`、`DailyExpenseLedgerSection`、`MortgageScreen`、`DashboardScreen`、`FinancialCharts`）：統一 `24.dp` 內距、`60.dp` 圖示容器、`titleLarge` 置中標題與 `bodyMedium` 置中說明。
- 統一 `LedgerScreen` 頂部「AI 帳單」按鈕高度為 `ExpressiveButtonSize.SMALL`（40dp）以對齊左側 `ExpressiveConnectedButtonGroup`；統一 `ToolsSettingsScreen` 提醒設定內嵌套面板圓角／內距、`CharityScreen` 卡片內面板圓角及刪除鍵安全間距（`8.dp`）。
- 補齊 `ToolsSettingsScreen` 提醒時間點擊列與匯出動態公式開關列的 `.clip(...)` 水波紋邊界與無障礙角色；全面補齊含起始圖示 `ExpressiveButton` 的 `hasStartIcon = true` 以套用官方 M3 Expressive 起始內距 Token。
- 抽離 `ExpressiveScrollPickers.kt` 內層對話框內容為無 Window 包裝之 `ExpressiveTimeScrollPickerContent` 與 `ExpressiveDayOfMonthScrollPickerContent`（並依截圖檢視結果微調標題與預覽膠囊間距、將 `ExpressiveScrollWheel` 預設高度由 `120.dp` 調整為 `156.dp` 避免上下相鄰數字貼邊），支援免模擬器 `android preview render` 正確輸出中英雙語 PNG 預覽圖。
- 於 `AGENTS.md` 新增 **Android CLI Visual QA & Screenshot Guidelines**，確立 `android preview render`（含彈窗 `*Content` 拆分鐵律）與無頭模擬器 `android screen capture` 截圖驗收標準流程。

## [1.1.0] - 2026-12-24

### Added
- 新增共用 M3 Expressive `ScrollField`（Material 3 `1.6.0-alpha03`）滾輪選擇元件（`ExpressiveScrollPickers.kt`）：封裝 `ExpressiveScrollWheel`（`overshootSelectionAnimationSpec`、`flingBehavior` 與觸覺刻度回饋）、`ExpressiveTimeScrollPickerDialog`（24h 雙輪時間選擇＋即時預覽膠囊＋常用時段快選）、`ExpressiveDayOfMonthScrollPickerDialog`（每月 1–31 日滾輪＋快選）與 `ExpressiveDayOfMonthField`（含中英雙語 `@Preview` 與完整三語系字串）。
- 新增「每日提醒時間」自訂偏好設定與排程同步（`AppPreferences`、`PreferencesRepository`、`LedgerViewModel`、`ReminderScheduler.computeNextTriggerDelayMs`、`ExportImportCodec.toIcsCalendar`、`MainActivity`），工具箱提醒設定支援自訂 `HH:mm` 並同步套用至 WorkManager 排程與 `.ics` 匯出（含跨午夜 `DTEND` 計算）。
- 新增 `ExpressiveScrollPickersTest` 與擴充 `ReminderScheduleEngineTest` 驗證自訂提醒時間排程延遲、跨午夜 `.ics` 匯出與 M3 `ScrollField` 雙輪／單輪互動與鎖定行為。
- 產出可直接匯入 Firebase Console 的 `firebase-prompt-templates/remoteconfig.template.json` 與完整匯入／安全升版指南（`firebase-prompt-templates/README.md`），涵蓋 3 組 Parameter Groups 共 9 項雲端 AI 控制參數。
- 新增 Remote Config 動態小精靈每日點按額度（`ai_sprite_max_daily_whispers`，安全區間 `1..50`）與雙功能緊急保養開關（`ai_sprite_enabled`、`ai_statement_parser_enabled`），並於 `FirebaseDreamSpriteAdvisor`、`FirebaseStatementAiParser`、`DreamSpriteViewModel`、`StatementImportViewModel`、`MainActivity` 與設定頁即時生效，暫停時顯示親切雙語保養提示且保留已快取悄悄話與 What-If 試算沙盒。
- 升級 `FirebaseTemplateModelRunner` 為多階去重 404 自動降級鏈（`遠端主模板 → 遠端備援模板 → 內建 v1 主模板 → 內建 v1 備援模板`）：若 Remote Config 誤切至尚未發佈的新版模板 ID（404）或遇逾時／429／503，自動平滑降級不中斷服務；遇到 400／401／403／App Check 驗證錯誤則維持即時快速失敗。
- 擴充 `FirebaseServerPromptTemplateTest` 完整驗證主／備援模板路由、404 多階降級至 v1、403 快速失敗、緊急開關阻斷、`statementPages` 巢狀 `JSONObject` 序列化、4 份 `.prompt` 契約與 `remoteconfig.template.json` 一致性。

### Changed
- 確立 **1.1.0 乾淨基準版本**（`versionName = "1.1.0"`、`versionCode = 17`，`app/build.gradle.kts`）：Room 維持 Schema `v8` 並掛載 `fallbackToDestructiveMigration(dropAllTables = true)`，確保既裝 v8 裝置覆蓋升級時 100% 保留現有帳本資料。
- 全 App 「每月 1–31 日」欄位統一導入 `ExpressiveDayOfMonthField`（`BankSettingsDialog` 結帳日／繳款日、`MortgageFormDialog` 房貸繳款日、`CharityDonationFormDialog` 公益扣款日、`StatementReviewSection` 新銀行結帳日／繳款日），取代原本數字鍵盤輸入並省去越界格式驗證樣板。
- 升級 `androidx-activity-compose` 至 `1.13.1`、`androidx-compose-material3` 至 `1.6.0-alpha03`（`gradle/libs.versions.toml`）。
- 演進 Firebase Remote Config 設定（`AiModelConfig`、`FirebaseAiModelConfigProvider`、`remote_config_defaults.xml`、`ToolsSettingsScreen`、`values`／`values-zh-rTW`／`values-en`）：全面支援 4 組 Template ID、主／備援逾時秒數、小精靈每日額度與雙緊急開關，設定頁同步呈現每日額度摘要與雲端保養狀態徽章。
- `ExportImportCodec.parseJsonBackup` 嚴格收斂為 v6 基準 JSON 物件格式（`version == 6`），遇到過期舊版或純陣列備份將明確回傳錯誤。
- `GitHubReleaseUpdateChecker` 收斂為單一零配額靜態 `latest.json` 清單與 ETag 快取流程。

### Removed
- 移除 `gradle/libs.versions.toml` 與 `app/build.gradle.kts` 中 14 組未使用／已註解的套件與對應 `[versions]` 宣告：Navigation Compose、Coil、Retrofit、OkHttp／Logging Interceptor、Moshi／Codegen、Accompanist Permissions、Play Services Location 與 CameraX 4 套件（`camera-core`、`camera-camera2`、`camera-lifecycle`、`camera-view`）。
- 進一步移除 `app/build.gradle.kts` 中 5 組未使用或已由上層 `api` 傳遞涵蓋的依賴項目並同步清理 `gradle/libs.versions.toml`（`androidx-lifecycle-runtime-ktx`、`androidx-espresso-core`、`androidx-compose-material-icons-core`、`androidx-room-runtime`、`kotlinx-coroutines-core`），另移除 3 條未使用的測試 scope 宣告（`testImplementation(libs.androidx.junit)`、`androidTestImplementation(platform(libs.androidx.compose.bom))`、`androidTestImplementation(libs.androidx.compose.ui.test.junit4)`）。
- 移除 Room v1–v7 歷史資料庫遷移腳本（`MIGRATION_1_2`..`MIGRATION_7_8`，`LedgerDatabase`）。
- 移除舊版單筆月收入預算偏好（`monthlyIncomeBudget`、`MONTHLY_INCOME_BUDGET`、`LEGACY_INCOME_MIGRATED`、`runLegacyIncomeMigrationOnce`、`IncomeEngine.createLegacyMigratedSalary`、`setMonthlyIncomeBudget` 與未使用回呼），月收基準統一改由多元收入投資組合提供。
- 移除舊版 JSON 備份格式相容（v1–v5 與純陣列 `[...]`，`ExportImportCodec`）。
- 移除 GitHub 舊版 Release 轉址相容鏈（`fallbackViaLatestRedirect`、`peekLatestRedirect`、`headAsset`、`extractTagFromRedirectLocation`，`GitHubReleaseUpdateChecker`）。
- 移除三大分類列舉之歷史舊別名對照（`InstallmentCategory`、`DailyExpenseCategory`、`IncomeCategory` 的 `legacyAliases`）、純文字 AI 串流介面橋接（`DreamSpriteAdvisor.streamInsight`）、舊版小精靈方法別名（`DreamSpriteViewModel.requestNextWhisper`）以及文件內的舊版 Remote Config 保留提醒。

## [1.0.6.4] - 2026-12-24

### Added
- 新增 AI 辨識 PDF 信用卡帳單「本期分期扣款狀態」自動判定與手動切換（`StatementSettlementStatus`、`StatementReconciliationEngine`、`StatementImportViewModel`、`StatementReviewSection`、`StatementImportEngineTest`、`StatementImportUiTest`）：依帳單年月與銀行結帳／繳款日自動推算扣款日，判定本期未扣（含本期）或本期已扣（扣本期），支援核對頁一鍵切換重算所有分期剩餘期數，並於寫入時對齊 `lastAutoSettledCycle` 防止重複扣期。
- 產出 4 份可直接貼入 Firebase Console 建立的 Firebase AI Logic Server Prompt Templates（Dotprompt `.prompt` 格式）與完整上架操作手冊（`firebase-prompt-templates/`）：
  - `dream-sprite-structured-v1.prompt` / `dream-sprite-structured-fallback-v1.prompt`（含六種人設、聖經經文去重規則、安全護欄與完整 JSON Output Schema）。
  - `statement-parser-v1.prompt` / `statement-parser-fallback-v1.prompt`（支援 `{{#each statementPages}}` 與 `{{media type=mimeType data=imageBase64}}` 多模態頁圖辨識與嚴格 JSON 輸出）。
- 新增共用 `FirebaseAiTemplateModelRunner` 與 `executeTemplateWithFailover` 容錯層（`FirebaseTemplateModelRunner`），集中封裝 `@OptIn(PublicPreviewAPI::class)` `Firebase.ai.templateGenerativeModel()` 串流呼叫、暫時性錯誤／分段逾時自動切換備援，以及 404 雲端模板未建立快速提示（`AiTemplateNotFoundException`、`StatementImportErrorReason.AI_TEMPLATE_NOT_FOUND`）。
- 新增 `FirebaseServerPromptTemplateTest` 完整驗證主／備援模板路由、逾時與 503/429 容錯切換、404 快速失敗、`statementPages` 巢狀 `JSONObject` 序列化與 4 份 `.prompt` 契約完整性。

### Changed
- 應用程式版號調整為 `1.0.6.4`（維持 `versionCode = 16`，`app/build.gradle.kts`）。
- 調整日常小帳新增／編輯表單（`DailyExpenseModals`）欄位順序，與夢想清單一致將「品項名稱」置於最上方、「金額與快選金額」緊接其後，並為品項輸入補上 `ImeAction.Next` 方便鍵盤連貫跳欄。
- 全面將「圓夢小精靈（`FirebaseDreamSpriteAdvisor`）」與「AI 辨識 PDF 信用卡帳單（`FirebaseStatementAiParser`）」切換為 **Firebase AI Logic Server Prompt Templates**，客戶端僅傳送精簡結構化輸入變數與 JPEG Base64 頁圖，所有系統提示詞、模型名稱、思考參數與 JSON Schema 均移至 Firebase 雲端託管。
- 演進 Firebase Remote Config 設定（`AiModelConfig`、`FirebaseAiModelConfigProvider`、`remote_config_defaults.xml`、`ToolsSettingsScreen`、`values`／`values-zh-rTW`／`values-en`）：由直連模型名稱與 `ThinkingLevel` 改為動態路由 4 組 Template ID（`ai_sprite_primary_template_id`、`ai_sprite_fallback_template_id`、`ai_statement_primary_template_id`、`ai_statement_fallback_template_id`）與主／備援逾時秒數，並同步更新設定頁「雲端 AI 模板設定」顯示摘要。

### Fixed
- 修正夢想清單與日常小帳搜尋列（`ExpressiveSearchBar`）點擊後無法彈出軟鍵盤的問題：以保留官方 M3 `SearchBarDefaults.inputFieldShape` 與 `InputFieldHeight` 膠囊視覺的標準可編輯 `TextField(state)`（含 `ImeAction.Search`）取代原單獨收合態 `SearchBar(state)`，消除 `SearchBarState` 攔截與清除焦點造成的無鍵盤異常，並於 `DailyExpenseUiTest` 補上雙清單搜尋聚焦輸入與日常表單欄位順序回歸測試。

### Removed
- 移除舊版 GitHub 遠端 Prompt 熱更新機制（`GitHubSpritePromptSyncer`、`.github/workflows/publish-sprite-prompt.yml`、`prompts/dream_sprite_prompt.json`、`SpritePromptConfig`、APK `prompts` assets 打包、DataStore 偏好欄位與設定頁同步區塊），全面收斂為 Firebase Server Prompt Templates 單一架構（保留 `GitHubReleaseUpdateChecker` 系統 APK 更新檢查功能）。

## [1.0.6.3] - 2026-12-23

### Added
- 圓夢項目卡片（`LedgerScreen`、`values`／`values-zh-rTW`／`values-en`、`LedgerUiFixesTest`）於右側「還差 NT$xx」正下方新增「總額 NT$xx」（英文 `Total NT$xx`）顯示，採等寬數字排版方便快速對照待解鎖餘額與項目總額。

### Changed
- 應用程式版號調整為 `1.0.6.3`（維持 `versionCode = 16`，`app/build.gradle.kts`）。

### Fixed
- 修正 AI 辨識 PDF 帳單精靈（特別是從 Gmail 等外部 App 直接分享開啟後）在核對頁展開軟鍵盤編輯項目時，清單內容被擠壓到頂部且鍵盤上方出現大塊空白的問題（`StatementImportSheet`、`Material3VersionCompat`、`AndroidManifest.xml`、`StatementImportUiTest`）：
  - 移除 `Scaffold(contentWindowInsets = WindowInsets.safeDrawing)` 內容區多餘的 `.imePadding()` 並改用 `.consumeWindowInsets(innerPadding)`，消除 `safeDrawing` 與 `imePadding()` 疊加造成的雙倍鍵盤推擠。
  - 為全螢幕帳單精靈 `Dialog` 啟用 `decorFitsSystemWindows = false`、零背景遮罩並同步系統列圖示深淺色，同時於 `MainActivity` 明確宣告 `android:windowSoftInputMode="adjustResize"`，確保從桌面或 Gmail 分享進入時軟鍵盤與 Edge-to-Edge 行為完全一致。
- 修正圓夢小精靈頂部「風格」切換列誤顯複選樣式且點擊即自動送出 AI 分析的問題（`DreamSpriteInteractiveSections`、`DreamSpriteOverlay`、`DreamSpriteViewModel`、`InteractiveAiEnginesTest`）：移除未選取但今日已快取風格上的額外打勾圖示並補齊 `Role.RadioButton` 單選無障礙語意，使畫面嚴格維持單選；點選其他風格時改與下方剖析維度一致，僅更新待套用風格（`selectedVoiceStyle`）並將底部按鈕切換為「套用並分析」，待使用者明確點擊按鈕後才正式送出分析（若命中今日同風格＋同維度快取仍保留零 Token 秒切）。
- 修正圓夢小精靈「補齊這項條件，建議更精準」反問卡片在深色／動態配色下的背景對比度異常（`DreamSpriteInteractiveSections`）：移除 `tertiaryContainer.copy(alpha = 0.55f)` 半透明混色與過黑的 `surfaceContainerLowest` 選項膠囊，改與微決策卡一致採 `surfaceContainerHigh` 搭配 `tertiary` 點綴標題與邊框、`onSurface` 正文及 `secondaryContainer` 選項膠囊；同步移除 `HighlightedRecordLinkCard` 與微決策回饋卡容器透明度以確保動態深淺色皆符合高對比規範。
- 調整設定頁「圓夢小精靈雲端腦袋」模型摘要文案（`values`／`values-zh-rTW`／`values-en`、`ToolsSettingsGroupingAndCopyTest`），將「主力」與「貼心備援」直接分行顯示，避免在手機寬度下於標籤與模型名稱間尷尬折行。

## [1.0.6.2] - 2026-12-22

### Added
- 升級系統更新檢查（`GitHubReleaseUpdateChecker`）與圓夢小精靈遠端 Prompt 同步（`GitHubSpritePromptSyncer`）為「零 Token、無 GitHub API 次數上限」靜態清單架構（`.github/workflows/release-apk.yml`、`.github/workflows/publish-sprite-prompt.yml`、`GitHubReleaseUpdateCheckerTest`）：
  - **免 Token、徹底擺脫 60 次／小時限制**：發版工作流程 `release-apk.yml` 於打包 APK 時自動產生並隨 Release 上傳靜態 `latest.json`（含版號、更新說明、APK 下載連結與檔案大小），App 改由 `github.com/.../releases/latest/download/latest.json`（搭配 `ETag`／`304 Not Modified` 快取）讀取，完全不呼叫受限的 `api.github.com`，也無須在任何環境設定或打包 GitHub Token。
  - **向下相容既有舊版 Release 與 Repo 改名轉址**：同步將預設倉庫 `DEFAULT_GITHUB_REPO` 更新為 `BoJiunWang/Dream-Bar-Android`；若目前線上 Release 尚未附帶 `latest.json`（404），自動改以 `HEAD /releases/latest` 的 `3xx Location` 轉址鏈（最多 3 跳，相容 repo 改名 301 → 302）解析最新 Tag 與新 repo slug，再透過 `HEAD` 驗證對應 APK 與大小，同樣零 API 配額消耗；並強制驗證下載與頁面連結皆屬 HTTPS GitHub 官方網域。
  - **遠端 Prompt 同步同步去 API 化**：`publish-sprite-prompt.yml` 同步產出固定檔名 `dream-sprite-prompt-latest.json` 供 App 直接下載，若 404 則平滑降級讀取 `raw.githubusercontent.com`，全程無 API 查詢上限。
- 導入「AI 辨識 PDF 信用卡帳單」全流程功能（`StatementImportModels`、`StatementReconciliationEngine`、`AndroidPdfStatementReader`、`FirebaseStatementAiParser`、`StatementImportViewModel`、`StatementImportSheet`、`StatementReviewSection`）：
  - **雙入口無縫匯入**：帳本頁頂部新增「AI 讀帳單 PDF」入口（採系統 SAF `OpenDocument` 零儲存權限安全選檔），並於 `AndroidManifest.xml` 與 `MainActivity` 支援從 Gmail、LINE 或檔案總管以 Android Share Sheet（`ACTION_SEND`）或開啟方式（`ACTION_VIEW`）傳入安全 `content://` PDF 帳單（拒絕 `file://` URI）。
  - **原生加密 PDF 密碼解鎖與多頁預覽勾選**：運用 Android 15+ 原生 `PdfRenderer` + `LoadParams.Builder().setPassword(...)` 解鎖受密碼保護的信用卡帳單（密碼僅暫存當次記憶體、關閉精靈即清零並刪除暫存檔）；提供縮圖網格讓使用者自由複選要送交 AI 辨識的明細頁碼（單次上限 8 頁並支援一鍵全選／清除）。
  - **Firebase AI Logic 多模態結構化解析**：透過既有 Firebase AI Logic 搭配 `AiModelConfigProvider`（Firebase Remote Config 動態控制，出廠預設 `gemini-helium` + `ThinkingLevel.MEDIUM` 與 `gemini-3.5-flash-lite` 自動故障轉移）與 `Schema.obj(...)` 嚴格 JSON 結構化輸出，同時傳入高解析頁面圖與原生 `page.textContents` 文字線索，精準辨識發卡銀行、帳單年月、結帳日／繳款日、單筆刷卡與分期明細（含期數與總額），並自動過濾負數退款折抵列。
  - **本機智慧比對、重複防呆與新舊銀行整合**：內建台灣常見銀行模糊別名配對，若為既有銀行自動綁定、若為新銀行則預填偵測到的銀行名稱與結帳／繳款日並於確認匯入時一併建檔；自動比對帳本內既有圓夢分期與日常小帳紀錄，命中項目自動標記「帳本已有」並預設「略過」，同時支援逐筆切換「更新既有」或「仍要新增」；單筆刷卡預設歸入「日常小帳」並自動歸戶信用卡銀行，審核時亦可一鍵改轉「圓夢分期」並於批次寫入後即時同步雲端與桌面小工具。
  - 新增 `StatementImportEngineTest` 與 `StatementImportUiTest` 完整驗證 JSON 解析、台灣銀行模糊配對、重複比對引擎、密碼解鎖與頁碼多選狀態機、成功提示與型別化錯誤雙語字串格式化及 Compose 精靈介面。
  - 為 `StatementImportSheet` 與 `StatementReviewSection` 補齊中英雙語 `@Preview`，並強化 M3 Expressive 物理展開動畫、大螢幕底部列寬度對齊、`FlowRow` 徽章排版、`toggleable` 無障礙勾選狀態、達頁碼上限視覺提示、按鈕熱區間距與消費日期 inline 格式驗證。
- 導入 Firebase Remote Config 動態管理 AI 模型設定（`AiModelConfig`、`FirebaseAiModelConfigProvider`、`remote_config_defaults.xml`、`AiModelConfigTest`）：支援遠端調整主／備援 Gemini 模型名稱、`ThinkingLevel` 與逾時毫秒數並即時生效，且於缺乏 `google-services.json` 或測試環境優雅降級回出廠預設值。
- 設定頁「圓夢小精靈 AI 顧問」卡片新增 Firebase AI 雲端模型設定狀態區塊與「幫小精靈同步最新雲端設定」按鈕（`ToolsSettingsScreen`、`MainActivity`、`AiModelConfig`、`FirebaseAiModelConfigProvider`、`ToolsSettingsGroupingAndCopyTest`）：即時區分「已連上雲端最新配方／使用內建安心預設／本機安心守護模式」，顯示主力／貼心備援模型與思考等級摘要、最近雲端充電時間與靜候秒數，全面採用正向有趣雙語文案，並於 Debug 建置支援 `fetch(0)` 立即驗收；複用既有 `ExpressiveBadge`、`ExpressiveButton`、`LoadingIndicator` 並加上 `LiveRegionMode.Polite` 無障礙播報。

### Changed
- 應用程式版號調整為 `1.0.6.2`（維持 `versionCode = 16`，`app/build.gradle.kts`）。
- 優化 GitHub Actions CI／CD 建置效能（`.github/workflows/dependabot-ci.yml`、`.github/workflows/release-apk.yml`）：維持 PR 驗證與合併後簽章發布之主流雙流程架構，並以 `actions/cache@v6` 快取 Android SDK `platforms/android-37.2` 與授權檔（`licenses`），避免每次工作流程重複下載安裝 SDK。
- 將 `FirebaseDreamSpriteAdvisor` 預設主模型由 `gemini-4-hydrogen`（`ThinkingLevel.LOW`）升級為 `gemini-helium`（`ThinkingLevel.MEDIUM`），改經 `AiModelConfigProvider` 介面統一讀取設定，日後切換模型無須修改程式碼或重新發版。

### Fixed
- 修正桌面小工具在實機 4×2 高度（如 220–245dp）且同時開啟 KPI、圓夢進度與日常小帳時，圓夢進度卡遭裁切至僅剩單條進度條的問題（`DreamDashboardGlanceWidget`、`DreamDashboardWidgetTest`）：新增 `DreamWidgetSizeResolver.resolveSizeBucket` 將展開版高度門檻對齊 `EXPANDED_SIZE`（250dp）以防誤入 `ExpandedDashboardBody`；為 `DreamWidgetWideLayoutSpec` 加入 3 段高度感知垂直預算（標準／緊湊／超緊湊），並為 `DreamWidgetMilestoneLayoutSpec` 補上 250–284dp 緊湊密度與 `< 245dp` 防壓扁保護。
- 修正整合 AI PDF 帳單匯入功能時的數項問題：
  - 修正 `MainActivity` 入帳成功 Snackbar 字串格式化參數錯位與缺漏（對齊 `statement_commit_success_toast` 與 `statement_commit_success_with_bank_toast`）。
  - 移除 `StatementImportViewModel.dismissSession()` 對 UI 縮圖 Bitmap 的手動 `recycle()`，避免 Compose 退出動畫期間閃退。
  - 收斂 `AndroidManifest.xml`、`MainActivity` 與 `AndroidPdfStatementReader` 僅接受 `content://` PDF URI（移除 `ACTION_VIEW` 的 `file://` 與 `BROWSABLE`）。
  - 修正 `LedgerViewModel.commitStatementImport` 僅在資料庫寫入成功時才累計成功筆數與新銀行建立狀態。
  - 修正 `StatementReviewSection` 數值欄位退格清空最後一位數字時無法重新輸入的問題。
  - 將 PDF 讀取、解鎖與 AI 解析錯誤訊息全面改為型別化 `StatementImportErrorReason` 與三語系友善文案（零硬編碼 i18n），統一「扣款日」等既有術語並移除未使用／重複字串資源；同步消除 `AndroidPdfStatementReader.kt` 的 4 筆 `runCatching` 未用回傳值編譯警告。

## [1.0.6.1] - 2026-12-21

### Changed
- 應用程式版號調整為 `1.0.6.1`（維持 `versionCode = 16`，`app/build.gradle.kts`）。

### Fixed
- 修正桌面小工具 4×2 與 2×2 尺寸之「圓夢進度條」在開啟日常小帳或單獨顯示時缺少「總圓夢進度 XX%」標題文案，且 `WidgetZeroFlickerProgressBar`（`AndroidRemoteViews`）於水平 `Row` 內搭配 `defaultWeight()` 可能擠壓同列百分比文字的問題（`DreamDashboardGlanceWidget`、`DreamWidgetSpritePlayground`、`DreamDashboardWidgetTest`）：統一改為扁平 `Column`「標題列在上、滿寬進度條在下」結構（與 4×4 及設定頁預覽一致），新增純函式 `DreamWidgetWideLayoutSpec` 依內容密度動態分配高度並保留「下月自由預算」第 3 行顯示（無 KPI＋日常衝突時），同時更新 `DreamWidgetSpaceCalculator` 高度估算並補齊回歸測試。
- 修正桌面小工具在展開型尺寸（如 4×3 或緊湊 4×4）同時開啟 KPI、3 行圓夢進度卡與日常小帳時，底部圓夢小精靈舞台因剩餘高度不足被壓扁至僅剩單行台詞條、看不到角色且無法互動的問題（`DreamWidgetSpaceCalculator`、`DreamDashboardGlanceWidget`、`DreamWidgetConfigActivity`）：將實際小工具高度（`widgetHeightDp`）納入剩餘空間估算並設定完整精靈與跑道最小顯示門檻（2×2 64dp／4×2 74dp／4×4 84dp），空間不足時自動隱藏小精靈並由既有卡片優雅填滿；同步修正 `ExpandedDashboardBody` 在隱藏小精靈時日常小帳上方遺漏間距與小精靈上方雙重間距問題，並於 `DreamDashboardWidgetTest` 補上高度門檻與版面配置回歸測試。

## [1.0.6] - 2026-12-21

### Added
- 全面導入「一般日常記帳（日常小帳）」功能，並統一採用正向、輕快有趣的中英雙語鼓勵文案（`DailyExpenseModels`、`DailyExpenseEngine`、`DailyExpenseLedgerSection`、`DailyExpenseChartsCard`、`DailyExpenseModals`）：
  - **無縫整合於帳本頁**：於「帳本」分頁頂部新增 `ExpressiveConnectedButtonGroup`（「圓夢分期」↔「日常小帳」），保留 5 格底部導覽列；切換至日常小帳時 FAB 自動改為一鍵「記一筆」入口。
  - **多元付款方式與刷卡歸戶**：支援現金、信用卡、行動支付與轉帳／金融卡 4 種方式；僅信用卡且指定銀行者會自動歸戶該銀行當月帳單，非刷卡支出獨立統計不混入信用卡帳單。
  - **9 大預設生活分類＋自訂分類**：內建美食充電、移動漫遊、日常補給、質感好物、快樂時光、健康能量、小窩帳單、升級充電、生活彩蛋（並保留舊別名於 `legacyAliases` 向下相容），支援最多 20 個自訂分類完整 CRUD（表單內行內 `+ 自訂`、更名連帶更新歷史明細與範本、刪除安全改歸類至生活彩蛋）。
  - **月預算進度條與固定日常開銷自動帶入**：提供每月安心額度設定、健康（<80%）／提醒（80%–99%）／超支（≥100%）語意進度與剩餘日均自由零用金建議；支援每月固定日常開銷範本（如房租、串流訂閱）按「範本 ID + 年月」冪等自動帶入（自動處理 2/28、4/30 大小月收斂且絕不重複入帳）。
  - **共用視覺圖表與總覽自由併入開關**：將甜甜圈圖與近 6 個月趨勢長條圖（含安心額度基準虛線）統一收斂至 `FinancialCharts` 共用 `ExpressiveDonutChartContent` 與 `ExpressiveMonthlyBarChart`，並將月份切換列改用 `ExpressiveSurfacePanel`；總覽頁與日常小帳提供「併入總覽」開關（預設關閉），開啟後僅計入本月總支出、多元收入結餘與信用卡銀行帳單，完全不影響夢想分期與圓夢進度。
  - **離線優先同步、備份與 AI 小精靈整合**：完成 Room v7→v8 無損遷移（`daily_expenses`、`recurring_expenses`）、Firebase Firestore 雲端即時同步與零信任安全規則（`/users/{userId}/dailyExpenses/{expenseId}`、`/users/{userId}/recurringExpenses/{templateId}`）、JSON v6 完整備份還原（向下相容 v1–v5）、日常支出 UTF-8 BOM CSV 匯出，以及圓夢小精靈 AI 日常開銷上下文注入。
- 桌面小工具（`DreamDashboardGlanceWidget`、`DreamWidgetConfigActivity`、`DreamWidgetDataProvider`、`DreamWidgetModels`）同步整合日常小帳：新增「顯示本月日常小帳」獨立開關、小工具日常花費與預算進度條（含即時預覽支援），以及 4×2／4×4 頂部一鍵「+記一筆」Deep Link（`QUICK_ADD_DAILY_EXPENSE`／`OPEN_DAILY_EXPENSES`）直達快速記帳彈窗；新增 `DailyExpenseEngineTest` 與 `DailyExpenseUiTest` 完整驗證。

### Changed
- 應用程式版號調整為 `1.0.6`（`versionCode = 16`，`app/build.gradle.kts`）。
- 更新 `AGENTS.md` 開發規範：新增「共用 M3 Expressive 元件複用鐵律與新增元件前必先討論確認必要性」及「正向有趣的文案風格（Copywriting Tone）」兩項準則，並同步納入標準開發 SOP。
- 對齊日常小帳正向有趣中英文案與 `DailyExpenseCategory` 顯示名稱，補齊 `daily_tools_section_desc` 與 `daily_form_item_placeholder` 遺漏的 `%1$s` 格式佔位符，並將 3 處棄用的 `Icons.Filled.ReceiptLong` 統一為 `Icons.AutoMirrored.Filled.ReceiptLong`。
- 更新 `AGENTS.md` 版控與收尾流程規範：明訂嚴禁本機直接合併或直推 `main`，改為一律從獨立 `git worktree` 分支推上遠端建立 GitHub PR，待 `Android Build & Test` CI 檢查通過後再由 PR 合併回 `main` 並清理 worktree。
- 統一 App 中英文小精靈稱呼文案為「圓夢小精靈／Dream Sprite」（`values/strings.xml`、`values-zh-rTW/strings.xml`、`values-en/strings.xml`）：將 `sprite_fab_cd` 與 `sprite_thinking_hint` 由「城堡小精靈／Castle Sprite／castle Dream Sprite」調整為「圓夢小精靈／Dream Sprite」，並於 `ToolsSettingsGroupingAndCopyTest` 新增回歸驗證。
- 調整小工具設定頁（`DreamWidgetConfigActivity`）分組排版與主題設定文案（`values/strings.xml`、`values-zh-rTW/strings.xml`、`values-en/strings.xml`）：將「納入『築巢進度』統計」移入「選擇要顯示的儀表板項目」卡片內，為「顯示頂部快速操作鈕／跟隨 App 主題設定」卡片補上「外觀與操作設定」群組標題，並將主題描述更新為即時同步深淺模式與系統動態配色；同步更新 `WidgetConfigAndPreviewUiTest`。

### Fixed
- 修正總覽頁「日常小帳 · 生活節奏」摘要卡（`DashboardScreen`）在手機窄寬度下標題與副標題遭截斷擁擠的問題：將「+ 記一筆」與「打開小帳」由 `ExpressiveSectionHeader.trailing` 移至標題下方獨立等寬雙按鈕列（間距 8dp、圖示尺寸改用 `ExpressiveButtonSize.SMALL` 官方 token），並於 `DailyExpenseUiTest` 補上 360dp 窄螢幕空態與有資料態版面回歸測試。
- 修正桌面小工具設定頁（`DreamWidgetConfigActivity`）非同步讀取 DataStore 既有模板時，可能覆蓋使用者於載入期間已切換開關之競態（新增 `hasUserEditedConfig` 與 `applyUserConfig` 保護，消除 `DailyExpenseUiTest` 偶發失敗）。
- 修正桌面小工具開啟「跟隨 App 主題設定」後，於 App 內切換「動態配色」或「深淺模式（跟隨系統／淺色／深色）」未能即時同步變色之問題（`DreamDashboardGlanceWidget`、`PreferencesRepository`、`DreamDashboardWidgetReceiver`、`MainActivity`）：將 `preferencesFlow`、`defaultWidgetConfigFlow` 與依 `REFRESH_REVISION` 驅動的帳本資料改於 Glance `provideContent` 組合內以 `collectAsState`／`produceState` 響應式訂閱，避免 Active `AppWidgetSession`（約 45 秒）期間 `widget.update()` 未重跑 `provideGlance` 而持續沿用舊偏好快照；同步新增應用層級 `DreamDashboardWidgetUpdater.launchUpdateAll()` 並於 `MainActivity` 套用深淺模式後零延遲立即觸發刷新，避免 `UiModeManager` 重建 Activity 時取消原有 `delay(250L)` 刷新協程；於 `DreamDashboardWidgetTest` 補上動態配色與深淺模式色盤解析及響應式偏好流驗證。

## [1.0.5.5] - 2026-12-16

### Added
- 愛心公益常態捐款新增「自訂月份（`CharityDonationFrequency.CUSTOM_MONTHS`）」扣款週期：表單支援以 12 個月 M3 Expressive 多選群組自由勾選任意扣款月份（例如 1、8、12 月，並防呆至少保留 1 個月），同步完成排程演算、卡片摘要顯示、Room v6→v7 無損遷移（`customMonthsJson`）、Firestore 雲端同步與安全規則更新、JSON 備份還原、RFC 5545 `.ics` 行事曆（`RRULE:FREQ=YEARLY;BYMONTH=...`）與 AI 小精靈上下文整合。
- 愛心公益常態捐款支援「信用卡銀行扣款日自動跟隨」：選擇「信用卡扣款」並指定已設定繳款日的銀行時，表單扣款日將自動帶入並鎖定為該銀行信用卡的 `paymentDueDay`（顯示連動提示，切換為銀行轉帳或其他方式即恢復手動編輯）；銀行設定頁日後修改該銀行信用卡扣款日時亦會自動同步既有關聯捐款，且彙總引擎、同銀行繳款提醒、`.ics` 行事曆與桌面小工具全面以銀行信用卡扣款日為單一真相源；新增 `CharityFormBehaviorUiTest` 並擴充 `CharityDonationEngineTest` 驗證。
- 桌面小工具設定頁（`DreamWidgetConfigActivity`）與每張小工具獨立配置（`DreamWidgetDisplayConfig.followAppTheme`）新增「跟隨 App 主題設定」開關：開啟後小工具本體（`GlanceTheme`）、零閃爍進度條（`widget_progress_bar_themed.xml` + API 31+ `RemoteViews.setColorInt`）與圓夢小精靈舞台皆會即時同步套用 App 的深淺模式（跟隨系統／淺色／深色）與動態取色／純粹霜白主題，關閉則維持跟隨系統預設 Material You 動態色；同步於 `MainActivity` 監聽 `themeMode` 與 `dynamicColorEnabled` 變更即時刷新已擺放的桌面小工具，並於設定頁即時預覽卡所見即所得呈現切換效果。

### Changed
- 應用程式版號調整為 `1.0.5.5`（維持 `versionCode = 15`，`app/build.gradle.kts`）。
- 全專案統一為單一 Android SDK 37.2 建置路線並移除 `useSdk37` 條件分支與 `m3Legacy`／`m3Sdk37` 雙軌 sourceSet（`app/build.gradle.kts`、`gradle/libs.versions.toml`、`Material3VersionCompat.kt` 併回 `src/main`、`.github/workflows/dependabot-ci.yml`、`.github/workflows/release-apk.yml`）：統一採用 `compileSdk = 37.2`、`targetSdk = 37` 與最新正式版套件（`core-ktx 1.19.1`、`lifecycle 2.11.1`、`composeBom 2026.12.00`、`credentials 1.6.0`、`androidx.test:core/runner 1.7.0`）搭配 `material3 1.6.0-alpha02`，同時將 `minSdk` 維持為 `35`（Android 15）以兼顧 API 35 雲端預覽模擬器安裝相容性（`AGENTS.md`、`LocaleHelper.kt`）。
- 全面盤點並統一全站中英文正向圓夢文案與跨功能一致性（`values/strings.xml`、`values-zh-rTW/strings.xml`、`values-en/strings.xml`、`ExportImportCodec.kt`）：
  - 統一日期與稱呼口徑：將愛心銀行連動提示「號」改為「日」、空態「單次捐款」統一為「單筆捐款」、同銀行提醒清單改為「今日／明日／3 天後圓夢扣款」、小精靈學習標籤改為「偏好優先解鎖夢想」、英文 `Load` 統一為 `Burden`、`periods left` 統一為 `periods to go`。
  - 清除殘留生硬詞彙：將築巢進度「提前清償本金」與「應繳月付金／應繳金額」改為正向的「提前還本金額」與「實際扣款金額」，`.ics` 行事曆事件同步改為 `[圓夢進度]`／「本期夢想投入」／「圓夢推進日」，並更新 `widget_config_preview_title` 以符合跟隨 App 主題設定後的即時預覽行為；同步更新 `ToolsSettingsGroupingAndCopyTest` 鎖定版號與文案回歸。
- 多元收入相關中英文文案全面由「單筆獎金／本月獎金／今年獎金／不定期獎金」調整為中性的「單筆收入／本月單筆／今年單筆」（`values/strings.xml`、`values-zh-rTW/strings.xml`、`values-en/strings.xml`，同時保留「績效獎金」與「年終獎金」兩個專屬預設收入類別，且維持 Room／DataStore／Firestore 既有資料鍵值 100% 向下相容）。
- 收入紀錄表單（`IncomeRecordFormDialog`）之「單筆收入」入帳日期改採原生 Material 3 `DatePickerDialog` 點擊選取，並移除原有的「今天／昨天／本月初」快速日期選項與手動格式輸入。

### Fixed
- 修正自訂收入類別分頁、收入表單行內新增類別列，以及工具箱自訂類別／AI 說話風格列中右側按鈕未與輸入框水平置中對齊的問題（`IncomeManagementSheet`、`ToolsSettingsScreen`）：將欄位標籤與錯誤提示抽離至並排列外部，移除硬編碼 `padding(top = 6.dp)`，讓輸入框本體與右側按鈕嚴格共用同一條水平中軸線；同步於 `IncomeSheetLayoutStabilityTest` 補上文案、DatePickerDialog 與按鈕置中座標回歸測試。
- 修正小工具設定頁「即時預覽 4×2」畫面中「本月夢想投入」與「待解鎖金額」數字遭垂直裁切或水平截斷顯示不全的問題（`DreamWidgetConfigActivity`、`DreamWidgetLivePreviewCard`、`PreviewKpiTile`、`DreamDashboardGlanceWidget`）：調整 4×2 預覽高度與外框內距、避免 2×2／4×2 進度卡與 KPI 同時搶佔 50% 高度權重，並於 `PreviewKpiTile` 套用 `TextAutoSize.StepBased`（搭配 `softWrap = false`）與真實 Glance `WidgetKpiCard` 長金額自適應字級；新增 `WidgetConfigAndPreviewUiTest` 與擴充 `DreamDashboardWidgetTest` 驗證。

## [1.0.5.4] - 2026-12-15

### Changed
- 應用程式版號調整為 `1.0.5.4`（維持 `versionCode = 15`，`app/build.gradle.kts`）。

### Fixed
- 全面盤點並修正全專案輸入框因 placeholder 換行造成高度被撐高或與並排欄位不一致的問題（`ExpressiveTextField`、`ExpressiveSearchBar`、`MortgageRateChangeDialog`）：於共用 `ExpressiveTextField` 強制單行輸入框的 placeholder 不換行截斷（`maxLines = 1, softWrap = false, TextOverflow.Ellipsis`）、多行輸入框的 placeholder 亦以 `minLines` 為上限不撐高預設框體，同步於 `ExpressiveSearchBar` 加入單行截斷並精簡 `mortgage_rate_effective_period_hint` 為「例：37／e.g., 37」；擴充 `LedgerUiFixesTest` 以極長 CJK placeholder 驗證單行、多行與搜尋列皆維持 0dp 高度差。
- 修正「更新利率風向」允許重複新增相同期數與年利率段落的問題（`MortgageLoan.hasDuplicateRateSegment`、`MortgageRateChangeDialog`、`LedgerViewModel.upsertMortgageRateSegment`）：於 UI 與 ViewModel 雙層攔截與既有段落（含第 1 期起始利率）完全相同的「期數＋年利率」輸入並顯示雙語錯誤提示，同步於 `LedgerUiFixesTest` 加入等高與防重複回歸測試。
- 修正「多元收入與自訂類別管理（`IncomeManagementSheet`）」切換「收入紀錄／自訂類別」分頁或「全部／每月固定／單筆獎金」篩選時工作表高度劇烈跳動的問題，將工作表固定為一致比例高度（`fillMaxHeight(0.85f)`）並由兩分頁內容區各自以 `weight(1f)` 填滿捲動視口；同時將「新增收入紀錄」主按鈕調整為 `ExpressiveButtonSize.EXTRA_SMALL`（32dp）以與左側篩選晶片高度完全齊平，並同步鎖定 `IncomeRecordFormDialog` 表單捲動高度。
- 全面健檢並消除全專案彈窗、底部工作表、圓夢小精靈與圖表的畫面高度跳動：固定 `CharityDonationFormDialog`（切換常態／單筆）、`MortgageFormDialog`／`MortgagePrepaymentDialog`／`MortgageRateSegmentsDialog`／`MortgageReconcileDialog`、`InstallmentFormDialog`／`BankSettingsDialog`、`DreamSpriteOverlay` 教練內容視口（切換角色與維度）之捲動容器高度，並為 `DonutChartCard` 中心讀數區與 `TimelineChartCard` 里程碑明細卡預留穩定高度；新增 `IncomeSheetLayoutStabilityTest` 驗證 0dp 跳動與按鈕／晶片等高回歸。
- 修正桌面小工具點擊圓夢小精靈時「總圓夢進度」進度條仍會短暫閃爍的問題（`DreamDashboardGlanceWidget`、`bg_widget_progress_on_primary_container.xml`、`bg_widget_progress_on_surface.xml`、`widget_progress_bar_primary_container.xml`、`widget_progress_bar_surface.xml`、`colors.xml`）：將 2×2／4×2／4×4 進度條由 Glance `LinearProgressIndicator`（Android 原生 `ProgressBar`）全面改為靜態綁定 Material You 動態語意色 `<clip>` Drawable 的 `ImageView`（透過 `setImageLevel(0..10000)` 驅動），在 `partiallyUpdateAppWidget` 觸發桌面重套時進度相同即為零重繪 NO-OP，徹底根除閃爍。
- 修正桌面小工具「總圓夢進度」進度條下方文字（「下月多出 NT$… 自由預算」）在緊湊展開高度下被底部裁切的問題（`DreamDashboardGlanceWidget`、`DreamWidgetMilestoneLayoutSpec`）：高度低於 270dp 且同時顯示 KPI 與進度卡時，改由 KPI 維持自然高度並將剩餘高度優先交給 3 行進度卡，且僅於進度卡單獨顯示時才放大為 Hero 字級與大間距；同步擴充 `DreamDashboardWidgetTest` 鎖定零閃爍進度條與高度配置回歸驗證。

## [1.0.5.3] - 2026-12-15

### Added
- 新增「多元收入來源與自訂收入類別管理」（`IncomeModels`、`IncomeEngine`、`IncomeManagementSheet`）：支援記錄多筆「每月固定收入」（本業月薪、打工兼職、接案等，並提供單筆啟用／暫停開關）與「單筆不定期獎金」（附入帳日期快速選擇、自動彙總本月／今年累積獎金），並內建 6 種雙語預設收入類別與完整自訂收入類別 CRUD（含表單內即時 `+ 自訂類別`、更名自動連帶更新歷史紀錄、刪除安全改歸類「其他收入」不遺失金額）。
- 總覽頁（`DashboardScreen`）新增「多元收入與月負擔比摘要卡」、工具箱（`ToolsSettingsScreen`）新增「多元收入與自訂收入類別管理卡」，並升級圓夢小精靈面板（`DreamSpriteOverlay`）收入徽章直通完整收入管理表單；提供獨立開關讓使用者自由選擇是否將本月單筆獎金併入月負擔比（預設僅以固定月收計算）。
- 完成 Room v5→v6 無損資料庫遷移（`income_records`）、DataStore 自訂收入類別與負擔比開關儲存、舊版單一月收入預算一次性無痛自動轉移為固定本業薪資紀錄、JSON v5 完整備份還原（向下相容 v1–v4）、Firebase Firestore 雲端即時同步與零信任安全規則（`/users/{userId}/incomeRecords/{incomeId}`，通過模擬器 10/10 安全規則測試），並將多元收入與獎金明細整合進圓夢小精靈 AI 上下文與帳本指紋。
- 新增 `IncomeManagementEngineTest` 單元測試，驗證固定收入／暫停來源／本月與年度獎金彙總、負擔比開關、自訂類別驗證與更名／刪除連帶處理、舊月預算自動遷移、JSON v5／v4 備份還原與 AI 上下文指紋。
- 新增點擊繳款提醒通知自動開啟 App 內「同銀行繳款提醒清單 Dialog（`BankReminderChecklistDialog`）」：展示銀行標題、提醒時機與繳款日徽章、本次合計總金額卡片與可捲動子項目清單；點擊單筆分期可直達帳本並高亮定位、點擊愛心項目直達愛心公益頁，並提供「前往該銀行帳單」一鍵篩選按鈕；新增 `BankReminderGroupingTest` 驗證同銀行歸戶、Intent 序列化與雙語格式化。

### Changed
- 應用程式版號調整為 `1.0.5.3`（`versionCode = 15`，`app/build.gradle.kts`）。
- Material 3 Expressive 原生元件與配色全面健檢（`ToolsSettingsScreen`、`DreamSpriteOverlay`、`DreamSpriteWhatIfSandbox`、`DreamSpriteInteractiveSections`、`MainActivity`、`MortgageScreen`、`MortgageModals`、`MortgageDetailSheet`、`CharityModals`、`BankReminderChecklistDialog`、`DreamWidgetConfigActivity`、`ShareCardRenderer`）：
  - 將可點擊的靜態徽章與自訂按鈕升級為官方原生 `FilterChip`（`ExpressiveSelectChipRow`）、`ToggleButton`（`ExpressiveConnectedButtonGroup`）、`ExpressiveIconButton`（`IconButtonDefaults.shapes()`，修正原 32dp／36dp 過小觸控目標為 ≥48dp 原生尺寸）與原生可點擊 `Card`/`Surface`。
  - 調整小工具設定頁多組 `ExpressiveSwitchRow` 之間的分隔為間距留白，並讓 `ShareCardRenderer` 深色卡片語意色階對齊 `Color.kt` 官方 Token（`#66D99F`、`#F6B75D`）。
- 全面統一中英文正向圓夢文案（`values/strings.xml`、`values-zh-rTW/strings.xml`、`values-en/strings.xml`、`ShareCardRenderer.kt`）：將分散頁面殘留的負面／生硬用語（如「尚欠分期」、「mortgages」、「Toolbox」、「待繳銀行清單」、What-If「結清」與舊版「已繳清／快還完了／還款進度／每期應繳／剩餘未繳」分享卡文案）統一調整為與桌面小工具一致的「Dream Bar 夢想進度條」正向、活潑語氣。
- 重整工具箱設定頁面（`ToolsSettingsScreen`）分組與優先順序（`ToolboxCategory`：`帳務設定 → 提醒與行事曆 → 個人化 → AI 小精靈 → 帳號與資料 → 系統更新`）：將「版本與系統更新」拆出為獨立群組、「提醒與行事曆」獨立為群組二、外觀卡內依「主題 → 動態取色 → 語言 → 中英字體 → 動畫預覽」排序，並移除「AI 小精靈卡內重複的收入管理面板」及「提醒卡內重複的銀行設定按鈕」。
- 升級每日繳款提醒通知為「同銀行單條彙整通知」（`ReminderModels`、`ReminderScheduleEngine`、`ReminderNotificationContract`、`ReminderWorker`）：將同銀行同一提醒時機（前 3 天／前 1 天／當天）的所有到期分期與綁定同銀行的常態愛心扣款合併為 1 則通知，以「銀行名稱＋提醒時機」作為標題、透過 Android 原生 `InboxStyle` 將所有子項目與金額條列於內文（超過 5 筆自動顯示剩餘筆數提示與合計金額頁尾），並為每間銀行配置獨立通知 ID 與專屬 `Uri` 避免 `PendingIntent` 互相覆蓋；工具箱「發送測試通知」同步改發同銀行彙整預覽通知供即時點擊體驗清單 Dialog。

### Fixed
- 徹底消除點擊桌面小工具圓夢小精靈時其他卡片閃爍的問題（`DreamDashboardGlanceWidget`、`DreamDashboardWidgetReceiver`、`widget_sprite_walk_flipper.xml`）：改採 `SizeMode.Single`（搭配 `DreamWidgetSizeResolver` 與 `onAppWidgetOptionsChanged` 維持 2×2／4×2／4×4 自適應縮放）並將對話氣泡、底部共享虛線跑道、8 幀自主散步 `ViewFlipper` 與 3 區預綁定驚嚇層整合至單一穩定 `RemoteViews`，點擊驚嚇與 1.5 秒自動恢復全程透過 `AppWidgetManager.partiallyUpdateAppWidget()` 就地切換可見度與台詞（0 張 Bitmap、不觸發 Glance 重建）。
- 修正大尺寸（4×4）桌面小工具小精靈模糊與點擊驚嚇動畫尺寸／位置落差的問題（`DreamWidgetSpriteRenderer`、`widget_sprite_walk_flipper.xml`）：透過單尺寸輸出與重複影格 Bitmap 參考去重將 4×4 小精靈解析度由 84px 提升至 160px（2×2 112px、4×2 128px，像素量提升 3.6 倍），並讓散步與驚嚇層共用完全相同的底部貼齊（`layout_gravity="bottom"` + `adjustViewBounds="true"`）與 `weightSum="6.6"` 比例，不再懸浮半空或造成虛線跑道位移縮放。

## [1.0.5.2] - 2026-12-14

### Changed
- 全面統一桌面小工具、預覽與設定頁文案風格與主 App「夢想進度條」一致（`values/strings.xml`、`values-zh-rTW/strings.xml`、`values-en/strings.xml`）：將「總清償進度／本月應繳／剩餘欠款／預估繳清／近期銀行帳單／下月釋放金額／快速記一筆」全面改為「總圓夢進度／本月夢想投入／待解鎖金額／預計圓夢／各銀行進度一覽／下月自由預算／新增夢想」，並同步讓真實 Glance 小工具 `provideGlance` 承接愛心公益總覽併入開關。

### Fixed
- 修正桌面小工具連續點擊圓夢小精靈時狀態依序排隊延遲重播的問題（`DreamDashboardWidgetReceiver`）：將原本於 `PokeWidgetSpriteAction.onAction()` 內阻塞 Glance 佇列的 `delay()` 抽離為每張小工具獨立可取消的 `SpriteStartleRecoveryScheduler`，每次點擊毫秒級即時反應並重設恢復計時，不再堆積排隊。
- 移除桌面小工具點擊時出現的突兀矩形波紋色塊（新增 `bg_widget_no_ripple.xml`，於 `DreamDashboardGlanceWidget` 全區 `clickable(..., rippleOverride = R.drawable.bg_widget_no_ripple)` 及設定頁即時預覽 `indication = null` 套用無波紋透明互動層）。

## [1.0.5.1] - 2026-12-13

### Added
- 新增「愛心公益（`CharityScreen`）」第 5 個獨立主分頁，完整支援常態定額（每月／每季／每年、1–31 日月底自動收斂扣款日）與單筆慈善捐款管理，並提供暫停／重啟扣款區間（`pauseIntervals`）與不回溯覆蓋歷史累積的定額調額歷程（`amountHistory`），搭配累積行善總額主視覺卡、連續行善月數徽章與狀態篩選列。
- 總覽頁（`DashboardScreen`）新增「愛心公益獨立摘要卡」，並於總覽卡片與工具箱設定頁提供獨立開關（`includeDonationsInDashboard`，預設關閉），讓使用者自由決定是否將本月排程扣款的常態捐款併入「本月應繳」、「銀行帳單彙整」與「桌面小工具」，同時嚴格隔離於「剩餘總欠款」、「總清償進度」與「預估繳清月份」之外。
- 整合常態愛心捐款扣款提醒（`PaymentReminderWorker` 共用全域前 3 天／前 1 天／當天多選設定）、`.ics` 行事曆循環匯出（`RRULE` + `VALARM`）、JSON v4 完整備份還原、Room v4→v5 無損遷移與 Firebase Firestore 雲端同步及零信任安全規則（`/users/{userId}/charityDonations/{donationId}`）。
- 擴充圓夢小精靈 AI 財務分析上下文（`SpriteLedgerContextBuilder`、`DebtInsightTriggerEngine`）：將愛心公益累積與連續月數正向鼓勵納入對話，並以折算月均額客觀評估每月固定現金流與未來 5 天內扣款預警，絕不將捐款歸類為負債或衝動消費。
- 新增 `CharityDonationEngineTest` 單元測試並擴充 `firestore.test.js` 規則測試，完整驗證月／季／年排程、月底收斂、中途調額、暫停復捐、連續月數寬限期、總覽負債隔離、JSON v4 / `.ics` 匯出、AI 上下文與 Firestore 安全規則。
- 桌面小工具「圓夢小精靈互動舞台」（全尺寸 2×2／4×2／4×4 支援）：當使用者於設定中開啟圓夢小精靈且小工具版面有剩餘空間時，平時透過 Android 原生 `ViewFlipper`（`AndroidRemoteViews` + `widget_sprite_walk_flipper.xml`，零背景耗電）自動每 900ms 推進 8 幀，讓小精靈沿著 5 個星光跑道點持續來回散步並穿插揮手、星光魔法棒、城堡小旗巡邏與跳躍打氣；點擊舞台左／中／右時立即觸發「被點到的驚嚇感」（睜大白眼圈 `O_O`、驚訝小 `O` 嘴、城堡小冠彈起、雙翅張開、驚嘆號 `!` 與藍色小冷汗 `💧`），約 1.8 秒後自動平復恢復散步，全程留在桌面執行絕不開啟 App。
- 為 App 內懸浮圓夢小精靈（`DreamSpriteMascot`、`DreamSpriteOverlay`）與小工具預覽卡同步加入持續來回散步動畫與點擊「驚嚇彈跳＋微震動回饋」反應，點到小精靈時立刻展現可愛的嚇一跳表情與彈簧跳動再自然恢復散步微笑。

### Changed
- 桌面小工具精準區分點擊熱區（`DreamDashboardGlanceWidget`）：小精靈舞台以外的所有區域（標題、KPI 卡片、進度條、銀行清單）完整維持原本點擊即開啟 App 的機制（右上「↻」原地刷新、「＋」快速記帳），僅點擊小精靈舞台時留在桌面進行純互動而不開啟 App。
- 桌面小工具關閉圓夢小精靈（或版面已滿）時全面自動延展填滿空間（`DreamDashboardGlanceWidget`、`DreamWidgetConfigActivity`、`DreamWidgetSpaceCalculator`）：於 2×2／4×2／4×4 各尺寸動態配置權重與放大 4×4 銀行明細顯示上限，徹底消除底部留白；並於 `MainActivity` 監聽 `dreamSpriteEnabled` 變更即時同步所有已擺放的桌面小工具。
- 強化「純粹霜白（Pure Frost White）」深淺色主題之元件層級對比度並全面取代原 `#F3F2EC`／`#525E28` 橄欖綠配色（`Color.kt`、`ExpressiveSelectChip`、`ShareCardRenderer`、`ReminderWorker` 備援強調色 `#141D2B`）：以 `#EFF2F6` 霜白畫布托出 `#FFFFFF` 純雪白卡片並拉開 5 階表面容器與進度條底軌色差，將主／副／點綴容器調整為高辨識度冰霜藍銀與冰川青層級（淺色主色 `#141D2B`、深色主色 `#DCEBFF`；Hero 卡片、FAB、Tonal 按鈕、底部導覽選中膠囊與框線皆達 WCAG AA／AAA），讓 `ExpressiveSelectChip` 選中態改採高對比 `primary / onPrimary`，並調整 `DreamWidgetConfigActivity` 遵循 App 內主題偏好（不再強制鎖定系統動態色）。

## [1.0.5] - 2026-12-10

### Added
- 新增「夢想儀表板」Android 桌面小工具（Jetpack Glance 1.2）：支援 2×2／4×2／4×4 三段自適應縮放與 Material You 系統動態配色（深淺模式自動同步），提供本月應繳、剩餘總欠款、總清償進度條、預估繳清月份、下月釋放金額與近期銀行帳單摘要；點擊卡片直達夢想儀表板並內建「即時重新整理」與「快速記一筆」快捷鈕。
- 支援每張桌面小工具獨立自訂顯示項目（`DreamWidgetConfigActivity`，支援長按小工具原生 `reconfigurable|configuration_optional` 編輯與 2×2／4×2／4×4 即時預覽，含至少保留 1 項防呆與併入築巢房貸切換），並於工具箱外觀設定新增「自訂預設顯示項目」與「一鍵釘選至桌面」卡片；新增 `DreamDashboardWidgetTest` 完整驗證。

### Changed
- 完整支援系統動態主題色（Material You）於啟動畫面與通知圖示：將 `values/colors.xml` 與 `values-night/colors.xml` 的啟動畫面底色、圓形光暈、卡片與進度條全面對應至 Android 14+ 原生 `@android:color/system_*` 語意動態色（新增 `splash_icon_bar_accent` 確保第三段進度條於深淺動態色下皆維持高對比），並將 `NotificationHelper` 通知小圖示強調色改為同步讀取 `R.color.splash_icon_primary`，與既有的桌面 `<monochrome>` 主題圖示保持一致；新增 `ThemedIconAndSplashColorsTest` 驗證深淺模式動態色解析與主題圖示圖層。
- 統一桌面小工具標題、小工具選擇器預覽與系統通知小圖示（`ic_stat_ledger.xml`）為與 App 桌面圖示一致的品牌剪影（斜角分期卡片、磁條、三段遞升圓角進度條與右上角四角星芒），並將小工具設定頁操作按鈕調整為標準 `SMALL` 尺寸以符合整體視覺比例。

### Fixed
- 修正執行「重設 AI 學習歷程」時一併清空當日語錄快取池與使用次數（歸零為 `0/10`）的問題：移除 `LedgerViewModel.resetAiLearning` 與 `DreamSpriteViewModel.resetAiLearning` 的清池呼叫，改為僅清除本地與雲端的 AI 互動學習紀錄及偏好畫像，完整保留當日已使用次數與歷史分析。

## [1.0.4.7] - 2026-12-09

### Fixed
- 修正圓夢小精靈關閉後重新開啟（或作答資料缺口補齊卡片後）配額歸零回 `0/10` 且先前分析紀錄被清空的問題：移除 `DreamSpriteViewModel.onGapFillAnswered` 誤清空整份每日語錄池的呼叫，並以 `Mutex + NonCancellable` 保護語錄池讀寫與強化 `PreferencesRepository` 容錯解析；作答微決策或缺口補齊時僅精準移除對應互動按鈕區並鎖定重複點選，完整保留當日所有歷史分析與 `X/10` 進度。
- 清理 Kotlin 2.5 與 Material 3 1.6 編譯警告：改用 `Icons.AutoMirrored.Filled.HelpOutline`、於 `m3Sdk37` / `m3Legacy` 新增 `M3CompatSlider` 轉接 `rememberSliderState` + `Slider(state, onValueChange)`，並將 `PreferencesRepository` 與 `DreamSpriteViewModel` 中未使用回傳值的 `runCatching` 改為 `try/catch`。

## [1.0.4.6] - 2026-12-09

### Added
- 升級圓夢小精靈為「圓夢小精靈 2.0」雙向互動財務陪跑面板：新增本地確定性觸發偵測與精算引擎（`DebtInsightTriggerEngine`），零幻覺計算分期畢業倒數與現金流解放日、房貸本金里程碑、寬限期跳升懸崖預警與帳本指紋，並於離線／AI 失敗時自動降級提供本地互動精算卡片。
- 新增 5 大互動體驗模組（搭配平滑自動捲動焦點切換）：AI 建議卡片聯動（點擊直達並高亮對應分期／房貸卡片）、零打字上下文追問 Chips、原生 M3 Slider What-If 即時試算沙盒（房貸提前還本省息與綁約違約金淨效益、分期結清現金流預覽、模擬新增分期壓力測試）、由 Gemini 依當下帳本動態生成之二選一財務微決策問答（等寬單行 A／B 選項，完成當日自動記錄並從快取移除以免重複顯示），以及主動反問補齊資料缺口（房貸綁約期與 0% 分期確認並即時寫回 Room + Firestore）。
- 擴充 AI 教練人設為 6 種風格，新增「毒舌醒腦（`SHARP_REALIST`）」並支援於小精靈面板頂部一鍵快切，搭配同帳本指紋之當日人設快取實現零額外 Token 秒切。
- 新增詳細 AI 互動學習歷程（`AiInteractionLog` 與本地蒸餾 `UserFinancialCoachProfile`），支援 Room v3→v4 無損遷移、Firestore 雲端同步、`firebase-blueprint.json` Schema 定義與零信任安全規則，並於小精靈面板與工具箱設定頁提供「檢視與一鍵重設 AI 學習歷程」功能。
- 新增 `InteractiveAiEnginesTest` 並擴充 `firestore.test.js` 規則測試，完整驗證本地精算、白名單別名校驗、PII 脫敏、人設快取、微決策蒸餾、缺口回寫、重設學習流程及 Firestore 安全規則。
- 於 `LedgerUiFixesTest` 補齊分類統一與相容性單元／Robolectric UI 測試，驗證內建分類別名正規化、新增表單快選列連動與夢想清單卡片顯示現行分類名稱。
- 新增 `FirebaseStartupGuard` 與 `FirebaseStartupGuardTest`，於缺少 `google-services.json` 或 `FirebaseApp` 未就緒時提供統一啟動防呆檢查。

### Changed
- 將「銀行設定」操作從夢想清單頁（`LedgerScreen`）移除並集中整合至工具箱（`ToolsSettingsScreen`）的「銀行與帳單日設定」卡片（支援點擊銀行列直接開啟管理表單並提示尚未設定結帳日的清單銀行），同步更新未設定銀行提示文案。
- 將 `FirebaseDreamSpriteAdvisor` 與 `prompts/dream_sprite_prompt.json`（升級至 Schema v3 / `3.0.0`）改用 Firebase AI Logic **Structured Output（JSON Schema）**，結合單次會話短別名白名單（`I1`、`M1`）與上雲前備註 PII 脫敏，直接驅動 Compose 互動卡片且杜絕數學與 ID 幻覺。
- 擴充 `InstallmentItem`（`trueZeroAprConfirmed`、`handlingFeeAmount`）與 `MortgageLoan`（`lockInPeriodMonths`、`earlyPrepaymentPenaltyRate`、`lockInConfirmed`）選填欄位，向下相容既有本地與雲端資料。
- 調整工具箱「圓夢小精靈 AI 顧問」設定群組排序，將「GitHub Prompt 自動熱更新」移至該設定組最下方（位於「AI 陪跑學習歷程」區塊之後）。
- 將新增／編輯夢想表單（`InstallmentFormDialog`）、夢想清單卡片（`LedgerScreen`）與總覽甜甜圈圖（`DashboardScreen`）的內建分類顯示全面改為透過 `stringResource(preset.labelRes)` 解析，與「工具箱 → 自訂夢想分類」共用 `strings.xml` 單一真相源。
- 將 `LedgerViewModel.uiState.customCategories` 統一改以 `PreferencesRepository` 偏好清單為唯一來源，並於首次載入且尚未設定時一次性回填既有帳本自訂分類（`seedCustomCategoriesIfUnset`），確保設定頁新增或刪除自訂分類與新增表單即時連動且不覆寫已刪項目。
- 精簡 `InstallmentModals` 預設快速選擇銀行清單（`DEFAULT_TW_BANKS`），移除「國泰世華」、「聯邦銀行」與「星展銀行」（保留「玉山銀行」、「中國信託」、「台新銀行」、「台北富邦」、「永豐銀行」）。

### Fixed
- 修正缺少 `google-services.json` 或 `FirebaseApp` 尚未初始化時的編譯期與冷啟動閃退風險：調整 `DreamBarApplication`、`CrashReporter`、`AppCheckConfig`、`AuthManager`（改以 `resolveWebClientId` 動態解析 `default_web_client_id`，避免缺檔時編譯期找不到符號）、`FirestoreLedgerDataSource.createOrNull`、`HybridLedgerRepository`（`remote` 可選）與 `MainActivity`，在 Firebase 未就緒時安全降級為純本機 Room SQLite 訪客模式而不拋出 `IllegalStateException`。
- 修正夢想清單、新增夢想表單與設定頁內建分類名稱不同步的問題（例如清單顯示「3C電子」、設定顯示「3C 逸品」）：將 `InstallmentCategory` 7 種內建分類標籤全面對齊 `strings.xml`（繁中／英文），並保留舊版別名（如「3C電子」、「家電家具」、「Electronics」等）與空白無感比對，確保既有資料無痛相容且不會重複建立內建分類。

## [1.0.4.5] - 2026-12-08

### Changed
- 將圓夢小精靈 5 種語氣風格提示詞（`voiceStylePromptsZh` / `voiceStylePromptsEn`，`BIBLE_WISDOM` 開放整本聖經 66 卷自由選用、採繁中當代譯本 CCB／英文 NIV，並支援 `{{RECENT_BIBLE_REFS}}` 黑名單佔位符）全面整合至 `prompts/dream_sprite_prompt.json`（Schema v2 / `2.0.0`）；同時將 `prompts/` 打包為 APK 內建 assets 成為單一真相源，移除 `SpriteStyleGuard` 內重複硬編碼之語氣文案，並同步更新 `.github/workflows/publish-sprite-prompt.yml` 驗證規則（不保留舊版 v1 相容）。

### Fixed
- 修正築巢房貸撥款起始日尚未到達（例如設定在下個月或同月較晚日期）時，本月夢想投入、銀行帳單彙整、築巢本月添磚金及圓夢小精靈月繳負擔與近期扣款提醒仍提前計入首期金額的問題；改為達撥款起始日當天起才開始列入本月投入，並於築巢卡片顯示「尚未撥款」狀態徽章與首期預估月付提示。
- 修正圓夢小精靈「聖經智慧」語氣長期重複輸出少數經文的問題：改採全自動無寫死清單設計（`BibleWisdomCatalog` + `BibleVerseHistoryStore`），每次開放整本聖經 66 卷由 Gemini 自由挑選經文，並於回覆後自動擷取引用章節跨日寫入 DataStore 黑名單（滾動保留近期 10 則）避免重複。
- 修正 `DreamSpriteViewModel` 避重上下文原本只截每則前 60 字導致後半段經文與建議漏送給 AI 的問題，改由 `SpriteLedgerContextBuilder.buildPreviousSpeechSummary` 保留最近 5 則的頭尾重點摘要。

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
