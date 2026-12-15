package io.github.bojiunwang.dreambar.domain.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import io.github.bojiunwang.dreambar.R

/**
 * 檔案層級：Domain / 多元收入領域模型層
 * 套用模式：Value Object Pattern + Immutable Domain Model
 *
 * 為什麼這樣設計（Why）：
 * 原本 App 僅有單一 `monthlyIncomeBudget` 數值，無法區分本業月薪、打工兼職與不定期獎金，
 * 也無法支援使用者自訂收入類別。獨立出純 Kotlin 不可變領域模型（`@Immutable`）：
 * 1. 不耦合 Room Entity 或 Firestore DTO，確保 Domain 計算引擎可在 JVM 上快速單元測試；
 * 2. 以 `IncomeCategory` 正規化內建鍵值與自訂字串，避免中英文語系切換後分類對不上；
 * 3. 明確區分「每月固定收入」與「單筆不定期獎金」，讓負擔比計算規則清楚透明。
 */

/**
 * 收入記錄型態：
 * - [FIXED_MONTHLY]：每月固定收入（例如本業薪資、固定打工兼職、穩定副業），預設納入月負擔比基準；
 * - [ONE_TIME_BONUS]：單筆不定期收入（例如績效獎金、年終獎金、接案進帳），預設不影響固定月負擔比，
 *   但使用者可隨時透過開關自由選擇是否將「當月獎金」併入本月負擔比計算。
 */
enum class IncomeKind {
    FIXED_MONTHLY,
    ONE_TIME_BONUS
}

/**
 * 內建常用收入類別（6 種預設類別），並相容使用者自由新增的自訂類別名稱（1..40 字元）。
 *
 * 設計重點：
 * 資料庫與雲端一律將內建類別存為標準 Enum 名稱（如 `"SALARY"`、`"PART_TIME"`），
 * 顯示時依目前語系動態翻譯；使用者自訂類別（如 `"外送兼職"`、`"接案設計"`）則原樣保留。
 */
enum class IncomeCategory(
    @StringRes val labelRes: Int,
    val zhLabel: String,
    val enLabel: String,
    val defaultKind: IncomeKind,
    val legacyAliases: List<String> = emptyList()
) {
    SALARY(
        labelRes = R.string.income_cat_salary,
        zhLabel = "本業薪資",
        enLabel = "Base Salary",
        defaultKind = IncomeKind.FIXED_MONTHLY,
        legacyAliases = listOf("月薪", "薪資", "Salary", "Monthly Salary")
    ),
    PART_TIME(
        labelRes = R.string.income_cat_part_time,
        zhLabel = "打工兼職",
        enLabel = "Part-Time / Gig",
        defaultKind = IncomeKind.FIXED_MONTHLY,
        legacyAliases = listOf("打工", "兼職", "打工薪資", "Part-time", "Side Gig", "Freelance")
    ),
    BONUS(
        labelRes = R.string.income_cat_bonus,
        zhLabel = "績效獎金",
        enLabel = "Performance Bonus",
        defaultKind = IncomeKind.ONE_TIME_BONUS,
        legacyAliases = listOf("獎金", "三節獎金", "Bonus")
    ),
    YEAR_END_BONUS(
        labelRes = R.string.income_cat_year_end_bonus,
        zhLabel = "年終獎金",
        enLabel = "Year-End Bonus",
        defaultKind = IncomeKind.ONE_TIME_BONUS,
        legacyAliases = listOf("年終", "Year End Bonus")
    ),
    INVESTMENT(
        labelRes = R.string.income_cat_investment,
        zhLabel = "投資配息",
        enLabel = "Dividends & Yield",
        defaultKind = IncomeKind.ONE_TIME_BONUS,
        legacyAliases = listOf("配息", "股息", "利息", "Investment", "Dividends")
    ),
    OTHER(
        labelRes = R.string.income_cat_other,
        zhLabel = "其他收入",
        enLabel = "Other Income",
        defaultKind = IncomeKind.ONE_TIME_BONUS,
        legacyAliases = listOf("其他", "Other")
    );

    companion object {
        const val MAX_CATEGORY_LENGTH = 40
        private val WHITESPACE_REGEX = Regex("\\s+")

        /** 移除空白並轉小寫，避免使用者因空白或大小寫差異重複建立既有內建類別。 */
        private fun compactKey(value: String): String =
            value.trim().replace(WHITESPACE_REGEX, "").lowercase()

        /**
         * 嘗試比對內建 6 種收入類別（Enum 代碼、繁中／英文標籤或相容別名）；
         * 回傳 null 表示屬於使用者自訂收入類別。
         */
        fun findPresetOrNull(raw: String?): IncomeCategory? {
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

        /**
         * 正規化寫入資料庫與 Firestore 的類別鍵值：
         * - 內建類別轉成標準 Enum 名稱（確保中英文切換自動翻譯）
         * - 自訂類別去除前後空白並限制最多 40 字元（對齊 firestore.rules）
         */
        fun normalizeForStorage(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return OTHER.name
            return findPresetOrNull(trimmed)?.name ?: trimmed.take(MAX_CATEGORY_LENGTH)
        }

        /**
         * 取得呈現給使用者的分類名稱：內建類別自動跟隨語系，自訂類別原樣顯示。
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
         * 判斷是否為使用者自訂收入類別（非內建 6 種預設類別）。
         */
        fun isCustom(raw: String?): Boolean {
            val trimmed = raw?.trim().orEmpty()
            return trimmed.isNotEmpty() && findPresetOrNull(trimmed) == null
        }

        /**
         * 判斷兩個類別字串是否指向同一收入類別（忽略大小寫與中英別名差異）。
         */
        fun isSameCategory(a: String?, b: String?): Boolean =
            normalizeForStorage(a).equals(normalizeForStorage(b), ignoreCase = true)
    }
}

/**
 * 單筆收入來源或獎金紀錄（不可變領域模型）。
 *
 * 注意：布林欄位刻意命名為 `active`（而非 `isActive`），
 * 以與 Firestore DTO 欄位命名完全對齊，避免 `CustomClassMapper` 反序列化命名不一致。
 */
@Immutable
data class IncomeRecord(
    val id: String,
    val title: String,
    val category: String,
    val kind: IncomeKind,
    val amount: Long,
    val receivedDate: String,
    val active: Boolean = true,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val isFixedMonthly: Boolean get() = kind == IncomeKind.FIXED_MONTHLY
    val isOneTimeBonus: Boolean get() = kind == IncomeKind.ONE_TIME_BONUS
}

/**
 * 單一收入類別的統計明細（依總金額由高至低排列，供卡片與 AI 摘要使用）。
 */
@Immutable
data class IncomeCategoryBreakdown(
    val category: String,
    val totalAmount: Long,
    val fixedAmount: Long,
    val bonusAmount: Long,
    val recordCount: Int
)

/**
 * 完整收入組合計算結果（由 [io.github.bojiunwang.dreambar.domain.engine.IncomeEngine] 產出）。
 */
@Immutable
data class IncomePortfolioSummary(
    val records: List<IncomeRecord> = emptyList(),
    val fixedMonthlyTotal: Long = 0L,
    val activeFixedCount: Int = 0,
    val pausedFixedCount: Int = 0,
    val currentMonthBonusTotal: Long = 0L,
    val currentMonthBonusCount: Int = 0,
    val currentYearBonusTotal: Long = 0L,
    val includeBonusInBurdenRatio: Boolean = false,
    val effectiveMonthlyIncome: Long = 0L,
    val categoryBreakdown: List<IncomeCategoryBreakdown> = emptyList()
) {
    val hasAnyIncome: Boolean get() = records.isNotEmpty()
    val hasEffectiveIncome: Boolean get() = effectiveMonthlyIncome > 0L
    val hasCurrentMonthBonus: Boolean get() = currentMonthBonusTotal > 0L
}

/**
 * 自訂收入類別名稱驗證結果（Sealed State Pattern）。
 */
sealed interface IncomeCategoryValidationResult {
    data class Valid(val normalizedName: String) : IncomeCategoryValidationResult
    data object Empty : IncomeCategoryValidationResult
    data object TooLong : IncomeCategoryValidationResult
    data object DuplicateBuiltin : IncomeCategoryValidationResult
    data object DuplicateCustom : IncomeCategoryValidationResult
    data object LimitReached : IncomeCategoryValidationResult
}
