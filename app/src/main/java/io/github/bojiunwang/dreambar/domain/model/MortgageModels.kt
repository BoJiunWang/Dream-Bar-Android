package io.github.bojiunwang.dreambar.domain.model

import androidx.compose.runtime.Immutable

/**
 * 檔案層級：Domain / 築巢房貸核心領域模型層
 * 套用模式：Value Objects & Immutable Aggregate Models
 *
 * 為什麼這樣設計（Why）：
 * 房貸最長可達 40 年（480 期），且具備寬限期、多段調息、提前清償本金（縮期／降月付）
 * 與銀行實繳帳單核對等複雜行為，與一般信用卡分期（InstallmentItem）本質不同。
 * 獨立領域模型讓演算引擎、Room 本地快取與 Firestore 雲端同步能各自演進且互不污染。
 */

enum class MortgageRepaymentMethod {
    /** 本息均攤（每月固定月付金，前期利息高、後期本金高） */
    EQUAL_TOTAL_PAYMENT,

    /** 本金均攤（每月固定償還本金，月付金逐期遞減） */
    EQUAL_PRINCIPAL
}

enum class PrepaymentStrategy {
    /** 暴擊縮期：維持原月付金（或原月還本金），縮短總期數、提早拿回權狀 */
    SHORTEN_TERM,

    /** 減壓護盾：維持原剩餘期數，重新試算降低每月月付金 */
    REDUCE_PAYMENT
}

enum class BankDiffReasonType {
    /** 與試算金額完全一致 */
    EXACT_MATCH,

    /** 四捨五入或無條件進位造成的微幅尾數差（±$1～$5） */
    ROUNDING_ONLY,

    /** 銀行採實際日曆天數計息（Actual/365）與標準月利率（1/12）之差異 */
    ACTUAL_365_DAYS,

    /** 銀行採閏年實際天數計息（Actual/366）與標準月利率（1/12）之差異 */
    ACTUAL_366_DAYS,

    /** 調息生效日落在計息週期中間，當期採新舊利率切期分段計息 */
    MID_CYCLE_RATE_CHANGE,

    /** 首期破月計息（撥款日至首次扣款日非完整一個月） */
    ODD_FIRST_PERIOD_DAYS,

    /** 其他銀行計息規則（如手續費、帳管費、寬限期天數或寬限結束切期） */
    OTHER_BANK_RULE
}

@Immutable
data class MortgageRateSegment(
    val id: String,
    val effectiveFromPeriod: Int,
    val annualRatePercent: Double,
    val label: String = ""
)

@Immutable
data class MortgagePrepayment(
    val id: String,
    val targetPeriod: Int,
    val amount: Long,
    val strategy: PrepaymentStrategy = PrepaymentStrategy.SHORTEN_TERM,
    val note: String = "",
    val recordedAt: Long = System.currentTimeMillis()
)

@Immutable
data class MortgagePaymentOverride(
    val period: Int,
    val actualTotalPayment: Long,
    val actualPrincipal: Long? = null,
    val actualInterest: Long? = null,
    val overrideEndingPrincipal: Long? = null,
    val note: String = ""
)

@Immutable
data class MortgageLoan(
    val id: String,
    val loanName: String,
    val bankName: String,
    val principalAmount: Long,
    val totalMonths: Int,
    val gracePeriodMonths: Int = 0,
    val repaymentMethod: MortgageRepaymentMethod = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT,
    val startDate: String,
    val paymentDay: Int = 15,
    val initialAnnualRate: Double,
    val rateSegments: List<MortgageRateSegment> = emptyList(),
    val prepayments: List<MortgagePrepayment> = emptyList(),
    val paymentOverrides: List<MortgagePaymentOverride> = emptyList(),
    val bankActualMonthlyPayment: Long? = null,
    val notes: String = "",
    val reminderEnabled: Boolean = true,
    /** 選填：綁約期月數（例如 24 或 36；0 代表無綁約；null 代表尚未填寫） */
    val lockInPeriodMonths: Int? = null,
    /** 選填：綁約期內提前清償違約金比例（%），預設 0.0 */
    val earlyPrepaymentPenaltyRate: Double = 0.0,
    /** 是否已由使用者確認過綁約狀態（未確認時 AI 會以單選 Chip 主動協助補齊） */
    val lockInConfirmed: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val totalYears: Int
        get() = (totalMonths / 12).coerceAtLeast(1)

    /** 依已繳期數判斷目前是否仍處於綁約期內 */
    fun isCurrentlyInLockIn(paidPeriods: Int): Boolean {
        val months = lockInPeriodMonths ?: return false
        return months > 0 && paidPeriods < months
    }

    /**
     * 檢查是否已存在相同「生效起始期數＋年利率」的利率段落（包含第 1 期初始利率），
     * 防止 UI 重複點擊或資料層誤寫入完全相同的調息紀錄。
     */
    fun hasDuplicateRateSegment(
        effectiveFromPeriod: Int,
        annualRatePercent: Double,
        excludeSegmentId: String? = null
    ): Boolean {
        val matchesInitial = effectiveFromPeriod == 1 &&
            kotlin.math.abs(initialAnnualRate - annualRatePercent) < 0.0001
        if (matchesInitial) return true
        return rateSegments.any { seg ->
            seg.id != excludeSegmentId &&
                seg.effectiveFromPeriod == effectiveFromPeriod &&
                kotlin.math.abs(seg.annualRatePercent - annualRatePercent) < 0.0001
        }
    }
}

@Immutable
data class BankDiffDiagnostic(
    val period: Int,
    val formulaPayment: Long,
    val bankActualPayment: Long,
    val delta: Long,
    val actual365EstimatedPayment: Long,
    val actual366EstimatedPayment: Long,
    val daysInMonth: Int,
    val likelyReason: BankDiffReasonType
)

@Immutable
data class MortgagePeriodRow(
    val period: Int,
    val yearMonth: String,
    val daysInMonth: Int,
    val annualRatePercent: Double,
    val isGracePeriod: Boolean,
    val isRateChangedHere: Boolean,
    val startingPrincipal: Long,
    val scheduledPrincipal: Long,
    val scheduledInterest: Long,
    val scheduledPayment: Long,
    val extraPrepayment: Long,
    val prepaymentStrategies: List<PrepaymentStrategy>,
    val endingPrincipal: Long,
    val actualBankPayment: Long?,
    val bankDiff: Long?,
    val hasOverride: Boolean,
    val overrideNote: String
)

@Immutable
data class PrepaymentImpactPreview(
    val interestSavedDelta: Long,
    val monthsSavedDelta: Int,
    val beforeMonthlyPayment: Long,
    val afterMonthlyPayment: Long,
    val newPayoffYearMonth: String?
)

@Immutable
data class MortgageScheduleSummary(
    val loan: MortgageLoan,
    val schedule: List<MortgagePeriodRow>,
    val baselineTotalInterest: Long,
    val actualTotalInterest: Long,
    val totalInterestSaved: Long,
    val baselinePayoffPeriods: Int,
    val actualPayoffPeriods: Int,
    val monthsSaved: Int,
    val currentPeriodIndex: Int,
    val paidPeriods: Int,
    val remainingPeriods: Int,
    val currentAnnualRate: Double,
    val isInGracePeriod: Boolean,
    val isPaidOff: Boolean,
    /**
     * 是否尚未達撥款起始日（referenceDate < startDate）。
     * 未撥款前本月應繳／本金／利息皆計為 0，避免提前列入本月夢想投入與近期扣款提醒。
     */
    val isNotStarted: Boolean = false,
    val formulaCurrentMonthPayment: Long,
    val effectiveCurrentMonthPayment: Long,
    /**
     * 下一期預計月付金（尚未撥款時為第 1 期預估月付；已撥款未清償時等於本期實繳／公式月付；已清償為 0）。
     * 讓「尚未撥款」的築巢卡片與新增慶祝彈窗仍可清楚預告每期投入金額。
     */
    val upcomingPeriodPayment: Long = effectiveCurrentMonthPayment,
    val currentMonthPrincipal: Long,
    val currentMonthInterest: Long,
    val remainingPrincipal: Long,
    val paidPrincipal: Long,
    val totalExtraPrepaid: Long,
    val ownershipProgress: Float,
    val estimatedPayoffYearMonth: String?,
    val currentBankDiffDiagnostic: BankDiffDiagnostic?,
    val baselinePrincipalByYear: List<Long>,
    val actualPrincipalByYear: List<Long>
)

@Immutable
data class MortgagePortfolioSummary(
    val loanSummaries: List<MortgageScheduleSummary>,
    val totalOriginalPrincipal: Long,
    val totalPaidPrincipal: Long,
    val totalRemainingPrincipal: Long,
    val totalMonthlyPayment: Long,
    val totalMonthlyPrincipal: Long,
    val totalMonthlyInterest: Long,
    val weightedAverageRate: Double,
    val totalInterestSaved: Long,
    val maxMonthsSaved: Int,
    val overallOwnershipProgress: Float,
    val activeLoanCount: Int,
    val paidOffLoanCount: Int,
    val latestPayoffYearMonth: String?
)
