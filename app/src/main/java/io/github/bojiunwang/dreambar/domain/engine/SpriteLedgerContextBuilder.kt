package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DebtAnalysisBundle
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.domain.model.ScopedLedgerAnalysis
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisThread
import io.github.bojiunwang.dreambar.domain.model.SpriteRuntimeConfig
import io.github.bojiunwang.dreambar.domain.model.SpriteScopeMode
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.WhatIfScenario
import java.text.NumberFormat
import java.util.Locale

/**
 * 檔案層級：Domain / 圓夢小精靈三層定額摘要與 Firebase Template 輸入建構器（純 Kotlin）
 * 套用模式：Builder Pattern（固定字數預算 `<= 6,500 chars` + Tier 3 反向修剪）
 *
 * 為什麼這樣設計（Why）：
 * 1. 將本機確定性聚合結果 [ScopedLedgerAnalysis] 壓縮為受 [MAX_DIGEST_CHARS] 保護的三層結構：
 *    Tier 1（範圍 KPI 與口徑聲明）、Tier 2（最多 12 行 `YYYY-MM` 矩陣）、
 *    Tier 3（分類明細、Top-K 消費、分期／房貸別名白名單與觸發器）。
 * 2. 若總長超額，僅依序修剪 Tier 3 次要區塊，不截斷 Tier 1、Tier 2 與 `[Record Alias Allowlist]`。
 * 3. 對所有使用者自填文字套用 [DebtInsightTriggerEngine.sanitizeNoteForCloud]，
 *    且不輸出 `counterpartyName`、`counterpartyBank` 與 `invoiceNumber`。
 */
object SpriteLedgerContextBuilder {

    const val MAX_DIGEST_CHARS = 6_500

    /** 組裝首輪範圍分析模板（`dream-sprite-scoped-v2` 家族）輸入變數 Map。 */
    fun buildScopedTemplateInputs(
        analysis: ScopedLedgerAnalysis,
        analysisBundle: DebtAnalysisBundle,
        runtimeConfig: SpriteRuntimeConfig,
        recentBibleRefs: List<String> = emptyList(),
        previousSpeechSummary: String? = null
    ): Map<String, Any> {
        val isEn = runtimeConfig.language == AppLanguage.EN
        val digest = buildScopedDigest(
            analysis = analysis,
            analysisBundle = analysisBundle,
            language = runtimeConfig.language
        )
        val safeCustomNote = SpriteStyleGuard.sanitizeCustomStyleNote(runtimeConfig.customStyleNote)
        val formattedBibleRefs = if (runtimeConfig.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM) {
            SpriteStyleGuard.formatRecentBibleRefs(recentBibleRefs, runtimeConfig.language)
        } else {
            ""
        }
        val priorityTriggers = analysisBundle.triggers
            .take(3)
            .joinToString("\n") { "- [${it.type.name} | alias=${it.recordAlias ?: "NONE"}] ${it.summaryForPrompt}" }

        return linkedMapOf(
            "language" to if (isEn) "en" else "zh-TW",
            "scopeLabel" to analysis.scopeLabel,
            "scopeMode" to analysis.scopeMode.name,
            "ledgerDigest" to digest,
            "voiceStyle" to runtimeConfig.voiceStyle.name,
            "customStyleNote" to safeCustomNote,
            "recentBibleRefs" to formattedBibleRefs,
            "priorityTriggers" to priorityTriggers,
            "previousSpeechSummary" to previousSpeechSummary.orEmpty().trim().take(520)
        )
    }

    /** 組裝多輪追問模板（`dream-sprite-followup-v1` 家族）輸入變數 Map（重用討論串錨定摘要）。 */
    fun buildFollowUpTemplateInputs(
        thread: SpriteAnalysisThread,
        runtimeConfig: SpriteRuntimeConfig,
        recentBibleRefs: List<String> = emptyList()
    ): Map<String, Any> {
        val isEn = runtimeConfig.language == AppLanguage.EN
        val safeCustomNote = SpriteStyleGuard.sanitizeCustomStyleNote(runtimeConfig.customStyleNote)
        val formattedBibleRefs = if (runtimeConfig.voiceStyle == SpriteVoiceStyle.BIBLE_WISDOM) {
            SpriteStyleGuard.formatRecentBibleRefs(recentBibleRefs, runtimeConfig.language)
        } else {
            ""
        }
        return linkedMapOf(
            "language" to if (isEn) "en" else "zh-TW",
            "scopeLabel" to thread.scopeLabel,
            "ledgerDigest" to thread.digestSnapshot,
            "voiceStyle" to runtimeConfig.voiceStyle.name,
            "customStyleNote" to safeCustomNote,
            "recentBibleRefs" to formattedBibleRefs
        )
    }

    /** 從當日已建立的討論串產生頭尾保留型避重摘要（取最近 5 串）。 */
    fun buildPreviousSpeechSummary(threads: List<SpriteAnalysisThread>): String? {
        if (threads.isEmpty()) return null
        return threads
            .takeLast(5)
            .mapNotNull { thread ->
                val normalized = thread.rootInsight.combinedPlainText
                    .replace(Regex("\\s+"), " ")
                    .trim()
                when {
                    normalized.isEmpty() -> null
                    normalized.length <= 110 -> normalized
                    else -> "${normalized.take(45)}…${normalized.takeLast(65)}"
                }
            }
            .joinToString(" / ")
            .takeIf { it.isNotBlank() }
    }

    /** 將本地 What-If 試算結果壓縮為 `<= 280` 字的一般追問提問句（Option A1）。 */
    fun formatWhatIfAsFollowUpQuestion(
        scenario: WhatIfScenario,
        isEn: Boolean
    ): String {
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        val text = when (scenario) {
            is WhatIfScenario.MortgageExtraPrepayment -> {
                val strategyLabel = if (scenario.strategy == PrepaymentStrategy.SHORTEN_TERM) {
                    if (isEn) "shorten term" else "縮短期數"
                } else {
                    if (isEn) "lower monthly payment" else "降低月付金"
                }
                if (isEn) {
                    "What-If prepay ${scenario.loanName}: extra NT$${fmt.format(scenario.extraAmount)} ($strategyLabel), " +
                        "interest saved NT$${fmt.format(scenario.interestSavedDelta)}, ${scenario.monthsSavedDelta} mos saved, " +
                        "penalty NT$${fmt.format(scenario.estimatedPenalty)}, net NT$${fmt.format(scenario.netBenefit)}. Risks?"
                } else {
                    "房貸提前還本試算「${scenario.loanName}」：多還 NT$${fmt.format(scenario.extraAmount)}（$strategyLabel），" +
                        "省息 NT$${fmt.format(scenario.interestSavedDelta)}、縮短 ${scenario.monthsSavedDelta} 個月、" +
                        "違約金 NT$${fmt.format(scenario.estimatedPenalty)}、淨效益 NT$${fmt.format(scenario.netBenefit)}。請幫我解讀風險與建議。"
                }
            }

            is WhatIfScenario.InstallmentPayoffPreview -> if (isEn) {
                "What-If pay off ${scenario.itemName}: remaining NT$${fmt.format(scenario.remainingAmount)}, " +
                    "frees NT$${fmt.format(scenario.freedMonthlyAmount)}/mo, outflow " +
                    "NT$${fmt.format(scenario.beforeTotalMonthlyOutflow)} -> NT$${fmt.format(scenario.afterTotalMonthlyOutflow)}. Worth doing?"
            } else {
                "結清分期試算「${scenario.itemName}」：剩餘 NT$${fmt.format(scenario.remainingAmount)}，" +
                    "每月釋放 NT$${fmt.format(scenario.freedMonthlyAmount)}，月支出 " +
                    "NT$${fmt.format(scenario.beforeTotalMonthlyOutflow)}→NT$${fmt.format(scenario.afterTotalMonthlyOutflow)}。請評估是否值得。"
            }

            is WhatIfScenario.NewInstallmentStressTest -> if (isEn) {
                "What-If new installment: NT$${fmt.format(scenario.simulatedTotalAmount)} / ${scenario.simulatedPeriods} mos, " +
                    "+NT$${fmt.format(scenario.monthlyDelta)}/mo, outflow " +
                    "NT$${fmt.format(scenario.beforeCombinedMonthlyOutflow)} -> NT$${fmt.format(scenario.afterCombinedMonthlyOutflow)}, " +
                    "payoff ${scenario.payoffMonthLabel}. Any strain?"
            } else {
                "新增分期試算：總額 NT$${fmt.format(scenario.simulatedTotalAmount)} 分 ${scenario.simulatedPeriods} 期，" +
                    "每月 +NT$${fmt.format(scenario.monthlyDelta)}，總月支出 " +
                    "NT$${fmt.format(scenario.beforeCombinedMonthlyOutflow)}→NT$${fmt.format(scenario.afterCombinedMonthlyOutflow)}，繳至 ${scenario.payoffMonthLabel}。壓力大嗎？"
            }
        }
        return text.take(SpriteFollowUpGuard.MAX_FOLLOW_UP_LENGTH)
    }

    /**
     * 建構受 [MAX_DIGEST_CHARS] 保護的三層定額帳本摘要。
     * Tier 1（KPI + Manifest）、Tier 2（月矩陣）與 `[Record Alias Allowlist]` 不會被截斷。
     */
    fun buildScopedDigest(
        analysis: ScopedLedgerAnalysis,
        analysisBundle: DebtAnalysisBundle,
        language: AppLanguage
    ): String {
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        val isEn = language == AppLanguage.EN

        // Tier 1: KPIs & Accounting Manifest
        val tier1 = buildString {
            appendLine("[Tier 1: Scope KPIs & Accounting Manifest]")
            appendLine("Reference Date: ${analysis.referenceDate}")
            appendLine("Scope: ${analysis.scopeLabel} (mode=${analysis.scopeMode.name}, months=${analysis.scope.monthCount})")
            appendLine(analysis.scopeManifest)
            appendLine("Total Outflow: NT$${fmt.format(analysis.totalOutflow)} | Monthly Avg: NT$${fmt.format(analysis.monthlyAverageOutflow)}")
            if (analysis.scopeMode == SpriteScopeMode.SINGLE_BANK) {
                val share = analysis.bankShareOfAllLedgerPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "N/A"
                val b = analysis.bankItemBreakdown
                appendLine("All-Ledger Same Period: NT$${fmt.format(analysis.allLedgerOutflowInScope)} | Bank Share: $share")
                appendLine(
                    "Bank Breakdown: DreamPlan=NT$${fmt.format(b.installmentTotal)}, " +
                        "CardDaily=NT$${fmt.format(b.cardDailyTotal)}, " +
                        "LinkedPay=NT$${fmt.format(b.linkedAccountDailyTotal)}, " +
                        "Mortgage=NT$${fmt.format(b.mortgageTotal)}, " +
                        "Charity=NT$${fmt.format(b.charityTotal)}"
                )
            } else {
                appendLine("Scoped Income: NT$${fmt.format(analysis.scopedIncomeTotal)}")
                analysis.monthlyAverageNetSurplus?.let {
                    appendLine("Monthly Avg Net Surplus: NT$${fmt.format(it)}")
                }
            }
            if (analysis.scopeMode == SpriteScopeMode.DEFAULT_CURRENT_MONTH) {
                val fixedRatio = analysis.fixedBurdenRatioPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "Unset"
                val totalRatio = analysis.totalBurdenRatioWithDailyPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "Unset"
                appendLine("Current-Month Fixed Outflow: NT$${fmt.format(analysis.currentMonthFixedOutflow)} | Fixed Burden Ratio: $fixedRatio")
                appendLine("Current-Month Daily Spent: NT$${fmt.format(analysis.currentMonthDailySpent)} | Total Burden Ratio (incl. Daily): $totalRatio")
                if (analysis.currentMonthDailyBudget > 0L) {
                    val dailyAllow = analysis.remainingDailyAllowance?.let { "NT$${fmt.format(it)}/day" } ?: "N/A"
                    appendLine("Cozy Target (Monthly Daily Budget): NT$${fmt.format(analysis.currentMonthDailyBudget)} | Remaining Daily Allowance: $dailyAllow")
                }
            }
        }.trimEnd()

        // Tier 2: Compact Monthly Matrix (max 12 rows)
        val tier2 = buildString {
            appendLine("[Tier 2: Monthly Matrix (YYYY-MM | total | inst | card | bankPay | mort | charity | cash)]")
            analysis.monthlyRows.takeLast(SpriteAnalysisScopeMaxRows).forEach { row ->
                appendLine(
                    "${row.yearMonth} | ${row.totalOutflow} | ${row.installmentOutflow} | " +
                        "${row.cardDailyOutflow} | ${row.bankPayDailyOutflow} | ${row.mortgageOutflow} | " +
                        "${row.charityOutflow} | ${row.cashDailyOutflow}"
                )
            }
        }.trimEnd()

        // Protected Alias Allowlist
        val allowlist = buildString {
            appendLine("[Record Alias Allowlist]")
            if (analysisBundle.aliases.isEmpty()) {
                appendLine("- NONE")
            } else {
                analysisBundle.aliases.forEach { entry ->
                    val safeName = DebtInsightTriggerEngine.sanitizeNoteForCloud(entry.displayName)
                    val safeSub = DebtInsightTriggerEngine.sanitizeNoteForCloud(entry.subtitle)
                    appendLine("- ${entry.alias} (${entry.recordType.name}): $safeName — $safeSub")
                }
            }
        }.trimEnd()

        // Tier 3 trimmable parts (highest priority first)
        var includeExamples = true
        var maxInstallments = 10
        var maxMortgages = 6
        var maxTopDaily = 5
        var includeHotspots = true
        var maxTriggers = 6

        fun assemble(): String {
            val parts = mutableListOf(tier1, tier2)

            val catText = buildString {
                appendLine("[Per-Category Breakdown]")
                if (analysis.categoryBreakdown.isEmpty()) {
                    appendLine("- None")
                } else {
                    analysis.categoryBreakdown.take(10).forEach { cat ->
                        val ex = if (includeExamples && cat.topExamples.isNotEmpty()) {
                            " [${cat.topExamples.joinToString(", ") { DebtInsightTriggerEngine.sanitizeNoteForCloud(it) }}]"
                        } else {
                            ""
                        }
                        appendLine("- ${cat.category}: NT$${fmt.format(cat.totalAmount)} (${cat.count})$ex")
                    }
                }
            }.trimEnd()
            parts += catText

            if (maxTopDaily > 0 && analysis.topDailyExpenses.isNotEmpty()) {
                parts += buildString {
                    appendLine("[Top Daily Expenses]")
                    analysis.topDailyExpenses.take(maxTopDaily).forEachIndexed { idx, item ->
                        val safeTitle = DebtInsightTriggerEngine.sanitizeNoteForCloud(item.expense.title)
                        val safeNote = DebtInsightTriggerEngine.sanitizeNoteForCloud(item.expense.notes)
                        val notePart = if (safeNote.isNotEmpty()) " ($safeNote)" else ""
                        val bankPart = item.canonicalBankName?.let { " [$it]" } ?: " [Cash]"
                        appendLine("- D${idx + 1}: ${item.expense.expenseDate} $safeTitle NT$${fmt.format(item.effectiveAmount)}$bankPart$notePart")
                    }
                }.trimEnd()
            }

            if (includeHotspots && analysis.highFrequencyHotspots.isNotEmpty()) {
                val safeHotspots = analysis.highFrequencyHotspots.map { DebtInsightTriggerEngine.sanitizeNoteForCloud(it) }
                parts += "[Frequent Hotspots]\n- ${safeHotspots.joinToString(", ")}"
            }

            if (maxInstallments > 0 && analysis.activeInstallmentsInScope.isNotEmpty()) {
                parts += buildString {
                    appendLine("[Dream Plan Installments in Scope]")
                    analysis.activeInstallmentsInScope.take(maxInstallments).forEach { item ->
                        val safeName = DebtInsightTriggerEngine.sanitizeNoteForCloud(item.itemName)
                        val safeNote = DebtInsightTriggerEngine.sanitizeNoteForCloud(item.notes)
                        val notePart = if (safeNote.isNotEmpty()) " ($safeNote)" else ""
                        appendLine("- $safeName [${item.bankName}] ${item.remainingPeriods}/${item.totalPeriods} NT$${fmt.format(item.currentPeriodAmount)}/mo$notePart")
                    }
                }.trimEnd()
            }

            if (maxMortgages > 0 && analysis.mortgagesInScope.isNotEmpty()) {
                parts += buildString {
                    appendLine("[Dream Nest Mortgages in Scope]")
                    analysis.mortgagesInScope.take(maxMortgages).forEach { loan ->
                        val safeName = DebtInsightTriggerEngine.sanitizeNoteForCloud(loan.loanName)
                        val safeNote = DebtInsightTriggerEngine.sanitizeNoteForCloud(loan.notes)
                        val notePart = if (safeNote.isNotEmpty()) " ($safeNote)" else ""
                        appendLine("- $safeName [${loan.bankName}] principal=NT$${fmt.format(loan.principalAmount)}$notePart")
                    }
                }.trimEnd()
            }

            parts += allowlist

            if (maxTriggers > 0 && analysisBundle.triggers.isNotEmpty()) {
                parts += buildString {
                    appendLine("[Deterministic On-Device Triggers]")
                    analysisBundle.triggers.take(maxTriggers).forEach { t ->
                        val label = if (isEn) t.summaryForPrompt else t.summaryForPrompt
                        appendLine("- severity=${t.severity} | ${t.type.name} | alias=${t.recordAlias ?: "NONE"} | $label")
                    }
                }.trimEnd()
            }

            return parts.joinToString("\n\n").trim()
        }

        // 依既定優先序反向修剪 Tier 3，永不截斷 Tier 1、Tier 2 與 Alias Allowlist
        var output = assemble()
        if (output.length > MAX_DIGEST_CHARS) {
            includeHotspots = false
            output = assemble()
        }
        if (output.length > MAX_DIGEST_CHARS) {
            maxTopDaily = 3
            output = assemble()
        }
        if (output.length > MAX_DIGEST_CHARS) {
            maxInstallments = 5
            maxMortgages = 3
            output = assemble()
        }
        if (output.length > MAX_DIGEST_CHARS) {
            includeExamples = false
            output = assemble()
        }
        if (output.length > MAX_DIGEST_CHARS) {
            maxTopDaily = 0
            maxInstallments = 0
            maxMortgages = 0
            maxTriggers = 2
            output = assemble()
        }
        return output
    }

    private const val SpriteAnalysisScopeMaxRows = 12
}
