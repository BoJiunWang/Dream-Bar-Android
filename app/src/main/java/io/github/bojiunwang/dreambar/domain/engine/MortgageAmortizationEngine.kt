package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BankDiffDiagnostic
import io.github.bojiunwang.dreambar.domain.model.BankDiffReasonType
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgagePaymentOverride
import io.github.bojiunwang.dreambar.domain.model.MortgagePeriodRow
import io.github.bojiunwang.dreambar.domain.model.MortgagePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.MortgagePrepayment
import io.github.bojiunwang.dreambar.domain.model.MortgageRateSegment
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.MortgageScheduleSummary
import io.github.bojiunwang.dreambar.domain.model.PrepaymentImpactPreview
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

/**
 * 檔案層級：Domain / 築巢房貸核心攤還與帳單差異診斷引擎（Pure Kotlin）
 * 套用模式：Strategy Pattern（本息均攤 / 本金均攤、縮短期數 / 降低月付金）+ Pure Function Engine
 *
 * 為什麼這樣設計（Why）：
 * 1. 完全不依賴 Android Context 或資料庫，方便以 JVM 單元測試驗證長達 40 年（480 期）的複利精準度。
 * 2. 同時推算「無提前還本基準線（Baseline）」與「實際時間表（Actual）」，即時算出每一波大招還本
 *    少送銀行多少利息小費、提早幾個月拿回權狀。
 * 3. 內建「帳單捉蟲雷達」：比對標準 1/12 月利率、實際日曆天數（Actual/365 與 366）、四捨五入與
 *    調息切期等常見台灣銀行計息差異，協助使用者定位銀行實際帳單金額為何與公式不同。
 */
object MortgageAmortizationEngine {

    const val MIN_MONTHS = 1
    const val MAX_MONTHS = 480 // 最長支援 40 年房貸
    const val MAX_GRACE_MONTHS = 120 // 最長支援 10 年寬限期
    const val MAX_PRINCIPAL = 1_000_000_000L

    private val YM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)

    /**
     * 計算單筆房貸之完整攤還表、累計省息、提早清償月數與銀行實繳差異診斷。
     */
    fun calculateSchedule(
        loan: MortgageLoan,
        referenceDate: LocalDate = LocalDate.now()
    ): MortgageScheduleSummary {
        val safeMonths = loan.totalMonths.coerceIn(MIN_MONTHS, MAX_MONTHS)
        val safeGrace = loan.gracePeriodMonths.coerceIn(0, (safeMonths - 1).coerceAtLeast(0))
        val safePrincipal = loan.principalAmount.coerceIn(1L, MAX_PRINCIPAL)
        val normalizedLoan = loan.copy(
            principalAmount = safePrincipal,
            totalMonths = safeMonths,
            gracePeriodMonths = safeGrace
        )

        val baselineRows = simulateSchedule(
            loan = normalizedLoan,
            includePrepayments = false,
            includeOverrides = false
        )
        val actualRows = simulateSchedule(
            loan = normalizedLoan,
            includePrepayments = true,
            includeOverrides = true
        )

        val baselineTotalInterest = baselineRows.sumOf { it.scheduledInterest }
        val actualTotalInterest = actualRows.sumOf { it.scheduledInterest }
        val totalInterestSaved = (baselineTotalInterest - actualTotalInterest).coerceAtLeast(0L)
        val baselinePayoffPeriods = baselineRows.size
        val actualPayoffPeriods = actualRows.size
        val monthsSaved = (baselinePayoffPeriods - actualPayoffPeriods).coerceAtLeast(0)

        val startDate = parseStartLocalDate(normalizedLoan.startDate) ?: referenceDate
        val startYm = YearMonth.from(startDate)
        val refYm = YearMonth.from(referenceDate)
        // 依精確撥款日判定：只要 referenceDate 仍早於撥款起始日，即視為尚未撥款（不列入本月投入）
        val isNotStarted = referenceDate.isBefore(startDate)
        val elapsedMonths = ChronoUnit.MONTHS.between(startYm, refYm).toInt()
        val paymentDay = normalizedLoan.paymentDay.coerceIn(1, 31)
        // 若今日已達撥款日且已過本月扣款日，視為當期已扣款完成；
        // 若撥款當月的扣款日早於撥款日（例如 20 日撥款、每月 15 日扣款），當月不應提前計為已結清
        val settledCount = when {
            isNotStarted || elapsedMonths < 0 -> 0
            elapsedMonths == 0 -> {
                if (startDate.dayOfMonth <= paymentDay && referenceDate.dayOfMonth >= paymentDay) 1 else 0
            }
            else -> elapsedMonths + if (referenceDate.dayOfMonth >= paymentDay) 1 else 0
        }.coerceIn(0, actualPayoffPeriods)

        val isPaidOff = actualRows.isEmpty() || settledCount >= actualPayoffPeriods
        val currentPeriodIndex = if (isPaidOff) actualPayoffPeriods + 1 else settledCount + 1
        val currentRow = if (isPaidOff) actualRows.lastOrNull() else actualRows.getOrNull(settledCount)
        val lastSettledRow = if (settledCount > 0) actualRows.getOrNull(settledCount - 1) else null

        val remainingPrincipal = when {
            isPaidOff -> 0L
            lastSettledRow != null -> lastSettledRow.endingPrincipal
            else -> safePrincipal
        }
        val paidPrincipal = (safePrincipal - remainingPrincipal).coerceAtLeast(0L)
        val ownershipProgress = (paidPrincipal.toFloat() / safePrincipal.toFloat()).coerceIn(0f, 1f)
        val totalExtraPrepaid = actualRows.sumOf { it.extraPrepayment }

        // 先計算下一期（未撥款時為第 1 期）預估月付金，供卡片預告與新增慶祝彈窗使用
        val upcomingFormulaPayment = if (isPaidOff) 0L else (currentRow?.scheduledPayment ?: 0L)
        val upcomingBankPayment = if (isPaidOff) {
            null
        } else {
            currentRow?.actualBankPayment ?: normalizedLoan.bankActualMonthlyPayment?.takeIf { it > 0L }
        }
        val upcomingPeriodPayment = if (isPaidOff) 0L else (upcomingBankPayment ?: upcomingFormulaPayment)

        // 尚未撥款或已清償時，本月實繳／公式月付與本月本息皆歸零，不計入本月夢想投入
        val isDueThisMonth = !isPaidOff && !isNotStarted
        val formulaCurrentPayment = if (isDueThisMonth) upcomingFormulaPayment else 0L
        val effectiveBankPayment = if (isDueThisMonth) upcomingBankPayment else null
        val effectiveCurrentPayment = if (isDueThisMonth) upcomingPeriodPayment else 0L

        val currentDiagnostic = if (isDueThisMonth && currentRow != null && effectiveBankPayment != null && effectiveBankPayment > 0L) {
            diagnoseBankDifference(
                row = currentRow,
                bankActualPayment = effectiveBankPayment
            )
        } else {
            null
        }

        val remainingPeriods = (actualPayoffPeriods - settledCount).coerceAtLeast(0)
        val estimatedPayoffYm = actualRows.lastOrNull()?.yearMonth

        return MortgageScheduleSummary(
            loan = normalizedLoan,
            schedule = actualRows,
            baselineTotalInterest = baselineTotalInterest,
            actualTotalInterest = actualTotalInterest,
            totalInterestSaved = totalInterestSaved,
            baselinePayoffPeriods = baselinePayoffPeriods,
            actualPayoffPeriods = actualPayoffPeriods,
            monthsSaved = monthsSaved,
            currentPeriodIndex = currentPeriodIndex,
            paidPeriods = settledCount,
            remainingPeriods = remainingPeriods,
            currentAnnualRate = currentRow?.annualRatePercent ?: normalizedLoan.initialAnnualRate,
            isInGracePeriod = isDueThisMonth && (currentRow?.isGracePeriod == true),
            isPaidOff = isPaidOff,
            isNotStarted = isNotStarted,
            formulaCurrentMonthPayment = formulaCurrentPayment,
            effectiveCurrentMonthPayment = effectiveCurrentPayment,
            upcomingPeriodPayment = upcomingPeriodPayment,
            currentMonthPrincipal = if (isDueThisMonth) (currentRow?.scheduledPrincipal ?: 0L) else 0L,
            currentMonthInterest = if (isDueThisMonth) (currentRow?.scheduledInterest ?: 0L) else 0L,
            remainingPrincipal = remainingPrincipal,
            paidPrincipal = paidPrincipal,
            totalExtraPrepaid = totalExtraPrepaid,
            ownershipProgress = ownershipProgress,
            estimatedPayoffYearMonth = estimatedPayoffYm,
            currentBankDiffDiagnostic = currentDiagnostic,
            baselinePrincipalByYear = sampleAnnualPrincipals(baselineRows, safePrincipal),
            actualPrincipalByYear = sampleAnnualPrincipals(actualRows, safePrincipal)
        )
    }

    /**
     * 彙總多筆房貸組合，產出總進度、加權平均利率、本月添磚總金與累計省息。
     */
    fun calculatePortfolio(
        loans: List<MortgageLoan>,
        referenceDate: LocalDate = LocalDate.now()
    ): MortgagePortfolioSummary {
        if (loans.isEmpty()) {
            return MortgagePortfolioSummary(
                loanSummaries = emptyList(),
                totalOriginalPrincipal = 0L,
                totalPaidPrincipal = 0L,
                totalRemainingPrincipal = 0L,
                totalMonthlyPayment = 0L,
                totalMonthlyPrincipal = 0L,
                totalMonthlyInterest = 0L,
                weightedAverageRate = 0.0,
                totalInterestSaved = 0L,
                maxMonthsSaved = 0,
                overallOwnershipProgress = 0f,
                activeLoanCount = 0,
                paidOffLoanCount = 0,
                latestPayoffYearMonth = null
            )
        }

        val summaries = loans.map { calculateSchedule(it, referenceDate) }
        val active = summaries.filter { !it.isPaidOff }
        val totalOriginal = summaries.sumOf { it.loan.principalAmount }
        val totalRemaining = summaries.sumOf { it.remainingPrincipal }
        val totalPaid = (totalOriginal - totalRemaining).coerceAtLeast(0L)
        val totalMonthly = active.sumOf { it.effectiveCurrentMonthPayment }
        val totalMonthlyPrincipal = active.sumOf { it.currentMonthPrincipal }
        val totalMonthlyInterest = active.sumOf { it.currentMonthInterest }
        val weightedRate = if (totalRemaining > 0L) {
            active.sumOf { it.remainingPrincipal.toDouble() * it.currentAnnualRate } / totalRemaining.toDouble()
        } else {
            summaries.map { it.currentAnnualRate }.average().takeIf { !it.isNaN() } ?: 0.0
        }

        return MortgagePortfolioSummary(
            loanSummaries = summaries,
            totalOriginalPrincipal = totalOriginal,
            totalPaidPrincipal = totalPaid,
            totalRemainingPrincipal = totalRemaining,
            totalMonthlyPayment = totalMonthly,
            totalMonthlyPrincipal = totalMonthlyPrincipal,
            totalMonthlyInterest = totalMonthlyInterest,
            weightedAverageRate = weightedRate,
            totalInterestSaved = summaries.sumOf { it.totalInterestSaved },
            maxMonthsSaved = summaries.maxOfOrNull { it.monthsSaved } ?: 0,
            overallOwnershipProgress = if (totalOriginal > 0L) {
                (totalPaid.toFloat() / totalOriginal.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            },
            activeLoanCount = active.size,
            paidOffLoanCount = summaries.count { it.isPaidOff },
            latestPayoffYearMonth = active.mapNotNull { it.estimatedPayoffYearMonth }.maxOrNull()
        )
    }

    /**
     * 即時預覽新增一筆「提前清償本金（大招還本）」後，相較目前狀態可再多省下多少利息與縮短幾期。
     */
    fun previewPrepaymentImpact(
        loan: MortgageLoan,
        candidate: MortgagePrepayment,
        referenceDate: LocalDate = LocalDate.now()
    ): PrepaymentImpactPreview {
        val before = calculateSchedule(loan, referenceDate)
        val after = calculateSchedule(
            loan = loan.copy(prepayments = loan.prepayments + candidate),
            referenceDate = referenceDate
        )
        val targetPeriodIdx = (candidate.targetPeriod - 1).coerceAtLeast(0)
        val nextPeriodIdx = (targetPeriodIdx + 1).coerceAtMost((after.schedule.size - 1).coerceAtLeast(0))
        val beforeMonthly = before.schedule.getOrNull(nextPeriodIdx)?.scheduledPayment
            ?: before.upcomingPeriodPayment
        val afterMonthly = after.schedule.getOrNull(nextPeriodIdx)?.scheduledPayment ?: 0L

        return PrepaymentImpactPreview(
            interestSavedDelta = (before.actualTotalInterest - after.actualTotalInterest).coerceAtLeast(0L),
            monthsSavedDelta = (before.actualPayoffPeriods - after.actualPayoffPeriods).coerceAtLeast(0),
            beforeMonthlyPayment = beforeMonthly,
            afterMonthlyPayment = afterMonthly,
            newPayoffYearMonth = after.estimatedPayoffYearMonth
        )
    }

    /**
     * 帳單捉蟲雷達：比對標準 1/12 月利率試算與使用者輸入的銀行真實帳單金額，診斷最可能的計息差異來源。
     */
    fun diagnoseBankDifference(
        row: MortgagePeriodRow,
        bankActualPayment: Long
    ): BankDiffDiagnostic {
        val formula = row.scheduledPayment
        val delta = bankActualPayment - formula
        val rateDecimal = row.annualRatePercent.coerceAtLeast(0.0) / 100.0
        val interest365 = (row.startingPrincipal.toDouble() * rateDecimal * row.daysInMonth.toDouble() / 365.0).roundToLong()
        val interest366 = (row.startingPrincipal.toDouble() * rateDecimal * row.daysInMonth.toDouble() / 366.0).roundToLong()
        val est365 = if (row.isGracePeriod) interest365 else row.scheduledPrincipal + interest365
        val est366 = if (row.isGracePeriod) interest366 else row.scheduledPrincipal + interest366

        val diff365 = abs(bankActualPayment - est365)
        val diff366 = abs(bankActualPayment - est366)
        val absDelta = abs(delta)

        val reason = when {
            absDelta == 0L -> BankDiffReasonType.EXACT_MATCH
            absDelta <= 5L -> BankDiffReasonType.ROUNDING_ONLY
            row.period == 1 && absDelta > 50L -> BankDiffReasonType.ODD_FIRST_PERIOD_DAYS
            row.isRateChangedHere && absDelta > 10L -> BankDiffReasonType.MID_CYCLE_RATE_CHANGE
            diff365 < absDelta && diff365 <= maxOf(25L, (absDelta * 0.35).roundToLong()) ->
                BankDiffReasonType.ACTUAL_365_DAYS
            diff366 < absDelta && diff366 <= maxOf(25L, (absDelta * 0.35).roundToLong()) ->
                BankDiffReasonType.ACTUAL_366_DAYS
            else -> BankDiffReasonType.OTHER_BANK_RULE
        }

        return BankDiffDiagnostic(
            period = row.period,
            formulaPayment = formula,
            bankActualPayment = bankActualPayment,
            delta = delta,
            actual365EstimatedPayment = est365,
            actual366EstimatedPayment = est366,
            daysInMonth = row.daysInMonth,
            likelyReason = reason
        )
    }

    /**
     * 核心逐期模擬器：支援最多 480 期、寬限期、多段調息、多筆提前清償與單期銀行實繳校正。
     */
    private fun simulateSchedule(
        loan: MortgageLoan,
        includePrepayments: Boolean,
        includeOverrides: Boolean
    ): List<MortgagePeriodRow> {
        val totalMonths = loan.totalMonths.coerceIn(MIN_MONTHS, MAX_MONTHS)
        val graceMonths = loan.gracePeriodMonths.coerceIn(0, (totalMonths - 1).coerceAtLeast(0))
        val startYm = parseStartYearMonth(loan.startDate) ?: YearMonth.now()

        // 整理利率段落（按生效期數升冪排列，同期間取最新一筆）
        val rateByPeriod: Map<Int, Double> = buildMap {
            put(1, loan.initialAnnualRate.coerceIn(0.0, 30.0))
            loan.rateSegments
                .sortedBy { it.effectiveFromPeriod }
                .forEach { seg ->
                    val p = seg.effectiveFromPeriod.coerceIn(1, totalMonths)
                    put(p, seg.annualRatePercent.coerceIn(0.0, 30.0))
                }
        }

        val prepaymentsByPeriod: Map<Int, List<MortgagePrepayment>> = if (includePrepayments) {
            loan.prepayments
                .filter { it.amount > 0L && it.targetPeriod in 1..totalMonths }
                .groupBy { it.targetPeriod }
        } else {
            emptyMap()
        }

        val overridesByPeriod: Map<Int, MortgagePaymentOverride> = if (includeOverrides) {
            loan.paymentOverrides
                .filter { it.period in 1..totalMonths && it.actualTotalPayment >= 0L }
                .associateBy { it.period }
        } else {
            emptyMap()
        }

        val rows = ArrayList<MortgagePeriodRow>(totalMonths)
        var remainingPrincipal = loan.principalAmount.coerceIn(1L, MAX_PRINCIPAL)
        var currentRate = rateByPeriod[1] ?: loan.initialAnnualRate.coerceIn(0.0, 30.0)
        var cachedFixedPayment: Long? = null
        var cachedFixedPrincipal: Long? = null

        for (period in 1..totalMonths) {
            if (remainingPrincipal <= 0L) break

            val ym = startYm.plusMonths((period - 1).toLong())
            val daysInMonth = ym.lengthOfMonth()
            val isGrace = period <= graceMonths

            val segmentRate = rateByPeriod[period]
            val isRateChangedHere = period > 1 && segmentRate != null && abs(segmentRate - currentRate) > 1e-6
            if (segmentRate != null) {
                currentRate = segmentRate
            }

            // 當寬限期剛結束、或利率發生變化時，需重算本息均攤月付金（或初始化本金均攤額）
            val justExitedGrace = graceMonths > 0 && period == graceMonths + 1
            val remainingScheduledPeriods = (totalMonths - period + 1).coerceAtLeast(1)
            val monthlyRate = currentRate / 100.0 / 12.0

            if (!isGrace) {
                when (loan.repaymentMethod) {
                    MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT -> {
                        if (cachedFixedPayment == null || justExitedGrace || isRateChangedHere) {
                            cachedFixedPayment = computeAnnuityPayment(
                                principal = remainingPrincipal,
                                monthlyRate = monthlyRate,
                                periods = remainingScheduledPeriods
                            )
                        }
                    }

                    MortgageRepaymentMethod.EQUAL_PRINCIPAL -> {
                        if (cachedFixedPrincipal == null || justExitedGrace) {
                            cachedFixedPrincipal = (remainingPrincipal.toDouble() / remainingScheduledPeriods.toDouble())
                                .roundToLong()
                                .coerceAtLeast(1L)
                        }
                    }
                }
            }

            val startingPrincipal = remainingPrincipal
            val interest = (startingPrincipal.toDouble() * monthlyRate).roundToLong().coerceAtLeast(0L)

            val (scheduledPrincipal, scheduledPayment) = when {
                isGrace -> {
                    0L to interest
                }

                loan.repaymentMethod == MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT -> {
                    val targetPmt = cachedFixedPayment ?: computeAnnuityPayment(
                        startingPrincipal,
                        monthlyRate,
                        remainingScheduledPeriods
                    )
                    if (period == totalMonths || targetPmt - interest >= startingPrincipal) {
                        startingPrincipal to (startingPrincipal + interest)
                    } else {
                        val principalPart = (targetPmt - interest).coerceIn(0L, startingPrincipal)
                        principalPart to (principalPart + interest)
                    }
                }

                else -> { // EQUAL_PRINCIPAL
                    val targetPrincipal = cachedFixedPrincipal
                        ?: (startingPrincipal.toDouble() / remainingScheduledPeriods.toDouble()).roundToLong()
                    val principalPart = if (period == totalMonths || targetPrincipal >= startingPrincipal) {
                        startingPrincipal
                    } else {
                        targetPrincipal.coerceIn(1L, startingPrincipal)
                    }
                    principalPart to (principalPart + interest)
                }
            }

            var endingPrincipal = (startingPrincipal - scheduledPrincipal).coerceAtLeast(0L)

            // 處理當期銀行實繳帳單覆寫與剩餘本金校正
            val override = overridesByPeriod[period]
            var effectiveInterest = interest
            var effectivePrincipalPaid = scheduledPrincipal
            if (override != null) {
                if (override.actualInterest != null) {
                    effectiveInterest = override.actualInterest.coerceAtLeast(0L)
                }
                if (override.actualPrincipal != null) {
                    effectivePrincipalPaid = override.actualPrincipal.coerceIn(0L, startingPrincipal)
                    endingPrincipal = (startingPrincipal - effectivePrincipalPaid).coerceAtLeast(0L)
                }
                if (override.overrideEndingPrincipal != null) {
                    endingPrincipal = override.overrideEndingPrincipal.coerceIn(0L, startingPrincipal)
                }
            }

            // 處理當期一筆或多筆「提前多清償本金」
            val periodPrepayments = prepaymentsByPeriod[period].orEmpty()
            var extraPaidThisPeriod = 0L
            val appliedStrategies = mutableListOf<PrepaymentStrategy>()
            if (periodPrepayments.isNotEmpty() && endingPrincipal > 0L) {
                for (pre in periodPrepayments) {
                    val applied = pre.amount.coerceIn(0L, endingPrincipal)
                    if (applied > 0L) {
                        endingPrincipal -= applied
                        extraPaidThisPeriod += applied
                        appliedStrategies += pre.strategy
                    }
                }
                // 若有任何一筆選擇「減壓護盾（REDUCE_PAYMENT）」，下期起重新依剩餘本金與原剩餘期數降低月付金
                if (appliedStrategies.any { it == PrepaymentStrategy.REDUCE_PAYMENT } && endingPrincipal > 0L) {
                    val nextRemainingPeriods = (totalMonths - period).coerceAtLeast(1)
                    val nextPeriodIsGrace = (period + 1) <= graceMonths
                    if (!nextPeriodIsGrace) {
                        when (loan.repaymentMethod) {
                            MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT -> {
                                cachedFixedPayment = computeAnnuityPayment(
                                    principal = endingPrincipal,
                                    monthlyRate = monthlyRate,
                                    periods = nextRemainingPeriods
                                )
                            }

                            MortgageRepaymentMethod.EQUAL_PRINCIPAL -> {
                                cachedFixedPrincipal = (endingPrincipal.toDouble() / nextRemainingPeriods.toDouble())
                                    .roundToLong()
                                    .coerceAtLeast(1L)
                            }
                        }
                    }
                }
                // 若選擇 SHORTEN_TERM，保留原本 cachedFixedPayment / cachedFixedPrincipal，自然提早清償！
            }

            val actualBankPayment = override?.actualTotalPayment
            val bankDiff = actualBankPayment?.let { it - scheduledPayment }

            rows.add(
                MortgagePeriodRow(
                    period = period,
                    yearMonth = ym.format(YM_FMT),
                    daysInMonth = daysInMonth,
                    annualRatePercent = currentRate,
                    isGracePeriod = isGrace,
                    isRateChangedHere = isRateChangedHere,
                    startingPrincipal = startingPrincipal,
                    scheduledPrincipal = effectivePrincipalPaid,
                    scheduledInterest = effectiveInterest,
                    scheduledPayment = scheduledPayment,
                    extraPrepayment = extraPaidThisPeriod,
                    prepaymentStrategies = appliedStrategies,
                    endingPrincipal = endingPrincipal,
                    actualBankPayment = actualBankPayment,
                    bankDiff = bankDiff,
                    hasOverride = override != null,
                    overrideNote = override?.note.orEmpty()
                )
            )

            remainingPrincipal = endingPrincipal
        }

        return rows
    }

    /**
     * 標準等額本息（本息均攤）月付金公式：PMT = P * r * (1+r)^n / ((1+r)^n - 1)。
     */
    fun computeAnnuityPayment(
        principal: Long,
        monthlyRate: Double,
        periods: Int
    ): Long {
        if (principal <= 0L || periods <= 0) return 0L
        if (monthlyRate <= 1e-9) {
            return (principal.toDouble() / periods.toDouble()).roundToLong().coerceAtLeast(1L)
        }
        val factor = (1.0 + monthlyRate).pow(periods.toDouble())
        val pmt = principal.toDouble() * monthlyRate * factor / (factor - 1.0)
        return pmt.roundToLong().coerceAtLeast(1L)
    }

    private fun sampleAnnualPrincipals(
        rows: List<MortgagePeriodRow>,
        initialPrincipal: Long
    ): List<Long> {
        if (rows.isEmpty()) return listOf(initialPrincipal, 0L)
        val result = mutableListOf(initialPrincipal)
        var idx = 11
        while (idx < rows.size) {
            result.add(rows[idx].endingPrincipal)
            idx += 12
        }
        val lastEnding = rows.last().endingPrincipal
        if (result.last() != lastEnding) {
            result.add(lastEnding)
        }
        return result
    }

    /**
     * 解析撥款起始日為精確 [LocalDate]：優先解析 `yyyy-MM-dd`，若僅填 `yyyy-MM` 則預設為該月 1 日。
     */
    fun parseStartLocalDate(rawDate: String): LocalDate? {
        val trimmed = rawDate.trim()
        if (trimmed.length >= 10) {
            runCatching {
                LocalDate.parse(trimmed.take(10), DateTimeFormatter.ISO_LOCAL_DATE)
            }.getOrNull()?.let { return it }
        }
        return parseStartYearMonth(trimmed)?.atDay(1)
    }

    fun parseStartYearMonth(rawDate: String): YearMonth? {
        val trimmed = rawDate.trim()
        if (trimmed.length < 7) return null
        return runCatching {
            YearMonth.parse(trimmed.take(7), YM_FMT)
        }.getOrNull()
    }
}

/**
 * 房貸嵌套陣列（多段利率、提前還本、單期帳單覆寫）的 JSON 編解碼工具，
 * 供 Room SQLite 儲存與完整 JSON 備份還原共用。
 */
object MortgageJsonCodec {

    fun encodeRateSegments(segments: List<MortgageRateSegment>): String =
        JSONArray().apply {
            segments.forEach { seg ->
                put(
                    JSONObject().apply {
                        put("id", seg.id)
                        put("effectiveFromPeriod", seg.effectiveFromPeriod)
                        put("annualRatePercent", seg.annualRatePercent)
                        put("label", seg.label)
                    }
                )
            }
        }.toString()

    fun decodeRateSegments(raw: String?): List<MortgageRateSegment> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val period = obj.optInt("effectiveFromPeriod", 1).coerceIn(1, MortgageAmortizationEngine.MAX_MONTHS)
                    val rate = obj.optDouble("annualRatePercent", 0.0)
                        .let { if (it.isNaN() || it.isInfinite()) 0.0 else it.coerceIn(0.0, 30.0) }
                    add(
                        MortgageRateSegment(
                            id = obj.optString("id", "rate_$i").ifBlank { "rate_$i" },
                            effectiveFromPeriod = period,
                            annualRatePercent = rate,
                            label = obj.optString("label", "").take(60)
                        )
                    )
                }
            }.sortedBy { it.effectiveFromPeriod }
        }.getOrDefault(emptyList())
    }

    fun encodePrepayments(prepayments: List<MortgagePrepayment>): String =
        JSONArray().apply {
            prepayments.forEach { pre ->
                put(
                    JSONObject().apply {
                        put("id", pre.id)
                        put("targetPeriod", pre.targetPeriod)
                        put("amount", pre.amount)
                        put("strategy", pre.strategy.name)
                        put("note", pre.note)
                        put("recordedAt", pre.recordedAt)
                    }
                )
            }
        }.toString()

    fun decodePrepayments(raw: String?): List<MortgagePrepayment> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val amount = obj.optLong("amount", 0L)
                    if (amount <= 0L) continue
                    val strategy = PrepaymentStrategy.entries.firstOrNull {
                        it.name == obj.optString("strategy", PrepaymentStrategy.SHORTEN_TERM.name)
                    } ?: PrepaymentStrategy.SHORTEN_TERM
                    add(
                        MortgagePrepayment(
                            id = obj.optString("id", "pre_$i").ifBlank { "pre_$i" },
                            targetPeriod = obj.optInt("targetPeriod", 1).coerceIn(1, MortgageAmortizationEngine.MAX_MONTHS),
                            amount = amount.coerceAtMost(MortgageAmortizationEngine.MAX_PRINCIPAL),
                            strategy = strategy,
                            note = obj.optString("note", "").take(120),
                            recordedAt = obj.optLong("recordedAt", System.currentTimeMillis())
                        )
                    )
                }
            }.sortedBy { it.targetPeriod }
        }.getOrDefault(emptyList())
    }

    fun encodePaymentOverrides(overrides: List<MortgagePaymentOverride>): String =
        JSONArray().apply {
            overrides.forEach { ov ->
                put(
                    JSONObject().apply {
                        put("period", ov.period)
                        put("actualTotalPayment", ov.actualTotalPayment)
                        if (ov.actualPrincipal != null) put("actualPrincipal", ov.actualPrincipal)
                        if (ov.actualInterest != null) put("actualInterest", ov.actualInterest)
                        if (ov.overrideEndingPrincipal != null) put("overrideEndingPrincipal", ov.overrideEndingPrincipal)
                        put("note", ov.note)
                    }
                )
            }
        }.toString()

    fun decodePaymentOverrides(raw: String?): List<MortgagePaymentOverride> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val period = obj.optInt("period", 0)
                    if (period !in 1..MortgageAmortizationEngine.MAX_MONTHS) continue
                    add(
                        MortgagePaymentOverride(
                            period = period,
                            actualTotalPayment = obj.optLong("actualTotalPayment", 0L).coerceAtLeast(0L),
                            actualPrincipal = if (obj.has("actualPrincipal") && !obj.isNull("actualPrincipal")) {
                                obj.optLong("actualPrincipal", 0L).coerceAtLeast(0L)
                            } else null,
                            actualInterest = if (obj.has("actualInterest") && !obj.isNull("actualInterest")) {
                                obj.optLong("actualInterest", 0L).coerceAtLeast(0L)
                            } else null,
                            overrideEndingPrincipal = if (obj.has("overrideEndingPrincipal") && !obj.isNull("overrideEndingPrincipal")) {
                                obj.optLong("overrideEndingPrincipal", 0L).coerceAtLeast(0L)
                            } else null,
                            note = obj.optString("note", "").take(120)
                        )
                    )
                }
            }.sortedBy { it.period }
        }.getOrDefault(emptyList())
    }
}
