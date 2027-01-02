package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.ScheduledBillProjectionEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteScopeAggregationEngine
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillMonthlyOverride
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteRawLedgerInput
import io.github.bojiunwang.dreambar.domain.model.SpriteScopeMode
import io.github.bojiunwang.dreambar.domain.model.SpriteScopePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * 測試層級：JVM Unit Test — [SpriteScopeAggregationEngine] 與 [SpriteAnalysisScope] 驗證。
 */
class SpriteScopeAggregationEngineTest {

    private val refDate = LocalDate.of(2026, 12, 15)
    private val refYm = YearMonth.of(2026, 12)

    private fun emptyInput(): SpriteRawLedgerInput = SpriteRawLedgerInput(
        allInstallments = emptyList(),
        allDailyExpenses = emptyList(),
        bankSettings = emptyList(),
        bookkeepingAccounts = emptyList(),
        accountTransfers = emptyList(),
        mortgages = emptyList(),
        charityDonations = emptyList(),
        incomeRecords = emptyList()
    )

    @Test
    fun `scope create validates bounds and presets match expected month formulas`() {
        val thisMonth = SpriteScopeAggregationEngine.resolvePresetScope(SpriteScopePreset.THIS_MONTH, null, refYm)
        assertEquals(YearMonth.of(2026, 12), thisMonth.startYearMonth)
        assertEquals(YearMonth.of(2026, 12), thisMonth.endYearMonth)
        assertEquals(SpriteScopeMode.DEFAULT_CURRENT_MONTH, thisMonth.scopeMode(refYm))

        val lastMonth = SpriteScopeAggregationEngine.resolvePresetScope(SpriteScopePreset.LAST_MONTH, null, refYm)
        assertEquals(YearMonth.of(2026, 11), lastMonth.startYearMonth)
        assertEquals(YearMonth.of(2026, 11), lastMonth.endYearMonth)
        assertEquals(SpriteScopeMode.RANGE_FULL_LEDGER, lastMonth.scopeMode(refYm))

        val last3 = SpriteScopeAggregationEngine.resolvePresetScope(SpriteScopePreset.LAST_3_MONTHS, null, refYm)
        assertEquals(YearMonth.of(2026, 10), last3.startYearMonth)
        assertEquals(YearMonth.of(2026, 12), last3.endYearMonth)
        assertEquals(3, last3.monthCount)

        val last6 = SpriteScopeAggregationEngine.resolvePresetScope(SpriteScopePreset.LAST_6_MONTHS, null, refYm)
        assertEquals(YearMonth.of(2026, 7), last6.startYearMonth)
        assertEquals(YearMonth.of(2026, 12), last6.endYearMonth)
        assertEquals(6, last6.monthCount)

        val thisYear = SpriteScopeAggregationEngine.resolvePresetScope(SpriteScopePreset.THIS_YEAR, null, refYm)
        assertEquals(YearMonth.of(2026, 1), thisYear.startYearMonth)
        assertEquals(YearMonth.of(2026, 12), thisYear.endYearMonth)
        assertEquals(12, thisYear.monthCount)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `scope create rejects start after end`() {
        SpriteAnalysisScope.create(YearMonth.of(2026, 12), YearMonth.of(2026, 11), null, refYm)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `scope create rejects future end month`() {
        SpriteAnalysisScope.create(YearMonth.of(2026, 12), YearMonth.of(2027, 1), null, refYm)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `scope create rejects range longer than 12 months`() {
        SpriteAnalysisScope.create(YearMonth.of(2025, 12), YearMonth.of(2026, 12), null, refYm)
    }

    @Test
    fun `bank alias canonicalizes without BankSetting and ignores counterpartyBank`() {
        val esunBankAcct = BookkeepingAccount(
            id = "acc_esun_bank",
            name = "玉山活存",
            type = BookkeepingAccountType.BANK,
            linkedBankName = "玉山銀行"
        )
        val ctbcCardAcct = BookkeepingAccount(
            id = "acc_ctbc_card",
            name = "中信卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "中國信託"
        )
        val input = emptyInput().copy(
            bookkeepingAccounts = listOf(esunBankAcct, ctbcCardAcct),
            allDailyExpenses = listOf(
                DailyExpense(
                    id = "e1",
                    title = "玉山刷卡餐飲",
                    amount = 1000L,
                    category = "FOOD",
                    paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                    bankName = "玉山",
                    expenseDate = "2026-12-03",
                    cardBillSettled = true
                ),
                DailyExpense(
                    id = "e2",
                    title = "玉山退刷折抵",
                    amount = -200L,
                    category = "FOOD",
                    paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                    bankName = "玉山銀行",
                    expenseDate = "2026-12-04"
                ),
                DailyExpense(
                    id = "e3",
                    title = "轉帳給玉山房東",
                    amount = 5000L,
                    category = "HOUSING_BILLS",
                    paymentMethod = DailyPaymentMethod.BANK_TRANSFER,
                    bankName = "國泰世華",
                    counterpartyBank = "玉山銀行",
                    transferFee = 15L,
                    expenseDate = "2026-12-05"
                ),
                DailyExpense(
                    id = "e4",
                    title = "錯配信用卡",
                    amount = 300L,
                    category = "SHOPPING",
                    paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                    bankName = "玉山銀行",
                    accountId = "acc_ctbc_card",
                    expenseDate = "2026-12-06"
                )
            )
        )

        val banks = SpriteScopeAggregationEngine.listCanonicalAvailableBanks(input)
        assertEquals(listOf("中國信託", "國泰世華", "玉山"), banks)

        val esunScope = SpriteAnalysisScope.create(refYm, refYm, "玉山銀行", refYm)
        val esunResult = SpriteScopeAggregationEngine.aggregate(input, esunScope, refDate)
        // 只納入 e1 (1000) + e2 (-200) = 800；排除 e3 (counterpartyBank) 與 e4 (錯配回退至中信)
        assertEquals(800L, esunResult.totalOutflow)
        assertEquals(800L, esunResult.bankItemBreakdown.cardDailyTotal)
        assertEquals(6115L, esunResult.allLedgerOutflowInScope)

        val cathayScope = SpriteAnalysisScope.create(refYm, refYm, "國泰", refYm)
        val cathayResult = SpriteScopeAggregationEngine.aggregate(input, cathayScope, refDate)
        assertEquals(5015L, cathayResult.totalOutflow)
        assertEquals(5015L, cathayResult.bankItemBreakdown.linkedAccountDailyTotal)
    }

    @Test
    fun `excludes AccountTransfer credit card bill payment from outflow and tracks excluded total`() {
        val esunBank = BookkeepingAccount("acc_bank", "玉山活存", BookkeepingAccountType.BANK, linkedBankName = "玉山銀行")
        val esunCard = BookkeepingAccount("acc_card", "玉山卡", BookkeepingAccountType.CREDIT_CARD, linkedBankName = "玉山銀行")
        val input = emptyInput().copy(
            bookkeepingAccounts = listOf(esunBank, esunCard),
            allDailyExpenses = listOf(
                DailyExpense("e1", "午餐", 500L, "FOOD", DailyPaymentMethod.CREDIT_CARD, "玉山銀行", "2026-12-02")
            ),
            accountTransfers = listOf(
                AccountTransfer("tr1", "acc_bank", "acc_card", 12000L, 0L, "2026-12-10")
            )
        )
        val scope = SpriteAnalysisScope.create(refYm, refYm, "玉山銀行", refYm)
        val result = SpriteScopeAggregationEngine.aggregate(input, scope, refDate)
        assertEquals(500L, result.totalOutflow)
        assertEquals(12000L, result.excludedCardBillTransferTotal)
    }

    @Test
    fun `historical mortgage does not backfill bankActualMonthlyPayment and respects overrides`() {
        val loan = MortgageLoan(
            id = "m1",
            loanName = "溫馨小窩",
            bankName = "玉山銀行",
            principalAmount = 10_000_000L,
            initialAnnualRate = 2.1,
            totalMonths = 360,
            startDate = "2026-09-01",
            paymentDay = 15,
            bankActualMonthlyPayment = 99999L
        )
        val skipOctKey = ScheduledBillProjectionEngine.overrideKey(ScheduledBillKind.MORTGAGE, "m1", YearMonth.of(2026, 10))
        val input = emptyInput().copy(
            mortgages = listOf(loan),
            scheduledBillOverrides = mapOf(
                skipOctKey to ScheduledBillMonthlyOverride(skipped = true)
            )
        )
        val scope = SpriteAnalysisScope.create(YearMonth.of(2026, 10), YearMonth.of(2026, 12), "玉山銀行", refYm)
        val result = SpriteScopeAggregationEngine.aggregate(input, scope, refDate)
        val oct = result.monthlyRows.first { it.yearMonth == "2026-10" }
        val nov = result.monthlyRows.first { it.yearMonth == "2026-11" }
        val dec = result.monthlyRows.first { it.yearMonth == "2026-12" }

        assertEquals(0L, oct.mortgageOutflow)
        assertTrue(nov.mortgageOutflow > 0L && nov.mortgageOutflow != 99999L)
        assertEquals(99999L, dec.mortgageOutflow)
    }

    @Test
    fun `charity applies bank credit card due day and respects skipped override`() {
        val bankSettings = listOf(BankSetting(id = "bs1", bankName = "玉山銀行", statementClosingDay = 10, paymentDueDay = 25))
        val donation = CharityDonation(
            id = "c1",
            organizationName = "兒福聯盟",
            amount = 600L,
            frequency = CharityDonationFrequency.MONTHLY,
            startDate = "2026-10-01",
            deductionDay = 5,
            paymentMethod = CharityPaymentMethod.CREDIT_CARD,
            bankName = "玉山銀行"
        )
        val skipNovKey = ScheduledBillProjectionEngine.overrideKey(ScheduledBillKind.CHARITY, "c1", YearMonth.of(2026, 11))
        val input = emptyInput().copy(
            bankSettings = bankSettings,
            charityDonations = listOf(donation),
            scheduledBillOverrides = mapOf(
                skipNovKey to ScheduledBillMonthlyOverride(skipped = true)
            )
        )
        val scope = SpriteAnalysisScope.create(YearMonth.of(2026, 10), YearMonth.of(2026, 12), "玉山銀行", refYm)
        val result = SpriteScopeAggregationEngine.aggregate(input, scope, refDate)
        assertEquals(1200L, result.bankItemBreakdown.charityTotal)
    }

    @Test
    fun `default current month excludes paid off installment while multi month includes history`() {
        val paidOffItem = InstallmentItem(
            id = "inst1",
            itemName = "耳機",
            bankName = "玉山銀行",
            totalAmount = 3000L,
            purchaseDate = "2026-10-01",
            totalPeriods = 3,
            remainingPeriods = 0,
            amountPerPeriod = 1000L,
            billingDay = 25,
            category = "3C"
        )
        val input = emptyInput().copy(
            allInstallments = listOf(paidOffItem),
            incomeRecords = listOf(
                IncomeRecord("inc1", "本薪", "SALARY", IncomeKind.FIXED_MONTHLY, 50000L, "2026-01-01", active = true)
            )
        )
        val defaultScope = SpriteAnalysisScope.defaultCurrentMonth(refYm)
        val defaultRes = SpriteScopeAggregationEngine.aggregate(input, defaultScope, refDate)
        assertEquals(0L, defaultRes.bankItemBreakdown.installmentTotal)

        val rangeScope = SpriteAnalysisScope.create(YearMonth.of(2026, 10), refYm, null, refYm)
        val rangeRes = SpriteScopeAggregationEngine.aggregate(input, rangeScope, refDate)
        assertTrue(rangeRes.bankItemBreakdown.installmentTotal > 0L)
        assertNotEquals(defaultRes.ledgerFingerprint, rangeRes.ledgerFingerprint)
        assertFalse(rangeRes.isEmptyScope)
    }

    @Test
    fun `empty scope sets isEmptyScope true`() {
        val scope = SpriteAnalysisScope.create(YearMonth.of(2026, 8), YearMonth.of(2026, 9), "台新銀行", refYm)
        val result = SpriteScopeAggregationEngine.aggregate(emptyInput(), scope, refDate)
        assertTrue(result.isEmptyScope)
        assertEquals(0L, result.totalOutflow)
        assertEquals(0, result.totalRecordCount)
    }
}
