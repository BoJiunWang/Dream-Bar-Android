package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategoryBreakdown
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategoryValidationResult
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseDayGroup
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseMonthlyTrendPoint
import io.github.bojiunwang.dreambar.domain.model.DailyExpensePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DonutSlice
import io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong

/**
 * 檔案層級：Domain / 一般日常記帳計算與固定開銷具現化引擎（純 Kotlin，零 Android 依賴）
 * 套用模式：Pure Domain Service + Idempotent Generator Pattern
 * 原生 API：java.time.LocalDate、java.time.YearMonth
 *
 * 為什麼這樣設計（Why）：
 * 1. 將月度總花費、預算進度警示（<80% 健康／80%–99% 提醒／>=100% 超支）、剩餘日均建議額度、
 *    分類佔比、近 6 個月趨勢、信用卡銀行帳單歸戶與固定開銷冪等具現化全部收斂至純 Kotlin 引擎，
 *    讓 UI、總覽頁、桌面小工具與 AI 小精靈共用同一真相源。
 * 2. 固定日常開銷採「範本 ID + 年月」冪等去重鍵產生當月實際日常支出，
 *    即使重複觸發或跨裝置同步也絕不重複入帳，且允許使用者修改單月金額不影響歷史紀錄。
 */
object DailyExpenseEngine {

    const val MAX_AMOUNT = 100_000_000L
    const val MAX_CUSTOM_CATEGORIES = 20
    private val DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val YM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)
    private val AXIS_YM_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yy/MM", Locale.US)

    fun todayIsoString(today: LocalDate = LocalDate.now()): String = today.format(DATE_FMT)

    fun parseLocalDate(raw: String?): LocalDate? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.length < 10) return null
        return runCatching { LocalDate.parse(trimmed.take(10), DATE_FMT) }.getOrNull()
    }

    fun parseYearMonth(raw: String?): YearMonth? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.length < 7) return null
        return runCatching { YearMonth.parse(trimmed.take(7), YM_FMT) }.getOrNull()
    }

    fun formatYearMonth(yearMonth: YearMonth): String = yearMonth.format(YM_FMT)

    /**
     * 產生確定性冪等 ID：同一個固定範本在同一個月份永遠對應同一筆 ID，
     * 結合既有清單檢查可雙重保證零重複入帳（即使多裝置同時啟動同步也不重複）。
     */
    fun deterministicRecurringExpenseId(templateId: String, cycle: YearMonth): String {
        val safeTemplateId = templateId.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").take(36)
        return "dexp_rec_${safeTemplateId}_${cycle.format(YM_FMT).replace("-", "")}"
    }

    /**
     * 計算選定月份中實際落下的入帳日（自動處理 2/28、2/29、4/30 等大小月收斂）。
     */
    fun effectiveDayDate(yearMonth: YearMonth, dayOfMonth: Int): LocalDate {
        val clampedDay = dayOfMonth.coerceIn(1, yearMonth.lengthOfMonth())
        return yearMonth.atDay(clampedDay)
    }

    /**
     * 冪等計算指定月份尚待自動帶入的固定開銷清單：
     * - 僅針對 `active == true` 且起算月份 <= [targetMonth] 的範本；
     * - 若目標月份為當月，只有在已達或超過該範本入帳日（或強制立即補帶 `ignoreDayCutoff = true`）時才產生；
     * - 若既有的 `existingExpenses` 已存在相同 `(recurringTemplateId, generatedCycle)` 或相同確定性 ID，
     *   或範本的 `lastGeneratedCycle` 已涵蓋該月份（代表使用者手動刪除了本月自動帶入項），則絕不再重複產生。
     */
    data class AutoMaterializePlan(
        val newExpenses: List<DailyExpense>,
        val updatedTemplates: List<RecurringExpenseTemplate>
    )

    fun planAutoMaterialization(
        templates: List<RecurringExpenseTemplate>,
        existingExpenses: List<DailyExpense>,
        targetMonth: YearMonth = YearMonth.now(),
        referenceDate: LocalDate = LocalDate.now(),
        ignoreDayCutoff: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): AutoMaterializePlan {
        if (templates.isEmpty()) return AutoMaterializePlan(emptyList(), emptyList())
        val cycleKey = formatYearMonth(targetMonth)
        val existingIds = existingExpenses.mapTo(HashSet()) { it.id }
        val existingPairs = existingExpenses
            .mapNotNull { exp ->
                val tid = exp.recurringTemplateId?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val cyc = exp.generatedCycle?.takeIf { it.isNotBlank() }
                    ?: parseLocalDate(exp.expenseDate)?.let { formatYearMonth(YearMonth.from(it)) }
                    ?: return@mapNotNull null
                tid to cyc
            }
            .toHashSet()

        val newExpenses = mutableListOf<DailyExpense>()
        val updatedTemplates = mutableListOf<RecurringExpenseTemplate>()

        templates.filter { it.active }.forEach { template ->
            val startDate = parseLocalDate(template.startDate) ?: referenceDate
            val startYm = YearMonth.from(startDate)
            if (targetMonth.isBefore(startYm)) return@forEach

            // 檢查是否已經針對此月份處理過（含使用者手動刪除後不再強迫重生）
            val lastGenYm = parseYearMonth(template.lastGeneratedCycle)
            if (lastGenYm != null && !targetMonth.isAfter(lastGenYm)) {
                return@forEach
            }

            val scheduledDate = effectiveDayDate(targetMonth, template.dayOfMonth)
            if (!ignoreDayCutoff && scheduledDate.isAfter(referenceDate)) {
                return@forEach
            }

            val deterministicId = deterministicRecurringExpenseId(template.id, targetMonth)
            if (deterministicId in existingIds || (template.id to cycleKey) in existingPairs) {
                if (template.lastGeneratedCycle != cycleKey) {
                    updatedTemplates += template.copy(
                        lastGeneratedCycle = cycleKey,
                        updatedAt = nowMillis
                    )
                }
                return@forEach
            }

            val createdExpense = DailyExpense(
                id = deterministicId,
                title = template.title.trim().take(120),
                amount = template.amount.coerceIn(1L, MAX_AMOUNT),
                category = DailyExpenseCategory.normalizeForStorage(template.category),
                paymentMethod = template.paymentMethod,
                bankName = if (template.paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
                    template.bankName.trim().take(60)
                } else {
                    ""
                },
                expenseDate = scheduledDate.format(DATE_FMT),
                notes = template.notes.trim().take(500),
                recurringTemplateId = template.id,
                generatedCycle = cycleKey,
                createdAt = nowMillis,
                updatedAt = nowMillis
            )
            newExpenses += createdExpense
            updatedTemplates += template.copy(
                lastGeneratedCycle = cycleKey,
                updatedAt = nowMillis
            )
        }

        return AutoMaterializePlan(
            newExpenses = newExpenses,
            updatedTemplates = updatedTemplates
        )
    }

    /**
     * 計算選定月份（以及供清單檢視的篩選條件）之日常記帳完整摘要。
     * 注意：月度 KPI、預算進度條、銀行歸戶與 6 個月趨勢永遠以「該月未篩選之全部支出」計算；
     * 清單分組則依使用者搜尋／分類／付款方式篩選條件即時過濾。
     */
    fun summarize(
        allExpenses: List<DailyExpense>,
        templates: List<RecurringExpenseTemplate>,
        selectedMonth: YearMonth = YearMonth.now(),
        monthlyBudget: Long? = null,
        referenceDate: LocalDate = LocalDate.now(),
        searchQuery: String = "",
        categoryFilter: String? = null,
        paymentMethodFilter: DailyPaymentMethod? = null
    ): DailyExpensePortfolioSummary {
        val monthKey = formatYearMonth(selectedMonth)
        val monthExpenses = allExpenses.filter { exp ->
            val date = parseLocalDate(exp.expenseDate)
            date != null && YearMonth.from(date) == selectedMonth
        }

        val monthTotal = monthExpenses.sumOf { it.amount.coerceAtLeast(0L) }
        val normalizedBudget = monthlyBudget?.takeIf { it > 0L }
        val budgetUsageRatio = if (normalizedBudget != null) {
            (monthTotal.toFloat() / normalizedBudget.toFloat()).coerceAtLeast(0f)
        } else {
            0f
        }
        val budgetStatus = when {
            normalizedBudget == null -> DailyBudgetStatus.UNSET
            monthTotal >= normalizedBudget -> DailyBudgetStatus.EXCEEDED
            budgetUsageRatio >= 0.8f -> DailyBudgetStatus.WARNING
            else -> DailyBudgetStatus.HEALTHY
        }
        val remainingBudget = if (normalizedBudget != null) {
            (normalizedBudget - monthTotal).coerceAtLeast(0L)
        } else {
            0L
        }
        val overBudgetAmount = if (normalizedBudget != null) {
            (monthTotal - normalizedBudget).coerceAtLeast(0L)
        } else {
            0L
        }

        // 若檢視的是當月且尚未超支，計算剩餘天數（含今天）之每日自由零用金建議
        val currentYm = YearMonth.from(referenceDate)
        val remainingDaysInMonth = when {
            selectedMonth == currentYm -> (selectedMonth.lengthOfMonth() - referenceDate.dayOfMonth + 1).coerceAtLeast(1)
            selectedMonth.isAfter(currentYm) -> selectedMonth.lengthOfMonth()
            else -> 0
        }
        val suggestedDailyAllowance = if (
            normalizedBudget != null &&
            remainingBudget > 0L &&
            remainingDaysInMonth > 0
        ) {
            (remainingBudget.toDouble() / remainingDaysInMonth.toDouble()).roundToLong()
        } else {
            null
        }

        // 各付款方式小計
        val paymentMethodTotals = DailyPaymentMethod.entries.associateWith { method ->
            monthExpenses.filter { it.paymentMethod == method }.sumOf { it.amount.coerceAtLeast(0L) }
        }
        val nonCreditCardTotal = monthExpenses
            .filter { it.paymentMethod != DailyPaymentMethod.CREDIT_CARD }
            .sumOf { it.amount.coerceAtLeast(0L) }

        // 僅將「信用卡」且具銀行名稱的支出歸戶至銀行帳單
        val creditCardByBank = monthExpenses
            .filter { it.paymentMethod == DailyPaymentMethod.CREDIT_CARD && it.bankName.isNotBlank() }
            .groupBy { it.bankName.trim() }
        val creditCardBankTotals = creditCardByBank.mapValues { (_, list) ->
            list.sumOf { it.amount.coerceAtLeast(0L) }
        }
        val creditCardBankCounts = creditCardByBank.mapValues { (_, list) -> list.size }

        // 依篩選條件過濾明細清單（搜尋品項／備註／銀行、分類、付款方式）
        val trimmedQuery = searchQuery.trim()
        val filteredExpenses = monthExpenses.filter { exp ->
            val matchQuery = trimmedQuery.isEmpty() ||
                exp.title.contains(trimmedQuery, ignoreCase = true) ||
                exp.notes.contains(trimmedQuery, ignoreCase = true) ||
                exp.bankName.contains(trimmedQuery, ignoreCase = true)
            val matchCat = categoryFilter.isNullOrBlank() ||
                DailyExpenseCategory.isSameCategory(exp.category, categoryFilter)
            val matchMethod = paymentMethodFilter == null || exp.paymentMethod == paymentMethodFilter
            matchQuery && matchCat && matchMethod
        }

        // 按日期由新到舊分組，同一天內以 updatedAt 由新到舊排序
        val dayGroups = filteredExpenses
            .groupBy { it.expenseDate.take(10) }
            .entries
            .sortedByDescending { it.key }
            .map { (dateIso, list) ->
                val sorted = list.sortedByDescending { it.updatedAt }
                DailyExpenseDayGroup(
                    dateIso = dateIso,
                    dayTotal = sorted.sumOf { it.amount.coerceAtLeast(0L) },
                    expenses = sorted
                )
            }

        // 分類佔比（以本月全部支出計算，讓圓餅圖呈現完整月度結構）
        val categoryBreakdown = monthExpenses
            .groupBy { DailyExpenseCategory.normalizeForStorage(it.category) }
            .map { (catKey, list) ->
                val catTotal = list.sumOf { it.amount.coerceAtLeast(0L) }
                DailyExpenseCategoryBreakdown(
                    category = catKey,
                    totalAmount = catTotal,
                    count = list.size,
                    ratio = if (monthTotal > 0L) catTotal.toFloat() / monthTotal.toFloat() else 0f
                )
            }
            .sortedByDescending { it.totalAmount }

        // 近 6 個月趨勢（以 selectedMonth 為最後一個月往回推 5 個月）
        val byMonthMap = allExpenses
            .mapNotNull { exp ->
                val ym = parseLocalDate(exp.expenseDate)?.let { YearMonth.from(it) } ?: return@mapNotNull null
                ym to exp
            }
            .groupBy({ it.first }, { it.second })

        val monthlyTrend = (5 downTo 0).map { offset ->
            val ym = selectedMonth.minusMonths(offset.toLong())
            val list = byMonthMap[ym].orEmpty()
            DailyExpenseMonthlyTrendPoint(
                yearMonthKey = formatYearMonth(ym),
                axisLabel = ym.format(AXIS_YM_FMT),
                totalAmount = list.sumOf { it.amount.coerceAtLeast(0L) },
                expenseCount = list.size,
                isSelectedMonth = ym == selectedMonth
            )
        }

        val activeTemplates = templates.filter { it.active }

        return DailyExpensePortfolioSummary(
            selectedMonthKey = monthKey,
            monthTotal = monthTotal,
            monthExpenseCount = monthExpenses.size,
            monthlyBudget = normalizedBudget,
            budgetUsageRatio = budgetUsageRatio,
            budgetStatus = budgetStatus,
            remainingBudget = remainingBudget,
            overBudgetAmount = overBudgetAmount,
            suggestedDailyAllowance = suggestedDailyAllowance,
            remainingDaysInMonth = remainingDaysInMonth,
            paymentMethodTotals = paymentMethodTotals,
            creditCardBankTotals = creditCardBankTotals,
            creditCardBankCounts = creditCardBankCounts,
            nonCreditCardTotal = nonCreditCardTotal,
            dayGroups = dayGroups,
            categoryBreakdown = categoryBreakdown,
            monthlyTrend = monthlyTrend,
            activeRecurringCount = activeTemplates.size,
            recurringMonthlyEstimate = activeTemplates.sumOf { it.amount.coerceAtLeast(0L) }
        )
    }

    /**
     * 將分類佔比轉換為既有 [DonutSlice] 格式，無縫複用全專案圓餅圖元件。
     */
    fun toDonutSlices(
        breakdown: List<DailyExpenseCategoryBreakdown>,
        isEnglish: Boolean
    ): List<DonutSlice> = breakdown.mapIndexed { index, row ->
        DonutSlice(
            label = DailyExpenseCategory.displayLabel(row.category, isEnglish = isEnglish),
            amount = row.totalAmount,
            percentage = row.ratio.coerceIn(0f, 1f),
            colorIndex = index
        )
    }

    /**
     * 驗證使用者新增或更名的自訂支出分類名稱，確保符合長度、去重與上限規範。
     */
    fun validateCustomCategory(
        rawName: String,
        existingCustomCategories: List<String>,
        ignoreCategoryName: String? = null
    ): DailyExpenseCategoryValidationResult {
        val trimmed = rawName.trim()
        if (trimmed.isEmpty()) return DailyExpenseCategoryValidationResult.Empty
        if (trimmed.length > DailyExpenseCategory.MAX_CATEGORY_LENGTH) {
            return DailyExpenseCategoryValidationResult.TooLong
        }
        if (DailyExpenseCategory.findPresetOrNull(trimmed) != null) {
            return DailyExpenseCategoryValidationResult.DuplicateBuiltin
        }
        val duplicateCustom = existingCustomCategories.any { existing ->
            val isIgnored = ignoreCategoryName != null &&
                existing.trim().equals(ignoreCategoryName.trim(), ignoreCase = true)
            !isIgnored && existing.trim().equals(trimmed, ignoreCase = true)
        }
        if (duplicateCustom) return DailyExpenseCategoryValidationResult.DuplicateCustom
        if (ignoreCategoryName == null && existingCustomCategories.size >= MAX_CUSTOM_CATEGORIES) {
            return DailyExpenseCategoryValidationResult.LimitReached
        }
        return DailyExpenseCategoryValidationResult.Valid(trimmed)
    }

    /**
     * 找出需要連帶更名自訂分類的日常支出清單（不影響其他分類，保留原有時間戳與金額）。
     */
    fun expensesAffectedByCategoryRename(
        expenses: List<DailyExpense>,
        oldCategory: String,
        newCategory: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DailyExpense> {
        val cleanedNew = DailyExpenseCategory.normalizeForStorage(newCategory)
        return expenses
            .filter { DailyExpenseCategory.isSameCategory(it.category, oldCategory) }
            .map { it.copy(category = cleanedNew, updatedAt = nowMillis) }
    }

    /**
     * 刪除自訂分類時，將受影響的日常支出安全歸類回預設「其他日常」，不遺失任何金額。
     */
    fun expensesAffectedByCategoryDelete(
        expenses: List<DailyExpense>,
        deletedCategory: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<DailyExpense> = expenses
        .filter { DailyExpenseCategory.isSameCategory(it.category, deletedCategory) }
        .map { it.copy(category = DailyExpenseCategory.OTHER.name, updatedAt = nowMillis) }

    /**
     * 找出需要連帶更名自訂分類的固定日常開銷範本清單。
     */
    fun templatesAffectedByCategoryRename(
        templates: List<RecurringExpenseTemplate>,
        oldCategory: String,
        newCategory: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<RecurringExpenseTemplate> {
        val cleanedNew = DailyExpenseCategory.normalizeForStorage(newCategory)
        return templates
            .filter { DailyExpenseCategory.isSameCategory(it.category, oldCategory) }
            .map { it.copy(category = cleanedNew, updatedAt = nowMillis) }
    }

    /**
     * 刪除自訂分類時，將受影響的固定日常開銷範本安全歸類回預設「其他日常」。
     */
    fun templatesAffectedByCategoryDelete(
        templates: List<RecurringExpenseTemplate>,
        deletedCategory: String,
        nowMillis: Long = System.currentTimeMillis()
    ): List<RecurringExpenseTemplate> = templates
        .filter { DailyExpenseCategory.isSameCategory(it.category, deletedCategory) }
        .map { it.copy(category = DailyExpenseCategory.OTHER.name, updatedAt = nowMillis) }
}
