package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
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
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.ProjectedScheduledBill
import io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillMonthlyOverride
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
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
     * 將有號金額安全收斂至 `[-MAX_AMOUNT, MAX_AMOUNT]`；保留正負號供日常支出與負數折抵共用。
     */
    fun sanitizeSignedAmount(raw: Long): Long = raw.coerceIn(-MAX_AMOUNT, MAX_AMOUNT)

    /**
     * 統一有號新台幣格式：負數一律顯示 `-NT$96`（絕不出現 `NT$-96`），正數顯示 `NT$30`。
     */
    fun formatSignedTwd(amount: Long): String {
        val formatted = NumberFormat.getNumberInstance(Locale.US).format(abs(amount))
        return if (amount < 0L) "-NT$$formatted" else "NT$$formatted"
    }

    private val ITEM_REBATE_NOTE_REGEX = Regex(
        """(?:原額|Orig\.)\s*NT\$\s*([\d,]+)\s*·\s*(?:折抵|Rebate)\s*-NT\$\s*([\d,]+)"""
    )
    private const val MAX_NOTES_LENGTH = 500

    /**
     * 產生單筆消費折抵摘要字串（與 PDF 帳單合併格式 100% 互通，零 schema 變更）。
     */
    fun formatItemRebateNote(
        originalAmount: Long,
        rebateAmount: Long,
        isEnglish: Boolean
    ): String {
        val fmt = NumberFormat.getNumberInstance(Locale.US)
        val orig = fmt.format(originalAmount)
        val reb = fmt.format(rebateAmount)
        return if (isEnglish) {
            "Orig. NT$$orig · Rebate -NT$$reb"
        } else {
            "原額 NT$$orig · 折抵 -NT$$reb"
        }
    }

    /**
     * 從備註解析單筆消費折抵 `(原額, 折抵金額)`；僅接受合法正數且折抵小於原額的紀錄。
     */
    fun parseItemRebateNote(notes: String): Pair<Long, Long>? {
        val match = ITEM_REBATE_NOTE_REGEX.find(notes) ?: return null
        val orig = match.groupValues[1].replace(",", "").toLongOrNull() ?: return null
        val reb = match.groupValues[2].replace(",", "").toLongOrNull() ?: return null
        if (orig <= 0L || reb <= 0L || reb >= orig) return null
        return orig to reb
    }

    /**
     * 剝除備註中的單筆折抵段落，保留使用者其餘自訂備註文字。
     */
    fun stripItemRebateNote(notes: String): String {
        if (notes.isBlank()) return ""
        return ITEM_REBATE_NOTE_REGEX.replace(notes, "")
            .split("·")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString(" · ")
    }

    /**
     * 將單筆消費折抵摘要合併進備註（覆寫既有折抵段落）；折抵歸零時僅保留其餘備註。
     */
    fun mergeItemRebateIntoNotes(
        existingNotes: String,
        originalAmount: Long,
        rebateAmount: Long,
        isEnglish: Boolean
    ): String {
        val cleaned = stripItemRebateNote(existingNotes)
        if (rebateAmount <= 0L || originalAmount <= 0L) {
            return cleaned.take(MAX_NOTES_LENGTH)
        }
        val rebateNote = formatItemRebateNote(originalAmount, rebateAmount, isEnglish)
        val merged = if (cleaned.isEmpty()) rebateNote else "$cleaned · $rebateNote"
        return merged.take(MAX_NOTES_LENGTH)
    }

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
                bankName = if (template.paymentMethod.supportsBankAssociation()) {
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
     * 產生固定收入單月覆寫鍵（格式 `"${incomeId}|${yyyy-MM}"`）。
     */
    fun fixedIncomeOverrideKey(incomeId: String, cycle: YearMonth): String =
        "${incomeId.trim()}|${formatYearMonth(cycle)}"

    /**
     * 解析固定收入於指定期別月份的實際入帳日期與是否為個別覆寫。
     */
    fun resolveFixedIncomeDateForMonth(
        income: io.github.bojiunwang.dreambar.domain.model.IncomeRecord,
        cycle: YearMonth,
        overrides: Map<String, String>
    ): Pair<LocalDate, Boolean> {
        val overrideRaw = overrides[fixedIncomeOverrideKey(income.id, cycle)]
        val parsedOverride = parseLocalDate(overrideRaw)
        if (parsedOverride != null) {
            return parsedOverride to true
        }
        val baseDay = parseLocalDate(income.receivedDate)?.dayOfMonth ?: 1
        return effectiveDayDate(cycle, baseDay) to false
    }

    /**
     * 將所有啟用中的固定收入投影至指定檢視月份（支援跨月提早／順延匯款覆寫）。
     */
    fun projectFixedIncomesForMonth(
        allIncomes: List<io.github.bojiunwang.dreambar.domain.model.IncomeRecord>,
        selectedMonth: YearMonth,
        overrides: Map<String, String>
    ): List<io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.IncomeEntry> {
        val candidateCycles = listOf(
            selectedMonth.minusMonths(1),
            selectedMonth,
            selectedMonth.plusMonths(1)
        )
        val seen = HashSet<String>()
        return buildList {
            allIncomes.forEach { inc ->
                if (inc.kind != io.github.bojiunwang.dreambar.domain.model.IncomeKind.FIXED_MONTHLY || !inc.active) {
                    return@forEach
                }
                val startYm = parseLocalDate(inc.receivedDate)?.let { YearMonth.from(it) }
                candidateCycles.forEach { cycle ->
                    if (startYm != null && cycle.isBefore(startYm)) return@forEach
                    val (resolvedDate, isOverridden) = resolveFixedIncomeDateForMonth(inc, cycle, overrides)
                    if (YearMonth.from(resolvedDate) == selectedMonth) {
                        val cycleKey = formatYearMonth(cycle)
                        val dedupeKey = "${inc.id}|$cycleKey"
                        if (seen.add(dedupeKey)) {
                            add(
                                io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.IncomeEntry(
                                    income = inc.copy(receivedDate = resolvedDate.format(DATE_FMT)),
                                    fixedCycleYearMonth = cycleKey,
                                    isDateOverridden = isOverridden
                                )
                            )
                        }
                    }
                }
            }
        }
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
        paymentMethodFilter: DailyPaymentMethod? = null,
        allIncomes: List<io.github.bojiunwang.dreambar.domain.model.IncomeRecord> = emptyList(),
        allTransfers: List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer> = emptyList(),
        accounts: List<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount> = emptyList(),
        categoryBudgets: Map<String, Long> = emptyMap(),
        accountFilter: String? = null,
        tagFilter: String? = null,
        fixedIncomeDateOverrides: Map<String, String> = emptyMap(),
        includeScheduledBills: Boolean = false,
        installments: List<InstallmentItem> = emptyList(),
        mortgages: List<MortgageLoan> = emptyList(),
        charityDonations: List<CharityDonation> = emptyList(),
        bankSettings: List<BankSetting> = emptyList(),
        scheduledBillOverrides: Map<String, ScheduledBillMonthlyOverride> = emptyMap(),
        autoBillDeductionBaselineMonth: YearMonth? = null
    ): DailyExpensePortfolioSummary {
        val monthKey = formatYearMonth(selectedMonth)
        val monthExpenses = allExpenses.filter { exp ->
            val date = parseLocalDate(exp.expenseDate)
            date != null && YearMonth.from(date) == selectedMonth
        }
        val monthTransfers = allTransfers.filter { tr ->
            val date = parseLocalDate(tr.transferDate)
            date != null && YearMonth.from(date) == selectedMonth
        }
        val projectedFixedIncomeEntries = projectFixedIncomesForMonth(
            allIncomes = allIncomes,
            selectedMonth = selectedMonth,
            overrides = fixedIncomeDateOverrides
        )
        val projectedScheduledBills = if (includeScheduledBills) {
            ScheduledBillProjectionEngine.projectBillsForMonth(
                selectedMonth = selectedMonth,
                installments = installments,
                mortgages = mortgages,
                charityDonations = charityDonations,
                bankSettings = bankSettings,
                allExpenses = allExpenses,
                allTransfers = allTransfers,
                accounts = accounts,
                overrides = scheduledBillOverrides,
                referenceDate = referenceDate
            )
        } else {
            emptyList()
        }

        // 本月收入：含當月實際落帳的固定月收入（支援跨月改日期）+ 落在選定月份的單筆收入／獎金
        val monthIncomeTotal = projectedFixedIncomeEntries.sumOf { it.income.amount.coerceAtLeast(0L) } +
            allIncomes.sumOf { inc ->
                if (inc.kind == io.github.bojiunwang.dreambar.domain.model.IncomeKind.ONE_TIME_BONUS) {
                    val date = parseLocalDate(inc.receivedDate)
                    if (date != null && YearMonth.from(date) == selectedMonth) {
                        inc.amount.coerceAtLeast(0L)
                    } else {
                        0L
                    }
                } else {
                    0L
                }
            }

        val monthTransferFeeTotal = monthTransfers.sumOf { it.fee.coerceAtLeast(0L) } +
            monthExpenses.sumOf { it.safeTransferFee }
        // 允許負數消費折抵／現金回饋直接扣減本月日常淨支出；自動帶入帳單僅將房貸／分期／愛心計入本月支出，
        // 銀行信用卡帳單扣款（CREDIT_CARD_BILL）屬活存→信用卡清償負債，絕不重複計入本月支出。
        val monthDailyExpenseTotal = monthExpenses.sumOf { it.amount }
        val monthScheduledBillExpenseTotal = projectedScheduledBills
            .filter { it.countsAsExpense }
            .sumOf { it.amount }
        val monthTotal = monthDailyExpenseTotal + monthScheduledBillExpenseTotal
        val monthNetBalance = monthIncomeTotal - monthTotal - monthTransferFeeTotal
        val normalizedBudget = monthlyBudget?.takeIf { it > 0L }
        // 每月安心額度僅衡量純日常消費（monthDailyExpenseTotal），避免月初即被房貸／分期／愛心固定帳單灌爆預算
        val budgetUsageRatio = if (normalizedBudget != null) {
            (monthDailyExpenseTotal.toFloat() / normalizedBudget.toFloat()).coerceAtLeast(0f)
        } else {
            0f
        }
        val budgetStatus = when {
            normalizedBudget == null -> DailyBudgetStatus.UNSET
            monthDailyExpenseTotal >= normalizedBudget -> DailyBudgetStatus.EXCEEDED
            budgetUsageRatio >= 0.8f -> DailyBudgetStatus.WARNING
            else -> DailyBudgetStatus.HEALTHY
        }
        val remainingBudget = if (normalizedBudget != null) {
            (normalizedBudget - monthDailyExpenseTotal).coerceAtLeast(0L)
        } else {
            0L
        }
        val overBudgetAmount = if (normalizedBudget != null) {
            (monthDailyExpenseTotal - normalizedBudget).coerceAtLeast(0L)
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

        // 各付款方式小計（保留負數回饋扣減）
        val paymentMethodTotals = DailyPaymentMethod.entries.associateWith { method ->
            monthExpenses.filter { it.paymentMethod == method }.sumOf { it.amount }
        }
        val nonCreditCardTotal = monthExpenses
            .filter { it.paymentMethod != DailyPaymentMethod.CREDIT_CARD }
            .sumOf { it.amount }

        // 僅將「信用卡」且具銀行名稱的支出歸戶至銀行帳單（負數折抵同步扣減該銀行帳單）
        val creditCardByBank = monthExpenses
            .filter { it.paymentMethod == DailyPaymentMethod.CREDIT_CARD && it.bankName.isNotBlank() }
            .groupBy { it.bankName.trim() }
        val creditCardBankTotals = creditCardByBank.mapValues { (_, list) ->
            list.sumOf { it.amount }
        }
        val creditCardBankCounts = creditCardByBank.mapValues { (_, list) -> list.size }

        // 依篩選條件過濾明細清單（搜尋品項／子分類／備註／銀行／標籤／發票號、分類、付款方式、帳戶、標籤）
        val trimmedQuery = searchQuery.trim()
        val normalizedTagFilter = io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.normalizeTag(tagFilter)
        val trimmedAccountFilter = accountFilter?.trim().orEmpty()

        val accountNameMap = accounts.associate { it.id to it.name }
        val filteredExpenses = monthExpenses.filter { exp ->
            val matchQuery = trimmedQuery.isEmpty() ||
                exp.title.contains(trimmedQuery, ignoreCase = true) ||
                exp.subcategory.contains(trimmedQuery, ignoreCase = true) ||
                exp.notes.contains(trimmedQuery, ignoreCase = true) ||
                exp.bankName.contains(trimmedQuery, ignoreCase = true) ||
                exp.counterpartyName.contains(trimmedQuery, ignoreCase = true) ||
                exp.counterpartyBank.contains(trimmedQuery, ignoreCase = true) ||
                exp.invoiceNumber.contains(trimmedQuery, ignoreCase = true) ||
                exp.tags.any { it.contains(trimmedQuery, ignoreCase = true) }
            val matchCat = categoryFilter.isNullOrBlank() ||
                DailyExpenseCategory.isSameCategory(exp.category, categoryFilter)
            val matchMethod = paymentMethodFilter == null || exp.paymentMethod == paymentMethodFilter
            val matchAccount = trimmedAccountFilter.isEmpty() ||
                AccountBalanceEngine.resolveAccountIdForExpense(exp, accounts) == trimmedAccountFilter
            val matchTag = normalizedTagFilter.isEmpty() ||
                exp.tags.any { it.equals(normalizedTagFilter, ignoreCase = true) }
            matchQuery && matchCat && matchMethod && matchAccount && matchTag
        }

        // 轉帳與單筆收入（含對外轉入）篩選（若篩選特定支出分類、付款方式或標籤則隱藏避免干擾）
        val filteredTransfers = if (!categoryFilter.isNullOrBlank() || paymentMethodFilter != null) {
            emptyList()
        } else {
            monthTransfers.filter { tr ->
                val fromName = accountNameMap[tr.fromAccountId].orEmpty()
                val toName = accountNameMap[tr.toAccountId].orEmpty()
                val matchQuery = trimmedQuery.isEmpty() ||
                    tr.notes.contains(trimmedQuery, ignoreCase = true) ||
                    fromName.contains(trimmedQuery, ignoreCase = true) ||
                    toName.contains(trimmedQuery, ignoreCase = true) ||
                    tr.tags.any { it.contains(trimmedQuery, ignoreCase = true) }
                val matchAccount = trimmedAccountFilter.isEmpty() ||
                    tr.fromAccountId == trimmedAccountFilter ||
                    tr.toAccountId == trimmedAccountFilter
                val matchTag = normalizedTagFilter.isEmpty() ||
                    tr.tags.any { it.equals(normalizedTagFilter, ignoreCase = true) }
                matchQuery && matchAccount && matchTag
            }
        }

        val filteredIncomeEntries: List<io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.IncomeEntry> =
            if (!categoryFilter.isNullOrBlank() || paymentMethodFilter != null || normalizedTagFilter.isNotEmpty()) {
                emptyList()
            } else {
                val oneTimeEntries = allIncomes
                    .filter { inc ->
                        if (inc.kind != io.github.bojiunwang.dreambar.domain.model.IncomeKind.ONE_TIME_BONUS) {
                            return@filter false
                        }
                        val date = parseLocalDate(inc.receivedDate)
                        date != null && YearMonth.from(date) == selectedMonth
                    }
                    .map { io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.IncomeEntry(it) }

                (oneTimeEntries + projectedFixedIncomeEntries).filter { entry ->
                    val inc = entry.income
                    val accName = accountNameMap[inc.accountId].orEmpty()
                    val matchQuery = trimmedQuery.isEmpty() ||
                        inc.title.contains(trimmedQuery, ignoreCase = true) ||
                        inc.notes.contains(trimmedQuery, ignoreCase = true) ||
                        inc.counterpartyName.contains(trimmedQuery, ignoreCase = true) ||
                        inc.counterpartyBank.contains(trimmedQuery, ignoreCase = true) ||
                        accName.contains(trimmedQuery, ignoreCase = true)
                    val matchAccount = trimmedAccountFilter.isEmpty() || inc.accountId == trimmedAccountFilter
                    matchQuery && matchAccount
                }
            }

        // 按日期由新到舊分組，同一天內以 updatedAt 由新到舊排序（保留舊版 dayGroups 與新版統一 ledgerDayGroups）
        val dayGroups = filteredExpenses
            .groupBy { it.expenseDate.take(10) }
            .entries
            .sortedByDescending { it.key }
            .map { (dateIso, list) ->
                val sorted = list.sortedByDescending { it.updatedAt }
                DailyExpenseDayGroup(
                    dateIso = dateIso,
                    dayTotal = sorted.sumOf { it.amount },
                    expenses = sorted
                )
            }

        val filteredScheduledBillEntries: List<io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.ScheduledBillEntry> =
            if (!categoryFilter.isNullOrBlank() || paymentMethodFilter != null || normalizedTagFilter.isNotEmpty()) {
                emptyList()
            } else {
                projectedScheduledBills
                    .filter { bill ->
                        val payAcctName = accountNameMap[bill.paymentAccountId].orEmpty()
                        val cardAcctName = accountNameMap[bill.targetCreditCardAccountId].orEmpty()
                        val matchQuery = trimmedQuery.isEmpty() ||
                            bill.title.contains(trimmedQuery, ignoreCase = true) ||
                            bill.bankName.contains(trimmedQuery, ignoreCase = true) ||
                            bill.notes.contains(trimmedQuery, ignoreCase = true) ||
                            payAcctName.contains(trimmedQuery, ignoreCase = true) ||
                            cardAcctName.contains(trimmedQuery, ignoreCase = true)
                        val matchAccount = trimmedAccountFilter.isEmpty() ||
                            bill.paymentAccountId == trimmedAccountFilter ||
                            bill.targetCreditCardAccountId == trimmedAccountFilter
                        matchQuery && matchAccount
                    }
                    .map { io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.ScheduledBillEntry(it) }
            }

        val allEntries: List<io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry> =
            filteredExpenses.map { io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.ExpenseEntry(it) } +
                filteredTransfers.map { io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.TransferEntry(it) } +
                filteredIncomeEntries +
                filteredScheduledBillEntries

        val ledgerDayGroups = allEntries
            .groupBy { it.dateIso }
            .entries
            .sortedByDescending { it.key }
            .map { (dateIso, entries) ->
                val sortedEntries = entries.sortedByDescending { it.updatedAt }
                val expSum = sortedEntries
                    .filterIsInstance<io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.ExpenseEntry>()
                    .sumOf { it.expense.amount } +
                    sortedEntries
                        .filterIsInstance<io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.ScheduledBillEntry>()
                        .filter { it.bill.countsAsExpense }
                        .sumOf { it.bill.amount }
                val trSum = sortedEntries
                    .filterIsInstance<io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.TransferEntry>()
                    .sumOf { it.transfer.amount.coerceAtLeast(0L) } +
                    sortedEntries
                        .filterIsInstance<io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.ScheduledBillEntry>()
                        .filter { !it.bill.isSkipped && it.bill.kind == ScheduledBillKind.CREDIT_CARD_BILL }
                        .sumOf { it.bill.amount.coerceAtLeast(0L) }
                val incSum = sortedEntries
                    .filterIsInstance<io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry.IncomeEntry>()
                    .sumOf { it.income.amount.coerceAtLeast(0L) }
                io.github.bojiunwang.dreambar.domain.model.DailyLedgerDayGroup(
                    dateIso = dateIso,
                    expenseTotal = expSum,
                    transferTotal = trSum,
                    entries = sortedEntries,
                    incomeTotal = incSum
                )
            }

        // 分類佔比（以本月全部支出淨額計算；負數分類比例歸 0 避免圓餅圖反轉）
        val spentByCategory = monthExpenses
            .groupBy { DailyExpenseCategory.normalizeForStorage(it.category) }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
        val positiveCategoryTotal = spentByCategory.values.filter { it > 0L }.sum()

        val categoryBreakdown = monthExpenses
            .groupBy { DailyExpenseCategory.normalizeForStorage(it.category) }
            .map { (catKey, list) ->
                val catTotal = list.sumOf { it.amount }
                DailyExpenseCategoryBreakdown(
                    category = catKey,
                    totalAmount = catTotal,
                    count = list.size,
                    ratio = if (catTotal > 0L && positiveCategoryTotal > 0L) {
                        (catTotal.toFloat() / positiveCategoryTotal.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                )
            }
            .sortedByDescending { it.totalAmount }

        // 各分類獨立月預算進度摘要（依使用率由高至低排列，超支優先浮上）
        val categoryBudgetSummaries = categoryBudgets.entries
            .mapNotNull { (rawCat, rawLimit) ->
                if (rawLimit <= 0L) return@mapNotNull null
                val catKey = DailyExpenseCategory.normalizeForStorage(rawCat)
                val spent = spentByCategory[catKey] ?: 0L
                val ratio = (spent.toFloat() / rawLimit.toFloat()).coerceAtLeast(0f)
                val status = when {
                    spent >= rawLimit -> DailyBudgetStatus.EXCEEDED
                    ratio >= 0.8f -> DailyBudgetStatus.WARNING
                    else -> DailyBudgetStatus.HEALTHY
                }
                io.github.bojiunwang.dreambar.domain.model.DailyCategoryBudgetSummary(
                    category = catKey,
                    budgetAmount = rawLimit,
                    spentAmount = spent,
                    usageRatio = ratio,
                    status = status,
                    remainingAmount = (rawLimit - spent).coerceAtLeast(0L),
                    overAmount = (spent - rawLimit).coerceAtLeast(0L)
                )
            }
            .sortedWith(
                compareByDescending<io.github.bojiunwang.dreambar.domain.model.DailyCategoryBudgetSummary> { it.usageRatio }
                    .thenByDescending { it.spentAmount }
            )

        // 專案／事件標籤統計（本月所有帶標籤支出淨額彙總）
        val tagTotals = mutableMapOf<String, Pair<Long, Int>>()
        monthExpenses.forEach { exp ->
            val amt = exp.amount
            exp.tags.distinctBy { it.lowercase() }.forEach { tag ->
                val clean = io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.normalizeTag(tag)
                if (clean.isNotEmpty()) {
                    val prev = tagTotals[clean] ?: (0L to 0)
                    tagTotals[clean] = (prev.first + amt) to (prev.second + 1)
                }
            }
        }
        val tagBreakdown = tagTotals.entries
            .map { (tag, pair) ->
                io.github.bojiunwang.dreambar.domain.model.DailyTagBreakdown(
                    tag = tag,
                    totalAmount = pair.first,
                    count = pair.second,
                    ratio = if (monthDailyExpenseTotal > 0L && pair.first > 0L) {
                        (pair.first.toFloat() / monthDailyExpenseTotal.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                )
            }
            .sortedByDescending { it.totalAmount }

        val allUsedTags = (
            allExpenses.flatMap { it.tags } +
                allTransfers.flatMap { it.tags }
            )
            .map { io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.normalizeTag(it) }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }

        // 月曆 7 欄（日～六）矩陣
        val calendarCells = buildCalendarCells(
            selectedMonth = selectedMonth,
            monthExpenses = monthExpenses,
            allIncomes = allIncomes,
            projectedFixedIncomes = projectedFixedIncomeEntries.map { it.income },
            projectedScheduledBills = projectedScheduledBills,
            monthTransfers = monthTransfers,
            referenceDate = referenceDate
        )

        // 常用消費快捷模板（近期高頻品項 + 啟用中固定開銷範本，最多 8 組）
        val quickTemplates = buildQuickTemplates(
            allExpenses = allExpenses,
            templates = templates
        )

        // 各主分類歷史品項建議（依出現頻率與最近更新排序，排除負數折抵列，每分類最多 8 筆）
        val recentItemSuggestionsByCategory = allExpenses
            .filter { it.title.isNotBlank() && it.amount > 0L }
            .groupBy { DailyExpenseCategory.normalizeForStorage(it.category) }
            .mapValues { (_, list) ->
                list.groupBy { it.title.trim() }
                    .entries
                    .sortedWith(
                        compareByDescending<Map.Entry<String, List<DailyExpense>>> { it.value.size }
                            .thenByDescending { entry -> entry.value.maxOf { it.updatedAt } }
                    )
                    .map { it.key }
                    .take(8)
            }

        // 多帳戶即時餘額彙算（含已到期之自動帳單活存扣款與信用卡待繳沖銷）
        val effectiveBaselineMonth = autoBillDeductionBaselineMonth ?: YearMonth.from(referenceDate)
        val dueScheduledBills = if (includeScheduledBills) {
            ScheduledBillProjectionEngine.collectDueBillsThroughReferenceDate(
                baselineMonth = effectiveBaselineMonth,
                referenceDate = referenceDate,
                installments = installments,
                mortgages = mortgages,
                charityDonations = charityDonations,
                bankSettings = bankSettings,
                allExpenses = allExpenses,
                allTransfers = allTransfers,
                accounts = accounts,
                overrides = scheduledBillOverrides
            )
        } else {
            emptyList()
        }
        val accountsSnapshot = AccountBalanceEngine.calculateSummaries(
            accounts = accounts,
            allExpenses = allExpenses,
            allIncomes = allIncomes,
            allTransfers = allTransfers,
            selectedMonth = selectedMonth,
            dueScheduledBills = dueScheduledBills,
            autoBillBaselineMonth = effectiveBaselineMonth
        )

        // 近 6 個月趨勢（以 selectedMonth 為最後一個月往回推 5 個月；保留負數折抵扣減並同步計入自動帳單支出）
        val byMonthMap = allExpenses
            .mapNotNull { exp ->
                val ym = parseLocalDate(exp.expenseDate)?.let { YearMonth.from(it) } ?: return@mapNotNull null
                ym to exp
            }
            .groupBy({ it.first }, { it.second })

        val monthlyTrend = (5 downTo 0).map { offset ->
            val ym = selectedMonth.minusMonths(offset.toLong())
            val list = byMonthMap[ym].orEmpty()
            val monthBills = when {
                !includeScheduledBills -> emptyList()
                ym == selectedMonth -> projectedScheduledBills
                else -> ScheduledBillProjectionEngine.projectBillsForMonth(
                    selectedMonth = ym,
                    installments = installments,
                    mortgages = mortgages,
                    charityDonations = charityDonations,
                    bankSettings = bankSettings,
                    allExpenses = allExpenses,
                    allTransfers = allTransfers,
                    accounts = accounts,
                    overrides = scheduledBillOverrides,
                    referenceDate = referenceDate
                )
            }.filter { it.countsAsExpense }
            DailyExpenseMonthlyTrendPoint(
                yearMonthKey = formatYearMonth(ym),
                axisLabel = ym.format(AXIS_YM_FMT),
                totalAmount = list.sumOf { it.amount } + monthBills.sumOf { it.amount },
                expenseCount = list.size + monthBills.size,
                isSelectedMonth = ym == selectedMonth
            )
        }

        val activeTemplates = templates.filter { it.active }

        return DailyExpensePortfolioSummary(
            selectedMonthKey = monthKey,
            monthTotal = monthTotal,
            monthExpenseCount = monthExpenses.size + projectedScheduledBills.count { it.countsAsExpense },
            monthIncomeTotal = monthIncomeTotal,
            monthNetBalance = monthNetBalance,
            monthTransferCount = monthTransfers.size + projectedScheduledBills.count { !it.isSkipped && it.kind == ScheduledBillKind.CREDIT_CARD_BILL },
            monthTransferFeeTotal = monthTransferFeeTotal,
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
            ledgerDayGroups = ledgerDayGroups,
            categoryBreakdown = categoryBreakdown,
            categoryBudgetSummaries = categoryBudgetSummaries,
            tagBreakdown = tagBreakdown,
            calendarCells = calendarCells,
            quickTemplates = quickTemplates,
            recentItemSuggestionsByCategory = recentItemSuggestionsByCategory,
            accountSummaries = accountsSnapshot.summaries,
            totalNetAssets = accountsSnapshot.totalNetAssets,
            totalAssetBalance = accountsSnapshot.totalAssetBalance,
            totalCreditCardDebt = accountsSnapshot.totalCreditCardDebt,
            allUsedTags = allUsedTags,
            monthlyTrend = monthlyTrend,
            activeRecurringCount = activeTemplates.size,
            recurringMonthlyEstimate = activeTemplates.sumOf { it.amount.coerceAtLeast(0L) },
            monthDailyExpenseTotal = monthDailyExpenseTotal,
            monthDailyExpenseCount = monthExpenses.size,
            monthScheduledBillExpenseTotal = monthScheduledBillExpenseTotal,
            projectedScheduledBills = projectedScheduledBills
        )
    }

    /**
     * 產生 7 欄（日～六）對齊的月曆矩陣（35 或 42 格），帶入每日支出總額、單筆與固定收入、自動帳單及筆數。
     */
    private fun buildCalendarCells(
        selectedMonth: YearMonth,
        monthExpenses: List<DailyExpense>,
        allIncomes: List<io.github.bojiunwang.dreambar.domain.model.IncomeRecord>,
        projectedFixedIncomes: List<io.github.bojiunwang.dreambar.domain.model.IncomeRecord>,
        projectedScheduledBills: List<ProjectedScheduledBill>,
        monthTransfers: List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer>,
        referenceDate: LocalDate
    ): List<io.github.bojiunwang.dreambar.domain.model.DailyCalendarCell> {
        val expenseByDate = monthExpenses.groupBy { it.expenseDate.take(10) }
        val transferByDate = monthTransfers.groupBy { it.transferDate.take(10) }
        val billByDate = projectedScheduledBills.groupBy { it.dateIso.take(10) }
        val oneTimeIncomes = allIncomes
            .filter { it.kind == io.github.bojiunwang.dreambar.domain.model.IncomeKind.ONE_TIME_BONUS }
            .filter { inc ->
                val parsed = parseLocalDate(inc.receivedDate)
                parsed != null && YearMonth.from(parsed) == selectedMonth
            }
        val incomeByDate = (oneTimeIncomes + projectedFixedIncomes)
            .groupBy { it.receivedDate.take(10) }

        val firstDay = selectedMonth.atDay(1)
        // DayOfWeek.SUNDAY.value == 7 → offset 0; MONDAY == 1 → offset 1 ... SATURDAY == 6 → offset 6
        val leadingDays = firstDay.dayOfWeek.value % 7
        val totalDaysInMonth = selectedMonth.lengthOfMonth()
        val totalCells = if (leadingDays + totalDaysInMonth > 35) 42 else 35
        val gridStart = firstDay.minusDays(leadingDays.toLong())

        return (0 until totalCells).map { idx ->
            val date = gridStart.plusDays(idx.toLong())
            val iso = date.format(DATE_FMT)
            val inMonth = YearMonth.from(date) == selectedMonth
            val dayExps = if (inMonth) expenseByDate[iso].orEmpty() else emptyList()
            val dayIncs = if (inMonth) incomeByDate[iso].orEmpty() else emptyList()
            val dayTrs = if (inMonth) transferByDate[iso].orEmpty() else emptyList()
            val dayBills = if (inMonth) billByDate[iso].orEmpty() else emptyList()
            val dayExpenseBills = dayBills.filter { it.countsAsExpense }
            val dayCardBills = dayBills.filter { !it.isSkipped && it.kind == ScheduledBillKind.CREDIT_CARD_BILL }
            io.github.bojiunwang.dreambar.domain.model.DailyCalendarCell(
                dateIso = iso,
                dayOfMonth = date.dayOfMonth,
                inSelectedMonth = inMonth,
                isToday = date == referenceDate,
                expenseTotal = dayExps.sumOf { it.amount } + dayExpenseBills.sumOf { it.amount },
                incomeTotal = dayIncs.sumOf { it.amount.coerceAtLeast(0L) },
                expenseCount = dayExps.size + dayExpenseBills.size,
                transferCount = dayTrs.size + dayCardBills.size
            )
        }
    }

    /**
     * 自動依歷史使用頻率與近期紀錄萃取常用消費快捷模板，並輔以啟用中的固定開銷範本（最多 8 組）。
     */
    private fun buildQuickTemplates(
        allExpenses: List<DailyExpense>,
        templates: List<RecurringExpenseTemplate>
    ): List<io.github.bojiunwang.dreambar.domain.model.DailyQuickTemplate> {
        val fromHistory = allExpenses
            .filter { it.title.isNotBlank() && it.amount > 0L }
            .groupBy {
                "${it.title.trim().lowercase()}|${DailyExpenseCategory.normalizeForStorage(it.category)}"
            }
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<DailyExpense>>> { it.value.size }
                    .thenByDescending { entry -> entry.value.maxOf { it.updatedAt } }
            )
            .take(6)
            .map { (_, group) ->
                val latest = group.maxBy { it.updatedAt }
                io.github.bojiunwang.dreambar.domain.model.DailyQuickTemplate(
                    id = "qt_hist_${latest.id}",
                    title = latest.title,
                    amount = latest.amount,
                    category = DailyExpenseCategory.normalizeForStorage(latest.category),
                    subcategory = latest.subcategory,
                    accountId = latest.accountId,
                    paymentMethod = latest.paymentMethod,
                    bankName = latest.bankName,
                    tags = latest.tags,
                    useCount = group.size,
                    isFromRecurring = false
                )
            }

        val seenKeys = fromHistory.mapTo(HashSet()) { "${it.title.trim().lowercase()}|${it.category}" }
        val fromRecurring = templates
            .filter { it.active && it.title.isNotBlank() && it.amount > 0L }
            .mapNotNull { tmpl ->
                val cat = DailyExpenseCategory.normalizeForStorage(tmpl.category)
                val key = "${tmpl.title.trim().lowercase()}|$cat"
                if (!seenKeys.add(key)) return@mapNotNull null
                io.github.bojiunwang.dreambar.domain.model.DailyQuickTemplate(
                    id = "qt_rec_${tmpl.id}",
                    title = tmpl.title,
                    amount = tmpl.amount,
                    category = cat,
                    paymentMethod = tmpl.paymentMethod,
                    bankName = tmpl.bankName,
                    useCount = 1,
                    isFromRecurring = true
                )
            }
            .take(3)

        return (fromHistory + fromRecurring).take(8)
    }

    /**
     * 將分類佔比轉換為既有 [DonutSlice] 格式，無縫複用全專案圓餅圖元件；
     * 僅納入淨支出 > 0 的分類切片，避免單一分類因純折抵呈現負值而導致圓弧反轉。
     */
    fun toDonutSlices(
        breakdown: List<DailyExpenseCategoryBreakdown>,
        isEnglish: Boolean
    ): List<DonutSlice> = breakdown
        .filter { it.totalAmount > 0L }
        .mapIndexed { index, row ->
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
