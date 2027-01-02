package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.DebtInsightTriggerEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteScopeAggregationEngine
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.SpriteAnalysisScope
import io.github.bojiunwang.dreambar.domain.model.SpriteRawLedgerInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * 測試層級：JVM Unit Test — [DebtInsightTriggerEngine] 三種範圍模式與範圍感知離線洞察驗證。
 */
class InteractiveAiEnginesTest {

    private val refDate = LocalDate.of(2026, 12, 15)
    private val refYm = YearMonth.of(2026, 12)

    @Test
    fun `offline fallback insight reflects scoped bank and range figures accurately`() {
        val input = SpriteRawLedgerInput(
            allInstallments = listOf(
                InstallmentItem(
                    id = "i1",
                    itemName = "耳機",
                    bankName = "玉山銀行",
                    totalAmount = 6000L,
                    totalPeriods = 6,
                    remainingPeriods = 2,
                    amountPerPeriod = 1000L,
                    billingDay = 25,
                    purchaseDate = "2026-08-01",
                    category = "3C"
                )
            ),
            allDailyExpenses = listOf(
                DailyExpense("e1", "午餐", 500L, "FOOD", DailyPaymentMethod.CREDIT_CARD, "玉山銀行", "2026-12-02"),
                DailyExpense("e2", "現金買菜", 300L, "GROCERIES", DailyPaymentMethod.CASH, "", "2026-12-03")
            ),
            bankSettings = emptyList(),
            bookkeepingAccounts = emptyList(),
            accountTransfers = emptyList(),
            mortgages = emptyList(),
            charityDonations = emptyList(),
            incomeRecords = emptyList()
        )

        val bankScope = SpriteAnalysisScope.create(refYm, refYm, "玉山銀行", refYm)
        val bankAnalysis = SpriteScopeAggregationEngine.aggregate(input, bankScope, refDate)
        val bankBundle = DebtInsightTriggerEngine.analyze(bankAnalysis, input, AppLanguage.ZH_TW)
        val bankFallback = DebtInsightTriggerEngine.buildOfflineFallbackInsight(bankAnalysis, bankBundle, AppLanguage.ZH_TW)

        assertTrue(bankFallback.isOfflineLocalFallback)
        assertTrue(bankFallback.body.contains("玉山銀行"))
        assertTrue(bankFallback.suggestedFollowUps.isNotEmpty())

        val defaultScope = SpriteAnalysisScope.defaultCurrentMonth(refYm)
        val defaultAnalysis = SpriteScopeAggregationEngine.aggregate(input, defaultScope, refDate)
        val defaultBundle = DebtInsightTriggerEngine.analyze(defaultAnalysis, input, AppLanguage.ZH_TW)
        val payoff = DebtInsightTriggerEngine.simulateInstallmentPayoff(input.allInstallments.first(), defaultAnalysis)
        assertEquals(1000L, payoff.freedMonthlyAmount)
        val stress = DebtInsightTriggerEngine.simulateNewInstallment(12000L, 12, defaultAnalysis)
        assertEquals(1000L, stress.monthlyDelta)
        assertTrue(defaultBundle.aliases.isNotEmpty())
    }
}
