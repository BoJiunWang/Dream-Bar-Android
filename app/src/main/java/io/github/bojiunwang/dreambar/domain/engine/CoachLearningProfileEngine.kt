package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.AiInteractionLog
import io.github.bojiunwang.dreambar.domain.model.AiInteractionType
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 檔案層級：Domain / 使用者完整互動歷程蒸餾學習引擎（Pure Kotlin）
 * 套用模式：Pure Aggregator + Token-Bounded Memory Distiller
 *
 * 為什麼這樣設計（Why）：
 * 1. 使用者每一次微決策選擇、What-If 試算確認、缺口補齊與教練人設偏好都會完整記錄至資料庫。
 * 2. 若把上百筆原始紀錄全塞進 Prompt 會造成 Token 爆炸與延遲；本引擎以純本地統計將完整歷程
 *    蒸餾成精簡結構化的 `UserFinancialCoachProfile`（< 180 字元摘要），零額外 LLM 成本即可讓 AI 越陪跑越懂你。
 */
object CoachLearningProfileEngine {

    private const val MAX_RECENT_BULLETS = 5
    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)

    /**
     * 從完整互動日誌清單重新計算最新的使用者財務性格畫像（支援增量寫入與重設驗證）。
     */
    fun distillProfile(
        logs: List<AiInteractionLog>,
        fallbackStyle: SpriteVoiceStyle = SpriteVoiceStyle.WARM_HUMOR
    ): UserFinancialCoachProfile {
        if (logs.isEmpty()) {
            return UserFinancialCoachProfile(preferredVoiceStyle = fallbackStyle)
        }

        val sorted = logs.sortedBy { it.createdAt }
        var emergencyCount = 0
        var prepayMortgageCount = 0
        var clearInstallmentCount = 0
        var treatSelfCount = 0
        var shortenTermCount = 0
        var reducePaymentCount = 0
        var latestStyle = fallbackStyle

        sorted.forEach { log ->
            val key = log.selectedOptionKey.lowercase(Locale.US)
            when {
                "emergency" in key || "buffer" in key || "save" in key -> emergencyCount++
                "prepay_mortgage" in key || "mortgage" in key -> prepayMortgageCount++
                "clear_installment" in key || "payoff_installment" in key -> clearInstallmentCount++
                "treat" in key || "reward" in key || "enjoy" in key -> treatSelfCount++
            }
            when {
                "shorten_term" in key -> shortenTermCount++
                "reduce_payment" in key -> reducePaymentCount++
            }
            if (log.type == AiInteractionType.PERSONA_SELECTED) {
                SpriteVoiceStyle.entries.firstOrNull { it.name.equals(log.selectedOptionKey, ignoreCase = true) }
                    ?.let { latestStyle = it }
            }
        }

        val highSignalLogs = sorted
            .filter {
                it.type == AiInteractionType.MICRO_DECISION ||
                    it.type == AiInteractionType.WHAT_IF_CONFIRMED ||
                    it.type == AiInteractionType.GAP_FILLED
            }
            .takeLast(MAX_RECENT_BULLETS)

        val bullets = highSignalLogs.map { log ->
            val dateStr = runCatching {
                Instant.ofEpochMilli(log.createdAt).atZone(ZoneId.systemDefault()).toLocalDate().format(DATE_FMT)
            }.getOrDefault("")
            val label = log.selectedOptionLabel.trim().take(36)
            if (dateStr.isNotEmpty()) "$dateStr: $label" else label
        }

        val latestUpdated = sorted.maxOf { it.createdAt }
        return UserFinancialCoachProfile(
            totalInteractions = sorted.size,
            preferEmergencyFundCount = emergencyCount,
            preferPrepayMortgageCount = prepayMortgageCount,
            preferClearInstallmentCount = clearInstallmentCount,
            preferTreatSelfCount = treatSelfCount,
            preferShortenTermCount = shortenTermCount,
            preferReducePaymentCount = reducePaymentCount,
            preferredVoiceStyle = latestStyle,
            recentDecisionBullets = bullets,
            learningVersion = sorted.size,
            updatedAt = latestUpdated
        )
    }

    /**
     * 產生注入 Gemini System Instruction 的超精簡學習記憶段（壓縮在 ~180 字元內）。
     */
    fun buildPromptMemorySummary(
        profile: UserFinancialCoachProfile,
        language: AppLanguage
    ): String {
        if (!profile.hasLearnedHistory) return ""

        val dominantCashflow = listOf(
            "emergency_fund" to profile.preferEmergencyFundCount,
            "prepay_mortgage" to profile.preferPrepayMortgageCount,
            "clear_installment" to profile.preferClearInstallmentCount,
            "balanced_treat" to profile.preferTreatSelfCount
        ).maxByOrNull { it.second }?.takeIf { it.second > 0 }?.first

        val dominantMortgage = when {
            profile.preferShortenTermCount > profile.preferReducePaymentCount -> "SHORTEN_TERM"
            profile.preferReducePaymentCount > profile.preferShortenTermCount -> "REDUCE_PAYMENT"
            else -> null
        }

        val recentText = profile.recentDecisionBullets.takeLast(3).joinToString("; ")
        return if (language == AppLanguage.EN) {
            buildString {
                append("Learned User Preferences (${profile.totalInteractions} past interactions): ")
                if (dominantCashflow != null) append("cashflowBias=$dominantCashflow; ")
                if (dominantMortgage != null) append("mortgagePrepayBias=$dominantMortgage; ")
                if (recentText.isNotBlank()) append("recent=[$recentText]")
            }.trim().take(240)
        } else {
            val biasZh = when (dominantCashflow) {
                "emergency_fund" -> "優先存緊急預備金"
                "prepay_mortgage" -> "優先提前還房貸省息"
                "clear_installment" -> "優先清償分期"
                "balanced_treat" -> "兼顧儲蓄與適度犒賞"
                else -> null
            }
            val mortZh = when (dominantMortgage) {
                "SHORTEN_TERM" -> "房貸偏好縮短期數"
                "REDUCE_PAYMENT" -> "房貸偏好降低月付"
                else -> null
            }
            buildString {
                append("使用者歷程學習記憶（累計 ${profile.totalInteractions} 次互動）：")
                if (biasZh != null) append("現金流偏好=$biasZh；")
                if (mortZh != null) append("$mortZh；")
                if (recentText.isNotBlank()) append("近期選擇=[$recentText]")
            }.trim().take(220)
        }
    }
}
