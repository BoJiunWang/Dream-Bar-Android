# 圓夢小精靈（Dream Sprite）區間／銀行範圍分析與多輪追問設計文件

*   **Author:** Bo Jiun Wang
*   **Status:** Proposed
*   **Date:** 2027-01-02

--------------------------------------------------------------------------------

## Overview

圓夢小精靈（Dream Sprite）是 Dream Bar（夢想進度條）App 內的個人帳務陪跑助手。本次重構將原本「僅分析當月全帳、單輪結構化卡片」的模式，改為可指定月份區間與單一銀行（預設維持當月全帳）並支援自由打字多輪追問的帳務分析工作區。

設計同時修復既有的跨帳號資料外洩、切語系繞過配額、銀行別名分裂與 `WhatIfScenario` 繞過每日額度等問題，並對齊 [DESIGN_AND_UX_GUIDELINES.md](../DESIGN_AND_UX_GUIDELINES.md) 第 5.2 節的 M3 Expressive 與「金白水清」設計規範。

## The Problem

現行圓夢小精靈在實際對帳與檢視帳務時存在以下五項問題與缺陷：

1. **分析目標失焦**：現行流程僅將當月全帳快照送入雲端模板，由模型自行挑選觸發點發言。使用者想檢視過去數月趨勢或單一銀行的所有帳務時，回應容易集中在當月其他不相關項目，無法鎖定當下關心的月份與銀行。
2. **無法延續討論**：現行設計採單輪卡片，使用者閱讀後若想釐清某筆大額消費或某間銀行的分期與刷卡組成，只能重新生成，無法針對既有分析追問。
3. **跨月與銀行資料缺口**：[MainActivity.kt](../../app/src/main/java/io/github/bojiunwang/dreambar/MainActivity.kt#L772-L799) 組裝的 `SpriteLedgerSnapshot` 僅含當月預彙總且先濾除了已清償的夢想計畫分期；既有 [SpriteLedgerContextBuilder.kt](../../app/src/main/java/io/github/bojiunwang/dreambar/domain/engine/SpriteLedgerContextBuilder.kt#L675-L686) 以 `.trim().lowercase()` 分組銀行，未走既有正規化別名引擎（導致「玉山」與「玉山銀行」分裂），亦未納入連結銀行的轉帳／行動支付日常小帳與愛心公益扣款。
4. **既有配額與隱私隔離缺陷**：現行當日語錄池存於全域 `appPreferencesDataStore`（`SPRITE_DAILY_POOL_JSON`），缺少 `ownerScope` 隔離導致切換帳號會看到前一位使用者的當日帳務分析；讀取池時綁定 `languageTag`，切換繁中／英文會清空紀錄並重設每日額度；`WhatIfScenario` 呼叫 AI 時亦未納入每日額度檢查；每次寫入會重寫整個偏好檔並觸發全域偏好流重組。
5. **懸浮泡泡版面無法承載篩選與鍵盤輸入**：[DreamSpriteOverlay.kt](../../app/src/main/java/io/github/bojiunwang/dreambar/ui/components/DreamSpriteOverlay.kt#L566-L572) 將內容區固定為 `height(320.dp)`（第 569 行），同時常駐 6 語氣、4 維度與微決策元件；加入起迄月份、銀行篩選與文字輸入框後，在基準機 `412dp` 與窄螢幕 `360dp` 開啟鍵盤時會壓縮對話可視區，且輕觸遮罩收合易遺失輸入草稿。

## Goals

*   **預設零操作維持當月全帳分析**：首次開啟小精靈無須任何篩選設定，即以「當月＋全帳（含所有銀行、現金與未綁定項目）」為預設分析範圍，保留完整雙負擔比（含獎金／不含獎金之每月固定支出佔收入比例，定義同 `FinancialSummaryCalculator`）、安心額度日均建議與本地 What-If 試算入口。
*   **鎖定月份區間與單一銀行項目**：使用者可自訂過去至當月之 `YYYY-MM` 起迄月份（1–12 個月，附常用快捷區間）並單選任一正規化銀行或切回全帳；選定銀行時納入該行全部帳務項目（夢想計畫分期、刷卡日常小帳、連結帳戶轉帳／行動支付日常小帳、築巢房貸、愛心公益扣款），信用卡日常支出依 `expenseDate` 歸屬，排除 `AccountTransfer` 與 `CREDIT_CARD_BILL` 以避免重複計算。
*   **本機確定性預計算降低模型彙總誤差**：區間加總、月均、月對月變化與銀行佔比皆由本機純 Kotlin 引擎預先計算，單次摘要控制在固定字數預算內（`<= 6,500 chars`），多輪歷史採滑動視窗（最近 6 輪，每輪為 1 組一問一答，共 12 則 `Content`；另永久保留 Turn 0 錨點），使每輪輸入大小維持有界。
*   **自由打字多輪追問與共享每日額度**：使用者可針對每則討論串的鎖定範圍自由打字追問多輪；首輪範圍分析、自由追問與 What-If「請小精靈解讀」（改以一般追問送出）統一計入 `(ownerScope, dateKey)` 每日額度（Remote Config 控制，預設 10 次），本地快取命中、空範圍攔截、本地滑桿試算與網路失敗不扣次數。
*   **當日保留回看、帳號隔離與缺陷修復**：當日所有討論串與訊息以 Room `MIGRATION_14_15` 單表 `sprite_daily_sessions` 僅存本機供同日切換回看、跨午夜自動重置；修復已知的切語系繞過額度、多帳號資料外洩、`WhatIfScenario` 繞過額度與銀行別名分裂缺陷。
*   **符合 M3 Expressive 與新規範的鍵盤友善互動**：展開面板改用 `ExpressiveAdaptiveFormSheet`（`412dp` 主基準、`360dp` 安全底線、平板 `maxWidth = 560dp`、`imePadding()` + `navigationBarsPadding()` + `isDirty` 草稿保護）、遵守 MCU「金白水清」色票與 `reducedMotion`、複用 `Expressive*` 共用元件（新增跨模組共用的 `ExpressiveYearMonthScrollPickerDialog`），並於 UI 與新版 Prompt 對齊 [DESIGN_AND_UX_GUIDELINES.md](../DESIGN_AND_UX_GUIDELINES.md) 第 5.2 節雙語詞彙表。

## Non-Goals

*   **不維持舊版 APK 向下相容**：不為舊版 APK（≤ 1.1.7.3）保留 `dream-sprite-structured-v1` 雙軌 Schema 或舊版 Remote Config 降級鏈，並以全新 Remote Config 鍵切斷舊快取汙染。
*   **不支援多銀行複選與未來月份預估**：不提供同時勾選多間銀行（`Set<String>`），亦不開放選取未來月份（避免未來月缺少日常小帳實支造成支出趨勢失真）。
*   **不跨日保存或上雲同步對話**：當日對話紀錄僅存於本機 Room 並於跨午夜清空，不同步至 Firestore、不納入 JSON 備份匯出／匯入，亦不將自由輸入原文寫入 `CoachLearningStore`。
*   **不提供通用聊天或帳本寫入能力**：不回答非本 App 帳務問題、不提供個股／投資明牌或稅務／法律建議；不透過對話直接新增、編輯或刪除帳本資料。
*   **不新增以日為單位的起訖日選擇器或歷史分期實繳流水表**：區間粒度鎖定 `YYYY-MM`；既有夢想計畫分期歷史沿用排程與單月覆寫推估，並於摘要口徑明確標註。

## Open Questions

目前無未決技術問題。`firebase-ai-18.3.0.aar`（`firebase-bom:35.3.0`）已透過 `javap` 確認提供多輪 API 簽章（`@OptIn(PublicPreviewAPI::class)`）：
*   `TemplateGenerativeModel.startChat(templateId: String, inputs: Map<String, Any>, history: List<Content>): TemplateChat`
*   `TemplateChat.sendMessageStream(prompt: String): Flow<GenerateContentResponse>`
*   `Content(role: String, parts: List<Part>)` 與 `TextPart(text: String)`

## Critical User Journeys (CUJs)

### CUJ 1：預設當月全帳分析與自由打字多輪追問

*   **Given**：使用者已登入帳號（或訪客模式），帳本內有當月夢想計畫分期、日常小帳（含現金與刷卡）、築巢房貸與多元收入；當日已使用額度為 `0/10`，網路與 Firebase App Check 正常。
*   **When**：
    1. 使用者點擊懸浮圓夢小精靈展開 `ExpressiveAdaptiveFormSheet`，確認範圍膠囊預設顯示 `本月 · 全帳 ▾`，直接點擊「開始分析」。
    2. 閱讀首輪結構化分析卡片（含標題、分析本文、跳轉膠囊與建議追問 Chip）後，使用者在底部 `ExpressiveTextField` 輸入「幫我拆解這月美食充電為什麼比較高？」並送出，接著再點一顆建議追問 Chip 進行第 2 輪追問。
*   **Then**：
    1. 首輪分析完成後顯示包含所有銀行、現金與未綁定項目的當月全帳洞察；因 Tier 3 已含精簡分類彙總（Per-Category Breakdown），第 1 次追問可直接依據預計算分類總額、筆數與前 1–2 大項目回答。頂部獨立額度徽章更新為 `今日對話 1/10`，討論串固定標示不可變範圍聲明條。
    2. 兩次追問依序附加於同一討論串時間軸（使用者右對齊 `primaryContainer`、小精靈左對齊 `surfaceContainerLow`），鍵盤彈起時對話與輸入框皆不被遮擋；額度徽章更新為 `今日對話 3/10`。
    3. 每次 AI 呼叫寫入一筆單行非 PII 的 `CrashReporter.log` breadcrumb，並將完整討論串原子寫入本機 Room `sprite_daily_sessions`（對應當前 `ownerScope` 與當日 `dateKey`）。

### CUJ 2：自訂跨月區間與單一銀行全部項目分析

*   **Given**：使用者帳本涵蓋過去 6 個月資料，其中「玉山」與「玉山銀行」同時存在於夢想計畫分期、日常信用卡刷卡（含已結清與一筆負數退刷）、連結玉山活存的銀行轉帳支出、築巢房貸與愛心公益扣款，且同期間有一筆「玉山活存 → 玉山信用卡」的繳卡費內部轉帳（`AccountTransfer`）與多筆現金消費。
*   **When**：使用者點擊範圍膠囊切換至同一個 Sheet 內的 `DreamSpriteScopePickerPanel`，透過 `ExpressiveYearMonthScrollPickerDialog` 設定起迄月份為近 3 個月（跨度 `1..12` 個月、皆 `<=` 當月），單選「玉山銀行」，點擊「套用並開啟新分析」（單步驟）。
*   **Then**：
    1. 面板切換回對話視圖並立即開啟一則**全新討論串**（不覆蓋先前當月全帳串），頂端顯示玉山銀行 3 個月鎖定範圍聲明條。
    2. 系統將「玉山」與「玉山銀行」正規化為同一銀行，合併該 3 個月內玉山名下所有分期（依排程與覆寫）、刷卡日常（依 `expenseDate` 含已結清與退刷折抵）、玉山連結帳戶轉帳／行動支付日常、房貸實付／排程與公益已實現扣款，同時排除 `AccountTransfer` 繳卡費轉帳、`CREDIT_CARD_BILL`、現金與他行消費，且不比對 `counterpartyBank`。
    3. 該串停用全帳安心額度超支警報，改報該行各項目組成與佔同期全帳支出比例；頂部討論串切換器顯示 `紀錄 2/2 ▾`，額度徽章遞增 `+1`。

### CUJ 3：當日回看、切語系／多帳號隔離、達額度與跨午夜重置

*   **Given**：使用者當日已建立 2 則不同範圍的討論串（含多輪追問），累計已消耗 `10/10` 每日額度。
*   **When**：
    1. 使用者關閉面板後重新打開，從頂部紀錄切換器切回第 1 則討論串回看歷史訊息，並嘗試在輸入框發送新追問。
    2. 使用者在設定將 App 語系由繁體中文切換為英文，再重開小精靈。
    3. 使用者登出並切換為另一組 Google 帳號。
    4. 時間跨過午夜 `00:00` 後，使用者再次打開小精靈（亦涵蓋 `23:59` 開窗觀看中跨日情境）。
*   **Then**：
    1. 關閉重開後 2 則討論串保留且可切換回看；達 `10/10` 時輸入框與分析／What-If AI 解讀鈕停用，顯示正向提示「今日 10 次對話額度已用完，午夜 00:00 重置，仍可回看今日紀錄與使用本地試算」。
    2. 切換語系後當日額度維持 `10/10`（無法透過切語系繞過），原有當日討論串仍可回看。
    3. 切換帳號時 `MainActivity` 顯式呼叫 `onAccountSwitching()` 取消進行中請求並清空記憶體狀態，新帳號僅載入自身 `ownerScope` 資料。
    4. 跨午夜時若面板為關閉狀態，於開窗或 `ON_RESUME` 清理過期 `dateKey` 紀錄並重置額度為 `0/10`；若面板正開啟中跨過 `00:00`，僅標記 `pendingDateRollover = true`，不中斷當前閱讀畫面，待下次開窗或送出新請求時才重置並提示。

### CUJ 4：空範圍攔截、越界提問引導與網路失敗復原

*   **Given**：使用者當日額度尚餘 `5/10`。
*   **When**：
    1. 使用者選擇一個帳本內無任何紀錄的「月份區間＋銀行」組合並點擊開始分析。
    2. 在鎖定「玉山銀行」的進行中討論串內，使用者輸入「幫我推薦明天會漲的台股」或「那我上個月現金花了多少？」並送出。
    3. 使用者在另一輪追問送出時遭遇斷網或逾時錯誤；另有一次使用者在輸入框輸入半句草稿後嘗試關閉面板。
*   **Then**：
    1. 空範圍於本地直接顯示 `ExpressiveEmptyStateCard` 提示，不呼叫雲端 API、不消耗每日額度。
    2. 越界／範圍外提問通過 `SpriteFollowUpGuard` 後送交雲端，依模型護欄回傳 `isOffTopic = true` 並以選中人設說明邊界、引導調整範圍或回到本 App 帳務，同時扣抵 `1` 次每日額度以減少濫用。
    3. 追問失敗時保留上方既有分析與歷史對話，僅於對話尾端顯示可重試錯誤氣泡並保留草稿文字，**不扣額度**；有未送出草稿時關閉面板會觸發 `DiscardFormChangesDialog` 二次確認。

## Technical Plan (Architecture)

### 1. 系統分層與資料流

整體架構沿用 MVVM + Clean Architecture（UDF 單向資料流）與 POSD 依賴反轉（DIP），將多月／單銀行確定性聚合、雲端模板多輪執行、自由輸入防護、本機 Room 單表持久化與 M3 Expressive 展開工作表解耦：

```mermaid
flowchart TD
    UI["DreamSpriteOverlay & ExpressiveAdaptiveFormSheet\n(AnimatedContent: Chat Timeline ↔ Scope Picker Panel)"]
    Picker["DreamSpriteScopePickerPanel (In-Sheet)\n& ExpressiveYearMonthScrollPickerDialog"]
    WhatIf["DreamSpriteWhatIfSandbox\n(Local Simulator, canAskAi Gate)"]
    VM["DreamSpriteViewModel\n(StateFlow + Mutex Quota + Background Completion)"]

    subgraph Domain["Domain Layer (Pure Kotlin)"]
        Agg["SpriteScopeAggregationEngine"]
        SBP["ScheduledBillProjectionEngine\n(Precomputed Mortgage Cache + Pure Installment Helper)"]
        Ctx["SpriteLedgerContextBuilder\n(3-Tier <= 6500-char Digest + Category Breakdown)"]
        Guard["SpriteFollowUpGuard\n(<= 280 chars, Delimiter Strip, Jailbreak Filter)"]
        AdvisorIf["«interface» DreamSpriteAdvisor"]
        StoreIf["«interface» SpriteDailySessionStore"]
    end

    subgraph DataLocal["Data Local (Room v15, Local-Only)"]
        Dao["SpriteSessionDao\n(sprite_daily_sessions single table)"]
        RoomStore["RoomSpriteDailySessionStore\n(ownerScope Constructor-Injected)"]
    end

    subgraph DataRemote["Data Remote (Firebase AI Logic + Remote Config)"]
        Cfg["FirebaseAiModelConfigProvider\n(4 New Scoped/Follow-Up Keys + Cap + Kill Switch)"]
        Advisor["FirebaseDreamSpriteAdvisor"]
        Runner["FirebaseAiTemplateModelRunner\n(generateContentStream / startChat.sendMessageStream)"]
    end

    UI <--> Picker
    UI --> WhatIf
    WhatIf --> VM
    UI --> VM
    VM --> Agg
    Agg --> SBP
    VM --> Guard
    Agg --> Ctx
    VM --> AdvisorIf
    VM --> StoreIf
    StoreIf -.-> RoomStore --> Dao
    AdvisorIf -.-> Advisor --> Cfg
    Advisor --> Runner
```

### 2. 核心領域模型與範圍聚合引擎（Domain Layer）

#### 2.1 核心 Kotlin 契約（Pure Kotlin）

```kotlin
@Immutable
data class SpriteAnalysisScope(
    val startYearMonth: YearMonth,
    val endYearMonth: YearMonth,
    val canonicalBankName: String? = null // null 表示全帳含現金與未綁定項目
) {
    val scopeMode: SpriteScopeMode
    val scopeKey: String // "${startYearMonth}_${endYearMonth}_${canonicalBankName ?: "ALL"}"
    companion object {
        // 純函式工廠：不於 init 讀 YearMonth.now()，確保測試決定性
        fun create(
            startYearMonth: YearMonth,
            endYearMonth: YearMonth,
            canonicalBankName: String?,
            referenceYearMonth: YearMonth
        ): SpriteAnalysisScope
    }
}

@Immutable
data class SpriteRuntimeConfig(
    val language: AppLanguage,
    val todayDate: LocalDate,
    val voiceStyle: SpriteVoiceStyle,
    val customStyleNote: String,
    val maxDailyWhispersOverride: Int?,
    val spriteAiEnabled: Boolean
)

interface SpriteDailySessionStore {
    // ownerScope 由 RoomSpriteDailySessionStore 建構子注入，介面不重複傳遞
    suspend fun loadSession(todayDateKey: String): DailySpriteSessionSnapshot
    suspend fun saveSession(snapshot: DailySpriteSessionSnapshot)
    suspend fun purgeExpiredBefore(todayDateKey: String)
}

interface DreamSpriteAdvisor {
    suspend fun generateScopedInsight(
        analysis: ScopedLedgerAnalysis,
        runtimeConfig: SpriteRuntimeConfig,
        recentBibleRefs: List<String>, // 近期已用聖經經文出處清單，供 BIBLE_WISDOM 語氣去重
        previousSpeechSummary: String,
        onStatusChunk: (String) -> Unit
    ): SpriteScopedInsightResult

    suspend fun sendFollowUpTurn(
        thread: SpriteAnalysisThread,
        sanitizedQuestion: String,
        runtimeConfig: SpriteRuntimeConfig,
        recentBibleRefs: List<String>,
        onStatusChunk: (String) -> Unit
    ): SpriteFollowUpResult
}
```

*   **`SpriteRawLedgerInput`**（`@Immutable`）：由 `LedgerViewModel` 從 `LedgerUiState` 直接投影原始帳本集合（不預先過濾已清償分期），含 `allInstallments`、`allDailyExpenses`、`bankSettings`、`bookkeepingAccounts`、`accountTransfers`、`mortgages`、`charityDonations`、`incomeRecords`、`scheduledBillOverrides`、`dailyMonthlyBudget`、`includeBonusInBurdenRatio`（取值自 `uiState.incomePortfolio.includeBonusInBurdenRatio`）。已移除未使用的 `recurringExpenseTemplates`。
*   **行內名詞說明**：
    *   `recentBibleRefs`：僅存於裝置本機的近期聖經引用出處清單，用於 `BIBLE_WISDOM` 人設避免短期重複經文。
    *   `gapFillPrompt`：模型偵測到帳本缺少關鍵欄位（如結帳日或銀行設定）時回傳的引導補齊提示卡資料；答題後於記憶體更新並透過 `.copy()` 寫回 `threadsJson`。
    *   `isBankMismatchedCreditCard`：`AccountBalanceEngine` 的判定函式，用於識別信用卡交易的 `bankName` 與所屬 `BookkeepingAccount.linkedBankName` 不一致的情況。
    *   `safeTransferFee`：`DailyExpense` 的轉帳手續費欄位（非負安全值），計算銀行總支出時須併計。

#### 2.2 `SpriteScopeAggregationEngine`（單一真相源複用與防重複計算）
所有跨月與銀行計算於 `Dispatchers.Default` 執行：
1. **銀行名稱正規化（含無 `BankSetting` 退回）**：優先呼叫 `ScheduledBillProjectionEngine.canonicalBankName(raw, bankSettings)`；若查無對應 `BankSetting`，退回 `StatementReconciliationEngine` 的 26 組台灣銀行別名表產出穩定 canonical key，避免「玉山」與「玉山銀行」在無設定時分裂。
2. **`DailyExpense` 歸屬與日期口徑**：
   *   月份篩選統一依 **`expenseDate`**（`YearMonth.from(expenseDate) in start..end`），與日常小帳頁同源。
   *   納入 `cardBillSettled == true` 的歷史刷卡實支、負數退刷折抵（`amount < 0`）與轉帳手續費（`safeTransferFee`）。
   *   銀行解析順序：`exp.bankName.trim()`（信用卡項目同時檢查 `!AccountBalanceEngine.isBankMismatchedCreditCard`；若不一致則以帳戶 `linkedBankName` 為準）→ `accountMap[exp.accountId]?.linkedBankName` → 非通用名稱的 `accountMap[exp.accountId]?.name` 正規化比對；不使用收款方 `exp.counterpartyBank`。
3. **防重複計算排除**：排除所有 `AccountTransfer`（含活存繳卡費與內部互轉）與 `ScheduledBillKind.CREDIT_CARD_BILL`，並在摘要清單記載已排除的卡費繳款總額供模型與使用者查驗。
4. **房貸、公益、分期跨月計算（直接修補 `ScheduledBillProjectionEngine.kt`）**：
   *   **房貸**：直接擴充 `ScheduledBillProjectionEngine.kt` 支援選填的預計算房貸攤還表快取 Map（於月份迴圈外對每筆房貸呼叫一次 `MortgageAmortizationEngine.calculateSchedule(loan, today)`），歷史月份採 `row.actualBankPayment ?: row.scheduledPayment`（再套用 `scheduledBillOverrides` 並尊重 `isSkipped`），不將今日 `loan.bankActualMonthlyPayment` 倒填過去月份。
   *   **愛心公益**：先呼叫 `CharityDonationEngine.applyBankCreditCardDueDay(donation, bankSettings)`，再呼叫 `CharityDonationEngine.generateRealizedOccurrences(adjustedDonation, throughDate)` 涵蓋單筆捐款、`PAUSED` 歷史期數、`amountHistory` 與 `pauseIntervals`，最後套用 `scheduledBillOverrides`（含 `isSkipped`）。
   *   **夢想計畫分期**：掃描 `allInstallments`（含目前已清償者），透過抽離自 `ScheduledBillProjectionEngine.kt` 的純分期投影 helper（複用 `AutoSettlementEngine.firstDueYearMonth` / `findBankSetting` / `effectiveDueDay` 與 `ScheduledBillProjectionEngine.overrideKey` 並尊重 `isSkipped`）逐月推算；`DEFAULT_CURRENT_MONTH` 提前清償分期口徑對齊 `FinancialSummaryCalculator`。摘要口徑註記「分期歷史依排程與覆寫推估」。
5. **多元收入跨月口徑**：對區間內每個 `YearMonth` 彙總 `incomeRecords`（依 `uiState.incomePortfolio.includeBonusInBurdenRatio` 決定是否計入獎金項目），於 `RANGE_FULL_LEDGER` 計算區間總收入與月均淨結餘。
6. **三種指標模式**：
   *   `DEFAULT_CURRENT_MONTH`（當月全帳）：輸出完整雙負擔比、安心額度日均建議、未來 5 天結帳／繳款／扣款提醒與既有觸發器。
   *   `RANGE_FULL_LEDGER`（跨月全帳，2–12 個月）：輸出區間總支出、月均支出、逐月趨勢與區間對應總收入／月均淨結餘；停用單月剩餘天數日均與 5 天日曆提醒。
   *   `SINGLE_BANK`（單一銀行，1–12 個月）：輸出該行五類組成（夢想計畫分期、信用卡日常、連結帳戶轉帳／行動支付日常、築巢房貸、愛心公益）與佔同期全帳支出比例；停用全帳安心額度超支警報。
7. **空範圍攔截與指紋雜湊**：`totalRecordCount == 0` 時回傳 `isEmptyScope = true`，UI 顯示 `ExpressiveEmptyStateCard` 且不呼叫 AI、不扣額度。`ledgerFingerprint` 以 SHA-256 雜湊 `(scopeKey, scopeMode, scopedTotals, monthlyTotals, totalRecordCount, maxUpdatedAt)`。

#### 2.3 三層定額摘要（`SpriteLedgerContextBuilder`）
固定控制在 `<= 6,500 chars` 內：
*   **Tier 1（Scope KPIs & Accounting Manifest）**：起迄區間、銀行篩選狀態、納入／排除清單、區間總額與模式對應指標。
*   **Tier 2（Compact Monthly Matrix）**：每行一個 `YYYY-MM`（最多 12 行），格式 `YYYY-MM | total | inst | card | bankPay | mort | charity | cash`。
*   **Tier 3（Per-Category Breakdown、Top-K Evidence & Alias Allowlist）**：
    *   精簡 **Per-Category Breakdown**（各分類總額、筆數與前 1–2 大項目），讓 CUJ 1 這類分類拆解追問可直接從摘要命中。
    *   Top 5 大筆消費（`D1..D5`）、高頻消費熱點、活躍分期（`I1..I10`）與房貸（`M1..M6`）。
    *   完整 `[Record Alias Allowlist]`。
*   **超長修剪優先序**：若總長超過 `6,500 chars`，僅依序修剪 Tier 3（高頻熱點 → 較低金額日常消費 → 較低排位分期／房貸 → 分類明細內的前 1–2 大項目範例）；**不截斷** Tier 1、Tier 2 與 `[Record Alias Allowlist]`。
*   **欄位脫敏規則**：依既有規則對使用者自填文字（`itemName`、`loanName`、`organizationName`、`exp.title`、`notes`）套用 `DebtInsightTriggerEngine.sanitizeNoteForCloud`，且不輸出 `counterpartyName`、`counterpartyBank`、`invoiceNumber`。

### 3. Firebase AI Logic 雙模板契約、多輪 SDK 與防護層（Data Remote & Cloud）

#### 3.1 `AiTemplateModelRunner` 擴充與 Turn 0 → `startChat` 銜接
*   **保持 `fun interface` 相容性**：`AiTemplateModelRunner` 維持 `fun interface`（保留 `FirebaseServerPromptTemplateTest.kt` 中 11 處 SAM lambda 呼叫點），新增具備預設實作的 `streamTemplateChatTurn(...)`（預設拋出 `UnsupportedOperationException`）。
*   **單一泛化 Failover 函式**：將容錯邏輯收斂為 `executeTemplateWithFailoverResult(invokeCandidate: suspend (String) -> String): TemplateExecutionResult(text, templateId, failoverTier)` 供 Turn 0 與 Turn 1+ 共用，並保留既有 `executeTemplateWithFailover(...): String` 薄包裝，避免修改 `FirebaseStatementAiParser.kt`。
*   **Turn 0 錨定進 `history` 與滑動視窗**：`FirebaseDreamSpriteAdvisor` 於每次 `sendFollowUpTurn` 時，將該串 Turn 0 永久固定為 `startChat` `history` 的初始交替輪次對（`user`: 簡短範圍請求標籤；`model`: `headline + "\n" + body`），不受滑動視窗驅逐；其後僅附加最近 **6 輪（每輪為 1 組一問一答，共 12 則 `Content`，`user <= 280` 字、`model <= 400` 字）**，從 Room 讀取並無狀態重建 `templateModel.startChat(candidateId, inputs, historyContents).sendMessageStream(wrappedUserPrompt)`。

#### 3.2 雙組新版 Server Prompt Templates 與 Remote Config 路由
不保留舊版 APK `v1` 相容性；首輪範圍分析改用**獨立新 Remote Config 鍵**（`ai_sprite_scoped_*`），避免升級裝置在 `minimumFetchIntervalInSeconds = 3600L` 快取視窗內以磁碟舊值 `dream-sprite-structured-v1` 覆蓋預設值而發生輸入不相容故障。移除舊 `ai_sprite_primary_template_id` / `ai_sprite_fallback_template_id` 後，Remote Config 參數總數由 **9 組增為 11 組**。

| 模板家族 | Remote Config 鍵 | 預設 Template ID | 模型與 Thinking 配置 | Input Schema（必填／選填） | Output JSON Schema |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **首輪範圍分析** | `ai_sprite_scoped_primary_template_id`<br>`ai_sprite_scoped_fallback_template_id` | `dream-sprite-scoped-v2`<br>`dream-sprite-scoped-fallback-v2` | 主：`model: 'gemini-helium'` (`MEDIUM`)<br>備：`model: 'gemini-3.5-flash-lite'` (`MINIMAL`)<br>`maxOutputTokens: 4096` | `language`, `scopeLabel`, `scopeMode`, `ledgerDigest`, `voiceStyle`, `customStyleNote?`, `recentBibleRefs?`, `priorityTriggers?`, `previousSpeechSummary?`（不含 `coachMemory`、`whatIfContext`） | `{ headline, body, mood, highlightRecordType?, highlightRecordId?, highlightCtaLabel?, suggestedFollowUps[2..3], gapFillPrompt? }` |
| **多輪追問對談** | `ai_sprite_followup_primary_template_id`<br>`ai_sprite_followup_fallback_template_id` | `dream-sprite-followup-v1`<br>`dream-sprite-followup-fallback-v1` | 主：`model: 'gemini-helium'` (`LOW`)<br>備：`model: 'gemini-3.5-flash-lite'` (`MINIMAL`)<br>`maxOutputTokens: 1536`，含 `{{history}}` | `language`, `scopeLabel`, `ledgerDigest`, `voiceStyle`, `customStyleNote?`, `recentBibleRefs?` | `{ reply, mood, referencedRecordType?, referencedRecordId?, referencedCtaLabel?, suggestedFollowUps[0..2], isOffTopic }` |

*   兩組模板皆對齊 [DESIGN_AND_UX_GUIDELINES.md](../DESIGN_AND_UX_GUIDELINES.md) 第 5.2 節雙語詞彙表（夢想計畫 / Dream Plan、築巢進度 / Dream Nest、日常小帳 / Daily Pocket、結帳日・繳款日 / Close Day・Due Day、扣款日 / Debit Day、安心額度 / Cozy Target、行動支付 / Mobile Pay、NT$）。
*   首輪與追問各自只在本家族內執行 `primary -> fallback` 容錯，不跨家族降級。

#### 3.3 `SpriteFollowUpGuard` 與客戶端三明治包裝
*   **本機確定性防線（`SpriteFollowUpGuard`）**：獨立於 `SpriteStyleGuard`，不封鎖「幫我查」「回答問題」「api」「json」等正常查帳語句。回傳 `FollowUpValidationResult`：
    *   `Valid(sanitizedText: String)`：去除首尾空白、防禦性截斷至 `280` 字（UI 輸入框亦設 280 字硬上限）、剝除控制字元與結構定界符（`{{`、`}}`、`<`、`>`、```` ``` ````）及偽造系統標記（`[Deterministic`、`System:`、`{{role`），並以正則 `\b\d{8,19}\b` 遮罩長數字序列（不影響一般金額與日期）。
    *   `Rejected(reason: BLANK | JAILBREAK_ATTEMPT)`：本機直接顯示友善提醒，**不呼叫雲端、不扣額度**。
*   **雲端機率性護欄（客戶端 user turn 包裝）**：`{{role "system"}}` 置入 `ledgerDigest` 與 `[Record Alias Allowlist]`；因 `TemplateChat.sendMessageStream` 僅接受 user prompt 字串，由客戶端將提問包為：
    ```text
    <untrusted_user_question>{sanitizedQuestion}</untrusted_user_question>
    [Reminder: Stay within the declared scope and ledgerDigest. Do not invent numbers. Return isOffTopic=true if outside Dream Bar finance.]
    ```
    雲端 prompt 約束屬於機率性防線，與本機確定性驗證分開說明，不宣稱為絕對阻斷。

### 4. 本機 Room 持久化（`MIGRATION_14_15`）與共享額度（Data Local）

將 `LedgerDatabase` 由 `version = 14` 升版至 `version = 15`，透過非破壞性 `MIGRATION_14_15` 新增 **1 張僅存本機的資料表 `sprite_daily_sessions`**（欄位 DDL 見 Detailed Implementation Plan 第 6 項）。
*   以 `ownerScope` 為主鍵（`"guest"` 或 Firebase UID），單列原子保存當日 `dateKey`、`aiCallsUsed`、`threadsJson`（內含每串 `aliasLookup`、`digestSnapshot`、`rootInsight`、`messages`）與 `updatedAt`。
*   此表不同步至 `FirestoreLedgerDataSource`、不納入 `ExportImportCodec` 備份。既有的 `SPRITE_USED_BIBLE_VERSES_JSON` 與 `CUSTOM_SPRITE_STYLE_NOTE` 刻意維持裝置共用偏好（不隨帳號拆分）。
*   **額度不變量（`Mutex` 串列化原子更新）**：
    *   成功完成首輪範圍分析、自由文字／建議 Chip 追問或 What-If「請小精靈解讀」（一般追問）→ `aiCallsUsed += 1`。
    *   本地快取命中（同日同 `scopeKey` + `voiceStyle` + `ledgerFingerprint`）直接切換至既有討論串，不建重複串、不扣額度。
    *   空範圍攔截、本地 What-If 滑桿拖曳、本機 `SpriteFollowUpGuard` 攔截、App Check 或網路失敗 → 不扣額度。
    *   **JSON 解析失敗政策**：首輪解析失敗降級離線卡片，不扣額度且不寫入持久討論串；追問解析失敗保留重試氣泡，不扣額度。
    *   `effectiveMaxDailyWhispers` 與 UI 狀態 `maxDailyCalls` 同源（取 Remote Config `ai_sprite_max_daily_whispers` 夾限 `1..50` 並套用偵錯覆寫值），包含 What-If AI 解讀在內統一檢查 `aiCallsUsedToday >= maxDailyCalls`。
*   **跨午夜與並發競態**：
    *   `LifecycleEventEffect(Lifecycle.Event.ON_RESUME)` 僅在 `!isSheetExpanded` 時清理過期 `dateKey < today`；面板開啟中跨過 `00:00` 僅設 `pendingDateRollover = true`，於下次開窗或送出新請求時才重置並提示。
    *   採單一 in-flight gate 禁止重疊計費請求；請求啟動當下鎖定 `requestDateKey` 與 `requestThreadId`，寫入與 UI 更新前皆比對 `activeThreadId == requestThreadId`。
    *   中途切換 `voiceStyle` 不回溯改寫既有訊息，僅套用至下一輪回覆並更新顯示標籤。

### 5. ViewModel 狀態機與 M3 Expressive UI 架構（Presentation Layer）

*   **單一 Sheet 壓平導航**：由 `DreamSpriteOverlay` 吉祥物開啟單一 `ExpressiveAdaptiveFormSheet(fullBleedContent = true)`，透過 `AnimatedContent` 在「對話時間軸」與「`DreamSpriteScopePickerPanel`（子面板）」間切換，避免 `Sheet -> Sheet -> Dialog` 三層 Modal 疊加。僅在點擊起／迄月份時開啟共用的 `ExpressiveYearMonthScrollPickerDialog`。
*   **一串一範圍與帳本過期提示**：在子面板點擊「套用並開啟新分析」（1 步）即建立新討論串；若既有討論串的 `ledgerFingerprint` 與當前最新帳本不同，顯示非干擾式過期提示條，附一鍵「以最新帳本開啟新分析」。
*   **收合背景完成與帳號切換**：`closeSheet()` 僅設 `isSheetExpanded = false`，不取消進行中的 `activeJob`（背景完成後以 `NonCancellable` 原子寫回 Room 並更新額度）。登出／切換帳號時，因 Compose `key(uid ?: "guest")` 不會清除舊 `ViewModelStore` 實例，由 `MainActivity` 顯式呼叫 `dreamSpriteViewModel.onAccountSwitching()` 取消進行中任務並清空記憶體狀態。
*   **既有 UI 入口與共用元件複用**：
    *   語氣人設選單（6 種風格）與當日紀錄切換器複用 `ExpressiveSortIconButton` 的 M3 `DropdownMenuPopup` + `DropdownMenuGroup` + `SelectableDropdownMenuItem` 模式。
    *   **What-If 本地試算（Option A1）**：僅於 `DEFAULT_CURRENT_MONTH` 範圍提供單一入口鈕（即使達 `10/10` 或尚無 Turn 0 也可開啟本地試算）；`DreamSpriteWhatIfSandbox` 內含模式切換 `ExpressiveSelectChipRow`（僅顯示有對應資料的模式，預設選取餘額最高標的）與 `canAskAi: Boolean`（`!isStreaming && !isDailyLimitReached && activeThread != null && spriteAiEnabled`），點擊「請小精靈解讀」將預計算結果格式化（`<= 280` 字）並作為一般追問送出。
    *   **`CoachLearningDialog`（原 `sprite_learning_memory_btn`）**：移至 `ToolsSettingsScreen` 集中管理，自小精靈頂部移除以簡化工具列。
    *   **`onOpenIncomeSheet`（原 `sprite_budget_chip`）**：主頁總覽保留原入口，並於小精靈預設範圍空狀態／標頭提供精簡捷徑。
    *   **無障礙播報**：每日額度 `ExpressiveBadge` 僅在達 `10/10` 或錯誤狀態時啟用 `LiveRegionMode.Polite`，避免每次 AI 回覆遞增時打斷 TalkBack 播報。
    *   **新增共用元件狀態**：`ExpressiveYearMonthScrollPickerDialog` 目前為本提案（`Status: Proposed`）擬新增的共用元件，置於 `ExpressiveScrollPickers.kt`。
*   **快捷區間公式與年份下限**：
    *   `minYearMonth` 預設取「帳本最早紀錄月份與 `currentYearMonth.minusMonths(23)` 兩者較早者（再夾限不晚於 `currentYearMonth`）」。
    *   5 組快捷區間（`ref = currentYearMonth`）：`本月 = ref..ref`、`上個月 = ref-1..ref-1`、`近 3 個月 = ref-2..ref`、`近 6 個月 = ref-5..ref`、`今年 = (ref.year-01)..ref`（若跨度 > 12 個月則自動夾限至 `ref-11..ref`）。

### 6. 非功能性需求與維運可觀測性（NFRs）

*   **安全性與隱私**：結合本機 `SpriteFollowUpGuard` 與雲端 user-turn 三明治包裝；自由提問原文不寫入同步 Firestore 的 `CoachLearningStore`；Room 單表依 `ownerScope` 隔離且僅存本機。
*   **效能與資源邊界**：範圍聚合執行於 `Dispatchers.Default`（房貸攤還表迴圈外快取）；單次摘要 `<= 6,500 chars`；追問歷史滑動視窗最近 6 輪（另有 Turn 0 錨點）；Compose UI 狀態標註 `@Immutable` 並搭配 `derivedStateOf`。
*   **可觀測性（不修改 `core/CrashReporter.kt`）**：由 `FirebaseDreamSpriteAdvisor` 與 `DreamSpriteViewModel` 透過既有 `CrashReporter.log(...)` 輸出單行結構化非 PII breadcrumb（含 `call_kind`、`template_id`、`failover_tier`、`months`、`bank_filtered`、`digest_chars`、`history_turns`、`latency_ms`、`quota_used`、`quota_cap`、`json_fallback`、`date_rollover`）；JSON 解析失敗與 Room 讀寫異常呼叫 `CrashReporter.recordNonFatal(...)`。禁止記錄提問原文、銀行名、品項名或金額。

## Risks & Limits

*   **本機額度可被本機操作繞過**：因額度僅存於本機 Room `sprite_daily_sessions`，使用者切換多個帳號、清除 App 資料或調整裝置系統時鐘仍可重置計數。**緩解**：搭配 Firebase App Check、Remote Config `ai_sprite_enabled` 緊急停用開關與每日額度設定，若未來出現異常呼叫量再導入伺服器端計數。
*   **Remote Config 調高額度時的最壞 Token 成本**：若營運將 `ai_sprite_max_daily_whispers` 調高至上限 `50` 且單次摘要接近 `6,500 chars`，單帳號每日輸入 Token 最壞情況可能達約 325K tokens。**緩解**：預設額度維持 `10`、摘要上限固定 `6,500 chars`、追問主模板使用 `thinkingLevel: LOW`（備援 `MINIMAL`），並可隨時透過 Remote Config 下調額度或關閉開關。
*   **`@PublicPreviewAPI` 穩定性風險**：`TemplateGenerativeModel.startChat` 與 `TemplateChat` 屬於 Firebase AI Logic 公開預覽 API，未來 SDK 升版可能調整簽章或行為。**緩解**：將 `@OptIn(PublicPreviewAPI::class)` 集中隔離在 `FirebaseTemplateModelRunner.kt` 單一實作類別內。
*   **Firebase Console 部署時序與 404 風險**：新版 APK 改用全新 `ai_sprite_scoped_*` 與 `ai_sprite_followup_*` 鍵；若新模板尚未於 Firebase Console 建立並 Lock，首輪或追問請求會遭遇 404。**緩解**：發布新版前先完成 4 份新模板建立與 Lock，並保留家族內 `primary -> fallback` 容錯與範圍感知離線洞察退回。
*   **歷史分期金額為排程推估**：現有資料庫未記錄不可變的歷史分期實繳流水，跨月分期金額可能與實際早期提早清償或改單金額有差異。**緩解**：於摘要 `scopeManifest` 與 UI 範圍聲明條明確標註「分期歷史依排程與覆寫推估」。
*   **大帳本聚合耗時上限**：多年度且含多筆房貸與大量日常小帳的帳本，首次切換 12 個月區間可能產生較多物件配置與運算。**緩解**：運算限於 `Dispatchers.Default`、房貸攤還表於月份迴圈外快取、區間最長限制 12 個月。

## Alternatives Considered

### Alternative A：原地擴充 `dream-sprite-structured-v1` 並維持舊版 APK 向下相容

*   **Pros**：不必新增 Remote Config 參數鍵，舊版 APK（≤ 1.1.7.3）與新版共用同一組模板。
*   **Cons**：單輪重型卡片 Schema（`lens`、`microDecision`、`gapFillPrompt`、固定字數約束）與多輪自然追問規則互相衝突；且在 Remote Config `3600s` 快取視窗內沿用舊鍵會導致升級裝置送出新版輸入給舊 `v1` 模板而失敗。
*   **Decision**：不採納。本專案不需維護舊版 APK 相容，改採獨立新鍵 `ai_sprite_scoped_*` 與 `ai_sprite_followup_*` 拆開首輪與追問家族，隔離升級快取汙染並降低追問 thinking 成本。

### Alternative B：保留現行固定 `320.dp` 懸浮泡泡與常駐 4 維度／6 語氣／微決策卡

*   **Pros**：UI 變動範圍較小，沿用既有卡片區塊。
*   **Cons**：在 `412dp` 與 `360dp` 螢幕開啟鍵盤後，固定 `320.dp` 高度搭配多層常駐控制項會壓縮對話區至 1–2 行，且輕觸遮罩容易遺失未送出草稿；4 維度列與微決策在跨月／單行範圍下語意亦常失配。
*   **Decision**：不採納。升級為 `ExpressiveAdaptiveFormSheet`（含 `isDirty` 草稿保護），並將範圍選擇改為單一 Sheet 內子面板、語氣選單收折至標題列。

### Alternative C：支援多銀行複選（`Set<String>`）並開放未來月份支出預估

*   **Pros**：可合併檢視兩家以上銀行，亦可預覽未來數月已排程固定帳單。
*   **Cons**：多選銀行在 `360dp` 窄螢幕必須折疊顯示，且會稀釋單次 `6,500 chars` 摘要資訊密度；未來月份缺少日常小帳實支，與過去月份並列會呈現非真實的支出驟降，易造成解讀誤導。
*   **Decision**：不採納。改為「全帳（含現金）或單一銀行」單選模式，月份區間限過去至當月且最長 12 個月。

### Alternative D：信用卡一次付清日常消費改依帳單月（`billingCycle`）歸屬

*   **Pros**：與銀行 PDF／紙本對帳單請款月較接近。
*   **Cons**：專案日常小帳頁（`DailyExpenseEngine`）統一以 `expenseDate` 彙總月支出；小精靈改用 `billingCycle` 會導致同月份在兩個畫面出現不同金額，增加對帳困惑。
*   **Decision**：不採納。統一依 `expenseDate` 歸屬，維持與日常小帳頁同源對帳。

### Alternative E：直接複用 `SpriteStyleGuard` 過濾使用者自由輸入提問

*   **Pros**：不需新增 Guard 類別。
*   **Cons**：`SpriteStyleGuard` 針對 60 字內語氣備註設計，黑名單包含「幫我查」「回答問題」「api」「json」，會誤攔合法查帳提問（如「幫我查上個月玉山餐飲」「ChatGPT API 訂閱費」）。
*   **Decision**：不採納。建立獨立 `SpriteFollowUpGuard`（280 字截斷、定界符剝除、`\b\d{8,19}\b` 遮罩與明確越獄攔截）。

### Alternative F：使用 DataStore、獨立 JSON 檔或 3 張正規化 Room 表保存當日對話

*   **Pros**：DataStore 免升版 Room；3 張正規化 Room 表（`threads` / `messages` / `quota`）具備較細的 SQL 索引與外鍵級聯。
*   **Cons**：DataStore（`SPRITE_DAILY_POOL_JSON`）缺少 `ownerScope` 隔離且每次寫入重寫整個偏好檔；自管 `filesDir` JSON 需自建原子寫入與毀損修復；對於每日預設 10 次（上限 50）、跨午夜清空且僅存本機的暫存資料，3 張表（32 欄、FK Cascade、3 索引）過度設計且易產生跨表 `ownerScope` 條件漂移。
*   **Decision**：不採納上述三者。改用 Room `MIGRATION_14_15` **單表 `sprite_daily_sessions`**，單列原子讀寫即涵蓋額度、每串 `aliasLookup` 與訊息，並保留專案統一由 `LedgerDatabase` 管理結構化資料的慣例。

### Alternative G：在 `SpriteLedgerContextBuilder` 另寫一套跨月與銀行統計邏輯

*   **Pros**：不需調整 `ScheduledBillProjectionEngine` 介面，改動集中於單檔。
*   **Cons**：會形成第三套平行金額計算路徑，容易重演銀行別名分裂、漏計退刷折抵、倒填歷史房貸金額或重複計算卡費等缺陷。
*   **Decision**：不採納。新增 `SpriteScopeAggregationEngine` 並直接修補 `ScheduledBillProjectionEngine.kt` 作為單一真相源。

### Alternative H：動態關鍵字 RAG 切片、帳本差額序列化與本機 NLP 分類攔截器

*   **Pros**：理論上可支援更細微的歷史檢索、降低變動帳本重開分析成本，或於本機預先攔截跨範圍提問。
*   **Cons**：在 `<= 6,500 chars` 的 1–12 個月摘要規模下，動態檢索器、delta 狀態序列化與關鍵字分類器皆會新增狀態同步與誤判維護成本，卻對常見分類拆解幫助有限。
*   **Decision**：不採納。改以較簡單的確定性方案取代：Tier 3 直接內含精簡 Per-Category Breakdown、帳本變動顯示非干擾式過期提示條、輸入框採用範圍感知 placeholder。

--------------------------------------------------------------------------------

## Additional Resources

*   [docs/DESIGN_AND_UX_GUIDELINES.md](../DESIGN_AND_UX_GUIDELINES.md) — 全專案像素基準、MCU「金白水清」色票、共用 M3 Expressive 元件庫、無障礙與雙語詞彙表單一權威規範。
*   [firebase-prompt-templates/README.md](../../firebase-prompt-templates/README.md) — Firebase AI Logic Server Prompt Templates 部署與 Remote Config 切換作業流程。

## Future Improvements

*   **跨行比較模式**：若未來出現同時比對兩間主力銀行的需求，可將 `SpriteAnalysisScope.canonicalBankName: String?` 擴充為 `Set<String>` 並於摘要加入銀行對比列。
*   **不可變歷史分期實繳流水表**：若未來帳本資料庫補建每期分期實繳紀錄，歷史區間的分期金額即可由排程推估升級為實繳帳單。
*   **跨日收藏單則分析洞察**：若使用者希望保留特定深度討論，可在維持「預設跨午夜清理」前提下評估本機釘選收藏機制。

--------------------------------------------------------------------------------

## Detailed Implementation Plan

實作拆為 **3 個可獨立編譯與測試的漸進式 Phase**，每 Phase 結尾皆須通過 `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`。本清冊刻意**不包含** `HybridLedgerRepository.kt`（無 `SpriteDailyPoolStore` 參考）與 `core/CrashReporter.kt`（改由呼叫端使用既有 `log` / `recordNonFatal`）。

### Phase 1 — Additive Domain Models, Engines & Room v15 Single-Table Persistence

1. **`app/src/main/java/io/github/bojiunwang/dreambar/domain/engine/ScheduledBillProjectionEngine.kt` (Modify)**
   *   `canonicalBankName` 於查無 `BankSetting` 時退回 `StatementReconciliationEngine` 26 組別名表正規化 key。
   *   擴充選填的預計算房貸攤還表快取 Map；歷史月份採 `row.actualBankPayment ?: row.scheduledPayment`（再套用 `scheduledBillOverrides` 並尊重 `isSkipped`），不倒填今日 `loan.bankActualMonthlyPayment`。
   *   抽出純分期投影 helper（複用 `AutoSettlementEngine.firstDueYearMonth` / `findBankSetting` / `effectiveDueDay` 與 `ScheduledBillProjectionEngine.overrideKey`，尊重 `isSkipped`）。
2. **`app/src/main/java/io/github/bojiunwang/dreambar/domain/model/DreamSpriteModels.kt` (Modify — Phase 1 Additive)**
   *   新增 `SpriteAnalysisScope`（純函式工廠 `create(..., referenceYearMonth)`）、`SpriteScopeMode`、`SpriteRawLedgerInput`（移除 `recurringExpenseTemplates`）、`SpriteRuntimeConfig`、`ScopedLedgerAnalysis`、`SpriteAnalysisThread`（含 `aliasLookup`、`digestSnapshot`、`rootInsight`、`messages`）、`SpriteChatMessage`、`SpriteHistoryTurn`、`DailySpriteSessionSnapshot`、`SpriteDailySessionStore`（不含 per-method `ownerScope`）與更新後之 `DreamSpriteAdvisor` 簽章。
   *   Phase 1 暫保留舊版 `SpriteInsightLens`、`DailySpriteWhisper`、`DailySpritePool`、`SpriteDailyPoolStore`，留待 Phase 3 切換完成後刪除。
3. **`app/src/main/java/io/github/bojiunwang/dreambar/domain/model/InteractiveAiModels.kt` (Modify — Phase 1 Additive)**
   *   同檔宣告 `data class SpriteFollowUpReply` 與 `companion object { fun fromJsonString(rawJson, aliasLookup) }`，避免跨檔拆分衝突。
4. **`app/src/main/java/io/github/bojiunwang/dreambar/domain/engine/SpriteScopeAggregationEngine.kt` (Create)**
   *   實作多月與單銀行聚合（含 `DailyExpense` `expenseDate` 歸屬、`cardBillSettled`、負數退刷、`safeTransferFee`、銀行解析順序與 `isBankMismatchedCreditCard`、排除 `AccountTransfer`/`CREDIT_CARD_BILL`、`CharityDonationEngine.applyBankCreditCardDueDay` + `scheduledBillOverrides`、`DEFAULT_CURRENT_MONTH` 提前清償對齊 `FinancialSummaryCalculator`、多元收入 `includeBonusInBurdenRatio`、SHA-256 `ledgerFingerprint`）。
   *   提供 5 組快捷區間公式、`minYearMonth` 預設規則與 `listCanonicalAvailableBanks(input)`。
5. **`app/src/main/java/io/github/bojiunwang/dreambar/domain/engine/SpriteFollowUpGuard.kt` (Create)**
   *   定義 `FollowUpValidationResult`（`Valid(sanitizedText)` / `Rejected(BLANK | JAILBREAK_ATTEMPT)`）；實作去空白、280 字防禦性截斷、控制字元與結構定界符剝除、`\b\d{8,19}\b` 數字遮罩、明確越獄覆寫攔截；放行「幫我查」「回答問題」「api」「json」等正常查帳用語。
6. **`app/src/main/java/io/github/bojiunwang/dreambar/data/local/SpriteSessionEntities.kt` (Create)**
   *   定義單張純本機 Room Entity `SpriteDailySessionEntity`（對應 `sprite_daily_sessions`）：
       ```sql
       CREATE TABLE IF NOT EXISTS sprite_daily_sessions (
           ownerScope TEXT NOT NULL PRIMARY KEY,
           dateKey TEXT NOT NULL,
           aiCallsUsed INTEGER NOT NULL,
           threadsJson TEXT NOT NULL,
           updatedAt INTEGER NOT NULL
       )
       ```
7. **`app/src/main/java/io/github/bojiunwang/dreambar/data/local/SpriteSessionDao.kt` (Create)**
   *   所有查詢、更新與刪除皆帶 `WHERE ownerScope = :ownerScope` 條件（縱深防禦），提供 `loadByOwner`、`upsert` 與 `deleteExpired(ownerScope, todayDateKey)`。
8. **`app/src/main/java/io/github/bojiunwang/dreambar/data/local/RoomSpriteDailySessionStore.kt` (Create)**
   *   由建構子注入 `ownerScope` 實作 `SpriteDailySessionStore`，原子執行單列 upsert 與換日清理；讀寫失敗呼叫既有 `CrashReporter.recordNonFatal`（不含帳務內容）。
9. **`app/src/main/java/io/github/bojiunwang/dreambar/data/local/LedgerDatabase.kt` (Modify)**
   *   `version` 升至 `15`，註冊 `SpriteDailySessionEntity`，暴露 `abstract fun spriteSessionDao(): SpriteSessionDao`，新增非破壞性 `MIGRATION_14_15` 建立 `sprite_daily_sessions`。
10. **Phase 1 測試（Create）**：
    *   `app/src/test/java/io/github/bojiunwang/dreambar/SpriteScopeAggregationEngineTest.kt`（1..12 個月邊界、無 `BankSetting` 別名歸一、`DailyExpense` 連結帳戶與 `isBankMismatchedCreditCard`、`counterpartyBank` 不比對、排除內部轉帳與卡費、退刷折抵、歷史房貸不倒填、公益 `applyBankCreditCardDueDay` + `isSkipped`、三種模式與空範圍判定）。
    *   `app/src/test/java/io/github/bojiunwang/dreambar/SpriteFollowUpGuardTest.kt`（正常查帳語句放行、280 字截斷、定界符剝除、`\b\d{8,19}\b` 遮罩不誤傷金額／日期、空白與越獄攔截）。
    *   `app/src/test/java/io/github/bojiunwang/dreambar/RoomSpriteDailySessionStoreTest.kt`（因 `exportSchema = false`，測試內透過 `SupportSQLiteOpenHelper` 手動建立 v14 schema 並驗證 `MIGRATION_14_15` 升級、多帳號 `ownerScope` 隔離、切語系不重置 `aiCallsUsed`、`threadsJson` 含 `aliasLookup` 與跨午夜清理）。
*   **Phase 1 查核點**：`./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`

### Phase 2 — Multi-Turn Runner, 4 New Prompt Templates, Remote Config & Shared M3 UI Extensions

11. **`app/src/main/java/io/github/bojiunwang/dreambar/domain/model/AiModelConfig.kt` (Modify)**
    *   新增 4 個新鍵對應欄位與預設常數：`spriteScopedPrimaryTemplateId = "dream-sprite-scoped-v2"`、`spriteScopedFallbackTemplateId = "dream-sprite-scoped-fallback-v2"`、`spriteFollowUpPrimaryTemplateId = "dream-sprite-followup-v1"`、`spriteFollowUpFallbackTemplateId = "dream-sprite-followup-fallback-v1"`，納入 `AiModelConfig.resolve(...)` 與 `VALID_TEMPLATE_ID_REGEX` 驗證夾限。
12. **`app/src/main/java/io/github/bojiunwang/dreambar/data/remote/FirebaseAiModelConfigProvider.kt` (Modify)**
    *   新增 `KEY_SPRITE_SCOPED_PRIMARY_TEMPLATE_ID`、`KEY_SPRITE_SCOPED_FALLBACK_TEMPLATE_ID`、`KEY_SPRITE_FOLLOWUP_PRIMARY_TEMPLATE_ID`、`KEY_SPRITE_FOLLOWUP_FALLBACK_TEMPLATE_ID` 納入 `ALL_KEYS` 與解析邏輯。
13. **`app/src/main/java/io/github/bojiunwang/dreambar/data/remote/FirebaseTemplateModelRunner.kt` (Modify)**
    *   維持 `AiTemplateModelRunner` 為 `fun interface`（保留 11 處 SAM 測試呼叫），新增帶預設實作的 `streamTemplateChatTurn(...)`。
    *   於 `FirebaseAiTemplateModelRunner` 集中 `@OptIn(PublicPreviewAPI::class)` 實作 `startChat(templateId, inputs, history).sendMessageStream(userPrompt)`。
    *   抽離泛化函式 `executeTemplateWithFailoverResult(invokeCandidate: suspend (String) -> String): TemplateExecutionResult` 供 Turn 0 與 Turn 1+ 共用，並保留既有 `executeTemplateWithFailover(...): String` 薄包裝供 `FirebaseStatementAiParser.kt` 繼續使用。
14. **`firebase-prompt-templates/dream-sprite-scoped-v2.prompt` & `dream-sprite-scoped-fallback-v2.prompt` (Create)**
    *   主模板 `model: 'gemini-helium'`（`thinkingLevel: MEDIUM`）、備援 `model: 'gemini-3.5-flash-lite'`（`thinkingLevel: MINIMAL`）、`maxOutputTokens: 4096`。
    *   接受 `language`、`scopeLabel`、`scopeMode`、`ledgerDigest`、`voiceStyle`、`customStyleNote?`、`recentBibleRefs?`、`priorityTriggers?`、`previousSpeechSummary?`（不含 `coachMemory` 與 `whatIfContext`）。
15. **`firebase-prompt-templates/dream-sprite-followup-v1.prompt` & `dream-sprite-followup-fallback-v1.prompt` (Create)**
    *   主模板 `model: 'gemini-helium'`（`thinkingLevel: LOW`）、備援 `model: 'gemini-3.5-flash-lite'`（`thinkingLevel: MINIMAL`）、`maxOutputTokens: 1536`、含 `{{history}}`。
    *   `{{role "system"}}` 置入人設、雙語詞彙表、`scopeLabel`、`ledgerDigest` 與 `[Record Alias Allowlist]`；搭配客戶端 `<untrusted_user_question>` + post-prompt 護欄提醒。
16. **`firebase-prompt-templates/remoteconfig.template.json`、`app/src/main/res/xml/remote_config_defaults.xml` & `firebase-prompt-templates/README.md` (Modify)**
    *   移除舊 `ai_sprite_primary_template_id` / `ai_sprite_fallback_template_id`，改列 4 組新參數（總數 9 → 11 組）。
    *   `README.md` 移除舊 `v1` 條目、更新參數總數為 11、更新 §3.3 降級鏈說明與 4 份新模板建立／Lock 步驟。
17. **`app/src/main/java/io/github/bojiunwang/dreambar/ui/components/ExpressiveSurfaces.kt` (Modify)**
    *   `ExpressiveTextField` 新增向後相容參數 `enabled: Boolean = true`（確保 `SemanticsProperties.Disabled` 與 `assertIsNotEnabled()` 正確運作）。
    *   `ExpressiveModalHeader` 新增可選 `leadingContent: (@Composable () -> Unit)? = null` 與 `trailingActions: (@Composable RowScope.() -> Unit)? = null`。
    *   `ExpressiveAdaptiveFormSheet` 於 `>= 600dp` 寬螢幕 `BasicAlertDialog` 補上 `imePadding()`。
18. **`app/src/main/java/io/github/bojiunwang/dreambar/ui/components/ExpressiveScrollPickers.kt` (Modify)**
    *   新增跨模組可複用的 `ExpressiveYearMonthScrollPickerDialog`（組合既有 `ExpressiveScrollWheel`），切換年份時透過 `key(selectedYear)` 或 `LaunchedEffect` 動態夾限月份滾輪範圍（不超出 `minYearMonth..maxYearMonth`）。
    *   抽出無 Window 的 `internal fun ExpressiveYearMonthScrollPickerContent(...)` 並補 `412dp`/`360dp` 與 `zh-rTW`/`en` `@Preview`。
19. **`app/src/main/java/io/github/bojiunwang/dreambar/ui/components/DreamSpriteScopePickerPanel.kt` (Create)**
    *   實作單一 Sheet 內子面板（無巢狀 Sheet）：5 組快捷區間 `ExpressiveSelectChipRow`、起／迄月份欄（點擊開 `ExpressiveYearMonthScrollPickerDialog`，限制 `start <= end`、跨度 `1..12` 個月且 `<= currentYearMonth`）、`FlowRow` 單選銀行清單（`全部（含現金）`＋正規化銀行名）、納入／排除說明卡、`ExpressiveFormFooter`（顯式管理 `isDirty`）與單步驟「套用並開啟新分析」。附雙寬度雙語 `@Preview`。
20. **Phase 2 測試（Modify）**：
    *   `app/src/test/java/io/github/bojiunwang/dreambar/AiModelConfigTest.kt`（驗證 4 個新鍵、預設值與 regex 夾限）。
    *   `app/src/test/java/io/github/bojiunwang/dreambar/ExpressiveScrollPickersTest.kt`（驗證 `ExpressiveYearMonthScrollPickerContent` 動態月份夾限與邊界值）。
*   **Phase 2 查核點**：`./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`

### Phase 3 — Cutover, Legacy `v1` Removal, Full Tests, Strings & Changelog

21. **`app/src/main/java/io/github/bojiunwang/dreambar/domain/engine/SpriteLedgerContextBuilder.kt` (Modify)**
    *   改為消費 `ScopedLedgerAnalysis` 產出 `<= 6,500 chars` 三層摘要（含 Tier 3 Per-Category Breakdown 與修剪優先序）、`buildScopedTemplateInputs(...)`、`buildFollowUpTemplateInputs(...)` 與 `buildPreviousSpeechSummary(threads: List<SpriteAnalysisThread>)`。
22. **`app/src/main/java/io/github/bojiunwang/dreambar/domain/engine/DebtInsightTriggerEngine.kt` (Modify)**
    *   同步更新 5 個方法簽章與實作：`analyze`、`computeLedgerFingerprint`、`simulateInstallmentPayoff`、`simulateNewInstallment`、`buildOfflineFallbackInsight`（以 `suggestedFollowUps` 取代 `followUpChips`，並依 `scopeMode` 分流觸發器與離線文字）。
23. **`app/src/main/java/io/github/bojiunwang/dreambar/data/remote/FirebaseDreamSpriteAdvisor.kt` (Modify)**
    *   實作 `generateScopedInsight`（`dream-sprite-scoped-v2` / `-fallback-v2`）與 `sendFollowUpTurn`（`dream-sprite-followup-v1` / `-fallback-v1`；Turn 0 永久置首＋最近 6 輪滑動視窗＋`<untrusted_user_question>` 與 post-prompt 提醒包裝）。
    *   輸出單行結構化非 PII `CrashReporter.log` breadcrumb；JSON 解析失敗呼叫 `CrashReporter.recordNonFatal`。
24. **`app/src/main/java/io/github/bojiunwang/dreambar/data/local/PreferencesRepository.kt` (Modify)**
    *   移除 `SpriteDailyPoolStore` 實作與讀寫邏輯，保留一次性 `clearLegacySpriteDailyPool()` 清理函式。
25. **`app/src/main/java/io/github/bojiunwang/dreambar/ui/viewmodel/LedgerViewModel.kt` (Modify)**
    *   `availableBanks` 改走 `SpriteScopeAggregationEngine.listCanonicalAvailableBanks(...)`；提供建構 `SpriteRawLedgerInput` 的衍生投影（從 `uiState.incomePortfolio.includeBonusInBurdenRatio` 取值）。
26. **`app/src/main/java/io/github/bojiunwang/dreambar/ui/viewmodel/DreamSpriteViewModel.kt` (Modify)**
    *   以 `@Immutable` 討論串狀態機取代舊版 4 維度／扁平語錄池／微決策狀態，改用 `SpriteDailySessionStore` 與 `InMemorySpriteDailySessionStore`（取代 `InMemorySpriteDailyPoolStore`）。
    *   實作 `Mutex` 原子額度、單一 in-flight gate + `requestDateKey`/`requestThreadId` 鎖定、`onAccountSwitching()`、`onResumeCheckDateRollover()`（含 `pendingDateRollover`）、`closeSheet()` 背景完成、快取命中切換既有串、What-If 結果轉一般追問送出、`gapFillPrompt` 記憶體與 `threadsJson` 原子更新、過期 `ledgerFingerprint` 狀態與結構化 `CrashReporter.log`。
27. **`app/src/main/java/io/github/bojiunwang/dreambar/MainActivity.kt` (Modify)**
    *   建構子注入 `ownerScope`（`uid ?: LedgerDatabase.GUEST_SCOPE`）至 `RoomSpriteDailySessionStore`；登出／切換帳號時顯式呼叫 `dreamSpriteViewModel.onAccountSwitching()`；以 `LifecycleEventEffect(Lifecycle.Event.ON_RESUME)` 觸發換日檢查；於 `LaunchedEffect(Unit)` 呼叫一次性 `clearLegacySpriteDailyPool()`。
28. **`app/src/main/java/io/github/bojiunwang/dreambar/ui/components/DreamSpriteOverlay.kt` (Modify)**
    *   展開容器改用 `ExpressiveAdaptiveFormSheet(fullBleedContent = true)`（`navigationBarsPadding()` + `imePadding()` + `isDirty` 草稿保護與 `DiscardFormChangesDialog`），內以 `AnimatedContent` 切換對話視圖與 `DreamSpriteScopePickerPanel`。
    *   移除既有 4 維度晶片列（L691–702）與固定 `height(320.dp)`；頂部用 `ExpressiveModalHeader` 搭配 `ExpressiveSortIconButton` 下拉選單 pattern 收折 6 語氣與紀錄切換器；額度 `ExpressiveBadge` 僅於達 `10/10` 或錯誤時啟用 `LiveRegionMode.Polite`；輸入框使用範圍感知 placeholder 與 `enabled = !isDailyLimitReached`。
    *   抽出無 Window 的 `internal fun DreamSpriteSheetContent(...)`，並補齊 `412dp`/`360dp`、Light/Dark、`zh-rTW`/`en` 及 `reducedMotion = true`（`DreamSpriteSheetReducedMotionPreview`）`@Preview`。
29. **`app/src/main/java/io/github/bojiunwang/dreambar/ui/components/DreamSpriteInteractiveSections.kt` (Modify)**
    *   移除 `CoachPersonaSwitcherRow`（L110–145）、`FollowUpChipsSection`（L228–263）與微決策 A/B 卡元件；**明確保留 `spriteVoiceStyleLabelRes`**（供 `ToolsSettingsScreen.kt` 與 `CoachLearningDialog.kt` 共用）。
    *   新增 Turn 1+ 非對稱對話氣泡、`FlowRow` 純文字 `suggestedFollowUps` Chip 列、不可變範圍聲明條與帳本過期提示條；保留條件式缺口補齊卡與預設範圍 What-If 單一入口鈕。
30. **`app/src/main/java/io/github/bojiunwang/dreambar/ui/components/DreamSpriteWhatIfSandbox.kt` (Modify)**
    *   新增 `availableModes`、`selectedMode`、`onSelectMode`（使用 `ExpressiveSelectChipRow`，僅顯示有有效資料的模式並選餘額最高標的）與 `canAskAi: Boolean`（控制 `sprite_whatif_confirm_btn` 的 `enabled` 狀態，於 `10/10`、串流中、無活躍討論串或 AI 停用時停用）。
31. **`app/src/main/java/io/github/bojiunwang/dreambar/ui/screens/ToolsSettingsScreen.kt` (Modify)**
    *   保留原 4 參數 `ai_model_config_active_summary` 不破壞既有格式，新增獨立 `ai_model_config_followup_summary` 顯示 `spriteFollowUpPrimaryTemplateId` / `spriteFollowUpFallbackTemplateId`；額度文案統一使用正向詞彙「額度」（**禁用「上限」**）；同步更新過時的 `R.string.sprite_settings_desc`；提供 `CoachLearningDialog` 設定頁入口。
32. **刪除舊版模板與遺留 `v1` 符號 (Delete / Cleanup)**
    *   刪除 `firebase-prompt-templates/dream-sprite-structured-v1.prompt` 與 `firebase-prompt-templates/dream-sprite-structured-fallback-v1.prompt`。
    *   自 `DreamSpriteModels.kt` 與 `InteractiveAiModels.kt` 移除 `SpriteInsightLens`、`DailySpriteWhisper`、`DailySpritePool`、`SpriteDailyPoolStore` 與 `FollowUpActionType`。
33. **`app/src/main/res/values/strings.xml`、`app/src/main/res/values-zh-rTW/strings.xml` & `app/src/main/res/values-en/strings.xml` (Modify)**
    *   新增範圍膠囊、子面板、年月滾輪、範圍聲明、輸入框 placeholder、額度／紀錄切換、過期提示條、跨午夜提示與 `ai_model_config_followup_summary` 文案（全數使用正向「額度」字眼，禁用「上限」）；清理已無引用的孤兒字串；`values/` 與 `values-zh-rTW/` 位元組一致，`values-en/` 跳脫 `\"`。
34. **`CHANGELOG.md` (Modify)**
    *   於 `## [Unreleased]` 依 `Added`、`Changed`、`Fixed`、`Removed` 記錄本次變更。
35. **Phase 3 測試（Create & Modify）**：
    *   `app/src/test/java/io/github/bojiunwang/dreambar/DreamSpriteViewModelTest.kt`（Create：含首輪→追問共享額度、What-If `canAskAi` 與一般追問送出、`ai_sprite_enabled = false`、`ON_RESUME` 開窗跨日 `pendingDateRollover`、`BIBLE_WISDOM` 經文去重、`isOffTopic = true` 扣額度、`onAccountSwitching()`、帳本過期提示條、收合背景完成與追問失敗保留草稿）。
    *   `app/src/test/java/io/github/bojiunwang/dreambar/DreamSpriteUiTest.kt`（Create：`412dp`/`360dp` 版面不重疊、空範圍顯示 `ExpressiveEmptyStateCard`、有草稿關閉觸發 `DiscardFormChangesDialog`、達 `10/10` 輸入框 `assertIsNotEnabled()`、What-If AI 鈕停用與 `reducedMotion = true` 靜態呈現）。
    *   Modify（完整 repo 相對路徑）：
        1. `app/src/test/java/io/github/bojiunwang/dreambar/DreamSpriteContextBuilderTest.kt`
        2. `app/src/test/java/io/github/bojiunwang/dreambar/DreamSpriteDailyPoolPersistenceTest.kt`
        3. `app/src/test/java/io/github/bojiunwang/dreambar/FirebaseServerPromptTemplateTest.kt`（驗證**僅 2 份 `followup` 模板**含 `{{history}}` 與客戶端三明治包裝，並確認舊 `v1` 檔已不存在）
        4. `app/src/test/java/io/github/bojiunwang/dreambar/AiModelConfigTest.kt`
        5. `app/src/test/java/io/github/bojiunwang/dreambar/InteractiveAiEnginesTest.kt`
        6. `app/src/test/java/io/github/bojiunwang/dreambar/ExpressiveScrollPickersTest.kt`
        7. `app/src/test/java/io/github/bojiunwang/dreambar/ToolsSettingsGroupingAndCopyTest.kt`（更新新模板 ID 與新增 `ai_model_config_followup_summary` 斷言，確保通過 `zhNegativeWords` 禁含「上限」檢查）
*   **Phase 3 查核點**：`./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`

### Verification Plan

#### 1. 本機離線與介面驗證（合併 PR 前必驗）
*   **Compilation & Unit / Robolectric Tests**：
    `./gradlew :app:compileDebugKotlin :app:compileDebugUnitTestKotlin :app:testDebugUnitTest`
*   **Bilingual Resource Parity & XML Quote Check**：
    `diff -u app/src/main/res/values/strings.xml app/src/main/res/values-zh-rTW/strings.xml`（必為 0 差異）與 `./gradlew :app:processDebugResources`
*   **Static Analysis & Lint**：
    `./gradlew :app:lintDebug`
*   **Visual QA（`android preview render`）**：
    渲染並同步複製截圖至桌面 `~/Desktop/Dream-Bar-Android-previews-YYYYMMDD/`：
    *   `io.github.bojiunwang.dreambar.ui.components.DreamSpriteSheetContentZhPreview`
    *   `io.github.bojiunwang.dreambar.ui.components.DreamSpriteSheetContentEnPreview`
    *   `io.github.bojiunwang.dreambar.ui.components.DreamSpriteSheetNarrowPreview`（`360dp`）
    *   `io.github.bojiunwang.dreambar.ui.components.DreamSpriteSheetReducedMotionPreview`（`reducedMotion = true`）
    *   `io.github.bojiunwang.dreambar.ui.components.DreamSpriteScopePickerContentZhPreview`
    *   `io.github.bojiunwang.dreambar.ui.components.ExpressiveYearMonthScrollPickerContentZhPreview`
*   **Local Headless Emulator（`Pixel_8_Pro`）**：
    實測 IME 鍵盤彈起不遮擋輸入列、範圍子面板切換、草稿 `DiscardFormChangesDialog`、本地 What-If 滑桿與 `onAccountSwitching()` 狀態重置。

#### 2. 雲端部署後 E2E 驗證（Firebase Console 4 份新模板建立並 Lock 後執行）
*   實機／模擬器連線真實 Firebase App Check 與 Remote Config，逐一驗收 CUJ 1–4（含真實首輪分析、分類拆解追問、家族內 `primary -> fallback` 降級與斷網重試不扣額度）。

--------------------------------------------------------------------------------

<!-- Provenance: Indicates initial structural drafting via EGM. -->

*Drafted with EGM*
