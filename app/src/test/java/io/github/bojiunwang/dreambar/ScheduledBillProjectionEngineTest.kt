package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.engine.ScheduledBillProjectionEngine
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillMonthlyOverride
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.CharityPortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.engine.SpriteScopeAggregationEngine
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteRawLedgerInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * 檔案層級：Test / 自動帶入帳單投影引擎與會計防重複精算單元測試
 * 套用模式：Robolectric Unit Test
 *
 * 為什麼這樣設計（Why）：
 * 驗證房貸、信用卡分期、愛心定期扣款與銀行信用卡帳單扣款自動帶入記帳本時：
 * 1. 本月支出、活存餘額、信用卡待繳與總淨值完全守恆且絕不重複計算卡費。
 * 2. 未到扣款日前不會提前扣減活存餘額；同月已手動繳卡費時會自動扣除已繳金額。
 * 3. 支援跨月改期、金額調整、帳戶覆寫與單月略過，且能完整走過 JSON 備份還原。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ScheduledBillProjectionEngineTest {

    private fun epochOf(date: LocalDate): Long =
        date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun sampleAccounts(createdAt: Long): List<BookkeepingAccount> = listOf(
        BookkeepingAccount(
            id = "bank_esun",
            name = "玉山活存",
            type = BookkeepingAccountType.BANK,
            initialBalance = 200_000L,
            linkedBankName = "玉山銀行",
            createdAt = createdAt,
            updatedAt = createdAt
        ),
        BookkeepingAccount(
            id = "card_esun",
            name = "玉山信用卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            initialBalance = 0L,
            linkedBankName = "玉山銀行",
            createdAt = createdAt,
            updatedAt = createdAt
        )
    )

    private fun sampleBankSettings(): List<BankSetting> = listOf(
        BankSetting(
            id = "bs_esun",
            bankName = "玉山銀行",
            statementClosingDay = 10,
            paymentDueDay = 25
        )
    )

    private fun sampleMortgage(): MortgageLoan = MortgageLoan(
        id = "loan_home",
        loanName = "溫馨小窩房貸",
        bankName = "玉山銀行",
        principalAmount = 6_000_000L,
        totalMonths = 360,
        gracePeriodMonths = 0,
        repaymentMethod = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT,
        startDate = "2026-01-01",
        paymentDay = 15,
        initialAnnualRate = 2.185,
        bankActualMonthlyPayment = 25_000L
    )

    private fun sampleInstallment(): InstallmentItem = InstallmentItem(
        id = "inst_macbook",
        itemName = "MacBook Pro 分期",
        bankName = "玉山銀行",
        totalAmount = 60_000L,
        totalPeriods = 12,
        remainingPeriods = 10,
        amountPerPeriod = 5_000L,
        firstPeriodAmount = 5_000L,
        billingDay = 10,
        purchaseDate = "2026-03-01",
        category = "TECH"
    )

    private fun sampleCardCharity(): CharityDonation = CharityDonation(
        id = "charity_card",
        organizationName = "家扶基金會",
        kind = CharityDonationKind.RECURRING,
        frequency = CharityDonationFrequency.MONTHLY,
        amount = 1_000L,
        startDate = "2026-01-05",
        deductionDay = 12,
        status = CharityDonationStatus.ACTIVE,
        paymentMethod = CharityPaymentMethod.CREDIT_CARD,
        bankName = "玉山銀行"
    )

    private fun sampleBankCharity(): CharityDonation = CharityDonation(
        id = "charity_bank",
        organizationName = "伊甸基金會",
        kind = CharityDonationKind.RECURRING,
        frequency = CharityDonationFrequency.MONTHLY,
        amount = 600L,
        startDate = "2026-01-05",
        deductionDay = 18,
        status = CharityDonationStatus.ACTIVE,
        paymentMethod = CharityPaymentMethod.BANK_TRANSFER,
        bankName = "玉山銀行"
    )

    @Test
    fun summarize_projectsAllFourBillKindsWithZeroDoubleCountingAndConservedNetWorth() {
        val accounts = sampleAccounts(epochOf(LocalDate.of(2026, 6, 1)))
        val dailyCardExpense = DailyExpense(
            id = "exp_dining",
            title = "週末聚餐",
            amount = 2_400L,
            category = DailyExpenseCategory.FOOD.name,
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "玉山銀行",
            accountId = "card_esun",
            expenseDate = "2026-06-08"
        )

        // 參考日期設在 2026-06-28（全部四類帳單皆已過扣款日）
        val summary = DailyExpenseEngine.summarize(
            allExpenses = listOf(dailyCardExpense),
            templates = emptyList(),
            selectedMonth = YearMonth.of(2026, 6),
            referenceDate = LocalDate.of(2026, 6, 28),
            accounts = accounts,
            includeScheduledBills = true,
            installments = listOf(sampleInstallment()),
            mortgages = listOf(sampleMortgage()),
            charityDonations = listOf(sampleCardCharity(), sampleBankCharity()),
            bankSettings = sampleBankSettings(),
            autoBillDeductionBaselineMonth = YearMonth.of(2026, 6)
        )

        val bills = summary.projectedScheduledBills
        assertEquals(5, bills.size) // 房貸 + 分期 + 2筆愛心 + 玉山卡費
        val mortgageBill = bills.first { it.kind == ScheduledBillKind.MORTGAGE }
        val installmentBill = bills.first { it.kind == ScheduledBillKind.INSTALLMENT }
        val cardBill = bills.first { it.kind == ScheduledBillKind.CREDIT_CARD_BILL }

        assertEquals(25_000L, mortgageBill.amount)
        assertEquals(5_000L, installmentBill.amount)
        // 卡費組成：日常刷卡 2,400 + 分期 5,000 + 刷卡愛心 1,000 = 8,400
        assertEquals(8_400L, cardBill.amount)
        assertEquals(2_400L, cardBill.cardDailyAmount)
        assertEquals(5_000L, cardBill.cardInstallmentAmount)
        assertEquals(1_000L, cardBill.cardCharityAmount)

        // 本月支出 = 日常 2,400 + 房貸 25,000 + 分期 5,000 + 刷卡愛心 1,000 + 轉帳愛心 600 = 34,000（絕不重複計入 8,400 卡費！）
        assertEquals(2_400L, summary.monthDailyExpenseTotal)
        assertEquals(31_600L, summary.monthScheduledBillExpenseTotal)
        assertEquals(34_000L, summary.monthTotal)

        // 帳戶餘額驗證：
        // 玉山活存 = 200,000 - 25,000 (房貸) - 600 (轉帳愛心) - 8,400 (卡費) = 166,000
        // 玉山信用卡 = 2,400 + 5,000 + 1,000 - 8,400 (自動扣款沖銷) = 0
        // 總淨值 = 166,000 == 200,000 - 34,000（完全守恆！）
        val bankSummary = summary.accountSummaries.first { it.account.id == "bank_esun" }
        val cardSummary = summary.accountSummaries.first { it.account.id == "card_esun" }
        assertEquals(166_000L, bankSummary.currentBalance)
        assertEquals(0L, cardSummary.currentBalance)
        assertEquals(166_000L, summary.totalNetAssets)

        // 明細群組應納入自動帳單項目
        val scheduledEntries = summary.ledgerDayGroups
            .flatMap { it.entries }
            .filterIsInstance<DailyLedgerEntry.ScheduledBillEntry>()
        assertEquals(5, scheduledEntries.size)
    }

    @Test
    fun summarize_beforeDueDate_showsBillsInMonthTotalWithoutPrematureBankDeduction() {
        val accounts = sampleAccounts(epochOf(LocalDate.of(2026, 6, 1)))
        // 參考日期設在 2026-06-05（房貸 15 日與卡費 25 日尚未到扣款日）
        val summary = DailyExpenseEngine.summarize(
            allExpenses = emptyList(),
            templates = emptyList(),
            selectedMonth = YearMonth.of(2026, 6),
            referenceDate = LocalDate.of(2026, 6, 5),
            accounts = accounts,
            includeScheduledBills = true,
            installments = listOf(sampleInstallment()),
            mortgages = listOf(sampleMortgage()),
            charityDonations = emptyList(),
            bankSettings = sampleBankSettings(),
            autoBillDeductionBaselineMonth = YearMonth.of(2026, 6)
        )

        // 本月支出應反映 25,000 房貸 + 5,000 分期 = 30,000
        assertEquals(30_000L, summary.monthTotal)
        // 但 6/5 尚未到期，玉山活存仍保持 200,000 未提前扣款
        val bankSummary = summary.accountSummaries.first { it.account.id == "bank_esun" }
        assertEquals(200_000L, bankSummary.currentBalance)
    }

    @Test
    fun summarize_subtractsManualCardPaymentTransferFromAutoCardBill() {
        val accounts = sampleAccounts(epochOf(LocalDate.of(2026, 6, 1)))
        val dailyCardExpense = DailyExpense(
            id = "exp_card",
            title = "百貨購物",
            amount = 3_000L,
            category = DailyExpenseCategory.SHOPPING.name,
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "玉山銀行",
            accountId = "card_esun",
            expenseDate = "2026-06-05"
        )
        // 使用者已於 6/20 手動轉帳繳款 3,000 元給玉山信用卡
        val manualPayment = AccountTransfer(
            id = "tr_manual_pay",
            fromAccountId = "bank_esun",
            toAccountId = "card_esun",
            amount = 3_000L,
            transferDate = "2026-06-20"
        )

        val summary = DailyExpenseEngine.summarize(
            allExpenses = listOf(dailyCardExpense),
            templates = emptyList(),
            allTransfers = listOf(manualPayment),
            selectedMonth = YearMonth.of(2026, 6),
            referenceDate = LocalDate.of(2026, 6, 28),
            accounts = accounts,
            includeScheduledBills = true,
            installments = listOf(sampleInstallment()), // 5,000 分期
            mortgages = emptyList(),
            charityDonations = emptyList(),
            bankSettings = sampleBankSettings(),
            autoBillDeductionBaselineMonth = YearMonth.of(2026, 6)
        )

        val cardBill = summary.projectedScheduledBills.first { it.kind == ScheduledBillKind.CREDIT_CARD_BILL }
        // 總卡費 8,000 - 手動已繳 3,000 = 自動卡費只扣剩餘 5,000
        assertEquals(3_000L, cardBill.cardManualPaidAmount)
        assertEquals(5_000L, cardBill.amount)

        // 玉山活存 = 200,000 - 3,000 (手動) - 5,000 (自動補扣) = 192,000；信用卡結清歸零
        val bankSummary = summary.accountSummaries.first { it.account.id == "bank_esun" }
        val cardSummary = summary.accountSummaries.first { it.account.id == "card_esun" }
        assertEquals(192_000L, bankSummary.currentBalance)
        assertEquals(0L, cardSummary.currentBalance)
    }

    @Test
    fun overrides_supportCrossMonthShiftAmountEditAndSkip() {
        val accounts = sampleAccounts(epochOf(LocalDate.of(2026, 6, 1)))
        val mortgage = sampleMortgage()
        val juneKey = ScheduledBillProjectionEngine.overrideKey(
            kind = ScheduledBillKind.MORTGAGE,
            sourceId = mortgage.id,
            cycle = YearMonth.of(2026, 6)
        )
        // 將 6 月房貸改期至 7/2 且調整實扣金額為 26,200
        val shiftOverrides = mapOf(
            juneKey to ScheduledBillMonthlyOverride(
                overrideDateIso = "2026-07-02",
                overrideAmount = 26_200L,
                overrideNote = "遇端午順延跨月"
            )
        )

        val juneSummary = DailyExpenseEngine.summarize(
            allExpenses = emptyList(),
            templates = emptyList(),
            selectedMonth = YearMonth.of(2026, 6),
            referenceDate = LocalDate.of(2026, 6, 30),
            accounts = accounts,
            includeScheduledBills = true,
            mortgages = listOf(mortgage),
            scheduledBillOverrides = shiftOverrides,
            autoBillDeductionBaselineMonth = YearMonth.of(2026, 6)
        )
        assertNull(juneSummary.projectedScheduledBills.firstOrNull { it.overrideKey == juneKey })

        val julySummary = DailyExpenseEngine.summarize(
            allExpenses = emptyList(),
            templates = emptyList(),
            selectedMonth = YearMonth.of(2026, 7),
            referenceDate = LocalDate.of(2026, 7, 5),
            accounts = accounts,
            includeScheduledBills = true,
            mortgages = listOf(mortgage),
            scheduledBillOverrides = shiftOverrides,
            autoBillDeductionBaselineMonth = YearMonth.of(2026, 6)
        )
        val shifted = julySummary.projectedScheduledBills.firstOrNull { it.overrideKey == juneKey }
        assertNotNull(shifted)
        assertEquals("2026-07-02", shifted!!.dateIso)
        assertEquals(26_200L, shifted.amount)
        assertTrue(shifted.isDateOverridden)
        assertTrue(shifted.isAmountOverridden)

        // 測試本月略過：不計入本月支出也不扣減活存餘額
        val skipOverrides = mapOf(juneKey to ScheduledBillMonthlyOverride(skipped = true))
        val skippedSummary = DailyExpenseEngine.summarize(
            allExpenses = emptyList(),
            templates = emptyList(),
            selectedMonth = YearMonth.of(2026, 6),
            referenceDate = LocalDate.of(2026, 6, 28),
            accounts = accounts,
            includeScheduledBills = true,
            mortgages = listOf(mortgage),
            scheduledBillOverrides = skipOverrides,
            autoBillDeductionBaselineMonth = YearMonth.of(2026, 6)
        )
        assertEquals(0L, skippedSummary.monthTotal)
        assertEquals(200_000L, skippedSummary.accountSummaries.first { it.account.id == "bank_esun" }.currentBalance)
    }

    @Test
    fun baselineMonth_protectsHistoricalAccountsFromRetroactiveMortgageDeduction() {
        // 帳戶建立於 2024 年且房貸已繳 2 年，但基準月份設在 2026-06，不應把 2024~2026-05 的舊房貸一口氣扣掉
        val oldAccount = sampleAccounts(epochOf(LocalDate.of(2024, 1, 1)))
        val oldMortgage = sampleMortgage().copy(startDate = "2024-01-01")
        val summary = DailyExpenseEngine.summarize(
            allExpenses = emptyList(),
            templates = emptyList(),
            selectedMonth = YearMonth.of(2026, 6),
            referenceDate = LocalDate.of(2026, 6, 28),
            accounts = oldAccount,
            includeScheduledBills = true,
            mortgages = listOf(oldMortgage),
            autoBillDeductionBaselineMonth = YearMonth.of(2026, 6)
        )

        val bankSummary = summary.accountSummaries.first { it.account.id == "bank_esun" }
        // 僅扣減 2026-06 單期 25,000 -> 175,000
        assertEquals(175_000L, bankSummary.currentBalance)
    }

    @Test
    fun exportImportCodec_roundTripsScheduledBillOverrides() {
        val overrides = mapOf(
            "MORTGAGE|loan_home|2026-06" to ScheduledBillMonthlyOverride(
                overrideDateIso = "2026-06-18",
                overrideAmount = 25_500L,
                overrideAccountId = "bank_esun",
                overrideNote = "利率微調",
                skipped = false
            ),
            "CHARITY|charity_card|2026-06" to ScheduledBillMonthlyOverride(skipped = true)
        )

        val json = ExportImportCodec.toJsonBackup(
            items = emptyList(),
            bankSettings = emptyList(),
            scheduledBillOverrides = overrides
        )
        val restored = ExportImportCodec.parseJsonBackup(json).getOrThrow()
        assertEquals(overrides, restored.scheduledBillOverrides)
    }

    @Test
    fun financialSummaryCalculator_doesNotDoubleCountMortgageInDashboardFallback() {
        val mortgage = sampleMortgage()
        val mortgagePortfolio = MortgageAmortizationEngine.calculatePortfolio(
            loans = listOf(mortgage),
            referenceDate = LocalDate.of(2026, 6, 20)
        )
        val dailyPortfolio = DailyExpenseEngine.summarize(
            allExpenses = listOf(
                DailyExpense(
                    id = "e1",
                    title = "午餐",
                    amount = 500L,
                    category = DailyExpenseCategory.FOOD.name,
                    paymentMethod = DailyPaymentMethod.CASH,
                    expenseDate = "2026-06-10"
                )
            ),
            templates = emptyList(),
            selectedMonth = YearMonth.of(2026, 6),
            referenceDate = LocalDate.of(2026, 6, 20),
            includeScheduledBills = true,
            mortgages = listOf(mortgage),
            autoBillDeductionBaselineMonth = YearMonth.of(2026, 6)
        )

        val dashboardSummary = FinancialSummaryCalculator.calculateSummary(
            items = emptyList(),
            bankSettings = emptyList(),
            mortgagePortfolio = mortgagePortfolio,
            includeMortgages = true,
            dailyExpensePortfolio = dailyPortfolio,
            includeDailyExpenses = true,
            allDailyExpenses = null, // 觸發 fallback 路徑，驗證只加日常 500 而非 25,500
            referenceDate = LocalDate.of(2026, 6, 20)
        )

        // 總覽本月合計 = 房貸 25,000 + 日常 500 = 25,500（不可重複把房貸算兩次成 50,500）
        assertEquals(25_500L, dashboardSummary.monthlyDueTotal)
    }

    @Test
    fun summarize_dailyBudgetAndTagBreakdownUseDailySpendOnlyWithoutMortgageInflation() {
        val dailyExpense = DailyExpense(
            id = "e_trip",
            title = "咖啡",
            amount = 3_000L,
            category = DailyExpenseCategory.FOOD.name,
            paymentMethod = DailyPaymentMethod.CASH,
            expenseDate = "2026-06-10",
            tags = listOf("旅遊")
        )
        val summary = DailyExpenseEngine.summarize(
            allExpenses = listOf(dailyExpense),
            templates = emptyList(),
            selectedMonth = YearMonth.of(2026, 6),
            monthlyBudget = 15_000L,
            referenceDate = LocalDate.of(2026, 6, 20),
            includeScheduledBills = true,
            mortgages = listOf(sampleMortgage()), // 25,000 房貸
            autoBillDeductionBaselineMonth = YearMonth.of(2026, 6)
        )

        // 記帳本本月總支出仍含房貸 = 28,000
        assertEquals(3_000L, summary.monthDailyExpenseTotal)
        assertEquals(1, summary.monthDailyExpenseCount)
        assertEquals(28_000L, summary.monthTotal)

        // 但日常安心額度只看純日常 3,000 / 15,000 = 20% HEALTHY
        assertEquals(DailyBudgetStatus.HEALTHY, summary.budgetStatus)
        assertEquals(0.2f, summary.budgetUsageRatio, 0.001f)
        assertEquals(12_000L, summary.remainingBudget)
        assertEquals(0L, summary.overBudgetAmount)

        // 標籤佔比分母也只看純日常 3,000，而非被房貸稀釋的 28,000
        val tripTag = summary.tagBreakdown.first { it.tag == "旅遊" }
        assertEquals(1.0f, tripTag.ratio, 0.001f)
    }

    @Test
    fun spriteSnapshot_totalMonthlyOutflowWithDaily_doesNotDoubleCountScheduledBills() {
        val mortgage = sampleMortgage()
        val installment = sampleInstallment()
        val mortgagePortfolio = MortgageAmortizationEngine.calculatePortfolio(
            loans = listOf(mortgage),
            referenceDate = LocalDate.of(2026, 6, 20)
        )
        val dailyPortfolio = DailyExpenseEngine.summarize(
            allExpenses = listOf(
                DailyExpense(
                    id = "e1",
                    title = "晚餐",
                    amount = 800L,
                    category = DailyExpenseCategory.FOOD.name,
                    paymentMethod = DailyPaymentMethod.CASH,
                    expenseDate = "2026-06-12"
                )
            ),
            templates = emptyList(),
            selectedMonth = YearMonth.of(2026, 6),
            referenceDate = LocalDate.of(2026, 6, 20),
            includeScheduledBills = true,
            installments = listOf(installment), // 5,000
            mortgages = listOf(mortgage), // 25,000
            autoBillDeductionBaselineMonth = YearMonth.of(2026, 6)
        )
        val input = SpriteRawLedgerInput(
            allInstallments = listOf(installment),
            allDailyExpenses = listOf(
                DailyExpense(
                    id = "d_pure",
                    title = "午餐",
                    amount = 800L,
                    category = "FOOD",
                    paymentMethod = DailyPaymentMethod.CASH,
                    expenseDate = "2026-06-12"
                )
            ),
            bankSettings = emptyList(),
            bookkeepingAccounts = emptyList(),
            accountTransfers = emptyList(),
            mortgages = listOf(mortgage),
            charityDonations = emptyList(),
            incomeRecords = emptyList()
        )
        val analysis = SpriteScopeAggregationEngine.aggregate(
            input = input,
            scope = SpriteAnalysisScope.defaultCurrentMonth(YearMonth.of(2026, 6)),
            referenceDate = LocalDate.of(2026, 6, 20)
        )
        assertEquals(800L, analysis.currentMonthDailySpent)
        assertTrue(analysis.totalOutflow > analysis.currentMonthFixedOutflow)
        assertEquals(analysis.currentMonthFixedOutflow + 800L, analysis.totalOutflow)
    }

    @Test
    fun resolveAccounts_neverCrossMatchesOtherBanksCreditCardOrCashWallet() {
        val createdAt = epochOf(LocalDate.of(2026, 12, 1))
        val accounts = listOf(
            BookkeepingAccount(
                id = "cash_wallet",
                name = "現金錢包",
                type = BookkeepingAccountType.CASH,
                initialBalance = 50_000L,
                createdAt = createdAt,
                updatedAt = createdAt
            ),
            // 模擬實機狀況：預設信用卡已被使用者改名並綁定為「台新信用卡」
            BookkeepingAccount(
                id = io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.DEFAULT_CREDIT_ID,
                name = "台新信用卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                initialBalance = 0L,
                linkedBankName = "台新銀行",
                createdAt = createdAt,
                updatedAt = createdAt
            ),
            BookkeepingAccount(
                id = "bank_taishin",
                name = "台新活存",
                type = BookkeepingAccountType.BANK,
                initialBalance = 100_000L,
                linkedBankName = "台新銀行",
                createdAt = createdAt,
                updatedAt = createdAt
            )
        )
        val shanghaiInstallment = InstallmentItem(
            id = "inst_shanghai",
            itemName = "Vic Wang",
            bankName = "上海銀行",
            totalAmount = 5_250L,
            totalPeriods = 6,
            remainingPeriods = 6,
            amountPerPeriod = 875L,
            firstPeriodAmount = 875L,
            billingDay = 4,
            purchaseDate = "2026-11-10",
            category = "SHOPPING"
        )
        val fubonInstallment = InstallmentItem(
            id = "inst_fubon",
            itemName = "汽車強制險",
            bankName = "台北富邦",
            totalAmount = 8_190L,
            totalPeriods = 6,
            remainingPeriods = 2,
            amountPerPeriod = 1_365L,
            firstPeriodAmount = 1_365L,
            billingDay = 6,
            purchaseDate = "2026-07-10",
            category = "INSURANCE"
        )

        val summary = DailyExpenseEngine.summarize(
            allExpenses = emptyList(),
            templates = emptyList(),
            selectedMonth = YearMonth.of(2026, 12),
            referenceDate = LocalDate.of(2026, 12, 31),
            accounts = accounts,
            includeScheduledBills = true,
            installments = listOf(shanghaiInstallment, fubonInstallment),
            bankSettings = listOf(
                BankSetting(id = "bs_sh", bankName = "上海銀行", statementClosingDay = 4, paymentDueDay = 23),
                BankSetting(id = "bs_fb", bankName = "台北富邦", statementClosingDay = 6, paymentDueDay = 22)
            ),
            autoBillDeductionBaselineMonth = YearMonth.of(2026, 12)
        )

        val shBills = summary.projectedScheduledBills.filter { it.bankName == "上海銀行" }
        val fbBills = summary.projectedScheduledBills.filter { it.bankName == "台北富邦" }
        assertTrue(shBills.isNotEmpty() && fbBills.isNotEmpty())
        (shBills + fbBills).forEach { bill ->
            assertEquals("不可錯配他行信用卡：${bill.title}", "", bill.targetCreditCardAccountId)
            assertEquals("不可誤扣現金錢包或他行活存：${bill.title}", "", bill.paymentAccountId)
        }

        // 確認現金錢包、台新信用卡與台新活存餘額完全不受污染
        assertEquals(50_000L, summary.accountSummaries.first { it.account.id == "cash_wallet" }.currentBalance)
        assertEquals(0L, summary.accountSummaries.first { it.account.id == io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.DEFAULT_CREDIT_ID }.currentBalance)
        assertEquals(100_000L, summary.accountSummaries.first { it.account.id == "bank_taishin" }.currentBalance)
    }

    @Test
    fun resolveAccounts_allowsGenericUnboundDefaultBankAndCard() {
        val accounts = listOf(
            BookkeepingAccount(
                id = io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.DEFAULT_BANK_ID,
                name = "活存銀行",
                type = BookkeepingAccountType.BANK,
                linkedBankName = ""
            ),
            BookkeepingAccount(
                id = io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.DEFAULT_CREDIT_ID,
                name = "信用卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = ""
            )
        )

        assertEquals(
            io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.DEFAULT_BANK_ID,
            ScheduledBillProjectionEngine.resolveDefaultPaymentAccountId("上海銀行", accounts)
        )
        assertEquals(
            io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.DEFAULT_CREDIT_ID,
            ScheduledBillProjectionEngine.resolveTargetCreditCardAccountId("上海銀行", accounts)
        )

        // 若預設帳戶雖未填 linkedBankName，但名稱已改為「台新信用卡」，仍不可誤配給上海銀行
        val renamedCards = listOf(
            BookkeepingAccount(
                id = io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.DEFAULT_CREDIT_ID,
                name = "台新信用卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = ""
            )
        )
        assertEquals(
            "",
            ScheduledBillProjectionEngine.resolveTargetCreditCardAccountId("上海銀行", renamedCards)
        )
    }
}
