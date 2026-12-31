package io.github.bojiunwang.dreambar.domain.model

import androidx.compose.runtime.Immutable
import java.time.LocalDate

/**
 * 檔案層級：Domain / 愛心公益（常態定額與單筆慈善捐款）核心領域模型層
 * 套用模式：Value Objects & Immutable Aggregate Models
 *
 * 為什麼這樣設計（Why）：
 * 慈善捐款不同於有固定終點期數的分期付款（InstallmentItem）或房貸（MortgageLoan），
 * 它屬於無負債終點、隨時間累積善意的長期正向現金流，且常伴隨「暫停／重啟」與「中途調額」。
 * 將其建模為獨立的不可變聚合（內含金額異動歷程與暫停區間），可讓純領域引擎精確推算
 * 歷史累積總額、連續行善月數、指定年度可抵稅彙整與當月帳單扣款，且完全不污染負債清償公式。
 */

enum class CharityDonationKind {
    /** 常態定額捐款（每月／每季／每年循環） */
    RECURRING,

    /** 單筆專案或臨時捐款 */
    ONE_TIME
}

enum class CharityDonationFrequency(val intervalMonths: Int) {
    /** 每月固定扣款 */
    MONTHLY(1),

    /** 每季固定扣款（每 3 個月一次） */
    QUARTERLY(3),

    /** 每年固定扣款（每 12 個月一次） */
    YEARLY(12),

    /** 自訂特定月份扣款（例如 1、8、12 月，由 [CharityDonation.customMonths] 指定 1..12） */
    CUSTOM_MONTHS(0),

    /** 單筆不重複 */
    ONE_TIME(0);

    companion object {
        /** 常態定額表單顯示之週期選項（排除僅供單筆捐款使用的 ONE_TIME） */
        val recurringOptions: List<CharityDonationFrequency> = listOf(
            MONTHLY,
            QUARTERLY,
            YEARLY,
            CUSTOM_MONTHS
        )
    }
}

enum class CharityPaymentMethod {
    /** 信用卡定期定額（可綁定銀行以併入帳單彙整，且扣款日自動跟隨該銀行信用卡繳款日） */
    CREDIT_CARD,

    /** 銀行帳戶自動轉帳／匯款 */
    BANK_TRANSFER,

    /** 現金、行動支付或其他方式 */
    OTHER
}

enum class CharityDonationStatus {
    /** 常態進行中 */
    ACTIVE,

    /** 常態暫停中（不計入後續本月應繳與扣款提醒，保留歷史累積） */
    PAUSED,

    /** 單筆捐款已完成 */
    COMPLETED
}

enum class CharityStatusFilter {
    ALL,
    ACTIVE_RECURRING,
    PAUSED_RECURRING,
    ONE_TIME
}

/**
 * 愛心公益清單排序方式。
 *
 * 為什麼將排序規則獨立為純列舉：
 * 1. 讓 UI 與領域計算引擎共享同一份強型別契約，搭配 Kotlin `when` 窮舉避免漏處理新排序方式。
 * 2. 除 `DEFAULT` 保留「進行中常態 → 已暫停 → 單筆」狀態分組外，其餘條件皆跨狀態全局排序，方便直覺比對金額或日期。
 */
enum class CharitySortOption {
    /** 預設排序：進行中常態優先 → 已暫停 → 單筆紀錄 */
    DEFAULT,

    /** 下次扣款日最近（無下次扣款日者排於後方） */
    NEXT_DEDUCTION_ASC,

    /** 單次／定額金額由高到低 */
    AMOUNT_DESC,

    /** 累積行善總額由高到低 */
    CUMULATIVE_DESC,

    /** 捐款／起捐日期由新到舊 */
    START_DATE_DESC
}

/**
 * 常態捐款金額異動歷程節點。
 *
 * 為什麼要記錄生效年月（effectiveYearMonth，格式 YYYY-MM）：
 * 當使用者日後將每月 NT$500 調整為 NT$1,000 時，引擎可依每期所屬年月套用當時金額，
 * 確保過去月份與去年度報稅彙整金額永遠精確，不因修改現額而回溯失真。
 */
@Immutable
data class CharityAmountChange(
    val effectiveYearMonth: String,
    val amount: Long,
    val note: String = ""
)

/**
 * 常態捐款歷史暫停區間（含起日 pausedFrom、不含復捐日 resumedAt，格式皆為 YYYY-MM-DD）。
 *
 * 為什麼用區間清單而非單純布林值：
 * 讓使用者暫停數月後再重啟時，系統仍精準記得過去哪幾個月未扣款，不重複累加虛假善款。
 */
@Immutable
data class CharityPauseInterval(
    val pausedFrom: String,
    val resumedAt: String
)

@Immutable
data class CharityDonation(
    val id: String,
    val organizationName: String,
    val kind: CharityDonationKind = CharityDonationKind.RECURRING,
    val frequency: CharityDonationFrequency = CharityDonationFrequency.MONTHLY,
    val amount: Long,
    /** 常態捐款為起捐日，單筆捐款為實際捐款日（YYYY-MM-DD） */
    val startDate: String,
    /** 常態每月／每季／每年／自訂月份扣款日（1..31，遇小月自動收斂至月底；信用卡綁定已設定銀行時自動跟隨銀行繳款日） */
    val deductionDay: Int = 15,
    val paymentMethod: CharityPaymentMethod = CharityPaymentMethod.CREDIT_CARD,
    /** 選填：扣款銀行名稱，供開啟「計入本月應繳與帳單」時歸入對應銀行列，並於信用卡扣款時連動銀行扣款日 */
    val bankName: String = "",
    val status: CharityDonationStatus = if (kind == CharityDonationKind.ONE_TIME) {
        CharityDonationStatus.COMPLETED
    } else {
        CharityDonationStatus.ACTIVE
    },
    /** 若目前為 PAUSED，記錄此次暫停起始日（YYYY-MM-DD） */
    val pausedSince: String? = null,
    val amountHistory: List<CharityAmountChange> = emptyList(),
    val pauseIntervals: List<CharityPauseInterval> = emptyList(),
    /** 僅於 [frequency] == [CharityDonationFrequency.CUSTOM_MONTHS] 使用：自訂扣款月份清單（1..12，如 [1, 8, 12]） */
    val customMonths: List<Int> = emptyList(),
    val reminderEnabled: Boolean = true,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isRecurring: Boolean get() = kind == CharityDonationKind.RECURRING
    val isActiveRecurring: Boolean get() = isRecurring && status == CharityDonationStatus.ACTIVE
    val isPausedRecurring: Boolean get() = isRecurring && status == CharityDonationStatus.PAUSED

    /** 正規化後的自訂月份清單（去重、限縮 1..12 並由小到大排序） */
    val normalizedCustomMonths: List<Int>
        get() = customMonths.filter { it in 1..12 }.distinct().sorted()

    /** 以現行定額估算之年化愛心金額（供新增表單與卡片預覽） */
    val estimatedAnnualAmount: Long
        get() = when {
            !isRecurring -> amount
            frequency == CharityDonationFrequency.MONTHLY -> amount * 12L
            frequency == CharityDonationFrequency.QUARTERLY -> amount * 4L
            frequency == CharityDonationFrequency.YEARLY -> amount
            frequency == CharityDonationFrequency.CUSTOM_MONTHS ->
                amount * normalizedCustomMonths.size.coerceAtLeast(1).toLong()
            else -> amount
        }
}

/**
 * 單次已發生或當月預計之扣款明細（供年度報稅彙整、連續月數與銀行帳單歸戶使用）。
 */
@Immutable
data class CharityDonationOccurrence(
    val donationId: String,
    val organizationName: String,
    val date: LocalDate,
    val amount: Long,
    val kind: CharityDonationKind,
    val bankName: String,
    val paymentMethod: CharityPaymentMethod
)

/**
 * 單筆捐款卡片即時計算狀態（由純領域引擎產出，UI 直接渲染零運算）。
 */
@Immutable
data class CharityDonationComputedItem(
    val donation: CharityDonation,
    val cumulativeAmount: Long,
    val completedCount: Int,
    /** 本月預計扣款金額（僅進行中常態捐款若本月屬扣款月才大於 0） */
    val currentMonthScheduledDue: Long,
    /** 折算月均固定愛心支出（月繳=1x、季繳=1/3、年繳=1/12） */
    val monthlyEquivalent: Long,
    /** 下一次預計扣款日（僅進行中常態捐款有值） */
    val nextDeductionDate: LocalDate?,
    /** 所選年度內此筆捐款之累積可抵稅金額 */
    val selectedYearAmount: Long
)

/**
 * 指定年度中單一受贈機構之報稅彙整列。
 */
@Immutable
data class CharityOrgAnnualBreakdown(
    val organizationName: String,
    val totalAmount: Long,
    val donationCount: Int,
    val hasRecurring: Boolean
)

/**
 * 指定年度之愛心捐款與可抵稅彙整摘要。
 */
@Immutable
data class CharityAnnualTaxSummary(
    val year: Int,
    val totalAmount: Long,
    val recurringAmount: Long,
    val oneTimeAmount: Long,
    val donationCount: Int,
    val orgBreakdowns: List<CharityOrgAnnualBreakdown>
)

/**
 * 愛心公益總覽組合摘要（供給「愛心公益」分頁、總覽獨立卡、桌面小工具與圓夢小精靈共用）。
 */
@Immutable
data class CharityPortfolioSummary(
    val items: List<CharityDonationComputedItem> = emptyList(),
    /** 歷史累積愛心總額（截至今日已發生之常態扣款 + 單筆捐款） */
    val lifetimeTotalAmount: Long = 0L,
    /** 本月應繳常態愛心總額（所有進行中常態捐款於本月扣款者之總和，供併入本月應繳與銀行帳單） */
    val currentMonthRecurringDueTotal: Long = 0L,
    /** 本月全部愛心總額（本月常態扣款 + 本月已記之單筆捐款） */
    val currentMonthTotalIncludingOneTime: Long = 0L,
    /** 常態捐款折算月均固定投入（季繳÷3、年繳÷12，供小精靈評估現金流健康度） */
    val monthlyEquivalentRecurringTotal: Long = 0L,
    val activeRecurringCount: Int = 0,
    val pausedRecurringCount: Int = 0,
    val oneTimeCount: Int = 0,
    /** 目前連續行善月數（Streak） */
    val currentStreakMonths: Int = 0,
    /** 歷史最長連續行善月數 */
    val longestStreakMonths: Int = 0,
    /** 可供切換檢視的年份清單（由新至舊，至少含今年） */
    val availableYears: List<Int> = emptyList(),
    val selectedYearSummary: CharityAnnualTaxSummary = CharityAnnualTaxSummary(
        year = LocalDate.now().year,
        totalAmount = 0L,
        recurringAmount = 0L,
        oneTimeAmount = 0L,
        donationCount = 0,
        orgBreakdowns = emptyList()
    ),
    /** 本月預計扣款之進行中常態項目清單（供銀行帳單彙整歸戶） */
    val currentMonthRecurringDueItems: List<CharityDonationComputedItem> = emptyList()
) {
    val isEmpty: Boolean get() = items.isEmpty()
}
