package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.model.BankDiffReasonType
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgagePaymentOverride
import io.github.bojiunwang.dreambar.domain.model.MortgagePrepayment
import io.github.bojiunwang.dreambar.domain.model.MortgageRateSegment
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import kotlin.math.abs

/**
 * 檔案層級：Unit Test / 築巢房貸攤還與對帳引擎核心單元測試
 * 驗證 40 年（480 期）本息均攤、本金均攤、寬限期、多段調息、提前還本雙策略與銀行帳單差異診斷。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MortgageAmortizationEngineTest {

    private fun sample40YearLoan(
        method: MortgageRepaymentMethod = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT,
        graceMonths: Int = 0,
        rate: Double = 2.185,
        rateSegments: List<MortgageRateSegment> = emptyList(),
        prepayments: List<MortgagePrepayment> = emptyList(),
        overrides: List<MortgagePaymentOverride> = emptyList(),
        bankActualMonthlyPayment: Long? = null
    ) = MortgageLoan(
        id = "loan_40y",
        loanName = "夢想城堡一號",
        bankName = "臺灣銀行",
        principalAmount = 10_000_000L,
        totalMonths = 480,
        gracePeriodMonths = graceMonths,
        initialAnnualRate = rate,
        repaymentMethod = method,
        startDate = "2026-01-15",
        paymentDay = 15,
        rateSegments = rateSegments,
        prepayments = prepayments,
        paymentOverrides = overrides,
        bankActualMonthlyPayment = bankActualMonthlyPayment
    )

    @Test
    fun `40 year equal total payment reaches zero balance at month 480`() {
        val loan = sample40YearLoan(method = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT)
        val summary = MortgageAmortizationEngine.calculateSchedule(
            loan = loan,
            referenceDate = LocalDate.of(2026, 2, 1)
        )

        assertEquals(480, summary.schedule.size)
        assertEquals(0L, summary.schedule.last().endingPrincipal)
        val totalPrincipalPaid = summary.schedule.sumOf { it.scheduledPrincipal + it.extraPrepayment }
        assertEquals(10_000_000L, totalPrincipalPaid)
        assertTrue(summary.formulaCurrentMonthPayment in 31_000L..32_000L)
        assertTrue(summary.actualTotalInterest > 4_500_000L)
    }

    @Test
    fun `40 year equal principal decreases monthly payment and ends at zero`() {
        val loan = sample40YearLoan(method = MortgageRepaymentMethod.EQUAL_PRINCIPAL)
        val summary = MortgageAmortizationEngine.calculateSchedule(
            loan = loan,
            referenceDate = LocalDate.of(2026, 2, 1)
        )

        assertEquals(480, summary.schedule.size)
        assertEquals(0L, summary.schedule.last().endingPrincipal)
        assertTrue(summary.schedule.first().scheduledPayment > summary.schedule[240].scheduledPayment)
        assertTrue(summary.schedule[240].scheduledPayment > summary.schedule.last().scheduledPayment)
        assertEquals(10_000_000L, summary.schedule.sumOf { it.scheduledPrincipal })
    }

    @Test
    fun `5 year grace period pays interest only for first 60 months`() {
        val loan = sample40YearLoan(graceMonths = 60, rate = 2.0)
        val summary = MortgageAmortizationEngine.calculateSchedule(
            loan = loan,
            referenceDate = LocalDate.of(2026, 2, 1)
        )

        assertEquals(480, summary.schedule.size)
        for (i in 0 until 60) {
            assertTrue("Period ${i + 1} should be grace", summary.schedule[i].isGracePeriod)
            assertEquals(0L, summary.schedule[i].scheduledPrincipal)
            assertEquals(10_000_000L, summary.schedule[i].endingPrincipal)
        }
        assertTrue(summary.schedule[60].scheduledPrincipal > 0L)
        assertEquals(0L, summary.schedule.last().endingPrincipal)
    }

    @Test
    fun `multi-stage rate step-up recalculates payment from effective period`() {
        val loan = sample40YearLoan(
            rate = 1.775,
            rateSegments = listOf(
                MortgageRateSegment(
                    id = "seg_1",
                    effectiveFromPeriod = 37,
                    annualRatePercent = 2.275,
                    label = "新青安補貼結束"
                )
            )
        )
        val summary = MortgageAmortizationEngine.calculateSchedule(
            loan = loan,
            referenceDate = LocalDate.of(2026, 2, 1)
        )

        val period36 = summary.schedule[35]
        val period37 = summary.schedule[36]
        assertEquals(1.775, period36.annualRatePercent, 0.0001)
        assertEquals(2.275, period37.annualRatePercent, 0.0001)
        assertTrue(period37.isRateChangedHere)
        assertTrue("Payment should increase after rate hike", period37.scheduledPayment > period36.scheduledPayment)
        assertEquals(0L, summary.schedule.last().endingPrincipal)
    }

    @Test
    fun `extra principal prepayment shorten term vs reduce payment both save interest`() {
        val baseLoan = sample40YearLoan(rate = 2.185)
        val shortenPrepay = MortgagePrepayment(
            id = "prep_1",
            targetPeriod = 24,
            amount = 1_000_000L,
            strategy = PrepaymentStrategy.SHORTEN_TERM,
            note = "年終大招"
        )
        val reducePrepay = shortenPrepay.copy(strategy = PrepaymentStrategy.REDUCE_PAYMENT)

        val shortenPreview = MortgageAmortizationEngine.previewPrepaymentImpact(
            loan = baseLoan,
            candidate = shortenPrepay,
            referenceDate = LocalDate.of(2026, 2, 1)
        )
        val reducePreview = MortgageAmortizationEngine.previewPrepaymentImpact(
            loan = baseLoan,
            candidate = reducePrepay,
            referenceDate = LocalDate.of(2026, 2, 1)
        )

        assertTrue("Shorten term should save months", shortenPreview.monthsSavedDelta > 40)
        assertTrue("Shorten term should save substantial interest", shortenPreview.interestSavedDelta > 800_000L)
        assertTrue(
            "Reduce payment should lower next payment",
            reducePreview.afterMonthlyPayment < reducePreview.beforeMonthlyPayment
        )
        assertTrue("Reduce payment also saves interest", reducePreview.interestSavedDelta > 300_000L)
        assertTrue(
            "Shorten term saves more interest than reduce payment",
            shortenPreview.interestSavedDelta > reducePreview.interestSavedDelta
        )
    }

    @Test
    fun `bank difference diagnostic detects exact match rounding and actual 365 days`() {
        val loan = sample40YearLoan(rate = 2.185)
        val baseSummary = MortgageAmortizationEngine.calculateSchedule(
            loan = loan,
            referenceDate = LocalDate.of(2026, 2, 1)
        )
        val row5 = baseSummary.schedule[4] // 2026-05 (31 days)

        val exactDiag = MortgageAmortizationEngine.diagnoseBankDifference(
            row = row5,
            bankActualPayment = row5.scheduledPayment
        )
        assertEquals(BankDiffReasonType.EXACT_MATCH, exactDiag.likelyReason)

        val roundingDiag = MortgageAmortizationEngine.diagnoseBankDifference(
            row = row5,
            bankActualPayment = row5.scheduledPayment + 2L
        )
        assertEquals(BankDiffReasonType.ROUNDING_ONLY, roundingDiag.likelyReason)

        val actual365Diag = MortgageAmortizationEngine.diagnoseBankDifference(
            row = row5,
            bankActualPayment = exactDiag.actual365EstimatedPayment
        )
        assertEquals(BankDiffReasonType.ACTUAL_365_DAYS, actual365Diag.likelyReason)
        assertTrue(abs(actual365Diag.delta) > 5L)
    }

    @Test
    fun `v3 json backup round-trip preserves mortgages and nested rules`() {
        val loan = sample40YearLoan(
            graceMonths = 36,
            rateSegments = listOf(MortgageRateSegment("s1", 37, 2.35, "補貼結束")),
            prepayments = listOf(MortgagePrepayment("p1", 12, 300_000L, PrepaymentStrategy.SHORTEN_TERM, "獎金")),
            overrides = listOf(MortgagePaymentOverride(period = 1, actualTotalPayment = 18_500L, note = "首期破月")),
            bankActualMonthlyPayment = 31_420L
        )
        val json = ExportImportCodec.toJsonBackup(
            items = emptyList(),
            bankSettings = emptyList(),
            mortgages = listOf(loan)
        )
        val parsed = ExportImportCodec.parseJsonBackup(json).getOrThrow()
        assertEquals(1, parsed.mortgages.size)
        val restored = parsed.mortgages.first()
        assertEquals(loan.loanName, restored.loanName)
        assertEquals(480, restored.totalMonths)
        assertEquals(36, restored.gracePeriodMonths)
        assertEquals(31_420L, restored.bankActualMonthlyPayment)
        assertEquals(1, restored.rateSegments.size)
        assertEquals(1, restored.prepayments.size)
        assertEquals(1, restored.paymentOverrides.size)
        assertNotNull(restored.prepayments.firstOrNull { it.strategy == PrepaymentStrategy.SHORTEN_TERM })
    }
}
