package io.github.bojiunwang.dreamprogress.domain.engine

import io.github.bojiunwang.dreamprogress.domain.model.BalancePoint
import io.github.bojiunwang.dreamprogress.domain.model.BankSetting
import io.github.bojiunwang.dreamprogress.domain.model.BankSummaryRow
import io.github.bojiunwang.dreamprogress.domain.model.DonutDimension
import io.github.bojiunwang.dreamprogress.domain.model.DonutSlice
import io.github.bojiunwang.dreamprogress.domain.model.FinancialSummary
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentItem
import io.github.bojiunwang.dreamprogress.domain.model.TimelineRange
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 檔案層級：Domain / 財務試算引擎層（java.time 現代化版本）
 * 套用模式：Strategy Pattern（依 DonutDimension 與 TimelineRange 切換分析維度）
 *
 * 為什麼這樣設計（Why）：
 * 1. 全面改用 `java.time.YearMonth` 與 `DateTimeFormatter` 取代舊式 `Calendar`。
 * 2. 完整支援首期不同金額與含利率總還款額，精確計算本月應繳、剩餘分期總額與未來曲線。
 */
object FinancialSummaryCalculator {

    private val PAYOFF_MONTH_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)
    private val AXIS_MONTH_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yy/MM", Locale.US)

    /**
     * 計算總覽頁 4 張 KPI 卡片與銀行彙整表資料。
     */
    fun calculateSummary(
        items: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        referenceMonth: YearMonth = YearMonth.now()
    ): FinancialSummary {
        val activeItems = items.filter { !it.isPaidOff }
        val paidOffCount = items.count { it.isPaidOff }

        val monthlyDueTotal = activeItems.sumOf { it.currentPeriodAmount }
        val remainingDebtTotal = activeItems.sumOf { it.remainingAmount }
        val totalOriginalAmount = items.sumOf { it.totalPayableAmount }
        val totalPaidAmount = items.sumOf { it.paidAmount }
        val overallProgress = if (totalOriginalAmount > 0L) {
            (totalPaidAmount.toFloat() / totalOriginalAmount.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

        // 計算預估全數繳清月份（取所有分期中最大剩餘期數）
        val maxRemaining = activeItems.maxOfOrNull { it.remainingPeriods } ?: 0
        val estimatedPayoffMonth = if (maxRemaining > 0) {
            referenceMonth.plusMonths((maxRemaining - 1).toLong()).format(PAYOFF_MONTH_FMT)
        } else {
            null
        }

        // 下月釋放金額：目前僅剩最後 1 期（remainingPeriods == 1）的分期月繳總和
        val nextMonthFreedAmount = activeItems
            .filter { it.remainingPeriods == 1 }
            .sumOf { it.currentPeriodAmount }

        // 銀行帳單彙整表
        val bankSettingMap = bankSettings.associateBy { it.bankName.trim() }
        val allBankNames = (items.map { it.bankName.trim() } + bankSettings.map { it.bankName.trim() })
            .filter { it.isNotBlank() }
            .distinct()

        val bankSummaryRows = allBankNames.map { bank ->
            val bankActive = activeItems.filter { it.bankName.trim() == bank }
            val setting = bankSettingMap[bank]
            BankSummaryRow(
                bankName = bank,
                activeCount = bankActive.size,
                monthlyDue = bankActive.sumOf { it.currentPeriodAmount },
                remainingTotal = bankActive.sumOf { it.remainingAmount },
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
            activeCount = activeItems.size,
            paidOffCount = paidOffCount,
            bankSummaryRows = bankSummaryRows
        )
    }

    /**
     * 依指定維度（銀行 / 分類 / 項目）計算甜甜圈圖分佈（以剩餘應繳金額為權重）。
     */
    fun calculateDonutSlices(
        items: List<InstallmentItem>,
        dimension: DonutDimension,
        categoryLabelProvider: (InstallmentItem) -> String
    ): List<DonutSlice> {
        val activeItems = items.filter { !it.isPaidOff && it.remainingAmount > 0L }
        if (activeItems.isEmpty()) return emptyList()

        val grouped: Map<String, Long> = when (dimension) {
            DonutDimension.BANK -> activeItems.groupBy { it.bankName }
                .mapValues { (_, list) -> list.sumOf { it.remainingAmount } }
            DonutDimension.CATEGORY -> activeItems.groupBy { categoryLabelProvider(it) }
                .mapValues { (_, list) -> list.sumOf { it.remainingAmount } }
            DonutDimension.ITEM -> activeItems.associate { item ->
                item.itemName to item.remainingAmount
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
     * 計算未來分期金額曲線與各月繳清里程碑節點。
     */
    fun calculateBalanceTimeline(
        items: List<InstallmentItem>,
        range: TimelineRange,
        referenceMonth: YearMonth = YearMonth.now()
    ): List<BalancePoint> {
        val activeItems = items.filter { !it.isPaidOff && it.remainingPeriods > 0 }
        if (activeItems.isEmpty()) return emptyList()

        val maxPeriods = activeItems.maxOf { it.remainingPeriods }
        val horizon = when (range) {
            TimelineRange.TWELVE_MONTHS -> minOf(12, maxPeriods + 1).coerceAtLeast(2)
            TimelineRange.FULL_HORIZON -> (maxPeriods + 1).coerceAtMost(60)
        }

        return (0 until horizon).map { offset ->
            val targetMonth = referenceMonth.plusMonths(offset.toLong())
            val label = targetMonth.format(AXIS_MONTH_FMT)

            // 第 offset 個月尚未繳清前之剩餘總額（精確反映首期不同金額）
            val remainingAtOffset = activeItems.sumOf { item ->
                val rem = (item.remainingPeriods - offset).coerceAtLeast(0)
                item.remainingAmountAt(rem)
            }

            // 該月份應繳金額
            val paymentAtOffset = activeItems.sumOf { item ->
                val rem = (item.remainingPeriods - offset).coerceAtLeast(0)
                item.paymentAmountAtRemaining(rem)
            }

            // 於此月剛好完成最後一期繳清之里程碑項目
            val milestones = activeItems
                .filter { it.remainingPeriods == offset }
                .map { it.itemName }

            BalancePoint(
                monthIndex = offset,
                monthLabel = label,
                remainingBalance = remainingAtOffset,
                monthlyPayment = paymentAtOffset,
                milestoneItems = milestones
            )
        }
    }
}
