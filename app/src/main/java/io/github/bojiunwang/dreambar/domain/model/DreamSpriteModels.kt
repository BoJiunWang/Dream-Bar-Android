package io.github.bojiunwang.dreambar.domain.model

import androidx.compose.runtime.Immutable
import org.json.JSONObject
import java.time.LocalDate

/**
 * 檔案層級：Domain / 圓夢小精靈 AI 深度分析模型、每日 10 句輪播池與遠端 Prompt 設定模型
 * 套用模式：Dependency Inversion Principle（純 Kotlin 介面隔離 AI 與本地儲存實作）+ Immutable State Models
 *
 * 為什麼這樣設計（Why）：
 * 1. 使用者無須打字互動，點擊童話城堡小精靈即跳出一段基於真實帳本（含今日銀行結帳／繳款日、各銀行尚欠分期）
 *    的深度財務分析悄悄話。
 * 2. 透過 `DailySpritePool` 與 `SpriteDailyPoolStore`，一天最多向 Gemini 產生 10 句不同角度深度語錄，
 *    滿額後自動於今日池內輪播（跨日歸零更新）。
 * 3. `SpritePromptConfig` 封裝從 GitHub Actions 發布的最新 Prompt JSON，讓提示詞無需發版即可熱更新。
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

/**
 * 由 GitHub `prompts/dream_sprite_prompt.json`（Schema v2 / v3）經 Action 發布之動態 Prompt 設定檔。
 * 集中管理系統主提示詞、六種語氣風格提示詞與四大分析視角提示詞，並支援結構化互動指引。
 */
@Immutable
data class SpritePromptConfig(
    val version: String,
    val assetName: String = "",
    val updatedAt: String = "",
    val maxDailyWhispers: Int = MAX_DAILY_SPRITE_WHISPERS,
    val systemPromptZh: String,
    val systemPromptEn: String,
    val structuredSystemPromptZh: String = "",
    val structuredSystemPromptEn: String = "",
    val voiceStylePromptsZh: Map<SpriteVoiceStyle, String> = emptyMap(),
    val voiceStylePromptsEn: Map<SpriteVoiceStyle, String> = emptyMap(),
    val lensPromptsZh: Map<SpriteInsightLens, String> = emptyMap(),
    val lensPromptsEn: Map<SpriteInsightLens, String> = emptyMap()
) {
    fun toJsonString(): String {
        val zhStyleObj = JSONObject().apply {
            voiceStylePromptsZh.forEach { (style, prompt) -> put(style.name, prompt) }
        }
        val enStyleObj = JSONObject().apply {
            voiceStylePromptsEn.forEach { (style, prompt) -> put(style.name, prompt) }
        }
        val zhLensObj = JSONObject().apply {
            lensPromptsZh.forEach { (lens, prompt) -> put(lens.name, prompt) }
        }
        val enLensObj = JSONObject().apply {
            lensPromptsEn.forEach { (lens, prompt) -> put(lens.name, prompt) }
        }
        return JSONObject().apply {
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("version", version)
            put("assetName", assetName)
            put("updatedAt", updatedAt)
            put("maxDailyWhispers", maxDailyWhispers)
            put("systemPromptZh", systemPromptZh)
            put("systemPromptEn", systemPromptEn)
            if (structuredSystemPromptZh.isNotBlank()) put("structuredSystemPromptZh", structuredSystemPromptZh)
            if (structuredSystemPromptEn.isNotBlank()) put("structuredSystemPromptEn", structuredSystemPromptEn)
            put("voiceStylePromptsZh", zhStyleObj)
            put("voiceStylePromptsEn", enStyleObj)
            put("lensPromptsZh", zhLensObj)
            put("lensPromptsEn", enLensObj)
        }.toString()
    }

    companion object {
        const val MIN_SUPPORTED_SCHEMA_VERSION = 2
        const val CURRENT_SCHEMA_VERSION = 3

        fun fromJsonString(raw: String, fallbackAssetName: String = ""): SpritePromptConfig? {
            if (raw.isBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                // Schema v2 起強制整合語氣風格 prompt，v1 舊版快取直接淘汰待自動同步更新
                if (obj.optInt("schemaVersion", 0) < MIN_SUPPORTED_SCHEMA_VERSION) return null

                val sysZh = obj.optString("systemPromptZh", "").trim()
                val sysEn = obj.optString("systemPromptEn", "").trim()
                if (sysZh.isEmpty() && sysEn.isEmpty()) return null

                val voiceZh = parseVoiceStyleMap(obj.optJSONObject("voiceStylePromptsZh"))
                val voiceEn = parseVoiceStyleMap(obj.optJSONObject("voiceStylePromptsEn"))
                if (voiceZh.isEmpty() && voiceEn.isEmpty()) return null

                val publishedVersion = obj.optString("publishedVersion", "").trim()
                val baseVersion = obj.optString("version", "").trim()
                val resolvedVersion = publishedVersion.ifBlank { baseVersion }.ifBlank { "remote" }
                val assetName = obj.optString("assetName", "").trim().ifBlank { fallbackAssetName }
                val updatedAt = obj.optString("updatedAt", "").trim()
                val maxDaily = obj.optInt("maxDailyWhispers", MAX_DAILY_SPRITE_WHISPERS).coerceIn(1, 50)

                SpritePromptConfig(
                    version = resolvedVersion,
                    assetName = assetName,
                    updatedAt = updatedAt,
                    maxDailyWhispers = maxDaily,
                    systemPromptZh = sysZh,
                    systemPromptEn = sysEn,
                    structuredSystemPromptZh = obj.optString("structuredSystemPromptZh", "").trim(),
                    structuredSystemPromptEn = obj.optString("structuredSystemPromptEn", "").trim(),
                    voiceStylePromptsZh = voiceZh,
                    voiceStylePromptsEn = voiceEn,
                    lensPromptsZh = parseLensMap(obj.optJSONObject("lensPromptsZh")),
                    lensPromptsEn = parseLensMap(obj.optJSONObject("lensPromptsEn"))
                )
            }.getOrNull()
        }

        private fun parseVoiceStyleMap(obj: JSONObject?): Map<SpriteVoiceStyle, String> {
            if (obj == null) return emptyMap()
            return buildMap {
                SpriteVoiceStyle.entries.forEach { style ->
                    val text = obj.optString(style.name, "").trim()
                    if (text.isNotEmpty()) {
                        put(style, text)
                    }
                }
            }
        }

        private fun parseLensMap(obj: JSONObject?): Map<SpriteInsightLens, String> {
            if (obj == null) return emptyMap()
            return buildMap {
                SpriteInsightLens.entries.forEach { lens ->
                    val text = obj.optString(lens.name, "").trim()
                    if (text.isNotEmpty()) {
                        put(lens, text)
                    }
                }
            }
        }
    }
}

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
    val monthlyIncomeBudget: Long?,
    val language: AppLanguage,
    val todayDate: LocalDate = LocalDate.now(),
    val promptConfig: SpritePromptConfig? = null,
    val voiceStyle: SpriteVoiceStyle = SpriteVoiceStyle.WARM_HUMOR,
    val customStyleNote: String = "",
    val recentBibleRefs: List<String> = emptyList(),
    val coachProfile: UserFinancialCoachProfile = UserFinancialCoachProfile(),
    val microDecisionAnsweredToday: Boolean = false,
    val recentAnsweredDecisionKeys: List<String> = emptyList()
) {
    /** 分期＋築巢＋常態愛心捐款（月均換算）每月合計固定支出 */
    val totalMonthlyOutflow: Long
        get() = installmentMonthlyDue +
            mortgagePortfolio.totalMonthlyPayment +
            charityPortfolio.monthlyEquivalentRecurringTotal

    /** 實際用於計算負擔比的月收入（優先採用多元收入摘要之有效月收入，兼容舊版單筆月預算） */
    val effectiveMonthlyIncomeForBurden: Long?
        get() = when {
            incomePortfolio.hasAnyIncome -> incomePortfolio.effectiveMonthlyIncome.takeIf { it > 0L }
            else -> monthlyIncomeBudget?.takeIf { it > 0L }
        }

    /** 若使用者有設定收入，計算月繳負擔比（百分比，0.0..999.0）；未填則回傳 null */
    val monthlyBurdenRatioPercent: Double?
        get() {
            val income = effectiveMonthlyIncomeForBurden ?: return null
            return (totalMonthlyOutflow.toDouble() / income.toDouble()) * 100.0
        }

    /** 實際生效之每日語錄上限（可由 GitHub Prompt 設定檔遠端調整，預設 10 句） */
    val effectiveMaxDailyWhispers: Int
        get() = promptConfig?.maxDailyWhispers?.coerceIn(1, 50) ?: MAX_DAILY_SPRITE_WHISPERS
}

/**
 * 圓夢小精靈深度分析顧問介面（由 Data 層 FirebaseDreamSpriteAdvisor 實作）。
 * 同時保留純文字串流介面（向下相容）與結構化互動輸出介面（Structured Output）。
 */
interface DreamSpriteAdvisor {
    suspend fun streamInsight(
        snapshot: SpriteLedgerSnapshot,
        lens: SpriteInsightLens,
        previousSpeech: String?,
        onChunk: (String) -> Unit
    ): String

    /**
     * 產生可驅動互動 UI 的結構化財務洞察。
     * 預設委派至 `streamInsight` 並平滑封裝，確保既有測試假物件零破壞相容。
     */
    suspend fun generateStructuredInsight(
        snapshot: SpriteLedgerSnapshot,
        lens: SpriteInsightLens,
        analysisBundle: DebtAnalysisBundle,
        previousSpeech: String?,
        whatIfScenario: WhatIfScenario? = null,
        onStatusChunk: (String) -> Unit = {}
    ): StructuredSpriteInsight {
        val raw = streamInsight(
            snapshot = snapshot,
            lens = lens,
            previousSpeech = previousSpeech,
            onChunk = onStatusChunk
        ).trim()
        val parsed = StructuredSpriteInsight.fromJsonString(raw, analysisBundle)
        if (parsed != null) return parsed
        val topTrigger = analysisBundle.triggers.firstOrNull()
        return StructuredSpriteInsight(
            headline = "",
            body = raw,
            mood = if ((snapshot.monthlyBurdenRatioPercent ?: 0.0) >= 50.0) SpriteMood.GENTLE_CARE else SpriteMood.HAPPY,
            highlightRecordType = topTrigger?.recordType ?: TargetRecordType.NONE,
            highlightRecordId = topTrigger?.recordId,
            highlightRecordName = topTrigger?.recordDisplayName
        )
    }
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
