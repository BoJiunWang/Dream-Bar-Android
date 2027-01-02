package io.github.bojiunwang.dreambar.domain.model

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * 檔案層級：Domain / 圓夢小精靈區間／銀行範圍分析與多輪追問模型契約
 * 套用模式：Dependency Inversion Principle（純 Kotlin 介面隔離 AI 與本機 Room 儲存實作）+ Immutable State Models
 *
 * 為什麼這樣設計（Why）：
 * 1. 使用者可預設檢視當月全帳，或自行指定過去至當月的 `YYYY-MM` 區間（1–12 個月）與單一正規化銀行，
 *    並針對鎖定範圍進行多輪自由打字追問。
 * 2. 所有提示詞、人設與輸出 Schema 託管於 Firebase AI Logic Server Prompt Templates
 *    （`dream-sprite-scoped-v2` 與 `dream-sprite-followup-v1` 雙家族）。
 */

const val MAX_DAILY_SPRITE_WHISPERS = 10

enum class SpriteMood {
    /** 悠閒眨眼、溫柔呼吸待命 */
    IDLE,

    /** 思考深度分析中，魔法星塵旋轉發亮 */
    THINKING,

    /** 正向鼓勵、瞇眼笑慶祝夢想進度 */
    HAPPY,

    /** 溫柔關心提醒繳款負擔或手滑消費 */
    GENTLE_CARE
}

/**
 * 使用者於設定或小精靈標頭選單可切換的安全語氣風格預設（僅調整表達風格，不改變帳務分析範圍）。
 */
enum class SpriteVoiceStyle {
    /** 溫暖正向＋輕盈幽默（預設） */
    WARM_HUMOR,

    /** 毒舌醒腦（犀利點破手滑與利息黑洞，但立足真實數字並給解方） */
    SHARP_REALIST,

    /** 正式專業理財顧問語氣 */
    FORMAL_ADVISOR,

    /** 引用聖經智慧金句鼓勵 */
    BIBLE_WISDOM,

    /** 童話城堡溫柔詩意 */
    GENTLE_POETIC,

    /** 俐落行動圓夢教練 */
    CRISP_COACH
}

/**
 * 圓夢小精靈分析顧問介面（由 Data 層 FirebaseDreamSpriteAdvisor 透過 Server Prompt Templates 實作）。
 */
interface DreamSpriteAdvisor {
    /** 執行首輪範圍結構化分析（`dream-sprite-scoped-v2` 家族）。 */
    suspend fun generateScopedInsight(
        analysis: ScopedLedgerAnalysis,
        analysisBundle: DebtAnalysisBundle,
        runtimeConfig: SpriteRuntimeConfig,
        recentBibleRefs: List<String> = emptyList(),
        previousSpeechSummary: String? = null,
        onStatusChunk: (String) -> Unit = {}
    ): SpriteScopedInsightResult

    /** 執行多輪追問對談（`dream-sprite-followup-v1` 家族）。 */
    suspend fun sendFollowUpTurn(
        thread: SpriteAnalysisThread,
        sanitizedQuestion: String,
        runtimeConfig: SpriteRuntimeConfig,
        recentBibleRefs: List<String> = emptyList(),
        onStatusChunk: (String) -> Unit = {}
    ): SpriteFollowUpResult
}

/**
 * 呼叫 AI 前的 reCAPTCHA / Firebase App Check 安全驗證介面（同一次開啟 App 僅驗證一次直到權杖逾期）。
 */
interface SpriteSecurityVerifier {
    fun isSessionVerified(): Boolean = false
    suspend fun verifyBeforeAi()
    fun invalidateSession() = Unit
}

/**
 * 聖經智慧模式「跨日已引用經文章節黑名單」儲存介面（由 Data 層 PreferencesRepository 實作）。
 * 每次 Gemini 回覆後自動擷取剛引用過的章節並跨日保存（最多保留近期 10 則），讓 AI 自由選經文同時避開近期重複。
 */
interface BibleVerseHistoryStore {
    suspend fun loadRecentBibleRefs(): List<String>
    suspend fun saveRecentBibleRefs(refs: List<String>)
}

/**
 * 圓夢小精靈分析範圍模式：
 * - [DEFAULT_CURRENT_MONTH]：當月全帳（含現金與未綁定項目），完整顯示雙負擔比與安心額度日均建議。
 * - [RANGE_FULL_LEDGER]：自訂 2–12 個月全帳區間，改報區間總額、月均支出與月對月趨勢。
 * - [SINGLE_BANK]：指定單一正規化銀行（1–12 個月），改報該行項目組成與佔同期全帳比例。
 */
enum class SpriteScopeMode {
    DEFAULT_CURRENT_MONTH,
    RANGE_FULL_LEDGER,
    SINGLE_BANK
}

/** 範圍選擇子面板提供的 5 組快捷月份區間。 */
enum class SpriteScopePreset {
    THIS_MONTH,
    LAST_MONTH,
    LAST_3_MONTHS,
    LAST_6_MONTHS,
    THIS_YEAR
}

/**
 * 不可變的圓夢小精靈分析範圍值物件（純 Kotlin，不於 init 讀取系統時鐘以確保測試決定性）。
 */
@Immutable
data class SpriteAnalysisScope(
    val startYearMonth: YearMonth,
    val endYearMonth: YearMonth,
    val canonicalBankName: String? = null
) {
    val monthCount: Int
        get() = ChronoUnit.MONTHS.between(startYearMonth, endYearMonth).toInt() + 1

    val isMultiMonth: Boolean
        get() = monthCount > 1

    val isBankFiltered: Boolean
        get() = !canonicalBankName.isNullOrBlank()

    val scopeKey: String
        get() = "${startYearMonth}_${endYearMonth}_${canonicalBankName?.trim()?.ifEmpty { null } ?: "ALL"}"

    fun scopeMode(referenceYearMonth: YearMonth): SpriteScopeMode = when {
        isBankFiltered -> SpriteScopeMode.SINGLE_BANK
        startYearMonth == referenceYearMonth && endYearMonth == referenceYearMonth -> SpriteScopeMode.DEFAULT_CURRENT_MONTH
        else -> SpriteScopeMode.RANGE_FULL_LEDGER
    }

    companion object {
        const val MAX_RANGE_MONTHS = 12

        fun defaultCurrentMonth(referenceYearMonth: YearMonth): SpriteAnalysisScope =
            SpriteAnalysisScope(
                startYearMonth = referenceYearMonth,
                endYearMonth = referenceYearMonth,
                canonicalBankName = null
            )

        /**
         * 純函式工廠：驗證起迄順序、不可超過 [referenceYearMonth] 且跨度為 1..[MAX_RANGE_MONTHS] 個月。
         */
        fun create(
            startYearMonth: YearMonth,
            endYearMonth: YearMonth,
            canonicalBankName: String? = null,
            referenceYearMonth: YearMonth
        ): SpriteAnalysisScope {
            require(!startYearMonth.isAfter(endYearMonth)) {
                "startYearMonth ($startYearMonth) must not be after endYearMonth ($endYearMonth)"
            }
            require(!endYearMonth.isAfter(referenceYearMonth)) {
                "endYearMonth ($endYearMonth) must not be after referenceYearMonth ($referenceYearMonth)"
            }
            val months = ChronoUnit.MONTHS.between(startYearMonth, endYearMonth).toInt() + 1
            require(months in 1..MAX_RANGE_MONTHS) {
                "Scope range must be within 1..$MAX_RANGE_MONTHS months, got $months"
            }
            return SpriteAnalysisScope(
                startYearMonth = startYearMonth,
                endYearMonth = endYearMonth,
                canonicalBankName = canonicalBankName?.trim()?.ifEmpty { null }
            )
        }
    }
}

/**
 * 由 `LedgerViewModel` 從 `LedgerUiState` 投影的純帳本原始輸入集合（不預先過濾已清償分期）。
 */
@Immutable
data class SpriteRawLedgerInput(
    val allInstallments: List<InstallmentItem>,
    val allDailyExpenses: List<DailyExpense>,
    val bankSettings: List<BankSetting>,
    val bookkeepingAccounts: List<BookkeepingAccount>,
    val accountTransfers: List<AccountTransfer>,
    val mortgages: List<MortgageLoan>,
    val charityDonations: List<CharityDonation>,
    val incomeRecords: List<IncomeRecord>,
    val scheduledBillOverrides: Map<String, ScheduledBillMonthlyOverride> = emptyMap(),
    val dailyMonthlyBudget: Long = 0L,
    val includeBonusInBurdenRatio: Boolean = false
)

/**
 * 每次呼叫 AI 所需的執行期設定（與純帳本資料分離，避免變動語氣／開關影響帳本聚合快取）。
 */
@Immutable
data class SpriteRuntimeConfig(
    val language: AppLanguage,
    val todayDate: LocalDate,
    val voiceStyle: SpriteVoiceStyle = SpriteVoiceStyle.WARM_HUMOR,
    val customStyleNote: String = "",
    val maxDailyWhispersOverride: Int? = null,
    val spriteAiEnabled: Boolean = AiModelConfig.DEFAULT_SPRITE_AI_ENABLED
) {
    val effectiveMaxDailyWhispers: Int
        get() = (maxDailyWhispersOverride ?: MAX_DAILY_SPRITE_WHISPERS)
            .coerceIn(
                AiModelConfig.MIN_SPRITE_MAX_DAILY_WHISPERS,
                AiModelConfig.MAX_SPRITE_MAX_DAILY_WHISPERS
            )
}

@Immutable
data class ScopedMonthlyRow(
    val yearMonth: String,
    val totalOutflow: Long,
    val installmentOutflow: Long,
    val cardDailyOutflow: Long,
    val bankPayDailyOutflow: Long,
    val mortgageOutflow: Long,
    val charityOutflow: Long,
    val cashDailyOutflow: Long,
    val incomeTotal: Long
)

@Immutable
data class ScopedCategoryBreakdown(
    val category: String,
    val totalAmount: Long,
    val count: Int,
    val topExamples: List<String> = emptyList()
)

@Immutable
data class ScopedBankItemBreakdown(
    val installmentTotal: Long = 0L,
    val cardDailyTotal: Long = 0L,
    val linkedAccountDailyTotal: Long = 0L,
    val mortgageTotal: Long = 0L,
    val charityTotal: Long = 0L
)

@Immutable
data class ScopedDailyExpenseItem(
    val expense: DailyExpense,
    val canonicalBankName: String?,
    val effectiveAmount: Long
)

/**
 * 由 `SpriteScopeAggregationEngine` 確定性產出的單次範圍聚合結果，供摘要建置器、觸發引擎與 UI 共用。
 */
@Immutable
data class ScopedLedgerAnalysis(
    val scope: SpriteAnalysisScope,
    val scopeMode: SpriteScopeMode,
    val referenceDate: LocalDate,
    val isEmptyScope: Boolean,
    val scopeLabel: String,
    val scopeManifest: String,
    val totalOutflow: Long,
    val monthlyAverageOutflow: Long,
    val scopedIncomeTotal: Long,
    val monthlyAverageNetSurplus: Long?,
    val allLedgerOutflowInScope: Long,
    val bankShareOfAllLedgerPercent: Double?,
    val monthlyRows: List<ScopedMonthlyRow>,
    val categoryBreakdown: List<ScopedCategoryBreakdown>,
    val bankItemBreakdown: ScopedBankItemBreakdown,
    val topDailyExpenses: List<ScopedDailyExpenseItem>,
    val highFrequencyHotspots: List<String>,
    val activeInstallmentsInScope: List<InstallmentItem>,
    val mortgagesInScope: List<MortgageLoan>,
    val excludedCardBillTransferTotal: Long,
    val totalRecordCount: Int,
    val ledgerFingerprint: String,
    val currentMonthFixedOutflow: Long = 0L,
    val currentMonthDailyBudget: Long = 0L,
    val currentMonthDailySpent: Long = 0L,
    val fixedBurdenRatioPercent: Double? = null,
    val totalBurdenRatioWithDailyPercent: Double? = null,
    val estimatedMonthlyNetSurplus: Long? = null,
    val remainingDailyAllowance: Long? = null
)

enum class SpriteChatRole {
    USER,
    MODEL
}

@Immutable
data class SpriteChatMessage(
    val id: String,
    val turnIndex: Int,
    val role: SpriteChatRole,
    val text: String,
    val mood: SpriteMood = SpriteMood.HAPPY,
    val referencedRecordType: TargetRecordType = TargetRecordType.NONE,
    val referencedRecordId: String? = null,
    val referencedCtaLabel: String? = null,
    val suggestedFollowUps: List<String> = emptyList(),
    val isOffTopic: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Immutable
data class SpriteHistoryTurn(
    val role: SpriteChatRole,
    val text: String
)

/**
 * 單一不可變範圍的當日對話討論串（隨單表 `sprite_daily_sessions` 原子保存）。
 */
@Immutable
data class SpriteAnalysisThread(
    val id: String,
    val dateKey: String,
    val languageTag: String,
    val scope: SpriteAnalysisScope,
    val scopeMode: SpriteScopeMode,
    val scopeLabel: String,
    val scopeManifest: String,
    val voiceStyle: SpriteVoiceStyle,
    val ledgerFingerprint: String,
    val digestSnapshot: String,
    val aliasLookup: List<RecordAliasEntry>,
    val rootInsight: StructuredSpriteInsight,
    val messages: List<SpriteChatMessage> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Immutable
data class DailySpriteSessionSnapshot(
    val dateKey: String,
    val aiCallsUsedToday: Int = 0,
    val threads: List<SpriteAnalysisThread> = emptyList()
)

@Immutable
data class SpriteScopedInsightResult(
    val insight: StructuredSpriteInsight,
    val templateId: String,
    val failoverTier: String,
    val usedOfflineFallback: Boolean
)

@Immutable
data class SpriteFollowUpResult(
    val reply: SpriteFollowUpReply,
    val templateId: String,
    val failoverTier: String
)

/**
 * 當日多輪對話與共享額度儲存介面（`ownerScope` 由 `RoomSpriteDailySessionStore` 建構子注入）。
 */
interface SpriteDailySessionStore {
    suspend fun loadSession(todayDateKey: String): DailySpriteSessionSnapshot
    suspend fun saveSession(snapshot: DailySpriteSessionSnapshot)
    suspend fun purgeExpiredBefore(todayDateKey: String)
}
