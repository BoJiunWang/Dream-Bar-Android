package io.github.bojiunwang.dreambar.domain.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import io.github.bojiunwang.dreambar.R

/**
 * 檔案層級：Domain / 一般日常記帳領域模型層
 * 套用模式：Value Object Pattern + Immutable Domain Model + Sealed State Pattern
 *
 * 為什麼這樣設計（Why）：
 * 一般日常消費涵蓋現金、行動支付、轉帳與一次付清信用卡，不需要分期期數、利率或清償進度欄位。
 * 將日常支出（[DailyExpense]）與固定開銷範本（[RecurringExpenseTemplate]）獨立建模為純 Kotlin
 * 不可變資料類別，可徹底隔離負債分期邏輯、加速 Jetpack Compose 重組最佳化，並支援快速 JVM 單元測試。
 */

/**
 * 帳本頁雙模式分頁鍵：整合於「帳本」主分頁頂部切換，不增加底部導覽負擔。
 */
enum class LedgerSubTab {
    INSTALLMENTS,
    DAILY_EXPENSES
}

/**
 * 日常支出付款方式：
 * - [CASH]：現金付款（不歸戶銀行帳單）
 * - [CREDIT_CARD]：信用卡一次付清（若有填寫銀行名稱且開啟總覽併入開關，會自動歸戶至該銀行當月帳單）
 * - [MOBILE_PAY]：行動支付（LINE Pay、街口、Apple Pay 等非信用卡帳單或另計）
 * - [BANK_TRANSFER]：銀行轉帳／簽帳金融卡（即時扣款，不歸戶信用卡帳單）
 */
enum class DailyPaymentMethod {
    CASH,
    CREDIT_CARD,
    MOBILE_PAY,
    BANK_TRANSFER
}

/**
 * 內建 9 種日常支出生活分類（搭配正向有趣中英雙語標籤，並支援使用者自訂最多 20 種分類）。
 *
 * 資料庫與 Firestore 一律儲存標準 Enum 名稱（如 `"FOOD"`），確保語系切換自動翻譯；
 * 自訂分類則原樣保留並截斷至 40 字元（對齊 firestore.rules）。
 */
enum class DailyExpenseCategory(
    @StringRes val labelRes: Int,
    val zhLabel: String,
    val enLabel: String,
    val legacyAliases: List<String> = emptyList()
) {
    FOOD(
        labelRes = R.string.daily_cat_food,
        zhLabel = "美食充電",
        enLabel = "Foodie Fuel",
        legacyAliases = listOf("美味食光", "餐飲", "餐飲美食", "飲食", "Food & Dining", "Food", "Dining")
    ),
    TRANSPORT(
        labelRes = R.string.daily_cat_transport,
        zhLabel = "移動漫遊",
        enLabel = "On the Go",
        legacyAliases = listOf("移動日常", "交通", "交通通勤", "Transit", "Transport", "Commute")
    ),
    GROCERIES(
        labelRes = R.string.daily_cat_groceries,
        zhLabel = "日常補給",
        enLabel = "Daily Stockup",
        legacyAliases = listOf("生活補給", "日用", "生活日用", "日用品", "Daily Needs", "Groceries", "Daily")
    ),
    SHOPPING(
        labelRes = R.string.daily_cat_shopping,
        zhLabel = "質感好物",
        enLabel = "Nice Finds",
        legacyAliases = listOf("好物犒賞", "購物", "購物消費", "Shopping")
    ),
    ENTERTAINMENT(
        labelRes = R.string.daily_cat_entertainment,
        zhLabel = "快樂時光",
        enLabel = "Fun Times",
        legacyAliases = listOf("快樂充電", "娛樂", "娛樂休閒", "Fun & Play", "Entertainment", "Fun")
    ),
    HEALTH(
        labelRes = R.string.daily_cat_health,
        zhLabel = "健康能量",
        enLabel = "Wellness Boost",
        legacyAliases = listOf("健康保養", "醫療", "醫療健康", "Wellness", "Health", "Medical")
    ),
    HOUSING_BILLS(
        labelRes = R.string.daily_cat_housing_bills,
        zhLabel = "小窩帳單",
        enLabel = "Cozy Home Bills",
        legacyAliases = listOf("居家帳單", "房租", "水電", "帳單", "訂閱", "Home & Bills", "Bills", "Utilities", "Rent")
    ),
    LEARNING(
        labelRes = R.string.daily_cat_learning,
        zhLabel = "升級充電",
        enLabel = "Level Up",
        legacyAliases = listOf("自我升級", "學習", "學習進修", "教育", "Education", "Learning")
    ),
    OTHER(
        labelRes = R.string.daily_cat_other,
        zhLabel = "生活彩蛋",
        enLabel = "Life Surprises",
        legacyAliases = listOf("其他日常", "其他", "其他支出", "Other Daily", "Other")
    );

    companion object {
        const val MAX_CATEGORY_LENGTH = 40
        private val WHITESPACE_REGEX = Regex("\\s+")

        private fun compactKey(value: String): String =
            value.trim().replace(WHITESPACE_REGEX, "").lowercase()

        fun findPresetOrNull(raw: String?): DailyExpenseCategory? {
            if (raw.isNullOrBlank()) return null
            val trimmed = raw.trim()
            val compact = compactKey(trimmed)
            return entries.firstOrNull { preset ->
                preset.name.equals(trimmed, ignoreCase = true) ||
                    compactKey(preset.zhLabel) == compact ||
                    compactKey(preset.enLabel) == compact ||
                    preset.legacyAliases.any { alias -> compactKey(alias) == compact }
            }
        }

        fun normalizeForStorage(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return OTHER.name
            return findPresetOrNull(trimmed)?.name ?: trimmed.take(MAX_CATEGORY_LENGTH)
        }

        fun displayLabel(raw: String?, isEnglish: Boolean): String {
            val preset = findPresetOrNull(raw)
            if (preset != null) {
                return if (isEnglish) preset.enLabel else preset.zhLabel
            }
            val trimmed = raw?.trim().orEmpty()
            return trimmed.ifEmpty { if (isEnglish) OTHER.enLabel else OTHER.zhLabel }
        }

        fun isCustom(raw: String?): Boolean {
            val trimmed = raw?.trim().orEmpty()
            return trimmed.isNotEmpty() && findPresetOrNull(trimmed) == null
        }

        fun isSameCategory(a: String?, b: String?): Boolean =
            normalizeForStorage(a).equals(normalizeForStorage(b), ignoreCase = true)
    }
}

/**
 * 單筆日常支出紀錄（不可變領域模型）。
 *
 * [recurringTemplateId] 與 [generatedCycle]（格式 `YYYY-MM`）用於標示由固定開銷範本自動帶入的項目，
 * 確保同一月份絕不重複具現化，且使用者可自由修改該月單筆金額而不破壞範本或歷史月份。
 */
@Immutable
data class DailyExpense(
    val id: String,
    val title: String,
    val amount: Long,
    val category: String,
    val paymentMethod: DailyPaymentMethod = DailyPaymentMethod.CASH,
    val bankName: String = "",
    val expenseDate: String,
    val notes: String = "",
    val recurringTemplateId: String? = null,
    val generatedCycle: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isFromRecurringTemplate: Boolean
        get() = !recurringTemplateId.isNullOrBlank()

    val isCreditCardWithBank: Boolean
        get() = paymentMethod == DailyPaymentMethod.CREDIT_CARD && bankName.isNotBlank()
}

/**
 * 每月固定日常開銷範本（例如：房租、串流訂閱、電信費、健身房會費）。
 * 布林欄位刻意命名為 `active`（而非 `isActive`），以與 Firestore DTO 欄位名稱完全一致。
 */
@Immutable
data class RecurringExpenseTemplate(
    val id: String,
    val title: String,
    val amount: Long,
    val category: String,
    val paymentMethod: DailyPaymentMethod = DailyPaymentMethod.BANK_TRANSFER,
    val bankName: String = "",
    val dayOfMonth: Int = 1,
    val startDate: String,
    val active: Boolean = true,
    val notes: String = "",
    val lastGeneratedCycle: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 月度日常預算使用狀態（驅動正向提示文案與語意色階）。
 */
enum class DailyBudgetStatus {
    UNSET,
    HEALTHY,
    WARNING,
    EXCEEDED
}

/**
 * 單一日期的支出分組（清單以「日期標題 + 當日小計」清晰呈現）。
 */
@Immutable
data class DailyExpenseDayGroup(
    val dateIso: String,
    val dayTotal: Long,
    val expenses: List<DailyExpense>
)

/**
 * 單一分類的月度統計（供分類佔比甜甜圈圖與 AI 上下文使用）。
 */
@Immutable
data class DailyExpenseCategoryBreakdown(
    val category: String,
    val totalAmount: Long,
    val count: Int,
    val ratio: Float
)

/**
 * 近 6 個月日常花費趨勢資料點（供長條趨勢圖與月預算基準線使用）。
 */
@Immutable
data class DailyExpenseMonthlyTrendPoint(
    val yearMonthKey: String,
    val axisLabel: String,
    val totalAmount: Long,
    val expenseCount: Int,
    val isSelectedMonth: Boolean
)

/**
 * 選定月份的完整日常記帳聚合摘要（由 [io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine] 產出）。
 */
@Immutable
data class DailyExpensePortfolioSummary(
    val selectedMonthKey: String = "",
    val monthTotal: Long = 0L,
    val monthExpenseCount: Int = 0,
    val monthlyBudget: Long? = null,
    val budgetUsageRatio: Float = 0f,
    val budgetStatus: DailyBudgetStatus = DailyBudgetStatus.UNSET,
    val remainingBudget: Long = 0L,
    val overBudgetAmount: Long = 0L,
    val suggestedDailyAllowance: Long? = null,
    val remainingDaysInMonth: Int = 0,
    val paymentMethodTotals: Map<DailyPaymentMethod, Long> = emptyMap(),
    val creditCardBankTotals: Map<String, Long> = emptyMap(),
    val creditCardBankCounts: Map<String, Int> = emptyMap(),
    val nonCreditCardTotal: Long = 0L,
    val dayGroups: List<DailyExpenseDayGroup> = emptyList(),
    val categoryBreakdown: List<DailyExpenseCategoryBreakdown> = emptyList(),
    val monthlyTrend: List<DailyExpenseMonthlyTrendPoint> = emptyList(),
    val activeRecurringCount: Int = 0,
    val recurringMonthlyEstimate: Long = 0L
) {
    val hasBudget: Boolean get() = monthlyBudget != null && monthlyBudget > 0L
    val hasExpensesInMonth: Boolean get() = monthExpenseCount > 0
}

/**
 * 自訂日常支出分類名稱驗證結果（Sealed State Pattern）。
 */
sealed interface DailyExpenseCategoryValidationResult {
    data class Valid(val normalizedName: String) : DailyExpenseCategoryValidationResult
    data object Empty : DailyExpenseCategoryValidationResult
    data object TooLong : DailyExpenseCategoryValidationResult
    data object DuplicateBuiltin : DailyExpenseCategoryValidationResult
    data object DuplicateCustom : DailyExpenseCategoryValidationResult
    data object LimitReached : DailyExpenseCategoryValidationResult
}
