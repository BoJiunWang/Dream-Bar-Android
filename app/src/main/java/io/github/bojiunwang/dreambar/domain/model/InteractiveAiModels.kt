package io.github.bojiunwang.dreambar.domain.model

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

/**
 * 檔案層級：Domain / 分期與房貸 AI 互動分析結構化模型、What-If 試算與學習歷程契約層
 * 套用模式：Value Objects + Sealed Domain Events + Dependency Inversion (`CoachLearningStore`)
 *
 * 為什麼這樣設計（Why）：
 * 1. 將「本地精算觸發器（DebtInsightTrigger）」、「Gemini Structured Output 結構（StructuredSpriteInsight）」、
 *    「原生 Slider What-If 試算結果（WhatIfScenario）」與「使用者決策學習歷程（AiInteractionLog / UserFinancialCoachProfile）」
 *    拆分為純不可變 Kotlin 模型，確保零數學幻覺、跨層解耦且易於單元測試。
 * 2. 提供純 `org.json` 序列化／反序列化，不額外引入額外編譯期外掛即可維持與既有專案一致的輕量架構。
 */

enum class DebtTriggerType {
    /** 剩餘 1~2 期即將畢業與下月／後月現金流解放日 */
    INSTALLMENT_GRADUATING_SOON,

    /** 房貸本金權狀或期數里程碑 */
    MORTGAGE_PRINCIPAL_MILESTONE,

    /** 房貸寬限期即將結束（6 個月內）的月付跳升懸崖預警 */
    MORTGAGE_GRACE_CLIFF_WARNING,

    /** 多筆分期集中或月支出負擔偏高（>= 50%） */
    INSTALLMENT_OVERLAP_PEAK,

    /** 存在有利息分期可優先檢視 */
    INTEREST_DRAG_ALERT,

    /** 今日或未來 5 天內銀行結帳日／繳款日／房貸扣款日 */
    BANK_BILLING_DUE_SOON,

    /** Phase 3 缺口：房貸尚未確認綁約期狀態 */
    DATA_GAP_MORTGAGE_LOCK_IN,

    /** Phase 3 缺口：0% 分期尚未確認是否無帳外手續費 */
    DATA_GAP_INSTALLMENT_ZERO_APR,

    /** 日常小帳月預算已超支（>= 100%） */
    DAILY_BUDGET_EXCEEDED,

    /** 日常小帳月預算達警戒線（80%–99%，附剩餘日均建議額度） */
    DAILY_BUDGET_WARNING,

    /** 本月日常花費較上月顯著激增（增幅 >= 25% 且增量 >= NT$2,000） */
    DAILY_SPEND_SURGE,

    /** 全帳現金流預警（含日常總支出已超支月收入，或含日常總支出負擔比 >= 85%） */
    TOTAL_CASHFLOW_DEFICIT
}

enum class TargetRecordType {
    NONE,
    INSTALLMENT,
    MORTGAGE,
    BANK,
    DAILY_EXPENSE
}

/**
 * 傳給 Gemini 的單次會話短別名映射（如 I1、M1、B1），避免外洩真實資料庫 UUID 並作為白名單防幻覺校驗。
 */
@Immutable
data class RecordAliasEntry(
    val alias: String,
    val recordType: TargetRecordType,
    val realRecordId: String,
    val displayName: String,
    val subtitle: String
)

/**
 * 本地 Kotlin 引擎確定性偵測出的財務洞察觸發事件。
 */
@Immutable
data class DebtInsightTrigger(
    val triggerId: String,
    val type: DebtTriggerType,
    val severity: Int,
    val recordType: TargetRecordType,
    val recordId: String?,
    val recordAlias: String?,
    val recordDisplayName: String?,
    val numericFacts: Map<String, Long> = emptyMap(),
    val dateFact: String? = null,
    val summaryForPrompt: String
)

/**
 * 單次分析前由本地引擎完整打包的確定性事實摘要包。
 */
@Immutable
data class DebtAnalysisBundle(
    val triggers: List<DebtInsightTrigger>,
    val aliases: List<RecordAliasEntry>,
    val ledgerFingerprint: String,
    val nextCashflowReleaseMonth: String?,
    val nextCashflowReleaseAmount: Long
) {
    fun resolveAlias(aliasOrId: String?): RecordAliasEntry? {
        if (aliasOrId.isNullOrBlank()) return null
        val cleaned = aliasOrId.trim()
        return aliases.firstOrNull { it.alias.equals(cleaned, ignoreCase = true) }
            ?: aliases.firstOrNull { it.realRecordId == cleaned }
    }
}

enum class FollowUpActionType {
    /** 本地預覽此分期繳完後的月支出降幅 */
    PREVIEW_PAYOFF_CASHFLOW,

    /** 展開原生 Slider：房貸提前還本省息沙盒 */
    OPEN_WHAT_IF_PREPAY,

    /** 展開原生 Slider：模擬新增一筆分期的壓力測試 */
    OPEN_WHAT_IF_NEW_ITEM,

    /** 跳轉並高亮帳本對應分期／房貸卡片 */
    FOCUS_RECORD,

    /** 切換下一個深度剖析視角再聽一段 */
    ASK_NEXT_ANGLE,

    /** 收合泡泡並一鍵跳轉至「帳本 → 日常小帳」檢視本月明細與預算 */
    OPEN_DAILY_EXPENSES
}

enum class GapFillType {
    MORTGAGE_LOCK_IN,
    INSTALLMENT_ZERO_APR
}

@Immutable
data class SpriteFollowUpChip(
    val chipId: String,
    val label: String,
    val actionType: FollowUpActionType,
    val targetRecordId: String? = null,
    val targetRecordType: TargetRecordType = TargetRecordType.NONE
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("chipId", chipId)
        put("label", label)
        put("actionType", actionType.name)
        if (!targetRecordId.isNullOrBlank()) put("targetRecordId", targetRecordId)
        put("targetRecordType", targetRecordType.name)
    }

    companion object {
        fun fromJsonObject(obj: JSONObject): SpriteFollowUpChip? {
            val label = obj.optString("label", "").trim().take(40)
            if (label.isEmpty()) return null
            val actionRaw = obj.optString("actionType", "").trim()
            val action = FollowUpActionType.entries.firstOrNull { it.name == actionRaw }
                ?: FollowUpActionType.ASK_NEXT_ANGLE
            val targetId = obj.optString("targetRecordId", "").trim().ifEmpty { null }
            val typeRaw = obj.optString("targetRecordType", TargetRecordType.NONE.name).trim()
            val targetType = TargetRecordType.entries.firstOrNull { it.name == typeRaw }
                ?: TargetRecordType.NONE
            val chipId = obj.optString("chipId", "").trim().ifEmpty { "chip_${label.hashCode()}" }
            return SpriteFollowUpChip(
                chipId = chipId,
                label = label,
                actionType = action,
                targetRecordId = targetId,
                targetRecordType = targetType
            )
        }
    }
}

@Immutable
data class SpriteMicroDecision(
    val questionKey: String,
    val prompt: String,
    val optionAKey: String,
    val optionALabel: String,
    val optionAFeedback: String,
    val optionBKey: String,
    val optionBLabel: String,
    val optionBFeedback: String
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("questionKey", questionKey)
        put("prompt", prompt)
        put("optionAKey", optionAKey)
        put("optionALabel", optionALabel)
        put("optionAFeedback", optionAFeedback)
        put("optionBKey", optionBKey)
        put("optionBLabel", optionBLabel)
        put("optionBFeedback", optionBFeedback)
    }

    companion object {
        fun fromJsonObject(obj: JSONObject?): SpriteMicroDecision? {
            if (obj == null) return null
            val prompt = obj.optString("prompt", "").trim()
            val aLabel = obj.optString("optionALabel", "").trim()
            val bLabel = obj.optString("optionBLabel", "").trim()
            if (prompt.isEmpty() || aLabel.isEmpty() || bLabel.isEmpty()) return null
            return SpriteMicroDecision(
                questionKey = obj.optString("questionKey", "decision_general").trim().ifEmpty { "decision_general" },
                prompt = prompt,
                optionAKey = obj.optString("optionAKey", "option_a").trim().ifEmpty { "option_a" },
                optionALabel = aLabel,
                optionAFeedback = obj.optString("optionAFeedback", "").trim(),
                optionBKey = obj.optString("optionBKey", "option_b").trim().ifEmpty { "option_b" },
                optionBLabel = bLabel,
                optionBFeedback = obj.optString("optionBFeedback", "").trim()
            )
        }
    }
}

@Immutable
data class SpriteGapFillPrompt(
    val gapType: GapFillType,
    val targetRecordId: String,
    val targetRecordName: String = "",
    val question: String,
    val quickChoices: List<String> = emptyList()
) {
    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("gapType", gapType.name)
        put("targetRecordId", targetRecordId)
        put("targetRecordName", targetRecordName)
        put("question", question)
        put("quickChoices", JSONArray().apply { quickChoices.forEach { put(it) } })
    }

    companion object {
        fun fromJsonObject(obj: JSONObject?): SpriteGapFillPrompt? {
            if (obj == null) return null
            val typeRaw = obj.optString("gapType", "").trim()
            val gapType = GapFillType.entries.firstOrNull { it.name == typeRaw } ?: return null
            val targetId = obj.optString("targetRecordId", "").trim()
            val question = obj.optString("question", "").trim()
            if (targetId.isEmpty() || question.isEmpty()) return null
            val arr = obj.optJSONArray("quickChoices")
            val choices = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val c = arr.optString(i, "").trim()
                        if (c.isNotEmpty()) add(c)
                    }
                }
            }
            return SpriteGapFillPrompt(
                gapType = gapType,
                targetRecordId = targetId,
                targetRecordName = obj.optString("targetRecordName", "").trim(),
                question = question,
                quickChoices = choices
            )
        }
    }
}

/**
 * Gemini Structured Output（或離線本地精算降級）所產出的互動卡片資料。
 */
@Immutable
data class StructuredSpriteInsight(
    val headline: String,
    val body: String,
    val mood: SpriteMood = SpriteMood.HAPPY,
    val highlightRecordType: TargetRecordType = TargetRecordType.NONE,
    val highlightRecordId: String? = null,
    val highlightRecordName: String? = null,
    val highlightCtaLabel: String? = null,
    val followUpChips: List<SpriteFollowUpChip> = emptyList(),
    val microDecision: SpriteMicroDecision? = null,
    val gapFillPrompt: SpriteGapFillPrompt? = null,
    val isOfflineLocalFallback: Boolean = false
) {
    /** 供避重與聖經章節擷取使用的純文字摘要 */
    val combinedPlainText: String
        get() = listOf(headline, body).filter { it.isNotBlank() }.joinToString("\n\n")

    fun toJsonObject(): JSONObject = JSONObject().apply {
        put("headline", headline)
        put("body", body)
        put("mood", mood.name)
        put("highlightRecordType", highlightRecordType.name)
        if (!highlightRecordId.isNullOrBlank()) put("highlightRecordId", highlightRecordId)
        if (!highlightRecordName.isNullOrBlank()) put("highlightRecordName", highlightRecordName)
        if (!highlightCtaLabel.isNullOrBlank()) put("highlightCtaLabel", highlightCtaLabel)
        put("followUpChips", JSONArray().apply { followUpChips.forEach { put(it.toJsonObject()) } })
        if (microDecision != null) put("microDecision", microDecision.toJsonObject())
        if (gapFillPrompt != null) put("gapFillPrompt", gapFillPrompt.toJsonObject())
        put("isOfflineLocalFallback", isOfflineLocalFallback)
    }

    companion object {
        fun fromJsonString(raw: String, bundle: DebtAnalysisBundle? = null): StructuredSpriteInsight? {
            if (raw.isBlank()) return null
            val trimmed = raw.trim()
            val candidate = if (trimmed.startsWith("{")) {
                trimmed
            } else {
                val start = trimmed.indexOf('{')
                val end = trimmed.lastIndexOf('}')
                if (start in 0 until end) trimmed.substring(start, end + 1) else return null
            }
            return runCatching {
                fromJsonObject(JSONObject(candidate), bundle)
            }.getOrNull()
        }

        fun fromJsonObject(obj: JSONObject, bundle: DebtAnalysisBundle? = null): StructuredSpriteInsight? {
            val headline = obj.optString("headline", "").trim()
            val body = obj.optString("body", "").trim()
            if (headline.isEmpty() && body.isEmpty()) return null

            val moodRaw = obj.optString("mood", SpriteMood.HAPPY.name).trim().uppercase()
            val mood = when (moodRaw) {
                "GENTLE_CARE", "ALERT" -> SpriteMood.GENTLE_CARE
                "THINKING" -> SpriteMood.THINKING
                "IDLE" -> SpriteMood.IDLE
                else -> SpriteMood.HAPPY
            }

            val rawHighlightType = TargetRecordType.entries.firstOrNull {
                it.name == obj.optString("highlightRecordType", TargetRecordType.NONE.name).trim().uppercase()
            } ?: TargetRecordType.NONE
            val rawHighlightId = obj.optString("highlightRecordId", "").trim().ifEmpty { null }
            val resolvedHighlight = if (bundle != null && rawHighlightId != null) {
                bundle.resolveAlias(rawHighlightId)
            } else {
                null
            }
            val isOverallDailyHighlight = rawHighlightType == TargetRecordType.DAILY_EXPENSE &&
                (rawHighlightId == null || rawHighlightId.equals("NONE", ignoreCase = true))
            // 白名單校驗：若有提供 bundle 且模型回傳的 ID 不在帳本白名單中，直接清空避免壞連結；
            // 若模型聚焦整體「日常小帳」且未指定單筆 ID（或為 NONE），則保留 DAILY_EXPENSE 供跳轉日常小帳頁
            val finalHighlightType = when {
                resolvedHighlight != null -> resolvedHighlight.recordType
                isOverallDailyHighlight -> TargetRecordType.DAILY_EXPENSE
                bundle == null && rawHighlightId != null -> rawHighlightType
                else -> TargetRecordType.NONE
            }
            val finalHighlightId = when {
                resolvedHighlight != null -> resolvedHighlight.realRecordId
                isOverallDailyHighlight -> null
                bundle == null -> rawHighlightId
                else -> null
            }
            val finalHighlightName = resolvedHighlight?.displayName
                ?: obj.optString("highlightRecordName", "").trim().ifEmpty { null }

            val chipsArr = obj.optJSONArray("followUpChips")
            val chips = buildList {
                if (chipsArr != null) {
                    for (i in 0 until chipsArr.length()) {
                        val chipObj = chipsArr.optJSONObject(i) ?: continue
                        val parsedChip = SpriteFollowUpChip.fromJsonObject(chipObj) ?: continue
                        val resolvedChipTarget = if (bundle != null && parsedChip.targetRecordId != null) {
                            bundle.resolveAlias(parsedChip.targetRecordId)
                        } else {
                            null
                        }
                        val resolvedChipType = when {
                            resolvedChipTarget != null -> resolvedChipTarget.recordType
                            parsedChip.actionType == FollowUpActionType.OPEN_DAILY_EXPENSES ->
                                TargetRecordType.DAILY_EXPENSE
                            else -> parsedChip.targetRecordType
                        }
                        add(
                            parsedChip.copy(
                                targetRecordId = resolvedChipTarget?.realRecordId
                                    ?: if (bundle == null) parsedChip.targetRecordId else null,
                                targetRecordType = resolvedChipType
                            )
                        )
                    }
                }
            }.take(3)

            val microDecision = SpriteMicroDecision.fromJsonObject(obj.optJSONObject("microDecision"))
            val rawGap = SpriteGapFillPrompt.fromJsonObject(obj.optJSONObject("gapFillPrompt"))
            val resolvedGap = rawGap?.let { gap ->
                if (bundle != null) {
                    val entry = bundle.resolveAlias(gap.targetRecordId) ?: return@let null
                    gap.copy(
                        targetRecordId = entry.realRecordId,
                        targetRecordName = entry.displayName
                    )
                } else {
                    gap
                }
            }

            return StructuredSpriteInsight(
                headline = headline.ifEmpty { body.take(22) },
                body = body.ifEmpty { headline },
                mood = mood,
                highlightRecordType = finalHighlightType,
                highlightRecordId = finalHighlightId,
                highlightRecordName = finalHighlightName,
                highlightCtaLabel = obj.optString("highlightCtaLabel", "").trim().ifEmpty { null },
                followUpChips = chips,
                microDecision = microDecision,
                gapFillPrompt = resolvedGap,
                isOfflineLocalFallback = obj.optBoolean("isOfflineLocalFallback", false)
            )
        }
    }
}

/**
 * 原生 Slider What-If 確定性試算結果模型。
 */
sealed interface WhatIfScenario {
    data class MortgageExtraPrepayment(
        val loanId: String,
        val loanName: String,
        val extraAmount: Long,
        val strategy: PrepaymentStrategy,
        val interestSavedDelta: Long,
        val monthsSavedDelta: Int,
        val beforeMonthlyPayment: Long,
        val afterMonthlyPayment: Long,
        val isInLockIn: Boolean,
        val estimatedPenalty: Long,
        val netBenefit: Long,
        val newPayoffYearMonth: String?
    ) : WhatIfScenario

    data class InstallmentPayoffPreview(
        val itemId: String,
        val itemName: String,
        val remainingAmount: Long,
        val freedMonthlyAmount: Long,
        val beforeTotalMonthlyOutflow: Long,
        val afterTotalMonthlyOutflow: Long,
        val beforeBurdenRatioPercent: Double?,
        val afterBurdenRatioPercent: Double?
    ) : WhatIfScenario

    data class NewInstallmentStressTest(
        val simulatedTotalAmount: Long,
        val simulatedPeriods: Int,
        val monthlyDelta: Long,
        val beforeCombinedMonthlyOutflow: Long,
        val afterCombinedMonthlyOutflow: Long,
        val beforeBurdenRatioPercent: Double?,
        val afterBurdenRatioPercent: Double?,
        val payoffMonthLabel: String
    ) : WhatIfScenario
}

/**
 * 使用者完整互動與決策歷程事件（持久化至 Room + Firestore）。
 */
enum class AiInteractionType {
    MICRO_DECISION,
    WHAT_IF_CONFIRMED,
    GAP_FILLED,
    FOLLOW_UP_CHIP_TAPPED,
    PERSONA_SELECTED
}

@Immutable
data class AiInteractionLog(
    val id: String,
    val type: AiInteractionType,
    val triggerType: DebtTriggerType? = null,
    val targetRecordType: TargetRecordType = TargetRecordType.NONE,
    val targetRecordId: String? = null,
    val questionKey: String,
    val selectedOptionKey: String,
    val selectedOptionLabel: String,
    val contextMetricsJson: String = "{}",
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * 由本地純 Kotlin 引擎從完整互動日誌蒸餾出的「使用者財務性格與陪跑學習畫像」。
 */
@Immutable
data class UserFinancialCoachProfile(
    val totalInteractions: Int = 0,
    val preferEmergencyFundCount: Int = 0,
    val preferPrepayMortgageCount: Int = 0,
    val preferClearInstallmentCount: Int = 0,
    val preferTreatSelfCount: Int = 0,
    val preferShortenTermCount: Int = 0,
    val preferReducePaymentCount: Int = 0,
    val preferredVoiceStyle: SpriteVoiceStyle = SpriteVoiceStyle.WARM_HUMOR,
    val recentDecisionBullets: List<String> = emptyList(),
    val learningVersion: Int = 0,
    val updatedAt: Long = 0L
) {
    val hasLearnedHistory: Boolean
        get() = totalInteractions > 0 || recentDecisionBullets.isNotEmpty()
}

/**
 * 互動學習歷程儲存與雲端同步介面（由 Repository 實作，支援完整記錄與一鍵重設）。
 */
interface CoachLearningStore {
    suspend fun loadLogs(): List<AiInteractionLog>
    suspend fun loadProfile(): UserFinancialCoachProfile
    suspend fun recordInteraction(log: AiInteractionLog, updatedProfile: UserFinancialCoachProfile): Result<Unit>
    suspend fun resetAllLearning(): Result<Unit>
}
