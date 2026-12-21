package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BalancePoint
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BankSummaryRow
import io.github.bojiunwang.dreambar.domain.model.CharityPortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.DailyExpensePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.DonutDimension
import io.github.bojiunwang.dreambar.domain.model.DonutSlice
import io.github.bojiunwang.dreambar.domain.model.FinancialSummary
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgagePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.MortgageScheduleSummary
import io.github.bojiunwang.dreambar.domain.model.TimelineRange
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 檔案層級：Domain / 財務試算引擎層（java.time 現代化版本）
 * 套用模式：Strategy Pattern（依 DonutDimension 與 TimelineRange 切換分析維度）
 *
 * 為什麼這樣設計（Why）：
 * 1. 全面改用 `java.time.YearMonth` 與 `DateTimeFormatter` 取代舊式 `Calendar`。
 * 2. 完整支援首期不同金額、含利率總還款額，並可依使用者儀表板開關選擇性併入築巢房貸、愛心公益與日常記帳支出。
 * 3. 愛心公益與一般日常記帳均屬於生活消費而非負債，因此即使開啟併入也僅影響「本月應繳／總花費」與「信用卡銀行帳單彙整」，絕不計入剩餘欠款與清償進度。
 */
object FinancialSummaryCalculator {

    private val PAYOFF_MONTH_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)
    private val AXIS_MONTH_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yy/MM", Locale.US)

    /**
     * 計算總覽頁 4 張 KPI 卡片與銀行彙整表資料（可選擇性併入築巢房貸、愛心公益與日常記帳當月花費）。
     */
    fun calculateSummary(
        items: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        referenceMonth: YearMonth = YearMonth.now(),
        mortgagePortfolio: MortgagePortfolioSummary? = null,
        includeMortgages: Boolean = false,
        charityPortfolio: CharityPortfolioSummary? = null,
        includeDonations: Boolean = false,
        otherCharityBankLabel: String = "愛心公益",
        dailyExpensePortfolio: DailyExpensePortfolioSummary? = null,
        includeDailyExpenses: Boolean = false
    ): FinancialSummary {
        val activeItems = items.filter { !it.isPaidOff }
        val paidOffCount = items.count { it.isPaidOff }

        val activeMortgages = if (includeMortgages && mortgagePortfolio != null) {
            mortgagePortfolio.loanSummaries.filter { !it.isPaidOff }
        } else {
            emptyList()
        }
        val paidOffMortgages = if (includeMortgages && mortgagePortfolio != null) {
            mortgagePortfolio.paidOffLoanCount
        } else {
            0
        }

        // 若使用者開啟「計入本月應繳與帳單」，僅併入本月實際排程扣款的常態定額捐款
        val currentMonthCharityItems = if (includeDonations && charityPortfolio != null) {
            charityPortfolio.currentMonthRecurringDueItems
        } else {
            emptyList()
        }
        val currentMonthCharityTotal = if (includeDonations && charityPortfolio != null) {
            charityPortfolio.currentMonthRecurringDueTotal
        } else {
            0L
        }

        // 若使用者開啟「日常記帳併入總覽」，本月日常花費計入當月總應繳／總支出與刷卡銀行帳單，絕不影響負債與進度
        val currentMonthDailyTotal = if (includeDailyExpenses && dailyExpensePortfolio != null) {
            dailyExpensePortfolio.monthTotal
        } else {
            0L
        }
        val dailyCardTotalsByBank = if (includeDailyExpenses && dailyExpensePortfolio != null) {
            dailyExpensePortfolio.creditCardBankTotals
        } else {
            emptyMap()
        }
        val dailyCardCountsByBank = if (includeDailyExpenses && dailyExpensePortfolio != null) {
            dailyExpensePortfolio.creditCardBankCounts
        } else {
            emptyMap()
        }

        val monthlyDueTotal = activeItems.sumOf { it.currentPeriodAmount } +
            activeMortgages.sumOf { it.effectiveCurrentMonthPayment } +
            currentMonthCharityTotal +
            currentMonthDailyTotal
        // 愛心捐款與日常記帳皆非負債，絕不混入剩餘總欠款、總清償進度或預估繳清月份
        val remainingDebtTotal = activeItems.sumOf { it.remainingAmount } +
            activeMortgages.sumOf { it.remainingPrincipal }
        val totalOriginalAmount = items.sumOf { it.totalPayableAmount } +
            if (includeMortgages && mortgagePortfolio != null) mortgagePortfolio.totalOriginalPrincipal else 0L
        val totalPaidAmount = items.sumOf { it.paidAmount } +
            if (includeMortgages && mortgagePortfolio != null) mortgagePortfolio.totalPaidPrincipal else 0L
        val overallProgress = if (totalOriginalAmount > 0L) {
            (totalPaidAmount.toFloat() / totalOriginalAmount.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        // 計算預估全數繳清月份
        val maxRemaining = activeItems.maxOfOrNull { it.remainingPeriods } ?: 0
        val installmentPayoffMonth = if (maxRemaining > 0) {
            referenceMonth.plusMonths((maxRemaining - 1).toLong()).format(PAYOFF_MONTH_FMT)
        } else {
            null
        }
        val mortgagePayoffMonth = if (includeMortgages && mortgagePortfolio != null) {
            mortgagePortfolio.latestPayoffYearMonth
        } else {
            null
        }
        val estimatedPayoffMonth = listOfNotNull(installmentPayoffMonth, mortgagePayoffMonth).maxOrNull()

        // 下月釋放金額：目前僅剩最後 1 期（且已開始扣款）的分期或房貸月繳總和
        val nextMonthFreedAmount = activeItems
            .filter { it.remainingPeriods == 1 }
            .sumOf { it.currentPeriodAmount } +
            activeMortgages
                .filter { !it.isNotStarted && it.remainingPeriods == 1 }
                .sumOf { it.effectiveCurrentMonthPayment }

        // 銀行帳單彙整表（日常記帳僅信用卡且填寫銀行者歸戶，現金／行動支付／轉帳不列入銀行帳單）
        val bankSettingMap = bankSettings.associateBy { it.bankName.trim() }
        val charityByBank = currentMonthCharityItems.groupBy { computed ->
            computed.donation.bankName.trim().ifBlank { otherCharityBankLabel }
        }
        val allBankNames = (
            items.map { it.bankName.trim() } +
                bankSettings.map { it.bankName.trim() } +
                if (includeMortgages && mortgagePortfolio != null) {
                    mortgagePortfolio.loanSummaries.map { it.loan.bankName.trim() }
                } else {
                    emptyList()
                } +
                charityByBank.keys +
                dailyCardTotalsByBank.keys
            )
            .filter { it.isNotBlank() }
            .distinct()

        val bankSummaryRows = allBankNames.map { bank ->
            val bankActive = activeItems.filter { it.bankName.trim() == bank }
            val bankMortgages = activeMortgages.filter { it.loan.bankName.trim() == bank }
            val bankCharities = charityByBank[bank].orEmpty()
            val bankDailyCardAmount = dailyCardTotalsByBank[bank] ?: 0L
            val bankDailyCardCount = dailyCardCountsByBank[bank] ?: 0
            val setting = bankSettingMap[bank]
            BankSummaryRow(
                bankName = bank,
                activeCount = bankActive.size + bankMortgages.size + bankCharities.size + bankDailyCardCount,
                monthlyDue = bankActive.sumOf { it.currentPeriodAmount } +
                    bankMortgages.sumOf { it.effectiveCurrentMonthPayment } +
                    bankCharities.sumOf { it.currentMonthScheduledDue } +
                    bankDailyCardAmount,
                remainingTotal = bankActive.sumOf { it.remainingAmount } +
                    bankMortgages.sumOf { it.remainingPrincipal },
                statementClosingDay = setting?.statementClosingDay,
                paymentDueDay = setting?.paymentDueDay
            )
        }.sortedWith(
            compareByDescending<BankSummaryRow> { it.remainingTotal }
                .thenByDescending { it.monthlyDue }
                .thenBy { it.bankName }
        )

        return FinancialSummary(
            monthlyDueTotal = monthlyDueTotal,
            remainingDebtTotal = remainingDebtTotal,
            totalOriginalAmount = totalOriginalAmount,
            totalPaidAmount = totalPaidAmount,
            overallProgress = overallProgress,
            estimatedPayoffMonth = estimatedPayoffMonth,
            nextMonthFreedAmount = nextMonthFreedAmount,
            activeCount = activeItems.size + activeMortgages.size,
            paidOffCount = paidOffCount + paidOffMortgages,
            bankSummaryRows = bankSummaryRows
        )
    }

    /**
     * 依指定維度（銀行 / 分類 / 項目）計算甜甜圈圖分佈（以剩餘金額為權重，可選擇性併入築巢房貸）。
     */
    fun calculateDonutSlices(
        items: List<InstallmentItem>,
        dimension: DonutDimension,
        categoryLabelProvider: (InstallmentItem) -> String,
        mortgageSummaries: List<MortgageScheduleSummary> = emptyList(),
        includeMortgages: Boolean = false,
        mortgageCategoryLabel: String = "築巢進度"
    ): List<DonutSlice> {
        val activeItems = items.filter { !it.isPaidOff && it.remainingAmount > 0L }
        val activeMortgages = if (includeMortgages) {
            mortgageSummaries.filter { !it.isPaidOff && it.remainingPrincipal > 0L }
        } else {
            emptyList()
        }
        if (activeItems.isEmpty() && activeMortgages.isEmpty()) return emptyList()

        val grouped = LinkedHashMap<String, Long>()
        fun addAmount(key: String, amount: Long) {
            if (amount <= 0L) return
            grouped[key] = (grouped[key] ?: 0L) + amount
        }

        when (dimension) {
            DonutDimension.BANK -> {
                activeItems.forEach { addAmount(it.bankName, it.remainingAmount) }
                activeMortgages.forEach { addAmount(it.loan.bankName, it.remainingPrincipal) }
            }
            DonutDimension.CATEGORY -> {
                activeItems.forEach { addAmount(categoryLabelProvider(it), it.remainingAmount) }
                activeMortgages.forEach { addAmount(mortgageCategoryLabel, it.remainingPrincipal) }
            }
            DonutDimension.ITEM -> {
                activeItems.forEach { addAmount(it.itemName, it.remainingAmount) }
                activeMortgages.forEach { addAmount(it.loan.loanName, it.remainingPrincipal) }
            }
        }

        val sortedEntries = grouped.entries.sortedByDescending { it.value }
        val total = sortedEntries.sumOf { it.value }.coerceAtLeast(1L)

        // 若項目過多，前 7 項獨立顯示，其餘合併為其他以保持視覺清晰
        val maxSlices = 7
        val consolidated = if (sortedEntries.size > maxSlices) {
            val top = sortedEntries.take(maxSlices - 1).map { it.key to it.value }
            val restSum = sortedEntries.drop(maxSlices - 1).sumOf { it.value }
            top + ("..." to restSum)
        } else {
            sortedEntries.map { it.key to it.value }
        }

        return consolidated.mapIndexed { index, (label, amount) ->
            DonutSlice(
                label = label,
                amount = amount,
                percentage = amount.toFloat() / total.toFloat(),
                colorIndex = index
            )
        }
    }

    /**
     * 計算分期（及選擇性併入之築巢房貸）每月應繳金額曲線與各月圓夢里程碑節點。
     */
    fun calculateBalanceTimeline(
        items: List<InstallmentItem>,
        range: TimelineRange,
        referenceMonth: YearMonth = YearMonth.now(),
        mortgageSummaries: List<MortgageScheduleSummary> = emptyList(),
        includeMortgages: Boolean = false
    ): List<BalancePoint> {
        val validItems = items.filter { it.totalPeriods > 0 }
        val activeItems = validItems.filter { !it.isPaidOff && it.remainingPeriods > 0 }
        val activeMortgages = if (includeMortgages) {
            mortgageSummaries.filter { !it.isPaidOff && it.schedule.isNotEmpty() }
        } else {
            emptyList()
        }

        if (range == TimelineRange.TWELVE_MONTHS && activeItems.isEmpty() && activeMortgages.isEmpty()) {
            return emptyList()
        }
        if (validItems.isEmpty() && activeMortgages.isEmpty()) return emptyList()

        data class TimelineItemSpan(
            val item: InstallmentItem,
            val startOffset: Int
        )

        val spans: List<TimelineItemSpan> = when (range) {
            TimelineRange.TWELVE_MONTHS -> activeItems.map { item ->
                TimelineItemSpan(item = item, startOffset = -item.paidPeriods)
            }
            TimelineRange.FULL_HORIZON -> validItems.mapNotNull { item ->
                if (!item.isPaidOff && item.remainingPeriods > 0) {
                    TimelineItemSpan(item = item, startOffset = -item.paidPeriods)
                } else {
                    val purchaseYm = parsePurchaseYearMonth(item.purchaseDate) ?: return@mapNotNull null
                    val diff = java.time.temporal.ChronoUnit.MONTHS.between(referenceMonth, purchaseYm).toInt()
                    val clampedStart = diff.coerceAtMost(-item.totalPeriods)
                    TimelineItemSpan(item = item, startOffset = clampedStart)
                }
            }
        }

        val mortgageRowMaps: List<Pair<MortgageScheduleSummary, Map<String, io.github.bojiunwang.dreambar.domain.model.MortgagePeriodRow>>> =
            activeMortgages.map { summary ->
                summary to summary.schedule.associateBy { it.yearMonth }
            }

        val minOffset = when (range) {
            TimelineRange.TWELVE_MONTHS -> 0
            TimelineRange.FULL_HORIZON -> {
                val instMin = spans.minOfOrNull { it.startOffset } ?: 0
                instMin.coerceIn(-36, 0)
            }
        }
        val instMaxEnd = spans.maxOfOrNull { it.startOffset + it.item.totalPeriods } ?: 0
        val mortgageMaxEnd = activeMortgages.maxOfOrNull { summary ->
            // 若房貸尚未撥款（起始日在未來），結束月偏移量需加上延後撥款的月數，避免曲線提前截斷
            val lastYm = summary.schedule.lastOrNull()?.yearMonth?.let { parsePurchaseYearMonth(it) }
            if (lastYm != null) {
                (java.time.temporal.ChronoUnit.MONTHS.between(referenceMonth, lastYm).toInt() + 1)
                    .coerceAtLeast(summary.remainingPeriods)
            } else {
                summary.remainingPeriods
            }
        } ?: 0
        val maxEndOffset = maxOf(instMaxEnd, mortgageMaxEnd)
        val maxOffset = when (range) {
            TimelineRange.TWELVE_MONTHS -> minOf(11, maxEndOffset).coerceAtLeast(1)
            TimelineRange.FULL_HORIZON -> maxEndOffset.coerceIn(1, 60)
        }
        val safeMaxOffset = maxOf(maxOffset, minOffset + 1)

        return (minOffset..safeMaxOffset).map { offset ->
            val targetMonth = referenceMonth.plusMonths(offset.toLong())
            val label = targetMonth.format(AXIS_MONTH_FMT)
            val targetYmKey = targetMonth.format(PAYOFF_MONTH_FMT)

            var remainingAtOffset = 0L
            var paymentAtOffset = 0L
            val milestones = mutableListOf<String>()

            spans.forEach { (item, startOffset) ->
                val periodIdx = offset - startOffset
                if (periodIdx in 0 until item.totalPeriods) {
                    val rem = item.totalPeriods - periodIdx
                    remainingAtOffset += item.remainingAmountAt(rem)
                    paymentAtOffset += item.paymentAmountAtRemaining(rem)
                } else if (periodIdx == item.totalPeriods) {
                    milestones += item.itemName
                }
            }

            mortgageRowMaps.forEach { (summary, rowByYm) ->
                val row = rowByYm[targetYmKey]
                if (row != null) {
                    remainingAtOffset += row.endingPrincipal
                    paymentAtOffset += row.actualBankPayment ?: row.scheduledPayment
                    if (row.period == summary.actualPayoffPeriods) {
                        milestones += summary.loan.loanName
                    }
                }
            }

            BalancePoint(
                monthIndex = offset,
                monthLabel = label,
                remainingBalance = remainingAtOffset,
                monthlyPayment = paymentAtOffset,
                milestoneItems = milestones
            )
        }
    }

    private fun parsePurchaseYearMonth(rawDate: String): YearMonth? {
        val trimmed = rawDate.trim()
        if (trimmed.length < 7) return null
        return runCatching {
            YearMonth.parse(trimmed.take(7), PAYOFF_MONTH_FMT)
        }.getOrNull()
    }
}
