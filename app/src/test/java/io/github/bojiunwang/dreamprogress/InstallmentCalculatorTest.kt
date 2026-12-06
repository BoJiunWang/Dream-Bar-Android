package io.github.bojiunwang.dreamprogress

import io.github.bojiunwang.dreamprogress.domain.engine.InstallmentCalculator
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallmentCalculatorTest {

    @Test
    fun zeroInterest_evenlyDivisible_producesIdenticalPeriods() {
        val schedule = InstallmentCalculator.calculate(
            totalAmount = 12_000L,
            totalPeriods = 12,
            annualInterestRatePercent = 0.0
        )

        assertEquals(1_000L, schedule.firstPeriodAmount)
        assertEquals(1_000L, schedule.regularPeriodAmount)
        assertEquals(0L, schedule.firstPeriodRemainder)
        assertEquals(0L, schedule.totalInterest)
        assertEquals(12_000L, schedule.totalPayable)
        assertFalse(schedule.hasDistinctFirstPeriod)
    }

    @Test
    fun zeroInterest_nonDivisible_addsRemainderToFirstPeriodAndSumsExactly() {
        val schedule = InstallmentCalculator.calculate(
            totalAmount = 10_000L,
            totalPeriods = 3,
            annualInterestRatePercent = 0.0
        )

        assertEquals(3_334L, schedule.firstPeriodAmount)
        assertEquals(3_333L, schedule.regularPeriodAmount)
        assertEquals(1L, schedule.firstPeriodRemainder)
        assertEquals(10_000L, schedule.totalPayable)
        assertTrue(schedule.hasDistinctFirstPeriod)
        assertEquals(
            schedule.totalPayable,
            schedule.firstPeriodAmount + schedule.regularPeriodAmount * (schedule.totalPeriods - 1)
        )

        val item = InstallmentItem(
            id = "test_1",
            itemName = "AirPods",
            bankName = "玉山銀行",
            totalAmount = 10_000L,
            totalPeriods = 3,
            remainingPeriods = 3,
            amountPerPeriod = schedule.regularPeriodAmount,
            firstPeriodAmount = schedule.firstPeriodAmount,
            interestRate = 0.0,
            billingDay = 15,
            purchaseDate = "2026-01-01",
            category = "ELECTRONICS"
        )
        assertEquals(3_334L, item.currentPeriodAmount)
        assertEquals(10_000L, item.remainingAmount)
        assertEquals(6_666L, item.remainingAmountAt(2))
        assertEquals(3_333L, item.remainingAmountAt(1))
        assertEquals(0L, item.remainingAmountAt(0))
        assertEquals(3_334L, item.paymentAmountAtRemaining(3))
        assertEquals(3_333L, item.paymentAmountAtRemaining(2))
        assertEquals(3_333L, item.paymentAmountAtRemaining(1))
    }

    @Test
    fun interestBearing_pmtScheduleSumsExactlyToTotalPayable() {
        val schedule = InstallmentCalculator.calculate(
            totalAmount = 100_000L,
            totalPeriods = 12,
            annualInterestRatePercent = 6.0
        )

        assertTrue(schedule.totalInterest > 0L)
        assertEquals(100_000L + schedule.totalInterest, schedule.totalPayable)
        assertEquals(
            schedule.totalPayable,
            schedule.firstPeriodAmount + schedule.regularPeriodAmount * 11
        )
        assertTrue(schedule.firstPeriodAmount >= schedule.regularPeriodAmount)
    }

    @Test
    fun fullHorizonTimeline_tracesBackToInstallmentStartMonth() {
        val item = InstallmentItem(
            id = "full_term_1",
            itemName = "MacBook",
            bankName = "玉山銀行",
            totalAmount = 10_000L,
            totalPeriods = 5,
            remainingPeriods = 3,
            amountPerPeriod = 2_000L,
            firstPeriodAmount = 2_000L,
            interestRate = 0.0,
            billingDay = 15,
            purchaseDate = "2026-10-15",
            category = "ELECTRONICS"
        )
        val refMonth = java.time.YearMonth.of(2026, 12)
        val points = io.github.bojiunwang.dreamprogress.domain.engine.FinancialSummaryCalculator
            .calculateBalanceTimeline(
                items = listOf(item),
                range = io.github.bojiunwang.dreamprogress.domain.model.TimelineRange.FULL_HORIZON,
                referenceMonth = refMonth
            )

        // paidPeriods = 2 -> starts at offset -2 (2026-10), ends at payoff offset +3 (2027-03)
        assertEquals(-2, points.first().monthIndex)
        assertEquals("26/10", points.first().monthLabel)
        assertEquals(2_000L, points.first().monthlyPayment)
        assertEquals(10_000L, points.first().remainingBalance)

        val currentMonthPoint = points.first { it.monthIndex == 0 }
        assertEquals("26/12", currentMonthPoint.monthLabel)
        assertEquals(2_000L, currentMonthPoint.monthlyPayment)
        assertEquals(6_000L, currentMonthPoint.remainingBalance)

        assertEquals(3, points.last().monthIndex)
        assertEquals(0L, points.last().monthlyPayment)
        assertEquals(0L, points.last().remainingBalance)
        assertEquals(listOf("MacBook"), points.last().milestoneItems)
    }
}
