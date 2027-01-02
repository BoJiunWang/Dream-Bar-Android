package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DebtAnalysisBundle
import io.github.bojiunwang.dreambar.domain.model.DebtInsightTrigger
import io.github.bojiunwang.dreambar.domain.model.DebtTriggerType
import io.github.bojiunwang.dreambar.domain.model.GapFillType
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgagePrepayment
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.domain.model.RecordAliasEntry
import io.github.bojiunwang.dreambar.domain.model.ScopedLedgerAnalysis
import io.github.bojiunwang.dreambar.domain.model.SpriteGapFillPrompt
import io.github.bojiunwang.dreambar.domain.model.SpriteMood
import io.github.bojiunwang.dreambar.domain.model.SpriteRawLedgerInput
import io.github.bojiunwang.dreambar.domain.model.SpriteScopeMode
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import io.github.bojiunwang.dreambar.domain.model.TargetRecordType
import io.github.bojiunwang.dreambar.domain.model.WhatIfScenario
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToLong

/**
 * 檔案層級：Domain / 圓夢小精靈確定性觸發偵測、What-If 試算與範圍感知離線降級引擎（純 Kotlin）
 * 套用模式：Rule Engine + Deterministic Calculator + Session Alias Allowlist
 *
 * 為什麼這樣設計（Why）：
 * 1. 所有金額、期數、月負擔比、提前還本省息／違約金淨效益與新分期壓力測試皆由本地 Kotlin 計算，
 *    並依 [SpriteScopeMode] 分流觸發規則（僅在當月全帳執行安心額度與未來 5 天日曆提醒）。
 * 2. 當網路失敗、逾時或雲端 JSON 解析失敗時，回傳與當前分析範圍完全對齊的離線結構化洞察，
 *    不會把當月全帳數字誤報到自訂區間或單一銀行範圍。
 */
object DebtInsightTriggerEngine {

    private val YM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)
    private val PII_DIGIT_SEQ_REGEX = Regex("\\b\\d{8,19}\\b")

    /** 掃描範圍聚合結果 [analysis]，產出短別名白名單、排序後的觸發器與帳本指紋。 */
    fun analyze(
        analysis: ScopedLedgerAnalysis,
        input: SpriteRawLedgerInput,
        language: AppLanguage
    ): DebtAnalysisBundle {
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        val today = analysis.referenceDate
        val refYm = YearMonth.from(today)

        val aliases = mutableListOf<RecordAliasEntry>()
        val installmentAliasMap = mutableMapOf<String, String>()
        val mortgageAliasMap = mutableMapOf<String, String>()
        val dailyExpenseAliasMap = mutableMapOf<String, String>()

        analysis.activeInstallmentsInScope
            .sortedByDescending { it.remainingAmount }
            .take(10)
            .forEachIndexed { idx, item ->
                val alias = "I${idx + 1}"
                installmentAliasMap[item.id] = alias
                aliases += RecordAliasEntry(
                    alias = alias,
                    recordType = TargetRecordType.INSTALLMENT,
                    realRecordId = item.id,
                    displayName = sanitizeNoteForCloud(item.itemName),
                    subtitle = "${item.bankName} · ${item.remainingPeriods}/${item.totalPeriods}"
                )
            }

        analysis.mortgagesInScope
            .take(6)
            .forEachIndexed { idx, loan ->
                val alias = "M${idx + 1}"
                mortgageAliasMap[loan.id] = alias
                aliases += RecordAliasEntry(
                    alias = alias,
                    recordType = TargetRecordType.MORTGAGE,
                    realRecordId = loan.id,
                    displayName = sanitizeNoteForCloud(loan.loanName),
                    subtitle = "${loan.bankName} · NT$${fmt.format(loan.principalAmount)}"
                )
            }

        analysis.topDailyExpenses
            .take(5)
            .forEachIndexed { idx, item ->
                val alias = "D${idx + 1}"
                dailyExpenseAliasMap[item.expense.id] = alias
                val safeTitle = sanitizeNoteForCloud(item.expense.title).ifEmpty { item.expense.category }
                aliases += RecordAliasEntry(
                    alias = alias,
                    recordType = TargetRecordType.DAILY_EXPENSE,
                    realRecordId = item.expense.id,
                    displayName = safeTitle,
                    subtitle = "${item.expense.expenseDate} · NT$${fmt.format(item.effectiveAmount)}"
                )
            }

        val triggers = mutableListOf<DebtInsightTrigger>()

        when (analysis.scopeMode) {
            SpriteScopeMode.DEFAULT_CURRENT_MONTH -> {
                // 未來 5 天銀行結帳／繳款日
                input.bankSettings.forEach { bank ->
                    val due = DailyExpenseEngine.effectiveDayDate(refYm, bank.paymentDueDay)
                    val daysToDue = ChronoUnit.DAYS.between(today, due)
                    if (daysToDue in 0L..5L) {
                        triggers += DebtInsightTrigger(
                            triggerId = "bank_due_${bank.id}",
                            type = DebtTriggerType.BANK_BILLING_DUE_SOON,
                            severity = if (daysToDue <= 1L) 5 else 4,
                            recordType = TargetRecordType.BANK,
                            recordId = bank.id,
                            recordAlias = null,
                            recordDisplayName = bank.bankName,
                            numericFacts = mapOf("daysToDue" to daysToDue),
                            dateFact = due.toString(),
                            summaryForPrompt = "${bank.bankName} Due Day in $daysToDue day(s) ($due)"
                        )
                    }
                }

                // 當月日常安心額度檢查
                if (analysis.currentMonthDailyBudget > 0L) {
                    val ratio = analysis.currentMonthDailySpent.toDouble() / analysis.currentMonthDailyBudget.toDouble()
                    if (ratio >= 1.0) {
                        triggers += DebtInsightTrigger(
                            triggerId = "daily_budget_exceeded",
                            type = DebtTriggerType.DAILY_BUDGET_EXCEEDED,
                            severity = 5,
                            recordType = TargetRecordType.DAILY_EXPENSE,
                            recordId = null,
                            recordAlias = null,
                            recordDisplayName = if (language == AppLanguage.EN) "Daily Pocket" else "日常小帳",
                            numericFacts = mapOf(
                                "spent" to analysis.currentMonthDailySpent,
                                "budget" to analysis.currentMonthDailyBudget
                            ),
                            summaryForPrompt = "Cozy Target reached: NT$${fmt.format(analysis.currentMonthDailySpent)} / NT$${fmt.format(analysis.currentMonthDailyBudget)}"
                        )
                    } else if (ratio >= 0.8) {
                        triggers += DebtInsightTrigger(
                            triggerId = "daily_budget_warning",
                            type = DebtTriggerType.DAILY_BUDGET_WARNING,
                            severity = 4,
                            recordType = TargetRecordType.DAILY_EXPENSE,
                            recordId = null,
                            recordAlias = null,
                            recordDisplayName = if (language == AppLanguage.EN) "Daily Pocket" else "日常小帳",
                            numericFacts = mapOf(
                                "spent" to analysis.currentMonthDailySpent,
                                "budget" to analysis.currentMonthDailyBudget
                            ),
                            summaryForPrompt = "Cozy Target ${(ratio * 100).toInt()}%: NT$${fmt.format(analysis.currentMonthDailySpent)} / NT$${fmt.format(analysis.currentMonthDailyBudget)}"
                        )
                    }
                }

                // 即將畢業分期與缺口補齊
                analysis.activeInstallmentsInScope.filter { it.isAlmostDone }.forEach { item ->
                    triggers += DebtInsightTrigger(
                        triggerId = "grad_${item.id}",
                        type = DebtTriggerType.INSTALLMENT_GRADUATING_SOON,
                        severity = 4,
                        recordType = TargetRecordType.INSTALLMENT,
                        recordId = item.id,
                        recordAlias = installmentAliasMap[item.id],
                        recordDisplayName = item.itemName,
                        numericFacts = mapOf("remainingPeriods" to item.remainingPeriods.toLong(), "freedMonthly" to item.currentPeriodAmount),
                        summaryForPrompt = "${sanitizeNoteForCloud(item.itemName)} has ${item.remainingPeriods} period(s) left (NT$${fmt.format(item.currentPeriodAmount)}/mo)"
                    )
                }

                analysis.mortgagesInScope.firstOrNull { !it.lockInConfirmed }?.let { loan ->
                    triggers += DebtInsightTrigger(
                        triggerId = "gap_mort_${loan.id}",
                        type = DebtTriggerType.DATA_GAP_MORTGAGE_LOCK_IN,
                        severity = 2,
                        recordType = TargetRecordType.MORTGAGE,
                        recordId = loan.id,
                        recordAlias = mortgageAliasMap[loan.id],
                        recordDisplayName = loan.loanName,
                        summaryForPrompt = "Mortgage '${sanitizeNoteForCloud(loan.loanName)}' lock-in status not confirmed yet"
                    )
                }

                analysis.activeInstallmentsInScope.firstOrNull { !it.hasInterest && it.trueZeroAprConfirmed == null }?.let { item ->
                    triggers += DebtInsightTrigger(
                        triggerId = "gap_inst_${item.id}",
                        type = DebtTriggerType.DATA_GAP_INSTALLMENT_ZERO_APR,
                        severity = 2,
                        recordType = TargetRecordType.INSTALLMENT,
                        recordId = item.id,
                        recordAlias = installmentAliasMap[item.id],
                        recordDisplayName = item.itemName,
                        summaryForPrompt = "Installment '${sanitizeNoteForCloud(item.itemName)}' 0% APR fee status not confirmed yet"
                    )
                }
            }

            SpriteScopeMode.RANGE_FULL_LEDGER -> {
                val rows = analysis.monthlyRows
                if (rows.size >= 2) {
                    val last = rows.last()
                    val prev = rows[rows.lastIndex - 1]
                    val delta = last.totalOutflow - prev.totalOutflow
                    if (prev.totalOutflow > 0L && delta >= 2_000L && delta.toDouble() / prev.totalOutflow.toDouble() >= 0.25) {
                        triggers += DebtInsightTrigger(
                            triggerId = "range_spend_surge",
                            type = DebtTriggerType.DAILY_SPEND_SURGE,
                            severity = 4,
                            recordType = TargetRecordType.DAILY_EXPENSE,
                            recordId = null,
                            recordAlias = null,
                            recordDisplayName = analysis.scopeLabel,
                            numericFacts = mapOf("last" to last.totalOutflow, "prev" to prev.totalOutflow, "delta" to delta),
                            summaryForPrompt = "${last.yearMonth} total outflow rose +NT$${fmt.format(delta)} vs ${prev.yearMonth}"
                        )
                    }
                }
            }

            SpriteScopeMode.SINGLE_BANK -> {
                val share = analysis.bankShareOfAllLedgerPercent
                if (share != null && share >= 40.0) {
                    triggers += DebtInsightTrigger(
                        triggerId = "single_bank_concentration",
                        type = DebtTriggerType.INSTALLMENT_OVERLAP_PEAK,
                        severity = 3,
                        recordType = TargetRecordType.BANK,
                        recordId = null,
                        recordAlias = null,
                        recordDisplayName = analysis.scope.canonicalBankName,
                        summaryForPrompt = "${analysis.scope.canonicalBankName} accounts for ${String.format(Locale.US, "%.1f%%", share)} of total period outflow"
                    )
                }
            }
        }

        val graduating = analysis.activeInstallmentsInScope.filter { it.isAlmostDone }
        val freedAmount = graduating.sumOf { it.currentPeriodAmount }
        val nextReleaseMonth = if (freedAmount > 0L) refYm.plusMonths(1).format(YM_FMT) else null

        return DebtAnalysisBundle(
            triggers = triggers.sortedByDescending { it.severity },
            aliases = aliases,
            ledgerFingerprint = computeLedgerFingerprint(analysis),
            nextCashflowReleaseMonth = nextReleaseMonth,
            nextCashflowReleaseAmount = freedAmount
        )
    }

    /** 統一直接複用 [ScopedLedgerAnalysis.ledgerFingerprint]，確保跨層指紋完全一致。 */
    fun computeLedgerFingerprint(analysis: ScopedLedgerAnalysis): String = analysis.ledgerFingerprint

    /** 遮罩備註內疑似手機／身分證／卡號的連續長數字並截斷至 40 字元。 */
    fun sanitizeNoteForCloud(rawNote: String): String {
        val trimmed = rawNote.trim().replace(Regex("\\s+"), " ")
        if (trimmed.isEmpty()) return ""
        return PII_DIGIT_SEQ_REGEX.replace(trimmed, "[REDACTED]").take(40)
    }

    /** 原生 Slider 試算 1：房貸額外提前還本試算（直接複用 MortgageAmortizationEngine，並計入綁約違約金淨效益）。 */
    fun simulateMortgagePrepayment(
        loan: MortgageLoan,
        extraAmount: Long,
        strategy: PrepaymentStrategy,
        referenceDate: LocalDate = LocalDate.now()
    ): WhatIfScenario.MortgageExtraPrepayment {
        val schedule = MortgageAmortizationEngine.calculateSchedule(loan, referenceDate)
        val targetPeriod = schedule.currentPeriodIndex.coerceIn(1, loan.totalMonths)
        val safeExtra = extraAmount.coerceIn(0L, schedule.remainingPrincipal.coerceAtLeast(0L))
        val preview = if (safeExtra > 0L) {
            MortgageAmortizationEngine.previewPrepaymentImpact(
                loan = loan,
                candidate = MortgagePrepayment(
                    id = "whatif_preview",
                    targetPeriod = targetPeriod,
                    amount = safeExtra,
                    strategy = strategy
                ),
                referenceDate = referenceDate
            )
        } else {
            null
        }
        val inLockIn = loan.isCurrentlyInLockIn(schedule.paidPeriods)
        val penalty = if (inLockIn && loan.earlyPrepaymentPenaltyRate > 0.0 && safeExtra > 0L) {
            (safeExtra.toDouble() * loan.earlyPrepaymentPenaltyRate / 100.0).roundToLong().coerceAtLeast(0L)
        } else {
            0L
        }
        val savedInterest = preview?.interestSavedDelta ?: 0L
        return WhatIfScenario.MortgageExtraPrepayment(
            loanId = loan.id,
            loanName = loan.loanName,
            extraAmount = safeExtra,
            strategy = strategy,
            interestSavedDelta = savedInterest,
            monthsSavedDelta = preview?.monthsSavedDelta ?: 0,
            beforeMonthlyPayment = preview?.beforeMonthlyPayment ?: schedule.effectiveCurrentMonthPayment,
            afterMonthlyPayment = preview?.afterMonthlyPayment ?: schedule.effectiveCurrentMonthPayment,
            isInLockIn = inLockIn,
            estimatedPenalty = penalty,
            netBenefit = savedInterest - penalty,
            newPayoffYearMonth = preview?.newPayoffYearMonth ?: schedule.estimatedPayoffYearMonth
        )
    }

    /** 原生互動試算 2：預覽指定分期繳清後的月支出與負擔比變化。 */
    fun simulateInstallmentPayoff(
        item: InstallmentItem,
        analysis: ScopedLedgerAnalysis
    ): WhatIfScenario.InstallmentPayoffPreview {
        val freed = item.currentPeriodAmount
        val beforeOutflow = analysis.currentMonthFixedOutflow.takeIf { it > 0L } ?: analysis.totalOutflow
        val afterOutflow = (beforeOutflow - freed).coerceAtLeast(0L)
        val income = analysis.monthlyRows.lastOrNull()?.incomeTotal?.takeIf { it > 0L }
        return WhatIfScenario.InstallmentPayoffPreview(
            itemId = item.id,
            itemName = item.itemName,
            remainingAmount = item.remainingAmount,
            freedMonthlyAmount = freed,
            beforeTotalMonthlyOutflow = beforeOutflow,
            afterTotalMonthlyOutflow = afterOutflow,
            beforeBurdenRatioPercent = income?.let { beforeOutflow.toDouble() / it * 100.0 },
            afterBurdenRatioPercent = income?.let { afterOutflow.toDouble() / it * 100.0 }
        )
    }

    /** 原生 Slider 試算 3：模擬再新增一筆分期後的月支出增量與負擔比。 */
    fun simulateNewInstallment(
        simulatedTotalAmount: Long,
        simulatedPeriods: Int,
        analysis: ScopedLedgerAnalysis
    ): WhatIfScenario.NewInstallmentStressTest {
        val safePeriods = simulatedPeriods.coerceIn(1, 48)
        val safeTotal = simulatedTotalAmount.coerceAtLeast(0L)
        val monthlyDelta = if (safeTotal > 0L) {
            (safeTotal.toDouble() / safePeriods.toDouble()).roundToLong().coerceAtLeast(1L)
        } else {
            0L
        }
        val beforeCombined = analysis.totalOutflow
        val afterCombined = beforeCombined + monthlyDelta
        val income = analysis.monthlyRows.lastOrNull()?.incomeTotal?.takeIf { it > 0L }
        val payoffLabel = YearMonth.from(analysis.referenceDate).plusMonths(safePeriods.toLong()).format(YM_FMT)
        return WhatIfScenario.NewInstallmentStressTest(
            simulatedTotalAmount = safeTotal,
            simulatedPeriods = safePeriods,
            monthlyDelta = monthlyDelta,
            beforeCombinedMonthlyOutflow = beforeCombined,
            afterCombinedMonthlyOutflow = afterCombined,
            beforeBurdenRatioPercent = income?.let { beforeCombined.toDouble() / it * 100.0 },
            afterBurdenRatioPercent = income?.let { afterCombined.toDouble() / it * 100.0 },
            payoffMonthLabel = payoffLabel
        )
    }

    /**
     * 範圍感知的離線確定性降級洞察：嚴格使用 [analysis] 對應範圍的實際金額，
     * 避免把當月全帳數字誤報給自訂區間或單一銀行範圍。
     */
    fun buildOfflineFallbackInsight(
        analysis: ScopedLedgerAnalysis,
        bundle: DebtAnalysisBundle,
        language: AppLanguage
    ): StructuredSpriteInsight {
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        val isEn = language == AppLanguage.EN
        val top = bundle.triggers.firstOrNull()
        val gapTrigger = bundle.triggers.firstOrNull {
            it.type == DebtTriggerType.DATA_GAP_MORTGAGE_LOCK_IN ||
                it.type == DebtTriggerType.DATA_GAP_INSTALLMENT_ZERO_APR
        }
        val gapPrompt = gapTrigger?.let { buildLocalGapPrompt(it, isEn) }

        val (headline, body, followUps) = when (analysis.scopeMode) {
            SpriteScopeMode.SINGLE_BANK -> {
                val bank = analysis.scope.canonicalBankName.orEmpty()
                val share = analysis.bankShareOfAllLedgerPercent?.let { String.format(Locale.US, "%.1f%%", it) } ?: "—"
                val b = analysis.bankItemBreakdown
                val h = if (isEn) "$bank Summary Ready" else "$bank 區間摘要已就緒"
                val txt = if (isEn) {
                    "Across ${analysis.scopeLabel}, $bank total outflow is NT$${fmt.format(analysis.totalOutflow)} ($share of all spending). " +
                        "Dream Plan: NT$${fmt.format(b.installmentTotal)}, Card Daily: NT$${fmt.format(b.cardDailyTotal)}, " +
                        "Linked Pay: NT$${fmt.format(b.linkedAccountDailyTotal)}, Mortgage: NT$${fmt.format(b.mortgageTotal)}, Charity: NT$${fmt.format(b.charityTotal)}."
                } else {
                    "在 ${analysis.scopeLabel} 範圍內，$bank 總支出為 NT$${fmt.format(analysis.totalOutflow)}（佔同期全帳 $share）。" +
                        "其中夢想計畫分期 NT$${fmt.format(b.installmentTotal)}、刷卡日常 NT$${fmt.format(b.cardDailyTotal)}、" +
                        "連結帳戶轉帳與行動支付 NT$${fmt.format(b.linkedAccountDailyTotal)}、房貸 NT$${fmt.format(b.mortgageTotal)}、公益 NT$${fmt.format(b.charityTotal)}。"
                }
                val chips = if (isEn) {
                    listOf("Break down top expenses for $bank", "Compare months in this range")
                } else {
                    listOf("拆解 $bank 最大筆支出", "比較這段期間的月變化")
                }
                Triple(h, txt, chips)
            }

            SpriteScopeMode.RANGE_FULL_LEDGER -> {
                val h = if (isEn) "Multi-Month Summary Ready" else "區間帳務摘要已就緒"
                val txt = if (isEn) {
                    "Across ${analysis.scopeLabel}, total outflow is NT$${fmt.format(analysis.totalOutflow)} " +
                        "(avg NT$${fmt.format(analysis.monthlyAverageOutflow)}/mo). " +
                        "Scoped income is NT$${fmt.format(analysis.scopedIncomeTotal)}."
                } else {
                    "在 ${analysis.scopeLabel} 期間，全帳總支出為 NT$${fmt.format(analysis.totalOutflow)}" +
                        "（月均 NT$${fmt.format(analysis.monthlyAverageOutflow)}），區間收入合計 NT$${fmt.format(analysis.scopedIncomeTotal)}。"
                }
                val chips = if (isEn) {
                    listOf("Which category grew the most?", "Which month spent the highest?")
                } else {
                    listOf("哪個分類支出最高？", "哪一個月份花最多？")
                }
                Triple(h, txt, chips)
            }

            SpriteScopeMode.DEFAULT_CURRENT_MONTH -> {
                val fixedRatio = analysis.fixedBurdenRatioPercent?.let { String.format(Locale.US, "%.1f%%", it) }
                val totalRatio = analysis.totalBurdenRatioWithDailyPercent?.let { String.format(Locale.US, "%.1f%%", it) }
                val h = if (isEn) "This Month's Snapshot" else "本月全帳本地摘要"
                val txt = if (isEn) {
                    "Total outflow this month is NT$${fmt.format(analysis.totalOutflow)} " +
                        "(fixed commitments NT$${fmt.format(analysis.currentMonthFixedOutflow)}, Daily Pocket NT$${fmt.format(analysis.currentMonthDailySpent)})." +
                        if (fixedRatio != null && totalRatio != null) " Fixed burden: $fixedRatio; total burden: $totalRatio." else ""
                } else {
                    "本月全帳支出為 NT$${fmt.format(analysis.totalOutflow)}" +
                        "（固定承諾 NT$${fmt.format(analysis.currentMonthFixedOutflow)}、日常小帳 NT$${fmt.format(analysis.currentMonthDailySpent)}）。" +
                        if (fixedRatio != null && totalRatio != null) "固定負擔比 $fixedRatio，含日常總負擔比 $totalRatio。" else ""
                }
                val chips = if (isEn) {
                    listOf("Break down my top spending category", "How is my Cozy Target pace?")
                } else {
                    listOf("幫我拆解本月最大分類支出", "我的安心額度進度如何？")
                }
                Triple(h, txt, chips)
            }
        }

        return StructuredSpriteInsight(
            headline = headline,
            body = body,
            mood = if (top != null && top.severity >= 4) SpriteMood.GENTLE_CARE else SpriteMood.HAPPY,
            highlightRecordType = top?.recordType ?: TargetRecordType.NONE,
            highlightRecordId = top?.recordId,
            highlightRecordName = top?.recordDisplayName,
            highlightCtaLabel = top?.recordDisplayName?.let { name ->
                if (isEn) "Inspect $name" else "前往查看「$name」"
            },
            gapFillPrompt = gapPrompt,
            suggestedFollowUps = followUps,
            isOfflineLocalFallback = true
        )
    }

    fun buildLocalGapPrompt(trigger: DebtInsightTrigger, isEn: Boolean): SpriteGapFillPrompt? {
        val targetId = trigger.recordId ?: return null
        val name = trigger.recordDisplayName.orEmpty()
        return when (trigger.type) {
            DebtTriggerType.DATA_GAP_MORTGAGE_LOCK_IN -> SpriteGapFillPrompt(
                gapType = GapFillType.MORTGAGE_LOCK_IN,
                targetRecordId = targetId,
                targetRecordName = name,
                question = if (isEn) {
                    "Does '$name' have a prepayment lock-in period?"
                } else {
                    "「$name」目前有房貸提前還本綁約期嗎？（補齊後省息試算更準確）"
                },
                quickChoices = if (isEn) {
                    listOf("No lock-in", "2 yrs (1%)", "3 yrs (1%)")
                } else {
                    listOf("無綁約", "綁約 2 年 (1%)", "綁約 3 年 (1%)")
                }
            )
            DebtTriggerType.DATA_GAP_INSTALLMENT_ZERO_APR -> SpriteGapFillPrompt(
                gapType = GapFillType.INSTALLMENT_ZERO_APR,
                targetRecordId = targetId,
                targetRecordName = name,
                question = if (isEn) {
                    "Is '$name' true 0% APR with no extra handling fee?"
                } else {
                    "「$name」是真 0 利率（沒有額外分期手續費）嗎？"
                },
                quickChoices = if (isEn) {
                    listOf("True 0% APR", "Has handling fee")
                } else {
                    listOf("確認真 0 利率", "有額外手續費")
                }
            )
            else -> null
        }
    }
}
