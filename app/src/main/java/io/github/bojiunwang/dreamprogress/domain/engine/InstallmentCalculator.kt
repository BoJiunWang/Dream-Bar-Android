package io.github.bojiunwang.dreamprogress.domain.engine

import androidx.compose.runtime.Immutable
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * 檔案層級：Domain / 分期金額與利率自動試算引擎
 * 套用模式：Pure Domain Value Calculator（無副作用純函式）
 *
 * 為什麼這樣設計（Why）：
 * 1. 0% 利率時以整數除法拆分：`base = total / n`、`remainder = total % n`，
 *    將不可整除之餘數併入首期（`firstPeriodAmount = base + remainder`），確保
 *    `firstPeriodAmount + regularPeriodAmount * (n - 1) == totalAmount` 零誤差。
 * 2. 勾選含利率（年利率 > 0%）時採銀行標準「本息平均攤還 (PMT)」試算總應付金額，
 *    同樣將無法整除之餘數計入首期，清晰列出首期金額、其餘每期金額、總利息與總應付額。
 */
@Immutable
data class InstallmentSchedule(
    val principalAmount: Long,
    val totalPeriods: Int,
    val annualInterestRatePercent: Double,
    val firstPeriodAmount: Long,
    val regularPeriodAmount: Long,
    val totalInterest: Long,
    val totalPayable: Long
) {
    val hasDistinctFirstPeriod: Boolean
        get() = totalPeriods > 1 && firstPeriodAmount != regularPeriodAmount

    val firstPeriodRemainder: Long
        get() = (firstPeriodAmount - regularPeriodAmount).coerceAtLeast(0L)

    val hasInterest: Boolean
        get() = annualInterestRatePercent > 0.0001 && totalInterest > 0L
}

object InstallmentCalculator {

    /**
     * 依本金總額、總期數與年利率（%，預設 0.0）自動試算首期與其餘各期應繳金額。
     */
    fun calculate(
        totalAmount: Long,
        totalPeriods: Int,
        annualInterestRatePercent: Double = 0.0
    ): InstallmentSchedule {
        val safePrincipal = totalAmount.coerceAtLeast(0L)
        val safePeriods = totalPeriods.coerceIn(1, 360)
        val safeRate = annualInterestRatePercent.coerceIn(0.0, 100.0)

        if (safePrincipal == 0L) {
            return InstallmentSchedule(
                principalAmount = 0L,
                totalPeriods = safePeriods,
                annualInterestRatePercent = safeRate,
                firstPeriodAmount = 0L,
                regularPeriodAmount = 0L,
                totalInterest = 0L,
                totalPayable = 0L
            )
        }

        val totalPayable: Long = if (safeRate <= 0.0001) {
            safePrincipal
        } else {
            val monthlyRate = (safeRate / 100.0) / 12.0
            val factor = (1.0 + monthlyRate).pow(safePeriods.toDouble())
            val exactMonthlyPayment = safePrincipal * (monthlyRate * factor) / (factor - 1.0)
            (exactMonthlyPayment * safePeriods).roundToLong().coerceAtLeast(safePrincipal)
        }

        val basePeriod = totalPayable / safePeriods
        val remainder = totalPayable % safePeriods
        val firstPeriod = basePeriod + remainder
        val regularPeriod = if (safePeriods == 1) firstPeriod else basePeriod
        val totalInterest = (totalPayable - safePrincipal).coerceAtLeast(0L)

        return InstallmentSchedule(
            principalAmount = safePrincipal,
            totalPeriods = safePeriods,
            annualInterestRatePercent = safeRate,
            firstPeriodAmount = firstPeriod,
            regularPeriodAmount = regularPeriod,
            totalInterest = totalInterest,
            totalPayable = totalPayable
        )
    }
}
