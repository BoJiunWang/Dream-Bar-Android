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
     * 計算分期每月應繳金額曲線與各月繳清里程碑節點：
     * - TWELVE_MONTHS：自本月（offset = 0）起算未來 12 個月。
     * - FULL_HORIZON（完整期程）：自動回推至最早一筆分期之起始月份（含已繳期數與歷史已繳清項目），
     *   完整呈現從最一開始到全部繳清為止的每月應繳變化。
     */
    fun calculateBalanceTimeline(
        items: List<InstallmentItem>,
        range: TimelineRange,
        referenceMonth: YearMonth = YearMonth.now()
    ): List<BalancePoint> {
        val validItems = items.filter { it.totalPeriods > 0 }
        val activeItems = validItems.filter { !it.isPaidOff && it.remainingPeriods > 0 }

        if (range == TimelineRange.TWELVE_MONTHS && activeItems.isEmpty()) return emptyList()
        if (validItems.isEmpty()) return emptyList()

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
        if (spans.isEmpty()) return emptyList()

        val minOffset = when (range) {
            TimelineRange.TWELVE_MONTHS -> 0
            TimelineRange.FULL_HORIZON -> spans.minOf { it.startOffset }.coerceIn(-36, 0)
        }
        val maxEndOffset = spans.maxOf { it.startOffset + it.item.totalPeriods }
        val maxOffset = when (range) {
            TimelineRange.TWELVE_MONTHS -> minOf(11, maxEndOffset).coerceAtLeast(1)
            TimelineRange.FULL_HORIZON -> maxEndOffset.coerceIn(1, 60)
        }
        val safeMaxOffset = maxOf(maxOffset, minOffset + 1)

        return (minOffset..safeMaxOffset).map { offset ->
            val targetMonth = referenceMonth.plusMonths(offset.toLong())
            val label = targetMonth.format(AXIS_MONTH_FMT)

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
