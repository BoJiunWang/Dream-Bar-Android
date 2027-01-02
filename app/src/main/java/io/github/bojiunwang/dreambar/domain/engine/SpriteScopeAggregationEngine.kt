package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import io.github.bojiunwang.dreambar.domain.model.ScopedBankItemBreakdown
import io.github.bojiunwang.dreambar.domain.model.ScopedCategoryBreakdown
import io.github.bojiunwang.dreambar.domain.model.ScopedDailyExpenseItem
import io.github.bojiunwang.dreambar.domain.model.ScopedLedgerAnalysis
import io.github.bojiunwang.dreambar.domain.model.ScopedMonthlyRow
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteRawLedgerInput
import io.github.bojiunwang.dreambar.domain.model.SpriteScopeMode
import io.github.bojiunwang.dreambar.domain.model.SpriteScopePreset
import java.security.MessageDigest
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * 檔案層級：Domain / 圓夢小精靈多月與單銀行範圍聚合引擎（純 Kotlin，零 Android 依賴）
 * 套用模式：Pure Domain Service + Single Source of Truth Reuse
 * 原生 API：java.time.LocalDate、java.time.YearMonth、java.security.MessageDigest
 *
 * 為什麼這樣設計（Why）：
 * 1. 將跨月（1–12 個月）與單一銀行（或全帳含現金）的統計彙總集中於單一純函式引擎，
 *    直接複用 [ScheduledBillProjectionEngine]、[StatementReconciliationEngine]、[MortgageAmortizationEngine]、
 *    [CharityDonationEngine] 與 [IncomeEngine]，避免在摘要建置器另起平行計算路徑而造成對帳誤差。
 * 2. 所有區間加總、月均、佔比與 SHA-256 指紋皆在本機確定性算出，減少雲端模型彙總誤差。
 */
object SpriteScopeAggregationEngine {

    private val YM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)

    private val GENERIC_ACCOUNT_IDS = setOf(
        AccountBalanceEngine.DEFAULT_CASH_ID,
        AccountBalanceEngine.DEFAULT_BANK_ID,
        AccountBalanceEngine.DEFAULT_EWALLET_ID,
        AccountBalanceEngine.DEFAULT_CREDIT_ID
    )

    /** 依 5 組快捷區間與 [referenceYearMonth] 計算合法分析範圍（跨度夾限 1..12 個月）。 */
    fun resolvePresetScope(
        preset: SpriteScopePreset,
        canonicalBankName: String? = null,
        referenceYearMonth: YearMonth
    ): SpriteAnalysisScope {
        val (start, end) = when (preset) {
            SpriteScopePreset.THIS_MONTH -> referenceYearMonth to referenceYearMonth
            SpriteScopePreset.LAST_MONTH -> {
                val prev = referenceYearMonth.minusMonths(1)
                prev to prev
            }
            SpriteScopePreset.LAST_3_MONTHS -> referenceYearMonth.minusMonths(2) to referenceYearMonth
            SpriteScopePreset.LAST_6_MONTHS -> referenceYearMonth.minusMonths(5) to referenceYearMonth
            SpriteScopePreset.THIS_YEAR -> {
                val jan = YearMonth.of(referenceYearMonth.year, 1)
                val maxStart = referenceYearMonth.minusMonths((SpriteAnalysisScope.MAX_RANGE_MONTHS - 1).toLong())
                (if (jan.isBefore(maxStart)) maxStart else jan) to referenceYearMonth
            }
        }
        return SpriteAnalysisScope.create(
            startYearMonth = start,
            endYearMonth = end,
            canonicalBankName = canonicalBankName,
            referenceYearMonth = referenceYearMonth
        )
    }

    /**
     * 決定年月滾輪選擇器的最早可選月份：
     * 取「帳本最早紀錄月份」與「參考月往前 23 個月」兩者較早者，並夾限不晚於 [referenceYearMonth]。
     */
    fun resolveMinYearMonth(
        input: SpriteRawLedgerInput,
        referenceYearMonth: YearMonth
    ): YearMonth {
        val defaultFloor = referenceYearMonth.minusMonths(23)
        val candidates = buildList {
            input.allDailyExpenses.forEach { exp ->
                DailyExpenseEngine.parseLocalDate(exp.expenseDate)?.let { add(YearMonth.from(it)) }
            }
            input.allInstallments.forEach { item ->
                DailyExpenseEngine.parseLocalDate(item.purchaseDate)?.let { add(YearMonth.from(it)) }
            }
            input.mortgages.forEach { loan ->
                DailyExpenseEngine.parseLocalDate(loan.startDate)?.let { add(YearMonth.from(it)) }
            }
            input.charityDonations.forEach { donation ->
                DailyExpenseEngine.parseLocalDate(donation.startDate)?.let { add(YearMonth.from(it)) }
            }
        }
        val earliest = candidates.minOrNull()
        val chosen = if (earliest != null && earliest.isBefore(defaultFloor)) earliest else defaultFloor
        return if (chosen.isAfter(referenceYearMonth)) referenceYearMonth else chosen
    }

    /**
     * 彙整帳本內所有正規化後的可用銀行名稱清單（消除「玉山」／「玉山銀行」別名重複）。
     * 不讀取 [DailyExpense.counterpartyBank]，避免把轉帳收款銀行混入己方篩選清單。
     */
    fun listCanonicalAvailableBanks(input: SpriteRawLedgerInput): List<String> {
        val bankSettings = input.bankSettings
        val accountMap = input.bookkeepingAccounts.associateBy { it.id }
        val result = linkedSetOf<String>()

        fun addIfValid(raw: String?) {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return
            val canonical = ScheduledBillProjectionEngine.canonicalBankName(trimmed, bankSettings)
            if (canonical.isNotEmpty() && result.none { StatementReconciliationEngine.isSameBank(it, canonical) }) {
                result += canonical
            }
        }

        bankSettings.forEach { addIfValid(it.bankName) }
        input.allInstallments.forEach { addIfValid(it.bankName) }
        input.mortgages.forEach { addIfValid(it.bankName) }
        input.charityDonations.forEach { addIfValid(it.bankName) }
        input.bookkeepingAccounts.forEach { acc ->
            if (acc.linkedBankName.isNotBlank()) {
                addIfValid(acc.linkedBankName)
            } else if (acc.id !in GENERIC_ACCOUNT_IDS) {
                val matched = StatementReconciliationEngine.matchExistingBank(acc.name, bankSettings)?.bankName
                    ?: StatementReconciliationEngine.canonicalAliasGroupName(acc.name)
                addIfValid(matched)
            }
        }
        input.allDailyExpenses.forEach { exp ->
            addIfValid(resolveDailyExpenseCanonicalBank(exp, accountMap, bankSettings))
        }
        return result.sorted()
    }

    /**
     * 解析單筆日常支出的己方正規化銀行名稱；現金或未綁定銀行者回傳 null。
     * 嚴禁讀取 [DailyExpense.counterpartyBank]。
     */
    fun resolveDailyExpenseCanonicalBank(
        exp: DailyExpense,
        accountMap: Map<String, BookkeepingAccount>,
        bankSettings: List<BankSetting>
    ): String? {
        val linkedAccount = accountMap[exp.accountId]
        val effectiveMethod = linkedAccount?.type?.toDefaultPaymentMethod() ?: exp.paymentMethod
        if (effectiveMethod == DailyPaymentMethod.CASH &&
            exp.bankName.isBlank() &&
            linkedAccount?.linkedBankName.isNullOrBlank()
        ) {
            return null
        }

        val expBank = exp.bankName.trim()
        val rawBank = when {
            expBank.isNotEmpty() -> {
                if (effectiveMethod == DailyPaymentMethod.CREDIT_CARD &&
                    AccountBalanceEngine.isBankMismatchedCreditCard(expBank, linkedAccount)
                ) {
                    linkedAccount?.linkedBankName?.trim()?.takeIf { it.isNotEmpty() } ?: expBank
                } else {
                    expBank
                }
            }
            !linkedAccount?.linkedBankName.isNullOrBlank() -> linkedAccount.linkedBankName.trim()
            linkedAccount != null && !(linkedAccount.id in GENERIC_ACCOUNT_IDS && linkedAccount.linkedBankName.isBlank()) -> {
                StatementReconciliationEngine.matchExistingBank(linkedAccount.name, bankSettings)?.bankName
                    ?: StatementReconciliationEngine.canonicalAliasGroupName(linkedAccount.name)
                    ?: ""
            }
            else -> ""
        }
        if (rawBank.isEmpty()) return null
        return ScheduledBillProjectionEngine.canonicalBankName(rawBank, bankSettings).ifEmpty { null }
    }

    /** 依 [scope] 確定性彙整帳本支出、收入、分類、月趨勢與 SHA-256 指紋。 */
    fun aggregate(
        input: SpriteRawLedgerInput,
        scope: SpriteAnalysisScope,
        referenceDate: LocalDate = LocalDate.now()
    ): ScopedLedgerAnalysis {
        val refMonth = YearMonth.from(referenceDate)
        val scopeMode = scope.scopeMode(refMonth)
        val accountMap = input.bookkeepingAccounts.associateBy { it.id }
        val months = (0 until scope.monthCount).map { scope.startYearMonth.plusMonths(it.toLong()) }
        val monthKeys = months.map { it.format(YM_FMT) }

        fun matchesBankFilter(canonicalBank: String?): Boolean {
            val target = scope.canonicalBankName ?: return true
            if (canonicalBank.isNullOrBlank()) return false
            return canonicalBank.equals(target, ignoreCase = true) ||
                StatementReconciliationEngine.isSameBank(canonicalBank, target)
        }

        // 房貸攤還表於月份迴圈外預先計算一次，避免 O(Months * Mortgages * 360) 重複計算
        val mortgageScheduleMap = input.mortgages.associate { loan ->
            loan.id to MortgageAmortizationEngine.calculateSchedule(loan, referenceDate)
        }

        data class MutableMonth(
            var installment: Long = 0L,
            var cardDaily: Long = 0L,
            var bankPayDaily: Long = 0L,
            var mortgage: Long = 0L,
            var charity: Long = 0L,
            var cashDaily: Long = 0L,
            var income: Long = 0L
        )

        val monthBuckets = LinkedHashMap<String, MutableMonth>(months.size)
        monthKeys.forEach { monthBuckets[it] = MutableMonth() }

        var allLedgerOutflow = 0L
        var totalRecordCount = 0
        var maxUpdatedAt = 0L
        var excludedCardBillTransferTotal = 0L

        // 1. 日常支出（依 expenseDate 歸屬；納入 cardBillSettled、負數退刷與 safeTransferFee）
        data class CatBucket(var total: Long = 0L, var count: Int = 0, val items: MutableList<Pair<Long, String>> = mutableListOf())

        val catBuckets = LinkedHashMap<String, CatBucket>()
        val titleFreq = HashMap<String, Int>()
        val matchedDailyItems = mutableListOf<ScopedDailyExpenseItem>()

        input.allDailyExpenses.forEach { exp ->
            val expDate = DailyExpenseEngine.parseLocalDate(exp.expenseDate) ?: return@forEach
            val ym = YearMonth.from(expDate)
            if (ym.isBefore(scope.startYearMonth) || ym.isAfter(scope.endYearMonth)) return@forEach

            val effectiveAmount = exp.amount + exp.safeTransferFee
            allLedgerOutflow += effectiveAmount

            val resolvedBank = resolveDailyExpenseCanonicalBank(exp, accountMap, input.bankSettings)
            if (!matchesBankFilter(resolvedBank)) return@forEach

            val bucket = monthBuckets[ym.format(YM_FMT)] ?: return@forEach
            val linkedAccount = accountMap[exp.accountId]
            val effectiveMethod = linkedAccount?.type?.toDefaultPaymentMethod() ?: exp.paymentMethod
            when (effectiveMethod) {
                DailyPaymentMethod.CREDIT_CARD -> bucket.cardDaily += effectiveAmount
                DailyPaymentMethod.BANK_TRANSFER, DailyPaymentMethod.MOBILE_PAY -> bucket.bankPayDaily += effectiveAmount
                DailyPaymentMethod.CASH -> bucket.cashDaily += effectiveAmount
            }

            totalRecordCount++
            if (exp.updatedAt > maxUpdatedAt) maxUpdatedAt = exp.updatedAt
            matchedDailyItems += ScopedDailyExpenseItem(exp, resolvedBank, effectiveAmount)

            val catKey = exp.category.trim().ifEmpty { "OTHER" }
            val cat = catBuckets.getOrPut(catKey) { CatBucket() }
            cat.total += effectiveAmount
            cat.count++
            val label = exp.title.trim().ifEmpty { catKey }
            cat.items += effectiveAmount to label

            if (exp.title.isNotBlank() && effectiveAmount > 0L) {
                val cleanTitle = exp.title.trim()
                titleFreq[cleanTitle] = (titleFreq[cleanTitle] ?: 0) + 1
            }
        }

        // 2. 排除 AccountTransfer 內部轉帳（僅統計繳卡費總額供查驗）
        input.accountTransfers.forEach { tr ->
            val trDate = DailyExpenseEngine.parseLocalDate(tr.transferDate) ?: return@forEach
            val ym = YearMonth.from(trDate)
            if (ym.isBefore(scope.startYearMonth) || ym.isAfter(scope.endYearMonth)) return@forEach
            val targetAcct = accountMap[tr.toAccountId] ?: return@forEach
            if (targetAcct.type != BookkeepingAccountType.CREDIT_CARD) return@forEach
            val rawBank = targetAcct.linkedBankName.trim().ifBlank { targetAcct.name.trim() }
            val canonicalBank = ScheduledBillProjectionEngine.canonicalBankName(rawBank, input.bankSettings)
            if (matchesBankFilter(canonicalBank.ifEmpty { null })) {
                excludedCardBillTransferTotal += tr.amount.coerceAtLeast(0L)
            }
        }

        // 3. 夢想計畫分期（掃描全部含已清償者，DEFAULT_CURRENT_MONTH 排除 refMonth 已清償項目對齊總覽）
        val activeInstallmentIds = LinkedHashSet<String>()
        val activeInstallmentsInScope = mutableListOf<InstallmentItem>()
        val excludePaidOffInRefMonth = scopeMode == SpriteScopeMode.DEFAULT_CURRENT_MONTH
        months.forEach { ym ->
            val ymKey = ym.format(YM_FMT)
            val bucket = monthBuckets[ymKey] ?: return@forEach
            input.allInstallments.forEach { item ->
                val projected = ScheduledBillProjectionEngine.projectInstallmentForCycle(
                    item = item,
                    cycle = ym,
                    bankSettings = input.bankSettings,
                    overrides = input.scheduledBillOverrides,
                    referenceDate = referenceDate,
                    excludePaidOffInRefMonth = excludePaidOffInRefMonth
                ) ?: return@forEach
                if (projected.isSkipped) return@forEach
                allLedgerOutflow += projected.amount
                if (!matchesBankFilter(projected.canonicalBank.ifEmpty { null })) return@forEach
                bucket.installment += projected.amount
                totalRecordCount++
                if (item.updatedAt > maxUpdatedAt) maxUpdatedAt = item.updatedAt
                if (activeInstallmentIds.add(item.id)) activeInstallmentsInScope += item
            }
        }

        // 4. 築巢房貸（歷史月份不倒填 bankActualMonthlyPayment，套用 scheduledBillOverrides 並尊重 isSkipped）
        val mortgageIdsInScope = LinkedHashSet<String>()
        val mortgagesInScope = mutableListOf<MortgageLoan>()
        months.forEach { ym ->
            val ymKey = ym.format(YM_FMT)
            val bucket = monthBuckets[ymKey] ?: return@forEach
            input.mortgages.forEach { loan ->
                val summary = mortgageScheduleMap[loan.id] ?: return@forEach
                val row = summary.schedule.firstOrNull { it.yearMonth == ymKey } ?: return@forEach
                val startDate = DailyExpenseEngine.parseLocalDate(loan.startDate)
                val defaultDate = DailyExpenseEngine.effectiveDayDate(ym, loan.paymentDay)
                if (startDate != null && YearMonth.from(startDate) == ym && defaultDate.isBefore(startDate)) {
                    return@forEach
                }
                val defaultAmount = if (ym.isBefore(refMonth)) {
                    (row.actualBankPayment ?: row.scheduledPayment).coerceAtLeast(0L)
                } else {
                    (row.actualBankPayment ?: loan.bankActualMonthlyPayment?.takeIf { it > 0L } ?: row.scheduledPayment)
                        .coerceAtLeast(0L)
                }
                val ov = input.scheduledBillOverrides[
                    ScheduledBillProjectionEngine.overrideKey(ScheduledBillKind.MORTGAGE, loan.id, ym)
                ]
                if (ov?.skipped == true) return@forEach
                val finalAmount = ov?.overrideAmount
                    ?.takeIf { it > 0L }
                    ?.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT)
                    ?: defaultAmount
                if (finalAmount <= 0L) return@forEach

                val canonicalBank = ScheduledBillProjectionEngine.canonicalBankName(loan.bankName, input.bankSettings)
                allLedgerOutflow += finalAmount
                if (!matchesBankFilter(canonicalBank.ifEmpty { null })) return@forEach
                bucket.mortgage += finalAmount
                totalRecordCount++
                if (loan.updatedAt > maxUpdatedAt) maxUpdatedAt = loan.updatedAt
                if (mortgageIdsInScope.add(loan.id)) mortgagesInScope += loan
            }
        }

        // 5. 愛心公益（先套用 applyBankCreditCardDueDay，再套用 scheduledBillOverrides）
        val endDateForCharity = scope.endYearMonth.atEndOfMonth()
        input.charityDonations.forEach { rawDonation ->
            val adjusted = CharityDonationEngine.applyBankCreditCardDueDay(rawDonation, input.bankSettings)
            val occurrences = CharityDonationEngine.generateRealizedOccurrences(adjusted, endDateForCharity)
            occurrences.forEach { occ ->
                val occYm = YearMonth.from(occ.date)
                if (occYm.isBefore(scope.startYearMonth) || occYm.isAfter(scope.endYearMonth)) return@forEach
                val ov = input.scheduledBillOverrides[
                    ScheduledBillProjectionEngine.overrideKey(ScheduledBillKind.CHARITY, adjusted.id, occYm)
                ]
                if (ov?.skipped == true) return@forEach
                val finalAmount = ov?.overrideAmount
                    ?.takeIf { it > 0L }
                    ?.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT)
                    ?: occ.amount
                if (finalAmount <= 0L) return@forEach

                val canonicalBank = ScheduledBillProjectionEngine.canonicalBankName(occ.bankName, input.bankSettings)
                allLedgerOutflow += finalAmount
                if (!matchesBankFilter(canonicalBank.ifEmpty { null })) return@forEach
                monthBuckets[occYm.format(YM_FMT)]?.let { it.charity += finalAmount }
                totalRecordCount++
                if (rawDonation.updatedAt > maxUpdatedAt) maxUpdatedAt = rawDonation.updatedAt
            }
        }

        // 6. 多元收入（依 includeBonusInBurdenRatio 彙總各月有效月收）
        var scopedIncomeTotal = 0L
        months.forEach { ym ->
            val incomeSummary = IncomeEngine.summarize(
                records = input.incomeRecords,
                includeBonusInBurdenRatio = input.includeBonusInBurdenRatio,
                referenceDate = ym.atEndOfMonth()
            )
            val monthlyInc = incomeSummary.effectiveMonthlyIncome
            monthBuckets[ym.format(YM_FMT)]?.income = monthlyInc
            scopedIncomeTotal += monthlyInc
        }

        val monthlyRows = monthKeys.map { key ->
            val b = monthBuckets.getValue(key)
            val total = b.installment + b.cardDaily + b.bankPayDaily + b.mortgage + b.charity + b.cashDaily
            ScopedMonthlyRow(
                yearMonth = key,
                totalOutflow = total,
                installmentOutflow = b.installment,
                cardDailyOutflow = b.cardDaily,
                bankPayDailyOutflow = b.bankPayDaily,
                mortgageOutflow = b.mortgage,
                charityOutflow = b.charity,
                cashDailyOutflow = b.cashDaily,
                incomeTotal = b.income
            )
        }

        val bankBreakdown = ScopedBankItemBreakdown(
            installmentTotal = monthlyRows.sumOf { it.installmentOutflow },
            cardDailyTotal = monthlyRows.sumOf { it.cardDailyOutflow },
            linkedAccountDailyTotal = monthlyRows.sumOf { it.bankPayDailyOutflow },
            mortgageTotal = monthlyRows.sumOf { it.mortgageOutflow },
            charityTotal = monthlyRows.sumOf { it.charityOutflow }
        )

        val totalOutflow = monthlyRows.sumOf { it.totalOutflow }
        val monthlyAvgOutflow = if (scope.monthCount > 0) totalOutflow / scope.monthCount else totalOutflow
        val monthlyAvgNetSurplus = if (scopedIncomeTotal > 0L) {
            (scopedIncomeTotal - totalOutflow) / scope.monthCount
        } else {
            null
        }
        val bankSharePercent = if (scope.isBankFiltered && allLedgerOutflow > 0L) {
            (totalOutflow.toDouble() / allLedgerOutflow.toDouble()) * 100.0
        } else {
            null
        }

        val categoryBreakdown = catBuckets.entries
            .map { (category, bucket) ->
                ScopedCategoryBreakdown(
                    category = category,
                    totalAmount = bucket.total,
                    count = bucket.count,
                    topExamples = bucket.items
                        .sortedByDescending { abs(it.first) }
                        .map { it.second }
                        .distinct()
                        .take(2)
                )
            }
            .sortedByDescending { abs(it.totalAmount) }

        val topDailyExpenses = matchedDailyItems
            .filter { it.effectiveAmount > 0L }
            .sortedByDescending { it.effectiveAmount }
            .take(5)

        val highFreqHotspots = titleFreq.entries
            .filter { it.value >= 3 }
            .sortedByDescending { it.value }
            .take(5)
            .map { "${it.key} (${it.value})" }

        // 當月全帳專用指標
        val currentMonthRow = monthlyRows.lastOrNull()
        val currentMonthFixed = if (scopeMode == SpriteScopeMode.DEFAULT_CURRENT_MONTH && currentMonthRow != null) {
            currentMonthRow.installmentOutflow + currentMonthRow.mortgageOutflow + currentMonthRow.charityOutflow
        } else {
            0L
        }
        val currentMonthDailySpent = if (scopeMode == SpriteScopeMode.DEFAULT_CURRENT_MONTH && currentMonthRow != null) {
            currentMonthRow.cardDailyOutflow + currentMonthRow.bankPayDailyOutflow + currentMonthRow.cashDailyOutflow
        } else {
            0L
        }
        val currentMonthIncome = if (scopeMode == SpriteScopeMode.DEFAULT_CURRENT_MONTH && currentMonthRow != null) {
            currentMonthRow.incomeTotal.takeIf { it > 0L }
        } else {
            null
        }
        val fixedBurden = currentMonthIncome?.let { (currentMonthFixed.toDouble() / it.toDouble()) * 100.0 }
        val totalBurden = currentMonthIncome?.let { (totalOutflow.toDouble() / it.toDouble()) * 100.0 }
        val estimatedSurplus = currentMonthIncome?.let { it - totalOutflow }
        val remainingDays = (refMonth.lengthOfMonth() - referenceDate.dayOfMonth + 1).coerceAtLeast(1)
        val remainingDailyAllowance = if (scopeMode == SpriteScopeMode.DEFAULT_CURRENT_MONTH && input.dailyMonthlyBudget > 0L) {
            ((input.dailyMonthlyBudget - currentMonthDailySpent).coerceAtLeast(0L)) / remainingDays
        } else {
            null
        }

        val scopeLabel = buildScopeLabel(scope, scopeMode)
        val scopeManifest = buildScopeManifest(scope, excludedCardBillTransferTotal)
        val fingerprint = sha256Hex(
            buildString {
                append(scope.scopeKey).append('|')
                append(scopeMode.name).append('|')
                append(totalOutflow).append('|')
                append(allLedgerOutflow).append('|')
                append(scopedIncomeTotal).append('|')
                append(totalRecordCount).append('|')
                append(maxUpdatedAt).append('|')
                append(monthlyRows.joinToString(",") { "${it.yearMonth}:${it.totalOutflow}" })
            }
        )

        return ScopedLedgerAnalysis(
            scope = scope,
            scopeMode = scopeMode,
            referenceDate = referenceDate,
            isEmptyScope = totalRecordCount == 0,
            scopeLabel = scopeLabel,
            scopeManifest = scopeManifest,
            totalOutflow = totalOutflow,
            monthlyAverageOutflow = monthlyAvgOutflow,
            scopedIncomeTotal = scopedIncomeTotal,
            monthlyAverageNetSurplus = monthlyAvgNetSurplus,
            allLedgerOutflowInScope = allLedgerOutflow,
            bankShareOfAllLedgerPercent = bankSharePercent,
            monthlyRows = monthlyRows,
            categoryBreakdown = categoryBreakdown,
            bankItemBreakdown = bankBreakdown,
            topDailyExpenses = topDailyExpenses,
            highFrequencyHotspots = highFreqHotspots,
            activeInstallmentsInScope = activeInstallmentsInScope,
            mortgagesInScope = mortgagesInScope,
            excludedCardBillTransferTotal = excludedCardBillTransferTotal,
            totalRecordCount = totalRecordCount,
            ledgerFingerprint = fingerprint,
            currentMonthFixedOutflow = currentMonthFixed,
            currentMonthDailyBudget = input.dailyMonthlyBudget,
            currentMonthDailySpent = currentMonthDailySpent,
            fixedBurdenRatioPercent = fixedBurden,
            totalBurdenRatioWithDailyPercent = totalBurden,
            estimatedMonthlyNetSurplus = estimatedSurplus,
            remainingDailyAllowance = remainingDailyAllowance
        )
    }

    private fun buildScopeLabel(scope: SpriteAnalysisScope, mode: SpriteScopeMode): String {
        val period = if (scope.isMultiMonth) {
            "${scope.startYearMonth}–${scope.endYearMonth}"
        } else {
            scope.startYearMonth.toString()
        }
        return when (mode) {
            SpriteScopeMode.DEFAULT_CURRENT_MONTH -> "$period · ALL"
            SpriteScopeMode.RANGE_FULL_LEDGER -> "$period · ALL"
            SpriteScopeMode.SINGLE_BANK -> "$period · ${scope.canonicalBankName.orEmpty()}"
        }
    }

    private fun buildScopeManifest(scope: SpriteAnalysisScope, excludedTransfers: Long): String {
        val bankText = scope.canonicalBankName ?: "ALL (incl. cash & unlinked)"
        return "Scope=${scope.startYearMonth}..${scope.endYearMonth}; Bank=$bankText; " +
            "Included=installments(schedule+overrides),daily(expenseDate,settled+rebates+transferFee),mortgages,charity; " +
            "Excluded=AccountTransfer/CREDIT_CARD_BILL(NT$$excludedTransfers)"
    }

    private fun sha256Hex(raw: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return buildString(bytes.size * 2) {
            bytes.forEach { b -> append(String.format(Locale.US, "%02x", b)) }
        }
    }
}
