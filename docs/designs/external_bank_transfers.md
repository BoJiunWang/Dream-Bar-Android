# 外部銀行轉帳（轉出給他人／他人轉入）

* **Author:** Bo Jiun Wang
* **Date:** 2026-12-30

## Overview

本構想目標是在 `DailyQuickEntrySheet` 支援兩種對外銀行轉帳情境：
1. **轉出給他人**：從使用者名下活存銀行帳戶轉出，計入本月支出統計與分類預算，並從該活存帳戶扣除本金與選填的跨行手續費。
2. **他人轉入給我**：從他人帳戶轉入使用者名下活存銀行帳戶，計入本月收入統計，並增加該活存帳戶餘額。
3. **內部帳戶互轉（含繳卡費）**：維持在既有 `AccountTransfer` 模型中，本金不重複計入支出或收入統計。

收款／匯款對象名稱、對方銀行與跨行手續費皆為選填。

## Analysis

經 7 路平行 Goldfish 審查（`egm-design`、`egm-codebase-details`、`egm-zoom-out`、`egm-comprehension`、`egm-implementation-readiness`、`egm-structural`、`egm-inventive-catalyst`）交叉核實專案原始碼後，收斂出以下關鍵發現：

### 1. 共識基礎與 Firestore 配額效益
- 維持三條互不重疊的資料落點：外部轉出 → `DailyExpense`（`BANK_TRANSFER`）、外部轉入 → `IncomeRecord`（`ONE_TIME_BONUS` + 顯式 `accountId`）、內部自有互轉 → `AccountTransfer`。
- 重用既有集合代表 **0 個新 Firestore collection、0 個新 listener、0 個複合索引**，每筆文件 payload 僅增加 <200 bytes。

### 2. 既有程式碼盤點出的兩處必修地雷
- **地雷 A — 單筆收入／外部轉入在記帳頁完全隱形，且編輯會遺失 `accountId`**：
  - `DailyLedgerEntry`（`DailyExpenseModels.kt`）僅有 `ExpenseEntry` 與 `TransferEntry`，缺少 `IncomeEntry`。
  - `DailyQuickEntrySheet` 沒有 `editingIncome` 與 `onDeleteIncome`；`DailyExpenseCalendarView` 雖會畫綠點，但點開當日明細卻顯示空白。
  - `IncomeRecordFormDialog`（`IncomeManagementSheet.kt:1147-1159`）重建 `IncomeRecord` 時未保留 `initialRecord?.accountId`，從收入管理表單編輯任何一筆紀錄都會把帳戶綁定洗成 `""`，導致銀行餘額失真。
- **地雷 B — `DailyExpense.bankName` 在非信用卡時被 4 層持久層靜默清空**：
  - `LedgerEntities.kt`、`FirestoreModels.kt`、`DailyExpenseEngine.kt`、`ExportImportCodec.kt` 目前皆寫死 `if (paymentMethod == CREDIT_CARD) bankName else ""`，即使 UI 允許為 `BANK_TRANSFER` / `MOBILE_PAY` 選銀行，存檔與同步時仍會被清空。
  - `DailyExpense.bankName` 必須嚴格保留給**使用者己方付款銀行**（用於 `formatPaymentSourceLabel` 與銀行帳單歸戶），絕不可用來存對方銀行。

### 3. 三大核心矛盾與待決策異議

1. **異議 1 — 結構化獨立欄位（Room v14 + `firestore.rules`）vs. 零遷移複用 `notes`（YAGNI）**：
   - `egm-zoom-out` 指出：目前專案的 Room `LedgerDatabase`（`version = 13`）啟用了 `fallbackToDestructiveMigration(dropAllTables = true)`，而 `firestore.rules` 強制嚴格的 `hasOnly` 白名單；為了選填且未做獨立聚合的對方資訊而啟動跨層 schema 升級，會帶來兩階段部署與舊版裝置同步覆寫風險。若以既有 `title`/`notes` 承載對象與銀行文字、並搭配計算機或 `+$15` 快捷晶片，可零遷移達成約 85% 效益。
   - 其餘 6 路則指出：結構化欄位（`daily_expenses` 新增 `transferFee`、`counterpartyName`、`counterpartyBank`；`income_records` 新增 `counterpartyName`、`counterpartyBank`）能保持單筆操作原子性、避免自由文字髒資料、支援精準搜尋並杜絕 2 筆拆帳產生的孤兒紀錄。前提是必須嚴守：
     - **兩階段部署**：先部署 additive `firestore.rules`（新欄位僅放 `hasOnly` 與選填檢查，絕不放 `hasAll`）並通過 `firestore.test.js`，再發布新版 App。
     - **清空語意**：`toFirestoreUpdateMap` 須顯式寫入 `""` / `0L`（不可被 `.filterValues { it != null }` 濾掉），否則使用者清空對方資訊後雲端舊值不會被刪除。
     - **遷移測試**：補齊 `MIGRATION_13_14` 與 `onValidateSchema` 單元測試，避免本地資料庫被破壞性重建。
     - **備份相容**：維持 `ExportImportCodec` `BACKUP_SCHEMA_VERSION = 6`，以 additive 選填 JSON 鍵擴充。

2. **異議 2 — 跨行手續費統計口徑與負數折抵互斥**：
   - 目前 `AccountTransfer.fee` **不計入** `monthTotal` 與分類預算，僅扣減來源帳戶餘額與 `monthNetBalance`。外部轉出手續費必須在實作前鎖定單一口徑，嚴防 `DailyExpenseEngine` 與 `AccountBalanceEngine` 重複扣款或對不上帳：
     - **口徑 A（本金與手續費分離，對齊 `AccountTransfer.fee`）**：`DailyExpense.amount` 存純本金、分類預算只計本金；`transferFee` 統一滾入 `monthTransferFeeTotal`、`monthNetBalance` 與 `AccountBalanceEngine.feeAll`。
     - **口徑 B（手續費併入支出與所選分類預算）**：所有統計端（`DailyExpenseEngine`、`FinancialSummaryCalculator`、日曆、統計頁、桌面小工具、CSV）一律以 `effectiveOutflow = amount + transferFee` 計算，且不得重複計入 `monthTransferFeeTotal`。
   - 必守不變量：`amount < 0`（負數折抵）或 `paymentMethod != BANK_TRANSFER` 時強制 `transferFee == 0L`；外部轉入以實收淨額記錄，不設轉入手續費欄位。

3. **異議 3 — 快速記帳入口心智模型（TRIZ 中介路由 vs. 嚴格三模式分流）**：
   - 頂部 `ExpressiveConnectedButtonGroup` 在 360dp 窄螢幕下已容納 3 分頁（`支出 / 收入 / 轉帳`），不宜再加第 4 分頁。
   - **方案 A（Transfer Intent Router，控制反轉＋中介層）**：頂部維持 3 分頁，在「轉帳」頁內提供三態子方向（`帳戶互轉（不計收支）` / `轉出給他人（計支出）` / `他人轉入（計收入）`）由路由寫入對應實體；同時在「支出／收入」選活存銀行時動態展開同一共用 `ExternalTransferDetailsSection` 以支援編輯回顯。編輯既有紀錄時鎖定不可跨實體類型切換。
   - **方案 B（嚴格三模式 + 引導跳轉）**：將「轉帳」明確更名／加註為「帳戶互轉（不計收支）」，並附上「轉給他人 → 記支出」「他人轉入 → 記收入」一鍵預選活存銀行跳轉晶片；對方與手續費欄位僅在「支出／收入」選活存銀行時動態展開。

### 4. 安全、隱私、UX 與維運護欄
- **PII 隱私**：`counterpartyName`、`counterpartyBank` 屬第三人個資，**嚴禁**傳入 `SpriteLedgerContextBuilder`（Firebase AI Logic / Gemini）或 Crashlytics log；CSV 匯出須消毒公式前綴（`=`, `+`, `-`, `@`）。
- **方向性雙語文案**：避免生硬的「對象／Counterparty」；轉出顯示「收款對象／收款銀行（Recipient / Recipient Bank）」，轉入顯示「匯款對象／匯款銀行（Sender / Sender Bank）」。
- **帳戶型態防呆**：外部轉帳禁止綁定 `CREDIT_CARD` 與 `CASH`；切換帳戶型態時自動清空 `transferFee`。若無啟用中活存帳戶，顯示引導建立活存帳戶的提示。
- **3 秒輸入節奏**：非銀行轉帳路徑維持零干擾；可從歷史紀錄推導近期常用對象晶片，並複用 `$0 / $15 / $30` 手續費快捷晶片。
- **可觀測性**：於 `HybridLedgerRepository` 寫入失敗與 `MIGRATION_13_14` 補上無 PII 的 `CrashReporter` breadcrumb，並撰寫跨引擎餘額守恆單元測試。

## Goals vs. Non-Goals

* **In-Scope Goals:**
  - 支援從自有活存銀行「轉出給他人」（計入支出統計與分類預算）與「他人轉入」（計入收入統計），扣減／增加對應活存餘額。
  - 對方名稱、對方銀行與轉出跨行手續費皆為選填。
  - 維持內部自有帳戶互轉（含繳卡費）在 `AccountTransfer` 且不計入收支。
  - 修復 `DailyLedgerEntry` 缺少 `IncomeEntry`、`IncomeRecordFormDialog` 遺失 `accountId` 與非信用卡 `bankName` 被持久層靜默清空的既有缺陷。
* **Out-of-Scope Non-Goals:**
  - 不改造 `AccountTransfer` 為可空 `fromAccountId`/`toAccountId` 或混合型別。
  - 不新增第 13 個 Firestore collection。
  - 不將單筆外部轉出拆成兩筆獨立 `DailyExpense` 文件。
  - 不支援外部轉入內扣手續費、外幣／SWIFT 匯款或跨裝置對方通訊錄同步。
  - 不將對方姓名或對方銀行送入 AI 小精靈雲端 Prompt。

## Alternatives Weighed

- **擴充 `AccountTransfer`（允許單邊帳戶為空 + 外部旗標）**：已排除。違反現有 `firestore.rules` 的 `fromAccountId != toAccountId` 與非空限制，且會讓損益計算分散於兩個資料表並破壞舊版裝置相容性。
- **將外部轉出拆成「本金 + 手續費」兩筆獨立 `DailyExpense`**：已排除。`HybridLedgerRepository` 目前未用 Firestore batch/transaction 寫入多筆關聯文件，編輯與左滑刪除／復原時極易產生孤兒手續費紀錄。
- **直接複用 `DailyExpense.bankName` 存對方銀行**：已排除。`bankName` 已被 `AccountBalanceEngine.formatPaymentSourceLabel` 與銀行帳單歸戶用於代表己方銀行，混用會破壞來源顯示與對帳。
- **零遷移 `notes` 方案**：已排除（由作者拍板採用結構化 Room v14 + additive Firestore 欄位）。單靠自由文字無法保證單筆原子手續費計算與結構化搜尋，亦難與備註清楚隔離。

## Key Decisions & Staging for Next Steps

以下 4 項關鍵決策已定案，供 `/egm-draft` 正式設計文件直接承接：
1. **儲存策略**：採用結構化欄位（Room `v13→v14` + `MIGRATION_13_14` 驗證測試 + 兩階段先部署 additive `firestore.rules` + 維持 JSON v6 additive 選填鍵），並同步修復 3 項既有缺陷（`DailyLedgerEntry.IncomeEntry` 缺口、`IncomeRecordFormDialog` 遺失 `accountId`、非信用卡 `DailyExpense.bankName` 靜默清空）。
2. **跨行手續費統計口徑**：採**口徑 A**（`DailyExpense.amount` 存純本金入分類預算與消費統計；`transferFee` 統一滾入 `monthTransferFeeTotal`、`monthNetBalance` 與 `AccountBalanceEngine.feeAll`，對齊 `AccountTransfer.fee`；`amount < 0` 或非 `BANK_TRANSFER` 強制 `transferFee == 0L`；轉入不設手續費）。
3. **快速記帳入口**：採**方案 A（Transfer Intent Router）**——頂部維持 3 分頁，`轉帳` 頁提供三態子方向（`帳戶互轉（不計收支）` / `轉出給他人（計支出）` / `他人轉入（計收入）`），同時於 `支出／收入` 選活存或行動支付帳戶時動態展開共用 `ExternalTransferDetailsSection`；編輯時鎖定不可跨實體切換。
4. **帳戶資格、收入標籤與隱私**：外部轉帳開放 `BANK` 與 `E_WALLET`、嚴禁 `CREDIT_CARD` 與 `CASH`；外部轉入沿用 `IncomeKind.ONE_TIME_BONUS` 並於報表顯示中性「單筆收入／轉入」標籤；嚴禁將對方姓名／對方銀行送入 `SpriteLedgerContextBuilder` 或 Crashlytics log，CSV 匯出須防公式注入。
