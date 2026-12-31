package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DebtAnalysisBundle
import io.github.bojiunwang.dreambar.domain.model.DebtInsightTrigger
import io.github.bojiunwang.dreambar.domain.model.DebtTriggerType
import io.github.bojiunwang.dreambar.domain.model.FollowUpActionType
import io.github.bojiunwang.dreambar.domain.model.GapFillType
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgagePrepayment
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.domain.model.RecordAliasEntry
import io.github.bojiunwang.dreambar.domain.model.SpriteFollowUpChip
import io.github.bojiunwang.dreambar.domain.model.SpriteGapFillPrompt
import io.github.bojiunwang.dreambar.domain.model.SpriteLedgerSnapshot
import io.github.bojiunwang.dreambar.domain.model.SpriteMicroDecision
import io.github.bojiunwang.dreambar.domain.model.SpriteMood
import io.github.bojiunwang.dreambar.domain.model.StructuredSpriteInsight
import io.github.bojiunwang.dreambar.domain.model.TargetRecordType
import io.github.bojiunwang.dreambar.domain.model.WhatIfScenario
import java.security.MessageDigest
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 檔案層級：Domain / 分期與房貸確定性觸發偵測、What-If 試算與離線降級引擎（Pure Kotlin）
 * 套用模式：Rule Engine + Pure Deterministic Calculator + Session Alias Allowlist
 *
 * 為什麼這樣設計（Why）：
 * 1. 所有金額、剩餘期數、寬限期跳升懸崖、提前還本省息／縮短期數、違約金淨效益與新分期負擔比，
 *    100% 在本地以 Kotlin 精算完畢，徹底杜絕 LLM 數學幻覺。
 * 2. 產生短別名（I1、M1、B1）送給 Gemini，避免外洩資料庫 UUID 並防止模型憑空捏造 recordId。
 * 3. 當離線、逾時或今日額度用罄時，仍可根據本地 Trigger 直接產出結構化互動卡片與即時 Slider 試算。
 */
object DebtInsightTriggerEngine {

    private val YM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)
    private val PII_DIGIT_SEQ_REGEX = Regex("\\b\\d{8,19}\\b")

    /**
     * 掃描即時帳本快照，產出短別名白名單、排序後的確定性觸發器與帳本指紋。
     */
    fun analyze(snapshot: SpriteLedgerSnapshot): DebtAnalysisBundle {
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        val today = snapshot.todayDate
        val refYm = YearMonth.from(today)

        val aliases = mutableListOf<RecordAliasEntry>()
        val installmentAliasMap = mutableMapOf<String, String>()
        val mortgageAliasMap = mutableMapOf<String, String>()
        val dailyExpenseAliasMap = mutableMapOf<String, String>()

        snapshot.activeInstallments
            .sortedByDescending { it.remainingAmount }
            .take(18)
            .forEachIndexed { idx, item ->
                val alias = "I${idx + 1}"
                installmentAliasMap[item.id] = alias
                aliases += RecordAliasEntry(
                    alias = alias,
                    recordType = TargetRecordType.INSTALLMENT,
                    realRecordId = item.id,
                    displayName = item.itemName,
                    subtitle = "${item.bankName} · ${item.remainingPeriods}/${item.totalPeriods}"
                )
            }

        snapshot.mortgagePortfolio.loanSummaries
            .filter { !it.isPaidOff }
            .take(6)
            .forEachIndexed { idx, summary ->
                val alias = "M${idx + 1}"
                mortgageAliasMap[summary.loan.id] = alias
                aliases += RecordAliasEntry(
                    alias = alias,
                    recordType = TargetRecordType.MORTGAGE,
                    realRecordId = summary.loan.id,
                    displayName = summary.loan.loanName,
                    subtitle = "${summary.loan.bankName} · NT$${fmt.format(summary.effectiveCurrentMonthPayment)}/mo"
                )
            }

        // 本月日常小帳前 5 大單筆消費納入短別名白名單（D1–D5），並先經長數字脫敏處理
        val isEn = snapshot.language == AppLanguage.EN
        val topDailyExpenses = snapshot.dailyExpensePortfolio.dayGroups
            .asSequence()
            .flatMap { it.expenses.asSequence() }
            .filter { it.amount > 0L }
            .sortedByDescending { it.amount }
            .take(5)
            .toList()
        topDailyExpenses.forEachIndexed { idx, exp ->
            val alias = "D${idx + 1}"
            val safeTitle = sanitizeNoteForCloud(exp.title).ifEmpty {
                DailyExpenseCategory.displayLabel(exp.category, isEnglish = isEn)
            }
            val catLabel = DailyExpenseCategory.displayLabel(exp.category, isEnglish = isEn)
            dailyExpenseAliasMap[exp.id] = alias
            aliases += RecordAliasEntry(
                alias = alias,
                recordType = TargetRecordType.DAILY_EXPENSE,
                realRecordId = exp.id,
                displayName = safeTitle,
                subtitle = "$catLabel · ${DailyExpenseEngine.formatSignedTwd(exp.amount)} · ${exp.expenseDate.take(10)}"
            )
        }

        val triggers = mutableListOf<DebtInsightTrigger>()

        // 1. 即將畢業分期倒數（剩餘 1~2 期）與「現金流解放日」
        val graduating = snapshot.activeInstallments
            .filter { it.remainingPeriods in 1..2 }
            .sortedBy { it.remainingPeriods }
        var nextReleaseMonth: String? = null
        var nextReleaseAmount = 0L
        if (graduating.isNotEmpty()) {
            val nextMonthItems = graduating.filter { it.remainingPeriods == 1 }
            val releaseOffset = if (nextMonthItems.isNotEmpty()) 1L else 2L
            val releaseItems = if (nextMonthItems.isNotEmpty()) nextMonthItems else graduating
            nextReleaseMonth = refYm.plusMonths(releaseOffset).format(YM_FMT)
            nextReleaseAmount = releaseItems.sumOf { it.currentPeriodAmount }
            val leadItem = releaseItems.maxByOrNull { it.currentPeriodAmount } ?: releaseItems.first()
            triggers += DebtInsightTrigger(
                triggerId = "grad_${leadItem.id}",
                type = DebtTriggerType.INSTALLMENT_GRADUATING_SOON,
                severity = 3,
                recordType = TargetRecordType.INSTALLMENT,
                recordId = leadItem.id,
                recordAlias = installmentAliasMap[leadItem.id],
                recordDisplayName = leadItem.itemName,
                numericFacts = mapOf(
                    "freedMonthly" to nextReleaseAmount,
                    "graduatingCount" to releaseItems.size.toLong(),
                    "remainingPeriods" to leadItem.remainingPeriods.toLong()
                ),
                dateFact = nextReleaseMonth,
                summaryForPrompt = "[TRIGGER:INSTALLMENT_GRADUATING_SOON | alias=${installmentAliasMap[leadItem.id] ?: "NONE"}] " +
                    "${leadItem.itemName} (${leadItem.bankName}) has ${leadItem.remainingPeriods} period(s) left; " +
                    "cashflow release month=$nextReleaseMonth frees NT$${fmt.format(nextReleaseAmount)}/mo across ${releaseItems.size} item(s)."
            )
        }

        // 2. 房貸寬限期即將結束（<= 6 個月）月付懸崖預警
        snapshot.mortgagePortfolio.loanSummaries
            .filter { !it.isPaidOff && !it.isNotStarted && it.isInGracePeriod }
            .forEach { summary ->
                val loan = summary.loan
                val monthsUntilGraceEnd = (loan.gracePeriodMonths - summary.paidPeriods).coerceAtLeast(0)
                if (monthsUntilGraceEnd in 1..6) {
                    val afterGraceRow = summary.schedule.getOrNull(loan.gracePeriodMonths)
                    val currentPay = summary.effectiveCurrentMonthPayment
                    val postGracePay = afterGraceRow?.scheduledPayment ?: currentPay
                    val jumpDelta = (postGracePay - currentPay).coerceAtLeast(0L)
                    val cliffYm = afterGraceRow?.yearMonth ?: refYm.plusMonths(monthsUntilGraceEnd.toLong()).format(YM_FMT)
                    triggers += DebtInsightTrigger(
                        triggerId = "cliff_${loan.id}",
                        type = DebtTriggerType.MORTGAGE_GRACE_CLIFF_WARNING,
                        severity = 3,
                        recordType = TargetRecordType.MORTGAGE,
                        recordId = loan.id,
                        recordAlias = mortgageAliasMap[loan.id],
                        recordDisplayName = loan.loanName,
                        numericFacts = mapOf(
                            "monthsLeft" to monthsUntilGraceEnd.toLong(),
                            "beforeMonthly" to currentPay,
                            "afterMonthly" to postGracePay,
                            "jumpDelta" to jumpDelta
                        ),
                        dateFact = cliffYm,
                        summaryForPrompt = "[TRIGGER:MORTGAGE_GRACE_CLIFF_WARNING | alias=${mortgageAliasMap[loan.id] ?: "NONE"}] " +
                            "Mortgage '${loan.loanName}' grace period ends in $monthsUntilGraceEnd month(s) ($cliffYm): " +
                            "monthly payment jumps from NT$${fmt.format(currentPay)} to NT$${fmt.format(postGracePay)} (+NT$${fmt.format(jumpDelta)}/mo)."
                    )
                }
            }

        // 3. 房貸本金權狀／期數／省息里程碑
        snapshot.mortgagePortfolio.loanSummaries
            .filter { !it.isPaidOff && !it.isNotStarted }
            .forEach { summary ->
                val loan = summary.loan
                val ownedPct = (summary.ownershipProgress * 100f).roundToInt()
                val reachedMilestone = ownedPct >= 5 || summary.paidPeriods >= 12 || summary.totalInterestSaved >= 10_000L
                if (reachedMilestone) {
                    triggers += DebtInsightTrigger(
                        triggerId = "milestone_${loan.id}",
                        type = DebtTriggerType.MORTGAGE_PRINCIPAL_MILESTONE,
                        severity = 2,
                        recordType = TargetRecordType.MORTGAGE,
                        recordId = loan.id,
                        recordAlias = mortgageAliasMap[loan.id],
                        recordDisplayName = loan.loanName,
                        numericFacts = mapOf(
                            "ownedPercent" to ownedPct.toLong(),
                            "paidPeriods" to summary.paidPeriods.toLong(),
                            "interestSaved" to summary.totalInterestSaved,
                            "monthsSaved" to summary.monthsSaved.toLong()
                        ),
                        dateFact = summary.estimatedPayoffYearMonth,
                        summaryForPrompt = "[TRIGGER:MORTGAGE_PRINCIPAL_MILESTONE | alias=${mortgageAliasMap[loan.id] ?: "NONE"}] " +
                            "Mortgage '${loan.loanName}': owned=${ownedPct}%, paidPeriods=${summary.paidPeriods}/${loan.totalMonths}, " +
                            "interestSaved=NT$${fmt.format(summary.totalInterestSaved)}, monthsSaved=${summary.monthsSaved}."
                    )
                }
            }

        // 4. 月負擔過高（>= 50%）或多筆分期重疊壓力
        val burdenPct = snapshot.monthlyBurdenRatioPercent
        if (burdenPct != null && burdenPct >= 50.0) {
            val topItem = snapshot.activeInstallments.maxByOrNull { it.currentPeriodAmount }
            val topMortgage = snapshot.mortgagePortfolio.loanSummaries
                .filter { !it.isPaidOff && !it.isNotStarted }
                .maxByOrNull { it.effectiveCurrentMonthPayment }
            val useMortgage = (topMortgage?.effectiveCurrentMonthPayment ?: 0L) > (topItem?.currentPeriodAmount ?: 0L)
            triggers += DebtInsightTrigger(
                triggerId = "burden_peak",
                type = DebtTriggerType.INSTALLMENT_OVERLAP_PEAK,
                severity = 3,
                recordType = if (useMortgage) TargetRecordType.MORTGAGE else TargetRecordType.INSTALLMENT,
                recordId = if (useMortgage) topMortgage?.loan?.id else topItem?.id,
                recordAlias = if (useMortgage) mortgageAliasMap[topMortgage?.loan?.id] else installmentAliasMap[topItem?.id],
                recordDisplayName = if (useMortgage) topMortgage?.loan?.loanName else topItem?.itemName,
                numericFacts = mapOf(
                    "burdenPercent" to burdenPct.roundToLong(),
                    "totalMonthlyOutflow" to snapshot.totalMonthlyOutflow
                ),
                dateFact = refYm.format(YM_FMT),
                summaryForPrompt = "[TRIGGER:INSTALLMENT_OVERLAP_PEAK | alias=${
                    if (useMortgage) mortgageAliasMap[topMortgage?.loan?.id] ?: "NONE"
                    else installmentAliasMap[topItem?.id] ?: "NONE"
                }] Combined monthly outflow NT$${fmt.format(snapshot.totalMonthlyOutflow)} is ${
                    String.format(Locale.US, "%.1f", burdenPct)
                }% of monthly income budget (>=50% warning threshold)."
            )
        }

        // 5. 有息分期提醒
        val highestInterestItem = snapshot.activeInstallments
            .filter { it.hasInterest && it.totalInterestAmount > 0L }
            .maxByOrNull { it.totalInterestAmount }
        if (highestInterestItem != null) {
            triggers += DebtInsightTrigger(
                triggerId = "interest_${highestInterestItem.id}",
                type = DebtTriggerType.INTEREST_DRAG_ALERT,
                severity = 2,
                recordType = TargetRecordType.INSTALLMENT,
                recordId = highestInterestItem.id,
                recordAlias = installmentAliasMap[highestInterestItem.id],
                recordDisplayName = highestInterestItem.itemName,
                numericFacts = mapOf(
                    "totalInterest" to highestInterestItem.totalInterestAmount,
                    "remainingAmount" to highestInterestItem.remainingAmount
                ),
                summaryForPrompt = "[TRIGGER:INTEREST_DRAG_ALERT | alias=${installmentAliasMap[highestInterestItem.id] ?: "NONE"}] " +
                    "${highestInterestItem.itemName} carries APR=${
                        String.format(Locale.US, "%.2f", highestInterestItem.interestRate)
                    }% (totalInterest=NT$${fmt.format(highestInterestItem.totalInterestAmount)})."
            )
        }

        // 6. Phase 3 決策缺口偵測（房貸綁約期 / 分期真 0 利率）
        val unconfirmedMortgage = snapshot.mortgagePortfolio.loanSummaries
            .firstOrNull { !it.isPaidOff && !it.loan.lockInConfirmed }
        if (unconfirmedMortgage != null) {
            val loan = unconfirmedMortgage.loan
            triggers += DebtInsightTrigger(
                triggerId = "gap_lockin_${loan.id}",
                type = DebtTriggerType.DATA_GAP_MORTGAGE_LOCK_IN,
                severity = 1,
                recordType = TargetRecordType.MORTGAGE,
                recordId = loan.id,
                recordAlias = mortgageAliasMap[loan.id],
                recordDisplayName = loan.loanName,
                summaryForPrompt = "[TRIGGER:DATA_GAP_MORTGAGE_LOCK_IN | alias=${mortgageAliasMap[loan.id] ?: "NONE"}] " +
                    "Mortgage '${loan.loanName}' has no confirmed lock-in period yet; ask user via quick-choice gapFillPrompt before advising extra prepayment."
            )
        }

        val unconfirmedZeroApr = snapshot.activeInstallments
            .filter { !it.hasInterest && it.trueZeroAprConfirmed == null }
            .maxByOrNull { it.remainingAmount }
        if (unconfirmedZeroApr != null) {
            triggers += DebtInsightTrigger(
                triggerId = "gap_zeroapr_${unconfirmedZeroApr.id}",
                type = DebtTriggerType.DATA_GAP_INSTALLMENT_ZERO_APR,
                severity = 1,
                recordType = TargetRecordType.INSTALLMENT,
                recordId = unconfirmedZeroApr.id,
                recordAlias = installmentAliasMap[unconfirmedZeroApr.id],
                recordDisplayName = unconfirmedZeroApr.itemName,
                summaryForPrompt = "[TRIGGER:DATA_GAP_INSTALLMENT_ZERO_APR | alias=${installmentAliasMap[unconfirmedZeroApr.id] ?: "NONE"}] " +
                    "Installment '${unconfirmedZeroApr.itemName}' is marked 0% APR but trueZeroAprConfirmed is unset; optionally confirm if there was any hidden handling fee."
            )
        }

        // 7. 日常小帳月預算超支（>= 100%）或警戒（80%–99% 附剩餘日均零用金）
        val dp = snapshot.dailyExpensePortfolio
        val topDaily = topDailyExpenses.firstOrNull()
        val topDailyAlias = topDaily?.let { dailyExpenseAliasMap[it.id] }
        val topDailyName = topDaily?.let {
            sanitizeNoteForCloud(it.title).ifEmpty {
                DailyExpenseCategory.displayLabel(it.category, isEnglish = isEn)
            }
        }
        val dailyBudget = dp.monthlyBudget
        if (dp.hasBudget && dailyBudget != null) {
            val usagePct = (dp.budgetUsageRatio * 100f).roundToLong()
            when (dp.budgetStatus) {
                DailyBudgetStatus.EXCEEDED -> {
                    triggers += DebtInsightTrigger(
                        triggerId = "daily_budget_exceeded_${dp.selectedMonthKey}",
                        type = DebtTriggerType.DAILY_BUDGET_EXCEEDED,
                        severity = 3,
                        recordType = TargetRecordType.DAILY_EXPENSE,
                        recordId = topDaily?.id,
                        recordAlias = topDailyAlias,
                        recordDisplayName = topDailyName,
                        numericFacts = mapOf(
                            "monthTotal" to dp.monthDailyExpenseTotal,
                            "monthlyBudget" to dailyBudget,
                            "overBudgetAmount" to dp.overBudgetAmount,
                            "usagePercent" to usagePct
                        ),
                        dateFact = dp.selectedMonthKey.ifBlank { refYm.format(YM_FMT) },
                        summaryForPrompt = "[TRIGGER:DAILY_BUDGET_EXCEEDED | alias=${topDailyAlias ?: "NONE"}] " +
                            "Daily living expenses reached NT$${fmt.format(dp.monthDailyExpenseTotal)} (${usagePct}% of NT$${fmt.format(dailyBudget)} monthly budget, " +
                            "over by NT$${fmt.format(dp.overBudgetAmount)})."
                    )
                }

                DailyBudgetStatus.WARNING -> {
                    val dailyAllowance = dp.suggestedDailyAllowance ?: 0L
                    triggers += DebtInsightTrigger(
                        triggerId = "daily_budget_warning_${dp.selectedMonthKey}",
                        type = DebtTriggerType.DAILY_BUDGET_WARNING,
                        severity = 2,
                        recordType = TargetRecordType.DAILY_EXPENSE,
                        recordId = topDaily?.id,
                        recordAlias = topDailyAlias,
                        recordDisplayName = topDailyName,
                        numericFacts = mapOf(
                            "monthTotal" to dp.monthDailyExpenseTotal,
                            "monthlyBudget" to dailyBudget,
                            "remainingBudget" to dp.remainingBudget,
                            "remainingDays" to dp.remainingDaysInMonth.toLong(),
                            "suggestedDailyAllowance" to dailyAllowance,
                            "usagePercent" to usagePct
                        ),
                        dateFact = dp.selectedMonthKey.ifBlank { refYm.format(YM_FMT) },
                        summaryForPrompt = "[TRIGGER:DAILY_BUDGET_WARNING | alias=${topDailyAlias ?: "NONE"}] " +
                            "Daily living expenses used ${usagePct}% of monthly budget (NT$${fmt.format(dp.monthDailyExpenseTotal)} / NT$${fmt.format(dailyBudget)}): " +
                            "NT$${fmt.format(dp.remainingBudget)} left across ${dp.remainingDaysInMonth} remaining day(s) " +
                            "(suggested daily allowance NT$${fmt.format(dailyAllowance)}/day)."
                    )
                }

                else -> Unit
            }
        }

        // 8. 日常花費較上月顯著激增（上月有記帳、增量 >= NT$2,000 且增幅 >= 25%）
        if (dp.monthlyTrend.size >= 2) {
            val prevMonthPoint = dp.monthlyTrend[dp.monthlyTrend.size - 2]
            val currMonthPoint = dp.monthlyTrend.last()
            val prevTotal = prevMonthPoint.totalAmount
            val currTotal = currMonthPoint.totalAmount
            if (prevTotal > 0L && currTotal > prevTotal) {
                val delta = currTotal - prevTotal
                val deltaPct = (delta.toDouble() / prevTotal.toDouble()) * 100.0
                if (delta >= 2_000L && deltaPct >= 25.0) {
                    triggers += DebtInsightTrigger(
                        triggerId = "daily_spend_surge_${currMonthPoint.yearMonthKey}",
                        type = DebtTriggerType.DAILY_SPEND_SURGE,
                        severity = 2,
                        recordType = TargetRecordType.DAILY_EXPENSE,
                        recordId = topDaily?.id,
                        recordAlias = topDailyAlias,
                        recordDisplayName = topDailyName,
                        numericFacts = mapOf(
                            "currentMonthTotal" to currTotal,
                            "previousMonthTotal" to prevTotal,
                            "deltaAmount" to delta,
                            "deltaPercent" to deltaPct.roundToLong()
                        ),
                        dateFact = currMonthPoint.yearMonthKey,
                        summaryForPrompt = "[TRIGGER:DAILY_SPEND_SURGE | alias=${topDailyAlias ?: "NONE"}] " +
                            "Daily living expenses jumped +${String.format(Locale.US, "%.1f", deltaPct)}% (+NT$${fmt.format(delta)}) " +
                            "vs last month (${prevMonthPoint.yearMonthKey} NT$${fmt.format(prevTotal)} -> ${currMonthPoint.yearMonthKey} NT$${fmt.format(currTotal)})."
                    )
                }
            }
        }

        // 9. 全帳現金流預警（有設定月收入且本月有日常消費，含日常全支出透支或總支出負擔比 >= 85%）
        val totalBurdenWithDaily = snapshot.totalBurdenRatioWithDailyPercent
        val netSurplus = snapshot.estimatedMonthlyNetSurplus
        if (totalBurdenWithDaily != null && netSurplus != null && dp.monthDailyExpenseTotal > 0L) {
            if (netSurplus < 0L || totalBurdenWithDaily >= 85.0) {
                val deficitLabel = if (netSurplus < 0L) {
                    "over income by NT$${fmt.format(-netSurplus)}"
                } else {
                    "only NT$${fmt.format(netSurplus)} net surplus left"
                }
                triggers += DebtInsightTrigger(
                    triggerId = "total_cashflow_deficit_${refYm.format(YM_FMT)}",
                    type = DebtTriggerType.TOTAL_CASHFLOW_DEFICIT,
                    severity = 3,
                    recordType = TargetRecordType.DAILY_EXPENSE,
                    recordId = topDaily?.id,
                    recordAlias = topDailyAlias,
                    recordDisplayName = topDailyName,
                    numericFacts = mapOf(
                        "totalOutflowWithDaily" to snapshot.totalMonthlyOutflowWithDaily,
                        "fixedOutflow" to snapshot.totalMonthlyOutflow,
                        "dailySpend" to dp.monthDailyExpenseTotal,
                        "netSurplus" to netSurplus,
                        "totalBurdenPercent" to totalBurdenWithDaily.roundToLong()
                    ),
                    dateFact = refYm.format(YM_FMT),
                    summaryForPrompt = "[TRIGGER:TOTAL_CASHFLOW_DEFICIT | alias=${topDailyAlias ?: "NONE"}] " +
                        "Total monthly outflow including daily spend reached NT$${fmt.format(snapshot.totalMonthlyOutflowWithDaily)} " +
                        "(${String.format(Locale.US, "%.1f", totalBurdenWithDaily)}% of effective monthly income; $deficitLabel; " +
                        "fixed=NT$${fmt.format(snapshot.totalMonthlyOutflow)}, daily=NT$${fmt.format(dp.monthDailyExpenseTotal)})."
                )
            }
        }

        return DebtAnalysisBundle(
            triggers = triggers.sortedByDescending { it.severity },
            aliases = aliases,
            ledgerFingerprint = computeLedgerFingerprint(snapshot),
            nextCashflowReleaseMonth = nextReleaseMonth,
            nextCashflowReleaseAmount = nextReleaseAmount
        )
    }

    /**
     * 計算輕量帳本指紋，用於判斷快取是否有效（帳本無實質異動時切換人設／重開面板直接零 Token 命中快取）。
     */
    fun computeLedgerFingerprint(snapshot: SpriteLedgerSnapshot): String {
        val raw = buildString {
            append(snapshot.installmentActiveCount).append('|')
            append(snapshot.installmentMonthlyDue).append('|')
            append(snapshot.installmentRemainingDebt).append('|')
            append(snapshot.effectiveMonthlyIncomeForBurden ?: -1L).append('|')
            snapshot.activeInstallments.sortedBy { it.id }.forEach {
                append(it.id).append(':').append(it.remainingPeriods).append(':')
                    .append(it.trueZeroAprConfirmed).append(':').append(it.handlingFeeAmount).append(';')
            }
            snapshot.mortgagePortfolio.loanSummaries.sortedBy { it.loan.id }.forEach {
                append(it.loan.id).append(':').append(it.remainingPrincipal).append(':')
                    .append(it.loan.prepayments.size).append(':').append(it.loan.lockInConfirmed).append(':')
                    .append(it.loan.lockInPeriodMonths).append(';')
            }
            val cp = snapshot.charityPortfolio
            append("chr:").append(cp.activeRecurringCount).append(':')
                .append(cp.monthlyEquivalentRecurringTotal).append(':')
                .append(cp.lifetimeTotalAmount).append(':')
                .append(cp.currentStreakMonths).append(';')
            val ip = snapshot.incomePortfolio
            append("inc:").append(ip.fixedMonthlyTotal).append(':')
                .append(ip.currentMonthBonusTotal).append(':')
                .append(ip.includeBonusInBurdenRatio).append(':')
                .append(ip.records.size).append(';')
            // 納入日常小帳與信用卡日常刷卡彙整，確保記帳或修改日常預算後立即失效舊快取
            val dp = snapshot.dailyExpensePortfolio
            append("dexp:").append(dp.monthDailyExpenseTotal).append(':')
                .append(dp.monthDailyExpenseCount).append(':')
                .append(dp.monthlyBudget ?: -1L).append(':')
                .append(dp.activeRecurringCount).append(':')
                .append(dp.creditCardBankTotals.values.sum()).append(';')
        }
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            digest.take(8).joinToString("") { "%02x".format(it) }
        }.getOrElse { raw.hashCode().toString(16) }
    }

    /**
     * 遮罩備註內疑似手機／身分證／卡號的連續長數字並截斷至 40 字元，實現上雲前 PII 最小化。
     */
    fun sanitizeNoteForCloud(rawNote: String): String {
        val trimmed = rawNote.trim().replace(Regex("\\s+"), " ")
        if (trimmed.isEmpty()) return ""
        return PII_DIGIT_SEQ_REGEX.replace(trimmed, "[REDACTED]").take(40)
    }

    /**
     * 原生 Slider 試算 1：房貸額外提前還本精確試算（直接複用 MortgageAmortizationEngine，並計入綁約違約金淨效益）。
     */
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

    /**
     * 原生互動試算 2：預覽指定分期繳清後的下月總支出與負擔比變化。
     */
    fun simulateInstallmentPayoff(
        snapshot: SpriteLedgerSnapshot,
        installmentId: String
    ): WhatIfScenario.InstallmentPayoffPreview? {
        val item = snapshot.activeInstallments.firstOrNull { it.id == installmentId } ?: return null
        val freed = item.currentPeriodAmount
        val beforeOutflow = snapshot.totalMonthlyOutflow
        val afterOutflow = (beforeOutflow - freed).coerceAtLeast(0L)
        val income = snapshot.effectiveMonthlyIncomeForBurden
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

    /**
     * 原生 Slider 試算 3：模擬再新增一筆分期（總額與期數）後的月支出增量與預算負擔比。
     */
    fun simulateNewInstallment(
        snapshot: SpriteLedgerSnapshot,
        totalAmount: Long,
        periods: Int
    ): WhatIfScenario.NewInstallmentStressTest {
        val safePeriods = periods.coerceIn(1, 48)
        val safeTotal = totalAmount.coerceAtLeast(0L)
        val monthlyDelta = if (safeTotal > 0L) {
            (safeTotal.toDouble() / safePeriods.toDouble()).roundToLong().coerceAtLeast(1L)
        } else {
            0L
        }
        val beforeOutflow = snapshot.totalMonthlyOutflow
        val afterOutflow = beforeOutflow + monthlyDelta
        val income = snapshot.effectiveMonthlyIncomeForBurden
        val payoffYm = YearMonth.from(snapshot.todayDate).plusMonths(safePeriods.toLong()).format(YM_FMT)
        return WhatIfScenario.NewInstallmentStressTest(
            simulatedTotalAmount = safeTotal,
            simulatedPeriods = safePeriods,
            monthlyDelta = monthlyDelta,
            beforeCombinedMonthlyOutflow = beforeOutflow,
            afterCombinedMonthlyOutflow = afterOutflow,
            beforeBurdenRatioPercent = income?.let { beforeOutflow.toDouble() / it * 100.0 },
            afterBurdenRatioPercent = income?.let { afterOutflow.toDouble() / it * 100.0 },
            payoffMonthLabel = payoffYm
        )
    }

    /**
     * 當離線、逾時或無法連線至 Firebase AI Logic 時，完全由本地精算資料產出可點擊互動卡片。
     */
    fun buildOfflineFallbackInsight(
        snapshot: SpriteLedgerSnapshot,
        bundle: DebtAnalysisBundle
    ): StructuredSpriteInsight {
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        val isEn = snapshot.language == AppLanguage.EN
        val top = bundle.triggers.firstOrNull()
        val hasMortgage = snapshot.mortgagePortfolio.loanSummaries.any { !it.isPaidOff }
        val firstMortgage = snapshot.mortgagePortfolio.loanSummaries.firstOrNull { !it.isPaidOff }
        val firstInstallment = snapshot.activeInstallments.maxByOrNull { it.currentPeriodAmount }

        val headline = when (top?.type) {
            DebtTriggerType.DAILY_BUDGET_EXCEEDED -> if (isEn) {
                "Cozy Target Slightly Over by NT$${fmt.format(top.numericFacts["overBudgetAmount"] ?: 0L)}"
            } else {
                "本月安心額度小小超速 NT$${fmt.format(top.numericFacts["overBudgetAmount"] ?: 0L)}"
            }
            DebtTriggerType.TOTAL_CASHFLOW_DEFICIT -> {
                val surplus = top.numericFacts["netSurplus"] ?: 0L
                if (surplus < 0L) {
                    if (isEn) "Monthly Pace Slightly Above Income" else "本月全帳步調略高於收入，一起微調一下"
                } else {
                    if (isEn) {
                        "Total Pace at ${top.numericFacts["totalBurdenPercent"] ?: 85}% of Income"
                    } else {
                        "含日常全支出已達月收入 ${top.numericFacts["totalBurdenPercent"] ?: 85}%"
                    }
                }
            }
            DebtTriggerType.DAILY_BUDGET_WARNING -> if (isEn) {
                "Cozy Target at ${top.numericFacts["usagePercent"] ?: 80}%"
            } else {
                "安心額度已用 ${top.numericFacts["usagePercent"] ?: 80}%，放慢步調"
            }
            DebtTriggerType.DAILY_SPEND_SURGE -> if (isEn) {
                "Daily Spend Up ${top.numericFacts["deltaPercent"] ?: 25}% vs Last Mo"
            } else {
                "本月日常花費較上月增加 ${top.numericFacts["deltaPercent"] ?: 25}%"
            }
            DebtTriggerType.INSTALLMENT_GRADUATING_SOON -> if (isEn) {
                "Cashflow Relief Coming in ${top.dateFact ?: "Soon"}"
            } else {
                "${top.dateFact ?: "近期"}即將解放月現金流！"
            }
            DebtTriggerType.MORTGAGE_GRACE_CLIFF_WARNING -> if (isEn) {
                "Grace Warm-Up Wraps in ${top.numericFacts["monthsLeft"] ?: 0} Mo"
            } else {
                "暖身寬限期倒數 ${top.numericFacts["monthsLeft"] ?: 0} 期，準備起跑！"
            }
            DebtTriggerType.INSTALLMENT_OVERLAP_PEAK -> if (isEn) {
                "Fixed Monthly Pace at ${top.numericFacts["burdenPercent"] ?: 50}%"
            } else {
                "本月固定投入佔比 ${top.numericFacts["burdenPercent"] ?: 50}%，穩穩抓好節奏"
            }
            DebtTriggerType.MORTGAGE_PRINCIPAL_MILESTONE -> if (isEn) {
                "Dream Castle Progress Reached ${top.numericFacts["ownedPercent"] ?: 0}%!"
            } else {
                "夢想城堡權狀已達 ${top.numericFacts["ownedPercent"] ?: 0}%！"
            }
            else -> if (isEn) {
                "Local Ledger Quick Check"
            } else {
                "本地即時財務精算摘要"
            }
        }

        val dp = snapshot.dailyExpensePortfolio
        val netSurplus = snapshot.estimatedMonthlyNetSurplus
        val body = if (isEn) {
            buildString {
                append("Fixed monthly commitments are NT$${fmt.format(snapshot.totalMonthlyOutflow)} ")
                append("(Installments NT$${fmt.format(snapshot.installmentMonthlyDue)}, Dream Nest NT$${fmt.format(snapshot.mortgagePortfolio.totalMonthlyPayment)})")
                if (dp.monthDailyExpenseTotal > 0L) {
                    append(", plus NT$${fmt.format(dp.monthDailyExpenseTotal)} in daily expenses (total NT$${fmt.format(snapshot.totalMonthlyOutflowWithDaily)}).")
                } else {
                    append(".")
                }
                if (dp.suggestedDailyAllowance != null && dp.remainingDaysInMonth > 0) {
                    append("\n\nDaily budget has NT$${fmt.format(dp.remainingBudget)} left (~NT$${fmt.format(dp.suggestedDailyAllowance)}/day for ${dp.remainingDaysInMonth} days).")
                } else if (netSurplus != null) {
                    val surplusText = if (netSurplus >= 0L) {
                        "Estimated net surplus is NT$${fmt.format(netSurplus)}."
                    } else {
                        "Combined spend is NT$${fmt.format(-netSurplus)} over effective monthly income."
                    }
                    append("\n\n$surplusText")
                } else if (bundle.nextCashflowReleaseAmount > 0L) {
                    append("\n\nIn ${bundle.nextCashflowReleaseMonth}, finishing upcoming installments will free NT$${fmt.format(bundle.nextCashflowReleaseAmount)}/mo.")
                } else {
                    append("\n\nYou can still tap any chip below to inspect records or run instant offline What-If simulations.")
                }
            }
        } else {
            buildString {
                append("目前每月固定承諾支出為 NT$${fmt.format(snapshot.totalMonthlyOutflow)}")
                append("（分期 NT$${fmt.format(snapshot.installmentMonthlyDue)}、築巢房貸 NT$${fmt.format(snapshot.mortgagePortfolio.totalMonthlyPayment)}）")
                if (dp.monthDailyExpenseTotal > 0L) {
                    append("，加上本月日常小帳 NT$${fmt.format(dp.monthDailyExpenseTotal)}，全帳合計 NT$${fmt.format(snapshot.totalMonthlyOutflowWithDaily)}。")
                } else {
                    append("。")
                }
                if (dp.suggestedDailyAllowance != null && dp.remainingDaysInMonth > 0) {
                    append("\n\n本月安心額度尚餘 NT$${fmt.format(dp.remainingBudget)}，剩餘 ${dp.remainingDaysInMonth} 天建議日均 NT$${fmt.format(dp.suggestedDailyAllowance)} 以內。")
                } else if (netSurplus != null) {
                    val surplusText = if (netSurplus >= 0L) {
                        "預估本月全帳淨結餘約 NT$${fmt.format(netSurplus)}，點選下方晶片即可檢視細節或模擬試算！"
                    } else {
                        "本月全帳支出暫時高於有效收入 NT$${fmt.format(-netSurplus)}，可先點選日常小帳調整步調。"
                    }
                    append("\n\n$surplusText")
                } else if (bundle.nextCashflowReleaseAmount > 0L) {
                    append("\n\n預計於 ${bundle.nextCashflowReleaseMonth} 圓夢解鎖並釋放 NT$${fmt.format(bundle.nextCashflowReleaseAmount)}／月現金流，點選下方晶片即可原地精算或跳轉檢視！")
                } else {
                    append("\n\n目前為本地即時精算模式，你仍可直接點擊下方互動晶片檢視帳本或拖拉 What-If 滑桿試算。")
                }
            }
        }

        val isDailyTopTrigger = top?.type == DebtTriggerType.DAILY_BUDGET_EXCEEDED ||
            top?.type == DebtTriggerType.DAILY_BUDGET_WARNING ||
            top?.type == DebtTriggerType.DAILY_SPEND_SURGE ||
            top?.type == DebtTriggerType.TOTAL_CASHFLOW_DEFICIT

        val chips = buildList {
            if (isDailyTopTrigger && (dp.hasDailyExpensesInMonth || dp.hasBudget)) {
                add(
                    SpriteFollowUpChip(
                        chipId = "local_open_daily_expenses",
                        label = if (isEn) "Inspect Daily Spend" else "檢視日常小帳",
                        actionType = FollowUpActionType.OPEN_DAILY_EXPENSES,
                        targetRecordId = top.recordId,
                        targetRecordType = TargetRecordType.DAILY_EXPENSE
                    )
                )
            }
            if (firstInstallment != null) {
                add(
                    SpriteFollowUpChip(
                        chipId = "local_preview_payoff",
                        label = if (isEn) "Preview post-payoff" else "預覽繳完後月支出",
                        actionType = FollowUpActionType.PREVIEW_PAYOFF_CASHFLOW,
                        targetRecordId = firstInstallment.id,
                        targetRecordType = TargetRecordType.INSTALLMENT
                    )
                )
            }
            if (!isDailyTopTrigger && (dp.hasDailyExpensesInMonth || dp.hasBudget)) {
                add(
                    SpriteFollowUpChip(
                        chipId = "local_open_daily_expenses",
                        label = if (isEn) "Inspect Daily Spend" else "檢視日常小帳",
                        actionType = FollowUpActionType.OPEN_DAILY_EXPENSES,
                        targetRecordType = TargetRecordType.DAILY_EXPENSE
                    )
                )
            }
            if (hasMortgage && firstMortgage != null) {
                add(
                    SpriteFollowUpChip(
                        chipId = "local_whatif_prepay",
                        label = if (isEn) "What-If Prepayment" else "房貸提前還本試算",
                        actionType = FollowUpActionType.OPEN_WHAT_IF_PREPAY,
                        targetRecordId = firstMortgage.loan.id,
                        targetRecordType = TargetRecordType.MORTGAGE
                    )
                )
            }
            add(
                SpriteFollowUpChip(
                    chipId = "local_whatif_new",
                    label = if (isEn) "Check New Dream Pace" else "模擬新夢想節奏",
                    actionType = FollowUpActionType.OPEN_WHAT_IF_NEW_ITEM
                )
            )
        }.take(3)

        val gapTrigger = bundle.triggers.firstOrNull {
            it.type == DebtTriggerType.DATA_GAP_MORTGAGE_LOCK_IN ||
                it.type == DebtTriggerType.DATA_GAP_INSTALLMENT_ZERO_APR
        }
        val gapPrompt = gapTrigger?.let { buildLocalGapPrompt(it, isEn) }
        val needsGentleCare = (snapshot.monthlyBurdenRatioPercent ?: 0.0) >= 50.0 ||
            (snapshot.totalBurdenRatioWithDailyPercent ?: 0.0) >= 85.0 ||
            dp.budgetStatus == DailyBudgetStatus.EXCEEDED ||
            (netSurplus != null && netSurplus < 0L)

        return StructuredSpriteInsight(
            headline = headline,
            body = body,
            mood = if (needsGentleCare) SpriteMood.GENTLE_CARE else SpriteMood.HAPPY,
            highlightRecordType = top?.recordType ?: TargetRecordType.NONE,
            highlightRecordId = top?.recordId,
            highlightRecordName = top?.recordDisplayName,
            highlightCtaLabel = top?.recordDisplayName?.let { name ->
                if (isEn) "Inspect $name" else "前往查看「$name」"
            },
            followUpChips = chips,
            // 微決策題目與選項一律由 Gemini AI 依當下帳本動態生成，離線降級不顯示硬編碼靜態題目
            microDecision = null,
            gapFillPrompt = gapPrompt,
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
