package io.github.bojiunwang.dreambar.widget

import android.content.Context
import io.github.bojiunwang.dreambar.core.FirebaseStartupGuard
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.data.local.toDomain
import io.github.bojiunwang.dreambar.data.remote.FirestoreLedgerDataSource
import io.github.bojiunwang.dreambar.data.repository.HybridLedgerRepository
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyQuickTemplate
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * 檔案層級：Widget / 日常記帳快手資料快照提供者與背景一鍵入帳協調器
 * 套用模式：Facade Pattern + Pure Domain Projection + Hybrid Repository Delegation
 * 原生 API：Jetpack Room、Jetpack DataStore、java.time
 *
 * 為什麼這樣設計（Why）：
 * 1. 所有記帳指標（今日花費、月預算進度、每日可用預算、收支淨結餘、多帳戶總淨資產、
 *    各銀行未繳卡費、超支分類警示、常用快捷模板與近期明細）100% 複用既有的純 Kotlin
 *    `DailyExpenseEngine` 與 `AccountBalanceEngine`，確保 App 內與桌面小工具數字零偏差。
 * 2. 桌面「常用快捷模板一鍵入帳」與「復原」直接透過 `HybridLedgerRepository` 寫入本地 Room
 *    並在已登入時背景同步 Firestore，讓使用者免開 App 即可 1 秒記帳且跨裝置即時一致。
 */
object BookkeepingWidgetDataProvider {

    private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val SHORT_DATE_FMT = DateTimeFormatter.ofPattern("MM/dd", Locale.US)

    /**
     * 從本地 Room 資料庫與 DataStore 偏好載入「日常記帳快手」即時快照。
     */
    suspend fun loadSnapshot(
        context: Context,
        referenceDate: LocalDate = LocalDate.now()
    ): BookkeepingWidgetSnapshot = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val ownerScope = resolveCurrentOwnerScope(appContext)
        val dao = LedgerDatabase.getInstance(appContext).ledgerDao()
        val appPrefs = PreferencesRepository(appContext).preferencesFlow.first()
        val isEnglish = appPrefs.language == AppLanguage.EN

        val expenses = dao.getDailyExpensesOnce(ownerScope).map { it.toDomain() }
        val recurring = dao.getRecurringExpensesOnce(ownerScope).map { it.toDomain() }
        val incomes = dao.getIncomeRecordsOnce(ownerScope).map { it.toDomain() }
        val transfers = dao.getAccountTransfersOnce(ownerScope).map { it.toDomain() }
        val rawAccounts = dao.getBookkeepingAccountsOnce(ownerScope).map { it.toDomain() }
        val effectiveAccounts = rawAccounts.ifEmpty {
            AccountBalanceEngine.defaultStarterAccounts(isEnglish = isEnglish)
        }

        buildSnapshot(
            allExpenses = expenses,
            recurringTemplates = recurring,
            allIncomes = incomes,
            allTransfers = transfers,
            accounts = effectiveAccounts,
            monthlyBudget = appPrefs.monthlyDailyBudget,
            categoryBudgets = appPrefs.categoryBudgets,
            isEnglish = isEnglish,
            referenceDate = referenceDate,
            updatedTimeText = LocalTime.now().format(TIME_FMT)
        )
    }

    /**
     * 純 Kotlin 快照投影函式（零 Android 依賴，可直接由 JVM 單元測試與即時預覽共用）。
     */
    fun buildSnapshot(
        allExpenses: List<DailyExpense>,
        recurringTemplates: List<RecurringExpenseTemplate> = emptyList(),
        allIncomes: List<IncomeRecord> = emptyList(),
        allTransfers: List<AccountTransfer> = emptyList(),
        accounts: List<BookkeepingAccount> = emptyList(),
        monthlyBudget: Long? = null,
        categoryBudgets: Map<String, Long> = emptyMap(),
        isEnglish: Boolean = false,
        referenceDate: LocalDate = LocalDate.now(),
        updatedTimeText: String = ""
    ): BookkeepingWidgetSnapshot {
        val currentMonth = YearMonth.from(referenceDate)
        val todayIso = DailyExpenseEngine.todayIsoString(referenceDate)
        val effectiveAccounts = accounts.ifEmpty {
            AccountBalanceEngine.defaultStarterAccounts(isEnglish = isEnglish)
        }

        val summary = DailyExpenseEngine.summarize(
            allExpenses = allExpenses,
            templates = recurringTemplates,
            selectedMonth = currentMonth,
            monthlyBudget = monthlyBudget,
            referenceDate = referenceDate,
            allIncomes = allIncomes,
            allTransfers = allTransfers,
            accounts = effectiveAccounts,
            categoryBudgets = categoryBudgets
        )

        val todayExpenses = allExpenses.filter { it.expenseDate.take(10) == todayIso }
        val todayTotal = todayExpenses.sumOf { it.amount.coerceAtLeast(0L) }

        val unpaidCreditCards = summary.accountSummaries
            .filter { it.account.active && it.account.type == BookkeepingAccountType.CREDIT_CARD && it.currentBalance > 0L }
            .sortedByDescending { it.currentBalance }
            .take(3)
            .map { card ->
                val label = card.account.linkedBankName.takeIf { it.isNotBlank() }
                    ?: card.account.name
                BookkeepingWidgetCreditCardItem(
                    accountId = card.account.id,
                    displayName = label,
                    unpaidBalance = card.currentBalance
                )
            }

        val categoryAlerts = summary.categoryBudgetSummaries
            .filter { it.status == DailyBudgetStatus.EXCEEDED || it.status == DailyBudgetStatus.WARNING }
            .take(3)
            .map { cat ->
                BookkeepingWidgetCategoryAlert(
                    categoryKey = cat.category,
                    displayLabel = DailyExpenseCategory.displayLabel(cat.category, isEnglish = isEnglish),
                    budgetAmount = cat.budgetAmount,
                    spentAmount = cat.spentAmount,
                    usageRatio = cat.usageRatio,
                    status = cat.status,
                    overAmount = cat.overAmount
                )
            }

        val accountById = effectiveAccounts.associateBy { it.id }
        val recentExpenses = allExpenses
            .sortedWith(
                compareByDescending<DailyExpense> { it.expenseDate.take(10) }
                    .thenByDescending { it.updatedAt }
            )
            .take(4)
            .map { exp ->
                val resolvedAccountId = AccountBalanceEngine.resolveAccountIdForExpense(exp, effectiveAccounts)
                val accountName = accountById[resolvedAccountId]?.name
                    ?: exp.bankName.takeIf { it.isNotBlank() }
                    ?: paymentMethodShortLabel(exp.paymentMethod, isEnglish)
                val parsedDate = DailyExpenseEngine.parseLocalDate(exp.expenseDate)
                val shortDate = parsedDate?.format(SHORT_DATE_FMT) ?: exp.expenseDate.takeLast(5)
                val catLabel = DailyExpenseCategory.displayLabel(exp.category, isEnglish = isEnglish)
                BookkeepingWidgetRecentItem(
                    id = exp.id,
                    title = exp.title.ifBlank { catLabel },
                    categoryLabel = if (exp.subcategory.isNotBlank()) exp.subcategory else catLabel,
                    accountOrMethodLabel = accountName,
                    dateShort = shortDate,
                    amount = exp.amount.coerceAtLeast(0L)
                )
            }

        val hasCustomAccountBalance = accounts.any { it.initialBalance != 0L }
        val hasAnyRecord = allExpenses.isNotEmpty() ||
            allIncomes.isNotEmpty() ||
            allTransfers.isNotEmpty() ||
            recurringTemplates.isNotEmpty() ||
            hasCustomAccountBalance

        return BookkeepingWidgetSnapshot(
            todayTotal = todayTotal,
            todayCount = todayExpenses.size,
            monthTotal = summary.monthTotal,
            monthExpenseCount = summary.monthExpenseCount,
            monthIncomeTotal = summary.monthIncomeTotal,
            monthNetBalance = summary.monthNetBalance,
            monthlyBudget = summary.monthlyBudget,
            budgetUsageRatio = summary.budgetUsageRatio,
            budgetStatus = summary.budgetStatus,
            remainingBudget = summary.remainingBudget,
            overBudgetAmount = summary.overBudgetAmount,
            suggestedDailyAllowance = summary.suggestedDailyAllowance,
            totalNetAssets = summary.totalNetAssets,
            totalAssetBalance = summary.totalAssetBalance,
            totalCreditCardDebt = summary.totalCreditCardDebt,
            unpaidCreditCards = unpaidCreditCards,
            categoryAlerts = categoryAlerts,
            quickTemplates = summary.quickTemplates.take(3),
            recentExpenses = recentExpenses,
            hasAnyRecord = hasAnyRecord,
            updatedTimeText = updatedTimeText
        )
    }

    /**
     * 桌面一鍵點擊常用消費快捷模板時直接於背景入帳（寫入本地 Room 並在登入時同步雲端 Firestore）。
     */
    suspend fun logQuickTemplateExpense(
        context: Context,
        template: DailyQuickTemplate,
        referenceDate: LocalDate = LocalDate.now(),
        nowMillis: Long = System.currentTimeMillis()
    ): DailyExpense = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val uid = resolveCurrentFirebaseUid(appContext)
        val dao = LedgerDatabase.getInstance(appContext).ledgerDao()
        val remote = if (uid != null) FirestoreLedgerDataSource.createOrNull(appContext) else null
        val repo = HybridLedgerRepository(dao = dao, remote = remote)

        val newExpense = DailyExpense(
            id = "dexp_wqt_${UUID.randomUUID().toString().replace("-", "").take(16)}",
            title = template.title.trim().take(120),
            amount = template.amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
            category = DailyExpenseCategory.normalizeForStorage(template.category),
            paymentMethod = template.paymentMethod,
            bankName = if (template.paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
                template.bankName.trim().take(60)
            } else {
                ""
            },
            expenseDate = DailyExpenseEngine.todayIsoString(referenceDate),
            accountId = template.accountId.trim(),
            subcategory = template.subcategory.trim(),
            tags = template.tags,
            createdAt = nowMillis,
            updatedAt = nowMillis
        )

        repo.upsertDailyExpense(uid = uid, expense = newExpense, isNew = true)
        newExpense
    }

    /**
     * 桌面點擊「復原」時直接撤銷剛剛一鍵入帳的支出紀錄（同步移除本地 Room 與雲端 Firestore）。
     */
    suspend fun undoLoggedExpense(
        context: Context,
        expenseId: String
    ) = withContext(Dispatchers.IO) {
        if (expenseId.isBlank()) return@withContext
        val appContext = context.applicationContext
        val uid = resolveCurrentFirebaseUid(appContext)
        val dao = LedgerDatabase.getInstance(appContext).ledgerDao()
        val remote = if (uid != null) FirestoreLedgerDataSource.createOrNull(appContext) else null
        val repo = HybridLedgerRepository(dao = dao, remote = remote)
        repo.deleteDailyExpense(uid = uid, expenseId = expenseId)
    }

    private fun resolveCurrentFirebaseUid(appContext: Context): String? {
        FirebaseStartupGuard.ensureFirebaseInitialized(appContext)
        return FirebaseStartupGuard.safeFirebaseAuth()?.currentUser?.uid?.takeIf { it.isNotBlank() }
    }

    private fun resolveCurrentOwnerScope(appContext: Context): String =
        resolveCurrentFirebaseUid(appContext) ?: LedgerDatabase.GUEST_SCOPE

    private fun paymentMethodShortLabel(method: DailyPaymentMethod, isEnglish: Boolean): String =
        when (method) {
            DailyPaymentMethod.CASH -> if (isEnglish) "Cash" else "現金"
            DailyPaymentMethod.CREDIT_CARD -> if (isEnglish) "Card" else "信用卡"
            DailyPaymentMethod.MOBILE_PAY -> if (isEnglish) "Pay" else "行動支付"
            DailyPaymentMethod.BANK_TRANSFER -> if (isEnglish) "Bank" else "轉帳"
        }
}
