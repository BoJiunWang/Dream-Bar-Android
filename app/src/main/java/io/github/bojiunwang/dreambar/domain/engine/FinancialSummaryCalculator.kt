package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BalancePoint
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BankSummaryRow
import io.github.bojiunwang.dreambar.domain.model.BankSummarySortOption
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.CharityPortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpensePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DonutDimension
import io.github.bojiunwang.dreambar.domain.model.DonutSlice
import io.github.bojiunwang.dreambar.domain.model.FinancialSummary
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgagePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.MortgageScheduleSummary
import io.github.bojiunwang.dreambar.domain.model.TimelineRange
import java.time.LocalDate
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
     * 銀行本期未過期帳單的結帳區間與扣款日視窗：
     * - [closingYearMonth]：本期結帳年月（格式對應 `YYYY-MM`，例如 `2026-12`）
     * - [cycleStartDate]：上期結帳日隔天（含）
     * - [cycleEndDate]：本期結帳日（含）
     * - [dueDate]：本期扣款／繳款截止日
     */
    data class BankBillingCycleWindow(
        val closingYearMonth: YearMonth,
        val cycleStartDate: LocalDate,
        val cycleEndDate: LocalDate,
        val dueDate: LocalDate
    ) {
        /** 精簡顯示區間，例如 `11/22–12/21`。 */
        val shortRangeLabel: String
            get() = "${cycleStartDate.monthValue}/${cycleStartDate.dayOfMonth}–${cycleEndDate.monthValue}/${cycleEndDate.dayOfMonth}"
    }

    /**
     * 正規化並驗證信用卡帳單歸屬期別字串（`YYYY-MM`）；空白或格式不合法時回傳 `null`（退回自動推算）。
     */
    fun normalizeBillingCycle(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        return runCatching { YearMonth.parse(trimmed).format(PAYOFF_MONTH_FMT) }.getOrNull()
    }

    private fun buildBillingCycleWindow(
        closingYm: YearMonth,
        safeClosing: Int,
        safeDue: Int
    ): BankBillingCycleWindow {
        val cycleEnd = closingYm.atDay(safeClosing.coerceIn(1, closingYm.lengthOfMonth()))
        val prevClosingYm = closingYm.minusMonths(1)
        val prevClose = prevClosingYm.atDay(safeClosing.coerceIn(1, prevClosingYm.lengthOfMonth()))
        val cycleStart = prevClose.plusDays(1)
        val dueYm = if (safeDue < safeClosing) closingYm.plusMonths(1) else closingYm
        val dueDate = dueYm.atDay(safeDue.coerceIn(1, dueYm.lengthOfMonth()))
        return BankBillingCycleWindow(
            closingYearMonth = closingYm,
            cycleStartDate = cycleStart,
            cycleEndDate = cycleEnd,
            dueDate = dueDate
        )
    }

    /**
     * 依銀行結帳日與扣款日推算截至 [referenceDate] 的「當期未過期帳單結帳區間」。
     *
     * 為什麼這樣設計（Why）：
     * 信用卡帳單橫跨日曆月（例如 21 日結帳、次月 6 日扣款，12 月底檢視時 11/22～12/21 將於 1/6 扣款）；
     * 若僅以日曆月（12/01～12/31）切分，11/30 的刷卡小帳會被遺漏。改為尋找「扣款日 >= referenceDate」的
     * 最早一期結帳週期，即可精準對應銀行真實出帳範圍。
     */
    fun resolveActiveBillingCycle(
        closingDay: Int,
        paymentDueDay: Int,
        referenceDate: LocalDate
    ): BankBillingCycleWindow {
        val safeClosing = closingDay.coerceIn(1, 31)
        val safeDue = paymentDueDay.coerceIn(1, 31)
        val refYm = YearMonth.from(referenceDate)
        val candidates = (-1L..2L).map { offset ->
            buildBillingCycleWindow(
                closingYm = refYm.plusMonths(offset),
                safeClosing = safeClosing,
                safeDue = safeDue
            )
        }
        return candidates.firstOrNull { !it.dueDate.isBefore(referenceDate) } ?: candidates.last()
    }

    /**
     * 依單筆刷卡的 [expenseDate] 與銀行結帳日／扣款日，推算預設歸屬的帳單週期視窗。
     *
     * 例如結帳日 21 日：
     * - `2026-11-20`（<= 11/21）預設歸屬 `2026-11` 帳單；
     * - `2026-11-22`（> 11/21）預設歸屬 `2026-12` 帳單。
     * 供記帳表單顯示「自動歸屬期別」與一鍵切換「延至下期／提前上期」（處理店家晚請款或假日提前結帳）。
     */
    fun resolveBillingCycleForExpenseDate(
        closingDay: Int,
        paymentDueDay: Int,
        expenseDate: LocalDate
    ): BankBillingCycleWindow {
        val safeClosing = closingDay.coerceIn(1, 31)
        val safeDue = paymentDueDay.coerceIn(1, 31)
        val expYm = YearMonth.from(expenseDate)
        val expMonthClose = expYm.atDay(safeClosing.coerceIn(1, expYm.lengthOfMonth()))
        val closingYm = if (expenseDate.isAfter(expMonthClose)) expYm.plusMonths(1) else expYm
        return buildBillingCycleWindow(
            closingYm = closingYm,
            safeClosing = safeClosing,
            safeDue = safeDue
        )
    }

    /**
     * 計算總覽頁 4 張 KPI 卡片與各銀行本期帳單彙整表（可選擇性併入築巢房貸、愛心公益與日常記帳支出）。
     *
     * 當傳入 [allDailyExpenses] 時，具銀行設定的信用卡支出會依該銀行的結帳日與扣款日週期（如 11/22–12/21）
     * 精準歸入當期未過期帳單，而非僅限於日曆月，並排除已手動標記「卡費已繳清」之項目。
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
        includeDailyExpenses: Boolean = false,
        allDailyExpenses: List<DailyExpense>? = null,
        bookkeepingAccounts: List<BookkeepingAccount> = emptyList(),
        referenceDate: LocalDate = LocalDate.now()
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

        fun canonicalBankName(rawName: String): String {
            val trimmed = rawName.trim()
            if (trimmed.isEmpty()) return ""
            return StatementReconciliationEngine.matchExistingBank(trimmed, bankSettings)
                ?.bankName
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: trimmed
        }

        val bankSettingMap = bankSettings
            .filter { it.bankName.isNotBlank() }
            .associateBy { it.bankName.trim() }
        val activeBillingCyclesByBank = bankSettingMap.mapValues { (_, setting) ->
            resolveActiveBillingCycle(
                closingDay = setting.statementClosingDay,
                paymentDueDay = setting.paymentDueDay,
                referenceDate = referenceDate
            )
        }

        // 若使用者開啟「日常記帳併入總覽」：
        // - 有傳入完整日常支出清單時，各銀行信用卡改依「該銀行結帳日／扣款日」的當期未過期帳單週期計算（跨月不遺漏），
        //   且自動繼承綁定信用卡帳戶之 linkedBankName、支援銀行別名合併並排除已繳清卡費項目；
        // - 未傳入完整清單時則相容既有行為，直接採用當月摘要。
        val dailyCardTotalsByBank: Map<String, Long>
        val dailyCardCountsByBank: Map<String, Int>
        val dailyCardItemsByBank: Map<String, List<DailyExpense>>
        val currentMonthDailyTotal: Long

        if (!includeDailyExpenses) {
            dailyCardTotalsByBank = emptyMap()
            dailyCardCountsByBank = emptyMap()
            dailyCardItemsByBank = emptyMap()
            currentMonthDailyTotal = 0L
        } else if (allDailyExpenses != null) {
            val accountMap = bookkeepingAccounts.associateBy { it.id }
            val totals = LinkedHashMap<String, Long>()
            val counts = LinkedHashMap<String, Int>()
            val itemsByBank = LinkedHashMap<String, MutableList<DailyExpense>>()
            var unbankedMonthCardTotal = 0L
            var nonCardMonthTotal = 0L

            allDailyExpenses.forEach { exp ->
                val expDate = DailyExpenseEngine.parseLocalDate(exp.expenseDate) ?: return@forEach
                // 保留負數折抵／現金回饋金額，使銀行當期帳單與日常支出淨額同步扣減
                val amount = exp.amount
                val linkedAccount = accountMap[exp.accountId]
                val effectiveMethod = linkedAccount?.type?.toDefaultPaymentMethod() ?: exp.paymentMethod
                if (effectiveMethod != DailyPaymentMethod.CREDIT_CARD) {
                    if (YearMonth.from(expDate) == referenceMonth) {
                        nonCardMonthTotal += amount
                    }
                    return@forEach
                }
                if (exp.cardBillSettled) return@forEach

                val rawBank = exp.bankName.trim()
                    .ifBlank { linkedAccount?.linkedBankName.orEmpty().trim() }
                if (rawBank.isEmpty()) {
                    if (YearMonth.from(expDate) == referenceMonth) {
                        unbankedMonthCardTotal += amount
                    }
                    return@forEach
                }

                val canonicalBank = canonicalBankName(rawBank)
                val cycleWindow = activeBillingCyclesByBank[canonicalBank]
                val explicitCycle = normalizeBillingCycle(exp.billingCycle)
                val inActiveCycle = if (cycleWindow != null) {
                    if (explicitCycle != null) {
                        explicitCycle == cycleWindow.closingYearMonth.format(PAYOFF_MONTH_FMT)
                    } else {
                        !expDate.isBefore(cycleWindow.cycleStartDate) && !expDate.isAfter(cycleWindow.cycleEndDate)
                    }
                } else {
                    if (explicitCycle != null) {
                        explicitCycle == referenceMonth.format(PAYOFF_MONTH_FMT)
                    } else {
                        YearMonth.from(expDate) == referenceMonth
                    }
                }
                if (inActiveCycle) {
                    totals[canonicalBank] = (totals[canonicalBank] ?: 0L) + amount
                    counts[canonicalBank] = (counts[canonicalBank] ?: 0) + 1
                    itemsByBank.getOrPut(canonicalBank) { mutableListOf() }.add(exp)
                }
            }

            dailyCardTotalsByBank = totals
            dailyCardCountsByBank = counts
            dailyCardItemsByBank = itemsByBank.mapValues { (_, list) ->
                list.sortedWith(
                    compareByDescending<DailyExpense> { it.expenseDate }
                        .thenByDescending { it.createdAt }
                        .thenByDescending { it.amount }
                )
            }
            currentMonthDailyTotal = nonCardMonthTotal + unbankedMonthCardTotal + totals.values.sum()
        } else if (dailyExpensePortfolio != null) {
            val totals = LinkedHashMap<String, Long>()
            val counts = LinkedHashMap<String, Int>()
            dailyExpensePortfolio.creditCardBankTotals.forEach { (rawBank, amt) ->
                val canonical = canonicalBankName(rawBank)
                if (canonical.isNotEmpty()) {
                    totals[canonical] = (totals[canonical] ?: 0L) + amt
                }
            }
            dailyExpensePortfolio.creditCardBankCounts.forEach { (rawBank, cnt) ->
                val canonical = canonicalBankName(rawBank)
                if (canonical.isNotEmpty()) {
                    counts[canonical] = (counts[canonical] ?: 0) + cnt
                }
            }
            dailyCardTotalsByBank = totals
            dailyCardCountsByBank = counts
            dailyCardItemsByBank = emptyMap()
            currentMonthDailyTotal = dailyExpensePortfolio.monthDailyExpenseTotal
        } else {
            dailyCardTotalsByBank = emptyMap()
            dailyCardCountsByBank = emptyMap()
            dailyCardItemsByBank = emptyMap()
            currentMonthDailyTotal = 0L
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

        // 各銀行本期帳單彙整表（透過別名引擎統一銀行鍵值，確保分期／房貸／愛心／刷卡小帳與帳單週期精準歸戶）
        val charityByBank = currentMonthCharityItems.groupBy { computed ->
            canonicalBankName(computed.donation.bankName).ifBlank { otherCharityBankLabel }
        }
        val allBankNames = (
            items.map { canonicalBankName(it.bankName) } +
                bankSettings.map { it.bankName.trim() } +
                if (includeMortgages && mortgagePortfolio != null) {
                    mortgagePortfolio.loanSummaries.map { canonicalBankName(it.loan.bankName) }
                } else {
                    emptyList()
                } +
                charityByBank.keys +
                dailyCardTotalsByBank.keys
            )
            .filter { it.isNotBlank() }
            .distinct()

        val rawBankSummaryRows = allBankNames.map { bank ->
            val bankActive = activeItems
                .filter { canonicalBankName(it.bankName) == bank }
                .sortedWith(
                    compareByDescending<InstallmentItem> { it.currentPeriodAmount }
                        .thenBy { it.remainingPeriods }
                        .thenBy { it.itemName }
                )
            val bankMortgages = activeMortgages
                .filter { canonicalBankName(it.loan.bankName) == bank }
                .sortedWith(
                    compareByDescending<MortgageScheduleSummary> { it.effectiveCurrentMonthPayment }
                        .thenBy { it.loan.loanName }
                )
            val bankCharities = charityByBank[bank].orEmpty()
                .sortedWith(
                    compareByDescending { it.currentMonthScheduledDue }
                )
            val bankDailyCardAmount = dailyCardTotalsByBank[bank] ?: 0L
            val bankDailyCardCount = dailyCardCountsByBank[bank] ?: 0
            val bankDailyCardItems = dailyCardItemsByBank[bank].orEmpty()
            val setting = bankSettingMap[bank]
            val cycleWindow = activeBillingCyclesByBank[bank]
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
                paymentDueDay = setting?.paymentDueDay,
                billingCycleLabel = cycleWindow?.shortRangeLabel,
                relatedInstallments = bankActive,
                relatedDailyExpenses = bankDailyCardItems,
                relatedMortgages = bankMortgages,
                relatedCharities = bankCharities
            )
        }
        val bankSummaryRows = sortBankSummaryRows(
            rows = rawBankSummaryRows,
            sortOption = BankSummarySortOption.MONTHLY_DUE_DESC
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
     * 依使用者選擇的 [BankSummarySortOption] 排序各銀行本期帳單列（純函式，便於單元測試與 Compose remember 快取）。
     *
     * 為什麼未設定結帳日／扣款日以 `Int.MAX_VALUE` 排至最末（Why）：
     * 使用者切換「扣款日由早到晚」或「結帳日由早到晚」是為了優先檢查近期將結帳或扣款的卡片，
     * 尚未設定日期的銀行（「待定」）放在清單尾端才不會蓋掉真正有日期的帳單。
     */
    fun sortBankSummaryRows(
        rows: List<BankSummaryRow>,
        sortOption: BankSummarySortOption
    ): List<BankSummaryRow> {
        val comparator = when (sortOption) {
            BankSummarySortOption.MONTHLY_DUE_DESC ->
                compareByDescending<BankSummaryRow> { it.monthlyDue }
                    .thenByDescending { it.remainingTotal }
                    .thenBy { it.bankName }

            BankSummarySortOption.MONTHLY_DUE_ASC ->
                compareBy<BankSummaryRow> { it.monthlyDue }
                    .thenBy { it.remainingTotal }
                    .thenBy { it.bankName }

            BankSummarySortOption.PAYMENT_DUE_DAY_ASC ->
                compareBy<BankSummaryRow> { it.paymentDueDay ?: Int.MAX_VALUE }
                    .thenByDescending { it.monthlyDue }
                    .thenBy { it.bankName }

            BankSummarySortOption.CLOSING_DAY_ASC ->
                compareBy<BankSummaryRow> { it.statementClosingDay ?: Int.MAX_VALUE }
                    .thenByDescending { it.monthlyDue }
                    .thenBy { it.bankName }

            BankSummarySortOption.REMAINING_DESC ->
                compareByDescending<BankSummaryRow> { it.remainingTotal }
                    .thenByDescending { it.monthlyDue }
                    .thenBy { it.bankName }
        }
        return rows.sortedWith(comparator)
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
