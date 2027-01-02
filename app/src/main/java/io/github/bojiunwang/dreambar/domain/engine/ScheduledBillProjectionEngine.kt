package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgageScheduleSummary
import io.github.bojiunwang.dreambar.domain.model.ProjectedScheduledBill
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillMonthlyOverride
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * 檔案層級：Domain / 記帳自動帶入週期帳單投影引擎（純 Kotlin，零 Android 依賴）
 * 套用模式：Pure Domain Service + Projection Pattern（與 `projectFixedIncomesForMonth` 對稱）
 * 原生 API：java.time.LocalDate、java.time.YearMonth、java.time.temporal.ChronoUnit
 *
 * 為什麼這樣設計（Why）：
 * 1. 將「房貸月付金」、「信用卡分期」、「愛心定期扣款」與「銀行信用卡當期帳單自動扣款」
 *    集中於同一純函式引擎，保證明細時間軸、月曆每日小計、本月總支出與多帳戶餘額 100% 同源。
 * 2. 支援跨月單月覆寫（例如 12 月扣款遇假日順延至隔年 1/2，掃描前後相鄰期別即可精準投影至實際落帳月）。
 * 3. 自動辨識使用者同月已手動建立的「活存 → 信用卡」繳卡費轉帳，從自動卡費扣款中扣減已繳額度，
 *    徹底避免卡費被雙重扣除活存餘額。
 */
object ScheduledBillProjectionEngine {

    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val YM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)

    /** 單筆分期於指定期別 [YearMonth] 的投影金額與略過狀態（供本引擎與範圍聚合引擎共用）。 */
    data class ProjectedInstallmentCycleAmount(
        val canonicalBank: String,
        val periodNumber: Int,
        val amount: Long,
        val defaultAmount: Long,
        val isSkipped: Boolean
    )

    /** 產生穩定單月覆寫鍵（格式 `"${kind.name}|${sourceId}|${yyyy-MM}"`）。 */
    fun overrideKey(kind: ScheduledBillKind, sourceId: String, cycle: YearMonth): String =
        "${kind.name}|${sourceId.trim()}|${cycle.format(YM_FMT)}"

    /**
     * 將銀行名稱對齊既有 [BankSetting] 主名稱，確保「玉山」與「玉山銀行」合併為同一張帳單；
     * 若尚未建立任何 [BankSetting]，改退回 [StatementReconciliationEngine.canonicalAliasGroupName] 維持別名一致。
     */
    fun canonicalBankName(rawName: String, bankSettings: List<BankSetting>): String {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return ""
        return StatementReconciliationEngine.matchExistingBank(trimmed, bankSettings)
            ?.bankName
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: StatementReconciliationEngine.canonicalAliasGroupName(trimmed)
            ?: trimmed
    }

    /**
     * 計算單筆分期在指定期別 [cycle] 的排程與覆寫金額（純函式）。
     *
     * 為什麼這樣設計（Why）：
     * 將分期期數對齊、首期金額與單月覆寫抽成單一 helper，讓帳單投影與圓夢小精靈跨月聚合共用同一套規則，
     * 避免出現兩套分期金額口徑。
     */
    fun projectInstallmentForCycle(
        item: InstallmentItem,
        cycle: YearMonth,
        bankSettings: List<BankSetting>,
        overrides: Map<String, ScheduledBillMonthlyOverride> = emptyMap(),
        referenceDate: LocalDate = LocalDate.now(),
        excludePaidOffInRefMonth: Boolean = false
    ): ProjectedInstallmentCycleAmount? {
        if (item.totalPeriods <= 0) return null
        val refMonth = YearMonth.from(referenceDate)
        // 已提前清償完畢之分期不對未來月份產生假扣款；預設當月總覽可視需求同步排除
        if (item.isPaidOff && (cycle.isAfter(refMonth) || (excludePaidOffInRefMonth && cycle == refMonth))) {
            return null
        }

        val canonicalBank = canonicalBankName(item.bankName, bankSettings)
        val setting = AutoSettlementEngine.findBankSetting(item.bankName, bankSettings)
        val purchaseDate = DailyExpenseEngine.parseLocalDate(item.purchaseDate) ?: referenceDate
        val firstDueYm = AutoSettlementEngine.firstDueYearMonth(purchaseDate, setting)
        val periodNumber = ChronoUnit.MONTHS.between(firstDueYm, cycle).toInt() + 1
        if (periodNumber !in 1..item.totalPeriods) return null

        val defaultAmount = (if (periodNumber == 1) item.effectiveFirstPeriodAmount else item.amountPerPeriod)
            .coerceAtLeast(0L)
        if (defaultAmount <= 0L) return null

        val ov = overrides[overrideKey(ScheduledBillKind.INSTALLMENT, item.id, cycle)]
        val finalAmount = ov?.overrideAmount
            ?.takeIf { it > 0L }
            ?.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT)
            ?: defaultAmount
        return ProjectedInstallmentCycleAmount(
            canonicalBank = canonicalBank,
            periodNumber = periodNumber,
            amount = finalAmount,
            defaultAmount = defaultAmount,
            isSkipped = ov?.skipped == true
        )
    }

    /**
     * 依銀行名稱解析預設扣款活存／資產帳戶：
     * 1. 若偏向現金（僅未指定銀行之其他愛心捐款），優先選擇現金錢包；
     * 2. 其餘（房貸、卡費自動扣款、銀行轉帳愛心等）**僅從活存帳戶（`BANK`）中尋找**，絕不誤扣現金錢包或行動支付：
     *    - 優先配對同銀行活存帳戶；
     *    - 否則僅允許回退至「未綁定銀行且名稱未指涉他行」之通用活存帳戶（優先 [AccountBalanceEngine.DEFAULT_BANK_ID]）；
     *    - 皆無則回傳空字串，由 UI 清楚標示「未綁定扣款活存」。
     */
    fun resolveDefaultPaymentAccountId(
        bankName: String,
        accounts: List<BookkeepingAccount>,
        preferCash: Boolean = false
    ): String {
        if (accounts.isEmpty()) return ""
        val activeNonLiability = accounts.filter { it.active && !it.type.isLiability }
            .ifEmpty { accounts.filter { !it.type.isLiability } }
        if (activeNonLiability.isEmpty()) return ""

        if (preferCash) {
            return activeNonLiability.firstOrNull { it.type == BookkeepingAccountType.CASH }?.id
                ?: activeNonLiability.first().id
        }

        val bankAccounts = activeNonLiability.filter { it.type == BookkeepingAccountType.BANK }
        if (bankAccounts.isEmpty()) return ""

        val trimmedBank = bankName.trim()
        if (trimmedBank.isNotEmpty()) {
            val exactBank = bankAccounts.firstOrNull { acc ->
                acc.linkedBankName.isNotBlank() && (
                    acc.linkedBankName.trim().equals(trimmedBank, ignoreCase = true) ||
                        StatementReconciliationEngine.isSameBank(acc.linkedBankName, trimmedBank)
                    )
            } ?: bankAccounts.firstOrNull { acc ->
                !(acc.id == AccountBalanceEngine.DEFAULT_BANK_ID && acc.linkedBankName.isBlank()) && (
                    acc.name.contains(trimmedBank, ignoreCase = true) ||
                        StatementReconciliationEngine.isSameBank(acc.name, trimmedBank)
                    )
            }
            if (exactBank != null) return exactBank.id
        }

        val genericBankAccounts = bankAccounts.filter { acc ->
            acc.linkedBankName.isBlank() &&
                !StatementReconciliationEngine.mentionsDifferentKnownBank(acc.name, trimmedBank)
        }
        return genericBankAccounts.firstOrNull { it.id == AccountBalanceEngine.DEFAULT_BANK_ID }?.id
            ?: genericBankAccounts.firstOrNull()?.id
            ?: ""
    }

    /**
     * 解析銀行對應之信用卡記帳帳戶 ID（供信用卡分期、刷卡愛心與卡費沖減共用）：
     * 1. 優先匹配同銀行專屬信用卡；
     * 2. 否則僅允許回退至「未綁定銀行且名稱未指涉他行」之通用信用卡（優先 [AccountBalanceEngine.DEFAULT_CREDIT_ID]）；
     * 3. **嚴禁**跨行誤配至已綁定或改名為他行的信用卡帳戶，找不到時回傳空字串。
     */
    fun resolveTargetCreditCardAccountId(
        bankName: String,
        accounts: List<BookkeepingAccount>
    ): String {
        if (accounts.isEmpty()) return ""
        val trimmedBank = bankName.trim()
        if (trimmedBank.isNotEmpty()) {
            AccountBalanceEngine.findMatchingCreditCardAccount(trimmedBank, accounts)?.let { return it.id }
        }
        val activeCards = accounts.filter { it.active && it.type == BookkeepingAccountType.CREDIT_CARD }
            .ifEmpty { accounts.filter { it.type == BookkeepingAccountType.CREDIT_CARD } }
        val genericCards = activeCards.filter { acc ->
            acc.linkedBankName.isBlank() &&
                !AccountBalanceEngine.isBankMismatchedCreditCard(trimmedBank, acc) &&
                !StatementReconciliationEngine.mentionsDifferentKnownBank(acc.name, trimmedBank)
        }
        return genericCards.firstOrNull { it.id == AccountBalanceEngine.DEFAULT_CREDIT_ID }?.id
            ?: genericCards.firstOrNull()?.id
            ?: ""
    }

    /**
     * 投影指定檢視月份 [selectedMonth] 的所有自動帶入帳單（支援跨月改期覆寫）。
     * 掃描前月、當月與次月三個原始期別，保留最終實際落帳日屬於 [selectedMonth] 的項目。
     */
    fun projectBillsForMonth(
        selectedMonth: YearMonth,
        installments: List<InstallmentItem>,
        mortgages: List<MortgageLoan>,
        charityDonations: List<CharityDonation>,
        bankSettings: List<BankSetting>,
        allExpenses: List<DailyExpense>,
        allTransfers: List<AccountTransfer>,
        accounts: List<BookkeepingAccount>,
        overrides: Map<String, ScheduledBillMonthlyOverride> = emptyMap(),
        referenceDate: LocalDate = LocalDate.now(),
        precomputedMortgageSchedules: Map<String, MortgageScheduleSummary> = emptyMap()
    ): List<ProjectedScheduledBill> {
        val candidateCycles = listOf(
            selectedMonth.minusMonths(1),
            selectedMonth,
            selectedMonth.plusMonths(1)
        )
        val seenKeys = HashSet<String>()
        return buildList {
            candidateCycles.forEach { cycle ->
                val cycleBills = projectBillsForCycle(
                    cycle = cycle,
                    installments = installments,
                    mortgages = mortgages,
                    charityDonations = charityDonations,
                    bankSettings = bankSettings,
                    allExpenses = allExpenses,
                    allTransfers = allTransfers,
                    accounts = accounts,
                    overrides = overrides,
                    referenceDate = referenceDate,
                    precomputedMortgageSchedules = precomputedMortgageSchedules
                )
                cycleBills.forEach { bill ->
                    val resolvedDate = DailyExpenseEngine.parseLocalDate(bill.dateIso) ?: return@forEach
                    if (YearMonth.from(resolvedDate) == selectedMonth && seenKeys.add(bill.overrideKey)) {
                        add(bill)
                    }
                }
            }
        }
    }

    /**
     * 彙整「從自動扣款基準月份起至 [referenceDate]（含）」所有已到期且未略過的自動帳單，
     * 專供 [AccountBalanceEngine] 計算活存餘額與信用卡待繳沖銷，避免回溯多年舊房貸壓垮現有期初餘額。
     */
    fun collectDueBillsThroughReferenceDate(
        baselineMonth: YearMonth,
        referenceDate: LocalDate,
        installments: List<InstallmentItem>,
        mortgages: List<MortgageLoan>,
        charityDonations: List<CharityDonation>,
        bankSettings: List<BankSetting>,
        allExpenses: List<DailyExpense>,
        allTransfers: List<AccountTransfer>,
        accounts: List<BookkeepingAccount>,
        overrides: Map<String, ScheduledBillMonthlyOverride> = emptyMap(),
        precomputedMortgageSchedules: Map<String, MortgageScheduleSummary> = emptyMap()
    ): List<ProjectedScheduledBill> {
        if (installments.isEmpty() && mortgages.isEmpty() && charityDonations.isEmpty() && allExpenses.isEmpty()) {
            return emptyList()
        }
        val refMonth = YearMonth.from(referenceDate)
        val safeStartMonth = if (baselineMonth.isAfter(refMonth)) refMonth else baselineMonth
        // 往前後各多掃 1 個月，確保跨月提前／順延覆寫也能準確計入
        val scanStart = safeStartMonth.minusMonths(1)
        val scanEnd = refMonth.plusMonths(1)
        val baselineStartDate = safeStartMonth.atDay(1)
        val seenKeys = HashSet<String>()
        val results = mutableListOf<ProjectedScheduledBill>()

        var cursor = scanStart
        var guard = 0
        while (!cursor.isAfter(scanEnd) && guard < 120) {
            guard++
            val cycleBills = projectBillsForCycle(
                cycle = cursor,
                installments = installments,
                mortgages = mortgages,
                charityDonations = charityDonations,
                bankSettings = bankSettings,
                allExpenses = allExpenses,
                allTransfers = allTransfers,
                accounts = accounts,
                overrides = overrides,
                referenceDate = referenceDate,
                precomputedMortgageSchedules = precomputedMortgageSchedules
            )
            cycleBills.forEach { bill ->
                if (bill.isSkipped || !seenKeys.add(bill.overrideKey)) return@forEach
                val resolvedDate = DailyExpenseEngine.parseLocalDate(bill.dateIso) ?: return@forEach
                if (!resolvedDate.isBefore(baselineStartDate) && !resolvedDate.isAfter(referenceDate)) {
                    results += bill
                }
            }
            cursor = cursor.plusMonths(1)
        }
        return results
    }

    /**
     * 計算單一帳務期別 [cycle] 產生的全部自動帶入帳單（房貸、分期、愛心定期、銀行信用卡帳單扣款）。
     */
    fun projectBillsForCycle(
        cycle: YearMonth,
        installments: List<InstallmentItem>,
        mortgages: List<MortgageLoan>,
        charityDonations: List<CharityDonation>,
        bankSettings: List<BankSetting>,
        allExpenses: List<DailyExpense>,
        allTransfers: List<AccountTransfer>,
        accounts: List<BookkeepingAccount>,
        overrides: Map<String, ScheduledBillMonthlyOverride> = emptyMap(),
        referenceDate: LocalDate = LocalDate.now(),
        precomputedMortgageSchedules: Map<String, MortgageScheduleSummary> = emptyMap()
    ): List<ProjectedScheduledBill> {
        val cycleKey = cycle.format(YM_FMT)
        val refMonth = YearMonth.from(referenceDate)
        val accountMap = accounts.associateBy { it.id }
        val bankSettingMap = bankSettings
            .filter { it.bankName.isNotBlank() }
            .associateBy { it.bankName.trim() }

        val bills = mutableListOf<ProjectedScheduledBill>()

        // 1. 房貸月付金扣款（歷史月份不倒填今日 bankActualMonthlyPayment）
        mortgages.forEach { loan ->
            val summary = precomputedMortgageSchedules[loan.id]
                ?: MortgageAmortizationEngine.calculateSchedule(loan, referenceDate)
            val row = summary.schedule.firstOrNull { it.yearMonth == cycleKey } ?: return@forEach
            val defaultAmount = if (cycle.isBefore(refMonth)) {
                (row.actualBankPayment ?: row.scheduledPayment).coerceAtLeast(0L)
            } else {
                (row.actualBankPayment ?: loan.bankActualMonthlyPayment?.takeIf { it > 0L } ?: row.scheduledPayment)
                    .coerceAtLeast(0L)
            }
            if (defaultAmount <= 0L) return@forEach

            val startDate = DailyExpenseEngine.parseLocalDate(loan.startDate)
            val defaultDate = DailyExpenseEngine.effectiveDayDate(cycle, loan.paymentDay)
            // 撥款當月若扣款日早於撥款日，當月尚未首次扣款
            if (startDate != null && YearMonth.from(startDate) == cycle && defaultDate.isBefore(startDate)) {
                return@forEach
            }

            val canonicalBank = canonicalBankName(loan.bankName, bankSettings)
            val defaultAcctId = resolveDefaultPaymentAccountId(canonicalBank, accounts)
            val key = overrideKey(ScheduledBillKind.MORTGAGE, loan.id, cycle)
            val ov = overrides[key]
            val applied = applyOverride(
                defaultDate = defaultDate,
                defaultAmount = defaultAmount,
                defaultAccountId = defaultAcctId,
                override = ov,
                accountMap = accountMap
            )
            bills += ProjectedScheduledBill(
                kind = ScheduledBillKind.MORTGAGE,
                sourceId = loan.id,
                cycleYearMonth = cycleKey,
                overrideKey = key,
                title = loan.loanName.trim(),
                bankName = canonicalBank,
                amount = applied.amount,
                defaultAmount = defaultAmount,
                dateIso = applied.dateIso,
                defaultDateIso = defaultDate.format(DATE_FMT),
                paymentAccountId = applied.accountId,
                defaultPaymentAccountId = defaultAcctId,
                isViaCreditCard = false,
                periodIndex = row.period,
                totalPeriods = summary.actualPayoffPeriods,
                notes = applied.note,
                isDateOverridden = applied.isDateOverridden,
                isAmountOverridden = applied.isAmountOverridden,
                isAccountOverridden = applied.isAccountOverridden,
                isSkipped = applied.isSkipped
            )
        }

        // 2. 信用卡分期扣款
        val cycleInstallmentsByBank = LinkedHashMap<String, Long>()
        installments.forEach { item ->
            val projectedInst = projectInstallmentForCycle(
                item = item,
                cycle = cycle,
                bankSettings = bankSettings,
                overrides = overrides,
                referenceDate = referenceDate
            ) ?: return@forEach

            val canonicalBank = projectedInst.canonicalBank
            val setting = bankSettingMap[canonicalBank]
                ?: AutoSettlementEngine.findBankSetting(item.bankName, bankSettings)
            val dueDay = AutoSettlementEngine.effectiveDueDay(item.billingDay, setting)
            val defaultDate = AutoSettlementEngine.dueDateInMonth(cycle, dueDay)
            val targetCardId = resolveTargetCreditCardAccountId(canonicalBank, accounts)
            val defaultPaymentAcctId = resolveDefaultPaymentAccountId(canonicalBank, accounts)
            val key = overrideKey(ScheduledBillKind.INSTALLMENT, item.id, cycle)
            val ov = overrides[key]
            val applied = applyOverride(
                defaultDate = defaultDate,
                defaultAmount = projectedInst.defaultAmount,
                defaultAccountId = defaultPaymentAcctId,
                override = ov,
                accountMap = accountMap
            )
            val projected = ProjectedScheduledBill(
                kind = ScheduledBillKind.INSTALLMENT,
                sourceId = item.id,
                cycleYearMonth = cycleKey,
                overrideKey = key,
                title = item.itemName.trim(),
                bankName = canonicalBank,
                amount = applied.amount,
                defaultAmount = projectedInst.defaultAmount,
                dateIso = applied.dateIso,
                defaultDateIso = defaultDate.format(DATE_FMT),
                paymentAccountId = applied.accountId,
                defaultPaymentAccountId = defaultPaymentAcctId,
                targetCreditCardAccountId = targetCardId,
                isViaCreditCard = true,
                periodIndex = projectedInst.periodNumber,
                totalPeriods = item.totalPeriods,
                notes = applied.note,
                isDateOverridden = applied.isDateOverridden,
                isAmountOverridden = applied.isAmountOverridden,
                isAccountOverridden = applied.isAccountOverridden,
                isSkipped = applied.isSkipped
            )
            bills += projected
            if (!projected.isSkipped && canonicalBank.isNotEmpty()) {
                cycleInstallmentsByBank[canonicalBank] =
                    (cycleInstallmentsByBank[canonicalBank] ?: 0L) + projected.amount
            }
        }

        // 3. 愛心公益常態定期扣款
        val cycleCharityCardByBank = LinkedHashMap<String, Long>()
        charityDonations.forEach { rawDonation ->
            if (!rawDonation.isRecurring) return@forEach
            val donation = CharityDonationEngine.applyBankCreditCardDueDay(rawDonation, bankSettings)
            val defaultAmount = CharityDonationEngine.scheduledRecurringAmountInMonth(donation, cycle)
            if (defaultAmount <= 0L) return@forEach

            val canonicalBank = canonicalBankName(donation.bankName, bankSettings)
            val isViaCard = donation.paymentMethod == CharityPaymentMethod.CREDIT_CARD
            val defaultDate = DailyExpenseEngine.effectiveDayDate(cycle, donation.deductionDay)
            val preferCash = !isViaCard && donation.paymentMethod == CharityPaymentMethod.OTHER && canonicalBank.isEmpty()
            val defaultPaymentAcctId = resolveDefaultPaymentAccountId(canonicalBank, accounts, preferCash = preferCash)
            val targetCardId = if (isViaCard) resolveTargetCreditCardAccountId(canonicalBank, accounts) else ""
            val key = overrideKey(ScheduledBillKind.CHARITY, donation.id, cycle)
            val ov = overrides[key]
            val applied = applyOverride(
                defaultDate = defaultDate,
                defaultAmount = defaultAmount,
                defaultAccountId = defaultPaymentAcctId,
                override = ov,
                accountMap = accountMap
            )
            val projected = ProjectedScheduledBill(
                kind = ScheduledBillKind.CHARITY,
                sourceId = donation.id,
                cycleYearMonth = cycleKey,
                overrideKey = key,
                title = donation.organizationName.trim(),
                bankName = canonicalBank,
                amount = applied.amount,
                defaultAmount = defaultAmount,
                dateIso = applied.dateIso,
                defaultDateIso = defaultDate.format(DATE_FMT),
                paymentAccountId = applied.accountId,
                defaultPaymentAccountId = defaultPaymentAcctId,
                targetCreditCardAccountId = targetCardId,
                isViaCreditCard = isViaCard,
                notes = applied.note,
                isDateOverridden = applied.isDateOverridden,
                isAmountOverridden = applied.isAmountOverridden,
                isAccountOverridden = applied.isAccountOverridden,
                isSkipped = applied.isSkipped
            )
            bills += projected
            if (!projected.isSkipped && isViaCard && canonicalBank.isNotEmpty()) {
                cycleCharityCardByBank[canonicalBank] =
                    (cycleCharityCardByBank[canonicalBank] ?: 0L) + projected.amount
            }
        }

        // 4. 銀行信用卡當期帳單自動扣款（活存 → 信用卡清償，不重複計入本月支出）
        val cycleDailyCardByBank = LinkedHashMap<String, Long>()
        allExpenses.forEach { exp ->
            if (exp.cardBillSettled) return@forEach
            val linkedAccount = accountMap[exp.accountId]
            val effectiveMethod = linkedAccount?.type?.toDefaultPaymentMethod() ?: exp.paymentMethod
            if (effectiveMethod != DailyPaymentMethod.CREDIT_CARD) return@forEach

            val rawBank = exp.bankName.trim().ifBlank { linkedAccount?.linkedBankName.orEmpty().trim() }
            if (rawBank.isEmpty()) return@forEach
            val canonicalBank = canonicalBankName(rawBank, bankSettings)
            val expDate = DailyExpenseEngine.parseLocalDate(exp.expenseDate) ?: return@forEach
            val setting = bankSettingMap[canonicalBank]
            val dueYm = resolveCreditCardDueMonth(exp, expDate, setting)
            if (dueYm == cycle) {
                cycleDailyCardByBank[canonicalBank] = (cycleDailyCardByBank[canonicalBank] ?: 0L) + exp.amount
            }
        }

        // 計算使用者當月是否已手動建立「活存 → 該銀行信用卡」轉帳（防雙重扣款）
        val manualPaidByBank = LinkedHashMap<String, Long>()
        allTransfers.forEach { tr ->
            val trDate = DailyExpenseEngine.parseLocalDate(tr.transferDate) ?: return@forEach
            if (YearMonth.from(trDate) != cycle) return@forEach
            val targetAcct = accountMap[tr.toAccountId] ?: return@forEach
            if (targetAcct.type != BookkeepingAccountType.CREDIT_CARD) return@forEach
            val rawBank = targetAcct.linkedBankName.trim().ifBlank { targetAcct.name.trim() }
            val canonicalBank = canonicalBankName(rawBank, bankSettings)
            if (canonicalBank.isNotEmpty()) {
                manualPaidByBank[canonicalBank] = (manualPaidByBank[canonicalBank] ?: 0L) + tr.amount.coerceAtLeast(0L)
            }
        }

        val allBillBanks = linkedSetOf<String>().apply {
            addAll(cycleDailyCardByBank.keys)
            addAll(cycleInstallmentsByBank.keys)
            addAll(cycleCharityCardByBank.keys)
        }

        allBillBanks.forEach { canonicalBank ->
            val dailyAmt = cycleDailyCardByBank[canonicalBank] ?: 0L
            val instAmt = cycleInstallmentsByBank[canonicalBank] ?: 0L
            val charityAmt = cycleCharityCardByBank[canonicalBank] ?: 0L
            val grossTotal = (dailyAmt + instAmt + charityAmt).coerceAtLeast(0L)
            val manualPaid = manualPaidByBank[canonicalBank] ?: 0L
            val defaultAmount = (grossTotal - manualPaid).coerceAtLeast(0L)
            val key = overrideKey(ScheduledBillKind.CREDIT_CARD_BILL, canonicalBank, cycle)
            val ov = overrides[key]
            if (grossTotal <= 0L && ov == null) return@forEach
            if (defaultAmount <= 0L && ov == null) return@forEach

            val setting = bankSettingMap[canonicalBank]
            val dueDay = setting?.paymentDueDay ?: inferFallbackDueDayForBank(
                canonicalBank = canonicalBank,
                installments = installments,
                charityDonations = charityDonations,
                bankSettings = bankSettings
            )
            val defaultDate = DailyExpenseEngine.effectiveDayDate(cycle, dueDay)
            val defaultPaymentAcctId = resolveDefaultPaymentAccountId(canonicalBank, accounts)
            val targetCardId = resolveTargetCreditCardAccountId(canonicalBank, accounts)
            val applied = applyOverride(
                defaultDate = defaultDate,
                defaultAmount = defaultAmount,
                defaultAccountId = defaultPaymentAcctId,
                override = ov,
                accountMap = accountMap
            )
            bills += ProjectedScheduledBill(
                kind = ScheduledBillKind.CREDIT_CARD_BILL,
                sourceId = canonicalBank,
                cycleYearMonth = cycleKey,
                overrideKey = key,
                title = canonicalBank,
                bankName = canonicalBank,
                amount = applied.amount,
                defaultAmount = defaultAmount,
                dateIso = applied.dateIso,
                defaultDateIso = defaultDate.format(DATE_FMT),
                paymentAccountId = applied.accountId,
                defaultPaymentAccountId = defaultPaymentAcctId,
                targetCreditCardAccountId = targetCardId,
                isViaCreditCard = false,
                cardDailyAmount = dailyAmt,
                cardInstallmentAmount = instAmt,
                cardCharityAmount = charityAmt,
                cardManualPaidAmount = manualPaid,
                notes = applied.note,
                isDateOverridden = applied.isDateOverridden,
                isAmountOverridden = applied.isAmountOverridden,
                isAccountOverridden = applied.isAccountOverridden,
                isSkipped = applied.isSkipped
            )
        }

        return bills
    }

    /** 依單筆刷卡日與銀行結帳／繳款日推算該筆消費歸屬的實際「扣款月份（Due YearMonth）」。 */
    internal fun resolveCreditCardDueMonth(
        expense: DailyExpense,
        expenseDate: LocalDate,
        bankSetting: BankSetting?
    ): YearMonth {
        val explicitClosingYm = FinancialSummaryCalculator.normalizeBillingCycle(expense.billingCycle)
            ?.let { DailyExpenseEngine.parseYearMonth(it) }
        if (bankSetting == null) {
            return explicitClosingYm ?: YearMonth.from(expenseDate)
        }
        val closingYm = explicitClosingYm ?: FinancialSummaryCalculator.resolveBillingCycleForExpenseDate(
            closingDay = bankSetting.statementClosingDay,
            paymentDueDay = bankSetting.paymentDueDay,
            expenseDate = expenseDate
        ).closingYearMonth
        return if (bankSetting.paymentDueDay < bankSetting.statementClosingDay) {
            closingYm.plusMonths(1)
        } else {
            closingYm
        }
    }

    private fun inferFallbackDueDayForBank(
        canonicalBank: String,
        installments: List<InstallmentItem>,
        charityDonations: List<CharityDonation>,
        bankSettings: List<BankSetting>
    ): Int {
        installments.firstOrNull {
            canonicalBankName(it.bankName, bankSettings).equals(canonicalBank, ignoreCase = true)
        }?.let { return it.billingDay.coerceIn(1, 31) }

        charityDonations.firstOrNull {
            it.isRecurring &&
                it.paymentMethod == CharityPaymentMethod.CREDIT_CARD &&
                canonicalBankName(it.bankName, bankSettings).equals(canonicalBank, ignoreCase = true)
        }?.let { return it.deductionDay.coerceIn(1, 31) }

        return 15
    }

    /**
     * 安全計算單一帳戶可開始自動扣減週期帳單的最早日期（避免回溯多年舊房貸壓垮期初餘額）。
     */
    fun resolveAccountBaselineDate(
        account: BookkeepingAccount,
        globalBaselineMonth: YearMonth
    ): LocalDate {
        val globalDate = globalBaselineMonth.atDay(1)
        if (account.createdAt <= 0L) return globalDate
        val createdMonthStart = runCatching {
            val createdDate = Instant.ofEpochMilli(account.createdAt)
                .atZone(ZoneId.systemDefault())
                .toLocalDate()
            YearMonth.from(createdDate).atDay(1)
        }.getOrDefault(globalDate)
        return if (createdMonthStart.isAfter(globalDate)) createdMonthStart else globalDate
    }

    private data class AppliedOverride(
        val dateIso: String,
        val amount: Long,
        val accountId: String,
        val note: String,
        val isDateOverridden: Boolean,
        val isAmountOverridden: Boolean,
        val isAccountOverridden: Boolean,
        val isSkipped: Boolean
    )

    private fun applyOverride(
        defaultDate: LocalDate,
        defaultAmount: Long,
        defaultAccountId: String,
        override: ScheduledBillMonthlyOverride?,
        accountMap: Map<String, BookkeepingAccount>
    ): AppliedOverride {
        val defaultDateIso = defaultDate.format(DATE_FMT)
        if (override == null) {
            return AppliedOverride(
                dateIso = defaultDateIso,
                amount = defaultAmount,
                accountId = defaultAccountId,
                note = "",
                isDateOverridden = false,
                isAmountOverridden = false,
                isAccountOverridden = false,
                isSkipped = false
            )
        }
        val validDate = override.overrideDateIso
            ?.trim()
            ?.take(10)
            ?.takeIf { DailyExpenseEngine.parseLocalDate(it) != null }
        val finalDateIso = validDate ?: defaultDateIso
        val finalAmount = override.overrideAmount
            ?.takeIf { it > 0L }
            ?.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT)
            ?: defaultAmount
        val validAccountId = override.overrideAccountId
            ?.trim()
            ?.takeIf { it.isNotEmpty() && accountMap.containsKey(it) }
        val finalAccountId = validAccountId ?: defaultAccountId
        val finalNote = override.overrideNote?.trim()?.take(200).orEmpty()

        return AppliedOverride(
            dateIso = finalDateIso,
            amount = finalAmount,
            accountId = finalAccountId,
            note = finalNote,
            isDateOverridden = validDate != null && validDate != defaultDateIso,
            isAmountOverridden = override.overrideAmount != null && finalAmount != defaultAmount,
            isAccountOverridden = validAccountId != null && validAccountId != defaultAccountId,
            isSkipped = override.skipped
        )
    }
}
