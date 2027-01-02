package io.github.bojiunwang.dreambar.domain.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import io.github.bojiunwang.dreambar.R

/**
 * 檔案層級：Domain / 核心領域模型層
 * 套用模式：Value Objects & Sealed State Models
 *
 * 為什麼這樣設計（Why）：
 * 領域模型保持純粹不可變（@Immutable），不直接耦合 Room Entity 或 Firestore 註解，
 * 讓 UI 重組最佳化更有效率，並方便 Domain 計算引擎進行單元測試與擴充。
 */

enum class InstallmentCategory(
    @StringRes val labelRes: Int,
    val zhLabel: String,
    val enLabel: String
) {
    ELECTRONICS(
        labelRes = R.string.cat_electronics,
        zhLabel = "3C 逸品",
        enLabel = "Tech & Gear"
    ),
    APPLIANCES(
        labelRes = R.string.cat_appliances,
        zhLabel = "居家電器",
        enLabel = "Home & Appliances"
    ),
    TRAVEL(
        labelRes = R.string.cat_travel,
        zhLabel = "旅行探險",
        enLabel = "Travel"
    ),
    INSURANCE_MEDICAL(
        labelRes = R.string.cat_insurance_medical,
        zhLabel = "健康保障",
        enLabel = "Health & Care"
    ),
    EDUCATION(
        labelRes = R.string.cat_education,
        zhLabel = "學習升級",
        enLabel = "Learning"
    ),
    SHOPPING(
        labelRes = R.string.cat_shopping,
        zhLabel = "生活好物",
        enLabel = "Lifestyle"
    ),
    OTHER(
        labelRes = R.string.cat_other,
        zhLabel = "其他夢想",
        enLabel = "Other Dreams"
    );

    companion object {
        private val WHITESPACE_REGEX = Regex("\\s+")

        /** 移除所有空白並轉小寫，確保「3C 逸品」與「3C逸品」等空白差異不會重複建立內建分類。 */
        private fun compactKey(value: String): String =
            value.trim().replace(WHITESPACE_REGEX, "").lowercase()

        /**
         * 嘗試比對內建分類（Enum 代碼與現行繁中／英文標籤，忽略大小寫與空白差異）；
         * 未命中代表為使用者自訂分類。
         */
        fun findPresetOrNull(raw: String?): InstallmentCategory? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            val compact = compactKey(trimmed)
            return entries.firstOrNull { preset ->
                preset.name.equals(trimmed, ignoreCase = true) ||
                    compactKey(preset.zhLabel) == compact ||
                    compactKey(preset.enLabel) == compact
            }
        }

        /**
         * 正規化寫入資料庫之分類鍵值：內建分類轉成標準 Enum 名稱（確保中英文切換自動翻譯），
         * 自訂分類則原樣保留並截斷至 40 字元（對齊 firestore.rules）。
         */
        fun normalizeForStorage(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return OTHER.name
            return findPresetOrNull(trimmed)?.name ?: trimmed.take(40)
        }

        /**
         * 取得顯示給使用者的分類名稱：內建分類隨語系顯示，自訂分類原樣呈現。
         */
        fun displayLabel(raw: String?, isEnglish: Boolean): String {
            val preset = findPresetOrNull(raw)
            if (preset != null) {
                return if (isEnglish) preset.enLabel else preset.zhLabel
            }
            val trimmed = raw?.trim().orEmpty()
            return trimmed.ifEmpty { if (isEnglish) OTHER.enLabel else OTHER.zhLabel }
        }

        /**
         * 判斷是否為使用者自訂分類（非內建 7 種預設值）。
         */
        fun isCustom(raw: String?): Boolean {
            val trimmed = raw?.trim().orEmpty()
            return trimmed.isNotEmpty() && findPresetOrNull(trimmed) == null
        }

        /**
         * 判斷兩筆分類字串是否指向相同分類（例如 "ELECTRONICS" 與 "3C 逸品" 視為同一分類）。
         */
        fun isSameCategory(a: String?, b: String?): Boolean =
            normalizeForStorage(a).equals(normalizeForStorage(b), ignoreCase = true)
    }
}

@Immutable
data class InstallmentItem(
    val id: String,
    val itemName: String,
    val bankName: String,
    val totalAmount: Long,
    val totalPeriods: Int,
    val remainingPeriods: Int,
    val amountPerPeriod: Long,
    val firstPeriodAmount: Long = amountPerPeriod,
    val interestRate: Double = 0.0,
    val billingDay: Int,
    val purchaseDate: String,
    val category: String,
    val notes: String = "",
    val reminderEnabled: Boolean = true,
    val lastAutoSettledCycle: String? = null,
    /** 是否已由使用者確認為真 0 利率（無帳外手續費）；null 表示尚未確認（供 AI 缺口補齊） */
    val trueZeroAprConfirmed: Boolean? = null,
    /** 若有帳外分期手續費，記錄總手續費金額（預設 0） */
    val handlingFeeAmount: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val effectiveFirstPeriodAmount: Long
        get() = if (firstPeriodAmount > 0L) firstPeriodAmount else amountPerPeriod

    val hasDistinctFirstPeriod: Boolean
        get() = totalPeriods > 1 && effectiveFirstPeriodAmount != amountPerPeriod

    val hasInterest: Boolean
        get() = interestRate > 0.0001

    val paidPeriods: Int
        get() = (totalPeriods - remainingPeriods).coerceAtLeast(0)

    /** 本期（下一次扣款）實際應繳金額：若首期尚未繳納則為首期金額，否則為其餘各期金額。 */
    val currentPeriodAmount: Long
        get() = paymentAmountAtRemaining(remainingPeriods)

    /** 含利息在內之總應付金額（首期 + 其餘期數總和）。 */
    val totalPayableAmount: Long
        get() = when {
            totalPeriods <= 0 -> totalAmount
            totalPeriods == 1 -> effectiveFirstPeriodAmount
            else -> effectiveFirstPeriodAmount + amountPerPeriod * (totalPeriods - 1).toLong()
        }

    val totalInterestAmount: Long
        get() = (totalPayableAmount - totalAmount).coerceAtLeast(0L)

    val remainingAmount: Long
        get() = remainingAmountAt(remainingPeriods)

    val paidAmount: Long
        get() = (totalPayableAmount - remainingAmount).coerceAtLeast(0L)

    val progressRatio: Float
        get() = if (totalPeriods <= 0) 1f else (paidPeriods.toFloat() / totalPeriods.toFloat()).coerceIn(0f, 1f)

    val isPaidOff: Boolean get() = remainingPeriods <= 0
    val isAlmostDone: Boolean get() = remainingPeriods in 1..2

    /** 依剩餘期數精確計算該時間點剩餘應付餘額（若含首期則計入首期金額）。 */
    fun remainingAmountAt(periodsLeft: Int): Long {
        if (periodsLeft <= 0) return 0L
        return if (periodsLeft >= totalPeriods && totalPeriods > 0) {
            effectiveFirstPeriodAmount + amountPerPeriod * (periodsLeft - 1).toLong()
        } else {
            amountPerPeriod * periodsLeft.toLong()
        }
    }

    /** 依該時間點剩餘期數回傳當月應繳金額。 */
    fun paymentAmountAtRemaining(periodsLeft: Int): Long {
        if (periodsLeft <= 0) return 0L
        return if (periodsLeft >= totalPeriods && totalPeriods > 0) {
            effectiveFirstPeriodAmount
        } else {
            amountPerPeriod
        }
    }
}

@Immutable
data class BankSetting(
    val id: String,
    val bankName: String,
    val statementClosingDay: Int,
    val paymentDueDay: Int,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class LatinFontOption { INTER, VARELA_ROUND, QUICKSAND }

enum class CjkFontOption { NOTO_SANS_TC, HUNINN, IANSUI }

enum class AppLanguage(val tag: String) {
    ZH_TW("zh-TW"),
    EN("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            if (tag.equals("en", ignoreCase = true)) EN else ZH_TW
    }
}

/**
 * 圓夢繳款提醒時機（工具箱全域多選設定）。
 *
 * 為什麼用 enum 封裝 `daysBefore`、`icsTrigger` 與 `dispatchTag`：
 * 讓 WorkManager 每日提醒、去重鍵值、UI 顯示順序與 `.ics` 行事曆 `VALARM` 共享單一真相源，
 * 避免不同層各自寫死天數常數導致行為不一致。
 */
enum class ReminderLeadDay(
    val daysBefore: Int,
    val icsTrigger: String,
    val dispatchTag: String
) {
    THREE_DAYS_BEFORE(daysBefore = 3, icsTrigger = "-P3D", dispatchTag = "due_in_3_days"),
    ONE_DAY_BEFORE(daysBefore = 1, icsTrigger = "-P1D", dispatchTag = "due_tomorrow"),
    ON_DUE_DAY(daysBefore = 0, icsTrigger = "PT0S", dispatchTag = "due_today");

    companion object {
        /** 預設勾選「前 1 天 + 當天」，維持既有使用者體驗並保留提早 3 天可選。 */
        val DEFAULT_SET: Set<ReminderLeadDay> = setOf(ONE_DAY_BEFORE, ON_DUE_DAY)

        /** 依固定時間先後順序（前 3 天 → 前 1 天 → 當天）回傳已啟用的時機清單。 */
        fun ordered(days: Set<ReminderLeadDay>): List<ReminderLeadDay> =
            entries.filter { it in days }
    }
}

@Immutable
data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColorEnabled: Boolean = false,
    val latinFont: LatinFontOption = LatinFontOption.INTER,
    val cjkFont: CjkFontOption = CjkFontOption.NOTO_SANS_TC,
    val language: AppLanguage = AppLanguage.ZH_TW,
    val globalReminderEnabled: Boolean = true,
    val reminderLeadDays: Set<ReminderLeadDay> = ReminderLeadDay.DEFAULT_SET,
    val reminderHour: Int = 9,
    val reminderMinute: Int = 0,
    val customCategories: List<String> = emptyList(),
    val autoCheckUpdates: Boolean = true,
    val includeMortgagesInDashboard: Boolean = false,
    val includeDonationsInDashboard: Boolean = false,
    val includeDailyExpensesInDashboard: Boolean = false,
    val monthlyDailyBudget: Long? = null,
    val customExpenseCategories: List<String> = emptyList(),
    val customIncomeCategories: List<String> = emptyList(),
    val includeBonusInBurdenRatio: Boolean = false,
    val dreamSpriteEnabled: Boolean = true,
    val spriteVoiceStyle: SpriteVoiceStyle = SpriteVoiceStyle.WARM_HUMOR,
    val customSpriteStyleNote: String = "",
    val lastDailyAccountId: String = "",
    val lastDailyPaymentMethod: DailyPaymentMethod = DailyPaymentMethod.CASH,
    val lastDailyPaymentBankName: String = "",
    val categoryBudgets: Map<String, Long> = emptyMap(),
    val customSubcategories: Map<String, List<String>> = emptyMap(),
    /** 是否啟用主要帳本雲端同步（預設關閉，登入後由使用者自主開啟）。 */
    val cloudSyncEnabled: Boolean = false,
    /** 是否啟用 AI 帳單記憶規則雲端同步（預設關閉，可與主帳本獨立開關）。 */
    val statementRulesCloudSyncEnabled: Boolean = false,
    /** 使用者主動刪除銀行後忽略的標準化銀行鍵值，避免被歷史消費或已結清紀錄拉回「尚待設定結帳日」提示。 */
    val dismissedUnconfiguredBankKeys: Set<String> = emptySet(),
    /** 固定收入（FIXED_MONTHLY）各月份實際入帳日覆寫（key = "${incomeId}|${yyyy-MM}", value = "yyyy-MM-dd"）。 */
    val fixedIncomeDateOverrides: Map<String, String> = emptyMap(),
    /** 記帳自動帶入帳單（房貸／分期／愛心／信用卡帳單）各月份使用者覆寫（key = "${kind}|${sourceId}|${yyyy-MM}"）。 */
    val scheduledBillOverrides: Map<String, ScheduledBillMonthlyOverride> = emptyMap(),
    /** 自動帳單扣減活存餘額的起始基準月份（格式 `yyyy-MM`；空字串代表自動以當月為基準，避免回溯多年舊帳單）。 */
    val autoBillDeductionBaselineMonth: String = ""
) {
    /** 格式化每日提醒時間為 24 小時制 `HH:mm` 字串，並防禦越界數值。 */
    fun formattedReminderTime(): String =
        String.format(
            java.util.Locale.US,
            "%02d:%02d",
            reminderHour.coerceIn(0, 23),
            reminderMinute.coerceIn(0, 59)
        )
}

enum class LedgerStatusFilter { ALL, ACTIVE, ALMOST_DONE, PAID_OFF }

enum class LedgerSortOption {
    REMAINING_ASC,
    REMAINING_DESC,
    MONTHLY_DESC,
    BILLING_DAY_ASC,
    PURCHASE_DATE_DESC
}

/**
 * 總覽頁「各銀行本期帳單」排序策略（Strategy Pattern 維度）：
 * - [MONTHLY_DUE_DESC]：預設排序，依本期應繳金額由高到低
 * - [MONTHLY_DUE_ASC]：依本期應繳金額由低到高
 * - [PAYMENT_DUE_DAY_ASC]：依扣款日由早到晚（未設定扣款日排至最末）
 * - [CLOSING_DAY_ASC]：依結帳日由早到晚（未設定結帳日排至最末）
 * - [REMAINING_DESC]：依夢想待解鎖總額由高到低
 */
enum class BankSummarySortOption {
    MONTHLY_DUE_DESC,
    MONTHLY_DUE_ASC,
    PAYMENT_DUE_DAY_ASC,
    CLOSING_DAY_ASC,
    REMAINING_DESC
}

enum class DonutDimension { BANK, CATEGORY, ITEM }

enum class TimelineRange { TWELVE_MONTHS, FULL_HORIZON }

enum class CelebrationMode { NEW_INSTALLMENT, SINGLE_PERIOD, PAID_OFF }

@Immutable
data class CelebrationEvent(
    val mode: CelebrationMode,
    val itemName: String,
    val bankName: String,
    val totalPeriods: Int,
    val paidPeriods: Int,
    val amountPerPeriod: Long,
    val totalAmount: Long,
    val isCastleTheme: Boolean = false,
    val beforeProgress: Float? = null,
    val afterProgress: Float? = null
)

@Immutable
data class DonutSlice(
    val label: String,
    val amount: Long,
    val percentage: Float,
    val colorIndex: Int
)

@Immutable
data class BalancePoint(
    val monthIndex: Int,
    val monthLabel: String,
    val remainingBalance: Long,
    val monthlyPayment: Long,
    val milestoneItems: List<String> = emptyList()
)

@Immutable
data class BankSummaryRow(
    val bankName: String,
    val activeCount: Int,
    val monthlyDue: Long,
    val remainingTotal: Long,
    val statementClosingDay: Int?,
    val paymentDueDay: Int?,
    val billingCycleLabel: String? = null,
    val relatedInstallments: List<InstallmentItem> = emptyList(),
    val relatedDailyExpenses: List<DailyExpense> = emptyList(),
    val relatedMortgages: List<MortgageScheduleSummary> = emptyList(),
    val relatedCharities: List<CharityDonationComputedItem> = emptyList()
)

@Immutable
data class FinancialSummary(
    val monthlyDueTotal: Long,
    val remainingDebtTotal: Long,
    val totalOriginalAmount: Long,
    val totalPaidAmount: Long,
    val overallProgress: Float,
    val estimatedPayoffMonth: String?,
    val nextMonthFreedAmount: Long,
    val activeCount: Int,
    val paidOffCount: Int,
    val bankSummaryRows: List<BankSummaryRow>
)
