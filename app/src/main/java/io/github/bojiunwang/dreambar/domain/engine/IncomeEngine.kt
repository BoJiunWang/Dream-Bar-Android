package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.IncomeCategoryBreakdown
import io.github.bojiunwang.dreambar.domain.model.IncomeCategoryValidationResult
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/**
 * 檔案層級：Domain / 多元收入計算與類別管理引擎
 * 套用模式：Pure Domain Service / Strategy Pattern
 * 原生 API：java.time（LocalDate / YearMonth）
 *
 * 為什麼這樣設計（Why）：
 * 將固定月收加總、當月／當年單筆獎金歸戶、月負擔比計算基準切換（是否併入當月獎金）、
 * 自訂類別合法性檢核、重新命名連帶更新與刪除回退邏輯集中於無副作用的純函式引擎：
 * 1. Dashboard、工具箱、圓夢小精靈 AI 與 What-If 沙盒共享同一套口徑，絕不出現數字不一致；
 * 2. 不依賴 Android Context，方便以純 JVM 單元測試完整覆蓋邊界條件。
 */
object IncomeEngine {

    const val MAX_AMOUNT: Long = 100_000_000L
    const val MAX_CUSTOM_CATEGORIES: Int = 30
    const val LEGACY_MIGRATED_SALARY_ID: String = "legacy_monthly_salary"

    private val ISO_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    /**
     * 彙整使用者的固定月收與單筆不定期獎金，產出總覽與 AI 可直接取用的 [IncomePortfolioSummary]。
     *
     * 計算口徑：
     * - `fixedMonthlyTotal`：僅加總 `kind == FIXED_MONTHLY && active == true` 的金額；
     * - `currentMonthBonusTotal`：加總 `kind == ONE_TIME_BONUS` 且 `receivedDate` 落於 `referenceDate` 同年月（`YYYY-MM`）的金額；
     * - `currentYearBonusTotal`：加總 `kind == ONE_TIME_BONUS` 且 `receivedDate` 落於 `referenceDate` 同年份（`YYYY`）的金額；
     * - `effectiveMonthlyIncome`：若 `includeBonusInBurdenRatio == true` 則為 `fixedMonthlyTotal + currentMonthBonusTotal`，否則為 `fixedMonthlyTotal`。
     */
    fun summarize(
        records: List<IncomeRecord>,
        includeBonusInBurdenRatio: Boolean,
        referenceDate: LocalDate = LocalDate.now()
    ): IncomePortfolioSummary {
        val currentYm = YearMonth.from(referenceDate)
        val currentYear = referenceDate.year

        var fixedTotal = 0L
        var activeFixedCount = 0
        var pausedFixedCount = 0
        var monthBonusTotal = 0L
        var monthBonusCount = 0
        var yearBonusTotal = 0L

        // 依正規化分類鍵彙總本月固定收入與當月獎金（若為其他月份獎金則不計入月結構，以免誤判月現金流）
        data class MutableBucket(
            val category: String,
            var fixedAmount: Long = 0L,
            var bonusAmount: Long = 0L,
            var recordCount: Int = 0
        )

        val buckets = linkedMapOf<String, MutableBucket>()

        for (record in records) {
            val safeAmount = record.amount.coerceIn(0L, MAX_AMOUNT)
            val normalizedCat = IncomeCategory.normalizeForStorage(record.category)
            val bucketKey = normalizedCat.lowercase()

            when (record.kind) {
                IncomeKind.FIXED_MONTHLY -> {
                    if (record.active) {
                        fixedTotal += safeAmount
                        activeFixedCount++
                        val bucket = buckets.getOrPut(bucketKey) { MutableBucket(normalizedCat) }
                        bucket.fixedAmount += safeAmount
                        bucket.recordCount++
                    } else {
                        pausedFixedCount++
                    }
                }

                IncomeKind.ONE_TIME_BONUS -> {
                    val parsedDate = parseLocalDateOrNull(record.receivedDate)
                    if (parsedDate != null) {
                        if (parsedDate.year == currentYear) {
                            yearBonusTotal += safeAmount
                        }
                        if (YearMonth.from(parsedDate) == currentYm) {
                            monthBonusTotal += safeAmount
                            monthBonusCount++
                            val bucket = buckets.getOrPut(bucketKey) { MutableBucket(normalizedCat) }
                            bucket.bonusAmount += safeAmount
                            bucket.recordCount++
                        }
                    }
                }
            }
        }

        val effectiveMonthly = if (includeBonusInBurdenRatio) {
            fixedTotal + monthBonusTotal
        } else {
            fixedTotal
        }

        val breakdown = buckets.values
            .map { bucket ->
                val effectiveBucketTotal = if (includeBonusInBurdenRatio) {
                    bucket.fixedAmount + bucket.bonusAmount
                } else {
                    bucket.fixedAmount + bucket.bonusAmount
                }
                IncomeCategoryBreakdown(
                    category = bucket.category,
                    totalAmount = effectiveBucketTotal,
                    fixedAmount = bucket.fixedAmount,
                    bonusAmount = bucket.bonusAmount,
                    recordCount = bucket.recordCount
                )
            }
            .sortedByDescending { it.totalAmount }

        return IncomePortfolioSummary(
            records = records,
            fixedMonthlyTotal = fixedTotal,
            activeFixedCount = activeFixedCount,
            pausedFixedCount = pausedFixedCount,
            currentMonthBonusTotal = monthBonusTotal,
            currentMonthBonusCount = monthBonusCount,
            currentYearBonusTotal = yearBonusTotal,
            includeBonusInBurdenRatio = includeBonusInBurdenRatio,
            effectiveMonthlyIncome = effectiveMonthly,
            categoryBreakdown = breakdown
        )
    }

    /**
     * 計算月收入負擔比百分比（0..999），若有效月收入 <= 0 回傳 null。
     */
    fun calculateBurdenPercent(monthlyDueTotal: Long, effectiveMonthlyIncome: Long): Int? {
        if (effectiveMonthlyIncome <= 0L) return null
        return ((monthlyDueTotal.coerceAtLeast(0L).toDouble() / effectiveMonthlyIncome.toDouble()) * 100.0)
            .toInt()
            .coerceAtLeast(0)
    }

    /**
     * 驗證使用者新增或重新命名的自訂收入類別名稱。
     *
     * @param rawName 使用者輸入的原始名稱
     * @param existingCustomCategories 現有的自訂類別清單
     * @param excludeExistingName 重新命名時排除原本自己的名稱，避免誤判重複
     */
    fun validateCategoryName(
        rawName: String,
        existingCustomCategories: List<String>,
        excludeExistingName: String? = null
    ): IncomeCategoryValidationResult {
        val cleaned = rawName.trim()
        if (cleaned.isEmpty()) return IncomeCategoryValidationResult.Empty
        if (cleaned.length > IncomeCategory.MAX_CATEGORY_LENGTH) {
            return IncomeCategoryValidationResult.TooLong
        }
        if (IncomeCategory.findPresetOrNull(cleaned) != null) {
            return IncomeCategoryValidationResult.DuplicateBuiltin
        }
        val duplicateCustom = existingCustomCategories.any { existing ->
            val isExcluded = excludeExistingName != null &&
                existing.trim().equals(excludeExistingName.trim(), ignoreCase = true)
            !isExcluded && existing.trim().equals(cleaned, ignoreCase = true)
        }
        if (duplicateCustom) return IncomeCategoryValidationResult.DuplicateCustom
        if (excludeExistingName == null && existingCustomCategories.size >= MAX_CUSTOM_CATEGORIES) {
            return IncomeCategoryValidationResult.LimitReached
        }
        return IncomeCategoryValidationResult.Valid(cleaned)
    }

    /**
     * 重新命名自訂收入類別時，找出所有受影響的 [IncomeRecord] 並回傳更新後的清單，
     * 確保既有紀錄的類別名稱同步遷移而不斷鏈。
     */
    fun recordsAffectedByCategoryRename(
        records: List<IncomeRecord>,
        oldCategory: String,
        newCategory: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<IncomeRecord> {
        val normalizedNew = IncomeCategory.normalizeForStorage(newCategory)
        return records
            .filter { IncomeCategory.isSameCategory(it.category, oldCategory) }
            .map { it.copy(category = normalizedNew, updatedAt = nowMillis) }
    }

    /**
     * 刪除自訂收入類別時，將所有仍引用該類別的 [IncomeRecord] 安全改歸類為 [IncomeCategory.OTHER]，
     * 絕對不遺失任何使用者的歷史收入金額。
     */
    fun recordsAffectedByCategoryDelete(
        records: List<IncomeRecord>,
        deletedCategory: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<IncomeRecord> {
        return records
            .filter { IncomeCategory.isSameCategory(it.category, deletedCategory) }
            .map { it.copy(category = IncomeCategory.OTHER.name, updatedAt = nowMillis) }
    }

    /**
     * 將舊版單一「月收入預算（monthlyIncomeBudget）」無痛轉換成一筆預設「本業薪資」固定月收紀錄。
     */
    fun createLegacyMigratedSalary(
        legacyMonthlyBudget: Long,
        isEnglish: Boolean,
        referenceDate: LocalDate = LocalDate.now(),
        nowMillis: Long = System.currentTimeMillis()
    ): IncomeRecord {
        val safeAmount = legacyMonthlyBudget.coerceIn(1L, MAX_AMOUNT)
        return IncomeRecord(
            id = LEGACY_MIGRATED_SALARY_ID,
            title = if (isEnglish) IncomeCategory.SALARY.enLabel else IncomeCategory.SALARY.zhLabel,
            category = IncomeCategory.SALARY.name,
            kind = IncomeKind.FIXED_MONTHLY,
            amount = safeAmount,
            receivedDate = referenceDate.format(ISO_DATE_FMT),
            active = true,
            notes = "",
            createdAt = nowMillis,
            updatedAt = nowMillis
        )
    }

    /**
     * 合併系統預設自訂類別清單與歷史紀錄中曾出現的自訂類別（大小寫去重）。
     */
    fun mergeCustomCategories(
        savedCustomCategories: List<String>,
        records: List<IncomeRecord>
    ): List<String> {
        val seen = linkedSetOf<String>()
        val result = mutableListOf<String>()
        fun addIfCustom(raw: String) {
            val cleaned = raw.trim().take(IncomeCategory.MAX_CATEGORY_LENGTH)
            if (cleaned.isNotEmpty() && IncomeCategory.isCustom(cleaned)) {
                val key = cleaned.lowercase()
                if (seen.add(key)) {
                    result.add(cleaned)
                }
            }
        }
        savedCustomCategories.forEach(::addIfCustom)
        records.forEach { addIfCustom(it.category) }
        return result
    }

    fun parseLocalDateOrNull(raw: String?): LocalDate? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        return runCatching { LocalDate.parse(cleaned, ISO_DATE_FMT) }.getOrNull()
    }

    fun todayIsoString(date: LocalDate = LocalDate.now()): String = date.format(ISO_DATE_FMT)
}
