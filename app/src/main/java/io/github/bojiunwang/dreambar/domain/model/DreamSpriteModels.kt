package io.github.bojiunwang.dreambar.domain.model

import androidx.compose.runtime.Immutable
import java.time.LocalDate

/**
 * 檔案層級：Domain / 圓夢小精靈 AI 深度分析模型與每日 10 句輪播池契約
 * 套用模式：Dependency Inversion Principle（純 Kotlin 介面隔離 AI 與本地儲存實作）+ Immutable State Models
 *
 * 為什麼這樣設計（Why）：
 * 1. 使用者無須打字互動，點擊童話城堡小精靈即跳出一段基於真實帳本（含今日銀行結帳／繳款日、各銀行尚欠分期）
 *    的結構化深度財務分析悄悄話。
 * 2. 透過 `DailySpritePool` 與 `SpriteDailyPoolStore`，一天最多向 Gemini 產生 10 句不同角度深度語錄，
 *    滿額後自動於今日池內輪播（跨日歸零更新）。
 * 3. 所有提示詞、人設與輸出 Schema 已全面託管於 Firebase AI Logic Server Prompt Templates，
 *    Domain 層僅傳遞純淨的帳本快照、語氣代碼與安全驗證後的口吻偏好。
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
 * 每次點擊小精靈或切換焦點時的深度財務剖析維度。
 */
enum class SpriteInsightLens {
    /** 綜合深度財務解析（串聯必要消費、現金流壓力、銀行帳單與夢想進度） */
    HOLISTIC_DEEP,

    /** 消費結構與必要度剖析（剛需投資 vs. 犒賞享樂、分類集中度） */
    NECESSITY_CHECK,

    /** 每月繳款負擔與銀行帳單剖析（負擔比、今日結帳／繳款日、各銀行尚欠分期） */
    PAYMENT_BURDEN,

    /** 夢想達成率與築巢城堡進度剖析（分期畢業率、城堡權狀里程碑、省息成果） */
    DREAM_PROGRESS
}

/**
 * 使用者於設定中可自由選擇的小精靈安全語氣風格預設（嚴格限定僅調整表達風格，不改變帳務分析範圍）。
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

@Immutable
data class DailySpriteWhisper(
    val lens: SpriteInsightLens,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
    val voiceStyle: SpriteVoiceStyle = SpriteVoiceStyle.WARM_HUMOR,
    val structuredInsight: StructuredSpriteInsight? = null,
    val ledgerFingerprint: String = "",
    val learningVersion: Int = 0
)

@Immutable
data class DailySpritePool(
    val dateKey: String,
    val languageTag: String,
    val whispers: List<DailySpriteWhisper> = emptyList()
)

@Immutable
data class SpriteLedgerSnapshot(
    val installmentMonthlyDue: Long,
    val installmentRemainingDebt: Long,
    val installmentActiveCount: Int,
    val installmentPaidOffCount: Int,
    val installmentOverallProgress: Float,
    val installmentNextMonthFreed: Long,
    val installmentEstimatedPayoffMonth: String?,
    val activeInstallments: List<InstallmentItem>,
    val bankSettings: List<BankSetting> = emptyList(),
    val mortgagePortfolio: MortgagePortfolioSummary,
    val charityPortfolio: CharityPortfolioSummary = CharityPortfolioSummary(),
    val incomePortfolio: IncomePortfolioSummary = IncomePortfolioSummary(),
    val dailyExpensePortfolio: DailyExpensePortfolioSummary = DailyExpensePortfolioSummary(),
    val language: AppLanguage,
    val todayDate: LocalDate = LocalDate.now(),
    val voiceStyle: SpriteVoiceStyle = SpriteVoiceStyle.WARM_HUMOR,
    val customStyleNote: String = "",
    val recentBibleRefs: List<String> = emptyList(),
    val coachProfile: UserFinancialCoachProfile = UserFinancialCoachProfile(),
    val microDecisionAnsweredToday: Boolean = false,
    val recentAnsweredDecisionKeys: List<String> = emptyList(),
    val maxDailyWhispersOverride: Int? = null,
    val spriteAiEnabled: Boolean = AiModelConfig.DEFAULT_SPRITE_AI_ENABLED
) {
    /** 分期＋築巢＋常態愛心捐款（月均換算）每月合計固定承諾支出 */
    val totalMonthlyOutflow: Long
        get() = installmentMonthlyDue +
            mortgagePortfolio.totalMonthlyPayment +
            charityPortfolio.monthlyEquivalentRecurringTotal

    /** 全帳本月合計支出：固定承諾支出（分期＋築巢＋常態公益）＋ 本月純日常小帳總花費（不含自動帶入帳單避免重複計算） */
    val totalMonthlyOutflowWithDaily: Long
        get() = totalMonthlyOutflow + dailyExpensePortfolio.monthDailyExpenseTotal.coerceAtLeast(0L)

    /** 實際用於計算負擔比的月收入（統一取自多元收入投資組合之有效月收入） */
    val effectiveMonthlyIncomeForBurden: Long?
        get() = incomePortfolio.effectiveMonthlyIncome.takeIf { incomePortfolio.hasAnyIncome && it > 0L }

    /** 固定負擔比（分期＋築巢＋常態公益 ÷ 有效月收入，百分比 0.0..999.0）；未填收入則回傳 null */
    val monthlyBurdenRatioPercent: Double?
        get() {
            val income = effectiveMonthlyIncomeForBurden ?: return null
            return (totalMonthlyOutflow.toDouble() / income.toDouble()) * 100.0
        }

    /** 含日常全支出負擔比（固定承諾＋本月日常小帳 ÷ 有效月收入，百分比）；未填收入則回傳 null */
    val totalBurdenRatioWithDailyPercent: Double?
        get() {
            val income = effectiveMonthlyIncomeForBurden ?: return null
            return (totalMonthlyOutflowWithDaily.toDouble() / income.toDouble()) * 100.0
        }

    /** 預估本月全帳淨結餘（有效月收入 − 含日常全支出；負值代表本月總花費已透支）；未填收入則回傳 null */
    val estimatedMonthlyNetSurplus: Long?
        get() {
            val income = effectiveMonthlyIncomeForBurden ?: return null
            return income - totalMonthlyOutflowWithDaily
        }

    /** 預估本月儲蓄率（預估淨結餘 ÷ 有效月收入 × 100%，透支時可為負值）；未填收入則回傳 null */
    val estimatedSavingsRatePercent: Double?
        get() {
            val income = effectiveMonthlyIncomeForBurden ?: return null
            val surplus = estimatedMonthlyNetSurplus ?: return null
            return (surplus.toDouble() / income.toDouble()) * 100.0
        }

    /** 每日語錄額度（預設 10 句，支援 Firebase Remote Config 動態調整並限制於 1..50 安全區間） */
    val effectiveMaxDailyWhispers: Int
        get() = (maxDailyWhispersOverride ?: MAX_DAILY_SPRITE_WHISPERS)
            .coerceIn(
                AiModelConfig.MIN_SPRITE_MAX_DAILY_WHISPERS,
                AiModelConfig.MAX_SPRITE_MAX_DAILY_WHISPERS
            )
}

/**
 * 圓夢小精靈深度分析顧問介面（由 Data 層 FirebaseDreamSpriteAdvisor 透過 Server Prompt Templates 實作）。
 * 自 1.1.0 基準版本起全面採用結構化互動輸出（Structured Output），不再保留純文字串流舊介面。
 */
interface DreamSpriteAdvisor {
    /**
     * 產生可驅動互動 UI 的結構化財務洞察。
     */
    suspend fun generateStructuredInsight(
        snapshot: SpriteLedgerSnapshot,
        lens: SpriteInsightLens,
        analysisBundle: DebtAnalysisBundle,
        previousSpeech: String?,
        whatIfScenario: WhatIfScenario? = null,
        onStatusChunk: (String) -> Unit = {}
    ): StructuredSpriteInsight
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
 * 今日小精靈語錄輪播池儲存介面（一天最多保存 10 句，跨日自動重置）。
 */
interface SpriteDailyPoolStore {
    suspend fun loadPool(dateKey: String, languageTag: String): DailySpritePool
    suspend fun savePool(pool: DailySpritePool)
    suspend fun clearPool() = Unit
}

/**
 * 聖經智慧模式「跨日已引用經文章節黑名單」儲存介面（由 Data 層 PreferencesRepository 實作）。
 * 每次 Gemini 回覆後自動擷取剛引用過的章節並跨日保存（最多保留近期 10 則），讓 AI 自由選經文同時避開近期重複。
 */
interface BibleVerseHistoryStore {
    suspend fun loadRecentBibleRefs(): List<String>
    suspend fun saveRecentBibleRefs(refs: List<String>)
}
