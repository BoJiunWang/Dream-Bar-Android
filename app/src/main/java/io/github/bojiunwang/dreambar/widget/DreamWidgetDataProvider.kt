package io.github.bojiunwang.dreambar.widget

import android.content.Context
import io.github.bojiunwang.dreambar.core.FirebaseStartupGuard
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.data.local.toDomain
import io.github.bojiunwang.dreambar.domain.engine.CharityDonationEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BankSummaryRow
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * 檔案層級：Widget / 夢想儀表板桌面小工具快照建構器
 * 套用模式：Facade Pattern + Pure Domain Projection
 * 原生 API：Jetpack Room（唯讀查詢）、java.time.LocalDate / YearMonth
 *
 * 為什麼這樣設計（Why）：
 * 1. 直接復用 App 內既有的 `FinancialSummaryCalculator`、`MortgageAmortizationEngine` 與 `CharityDonationEngine`，
 *    確保桌面小工具上的本月夢想投入、待解鎖金額、總圓夢進度與預計全數圓夢月份與 App 內夢想儀表板 100% 一致。
 * 2. 依當前登入帳號 UID（未登入則退回訪客 Scope）讀取本地 SQLite，離線也能毫秒級更新且不耗用網路電量。
 */
object DreamWidgetDataProvider {

    private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    /**
     * 從本地 Room 讀取當前帳號（或訪客）的帳本資料，並依該小工具的自訂設定產出摘要快照。
     */
    suspend fun loadSnapshot(
        context: Context,
        config: DreamWidgetDisplayConfig,
        referenceDate: LocalDate = LocalDate.now(),
        referenceTime: LocalTime = LocalTime.now()
    ): DreamWidgetSnapshot {
        val appContext = context.applicationContext
        val ownerScope = resolveActiveOwnerScope(appContext)
        val dao = LedgerDatabase.getInstance(appContext).ledgerDao()
        val prefs = PreferencesRepository(appContext).preferencesFlow.first()

        val installments = dao.getInstallmentsOnce(ownerScope).map { it.toDomain() }
        val bankSettings = dao.getBankSettingsOnce(ownerScope).map { it.toDomain() }
        val mortgages = if (config.includeMortgages) {
            dao.getMortgagesOnce(ownerScope).map { it.toDomain() }
        } else {
            emptyList()
        }
        val charityDonations = if (prefs.includeDonationsInDashboard) {
            dao.getCharityDonationsOnce(ownerScope).map { it.toDomain() }
        } else {
            emptyList()
        }
        val dailyExpenses = dao.getDailyExpensesOnce(ownerScope).map { it.toDomain() }
        val accounts = dao.getBookkeepingAccountsOnce(ownerScope).map { it.toDomain() }
        val otherCharityBankLabel = if (prefs.language == AppLanguage.EN) "Charity" else "愛心公益"

        return buildSnapshot(
            installments = installments,
            bankSettings = bankSettings,
            mortgages = mortgages,
            includeMortgages = config.includeMortgages,
            charityDonations = charityDonations,
            includeDonations = prefs.includeDonationsInDashboard,
            dailyExpenses = dailyExpenses,
            accounts = accounts,
            includeDailyExpenses = prefs.includeDailyExpensesInDashboard,
            monthlyDailyBudget = prefs.monthlyDailyBudget,
            otherCharityBankLabel = otherCharityBankLabel,
            referenceDate = referenceDate,
            updatedTimeText = referenceTime.format(TIME_FMT)
        )
    }

    /**
     * 純函式快照建構入口：方便單元測試與設定畫面即時預覽直接使用。
     */
    fun buildSnapshot(
        installments: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        mortgages: List<MortgageLoan> = emptyList(),
        includeMortgages: Boolean = false,
        charityDonations: List<CharityDonation> = emptyList(),
        includeDonations: Boolean = false,
        dailyExpenses: List<DailyExpense> = emptyList(),
        accounts: List<BookkeepingAccount> = emptyList(),
        includeDailyExpenses: Boolean = false,
        monthlyDailyBudget: Long? = null,
        otherCharityBankLabel: String = "愛心公益",
        referenceDate: LocalDate = LocalDate.now(),
        updatedTimeText: String = LocalTime.now().format(TIME_FMT)
    ): DreamWidgetSnapshot {
        val referenceMonth = YearMonth.from(referenceDate)
        val mortgagePortfolio = if (includeMortgages && mortgages.isNotEmpty()) {
            MortgageAmortizationEngine.calculatePortfolio(
                loans = mortgages,
                referenceDate = referenceDate
            )
        } else {
            null
        }
        val charityPortfolio = if (includeDonations && charityDonations.isNotEmpty()) {
            CharityDonationEngine.calculatePortfolio(
                donations = charityDonations,
                referenceDate = referenceDate,
                bankSettings = bankSettings
            )
        } else {
            null
        }
        val dailyExpensePortfolio = DailyExpenseEngine.summarize(
            allExpenses = dailyExpenses,
            templates = emptyList(),
            selectedMonth = referenceMonth,
            monthlyBudget = monthlyDailyBudget,
            referenceDate = referenceDate
        )

        val summary = FinancialSummaryCalculator.calculateSummary(
            items = installments,
            bankSettings = bankSettings,
            referenceMonth = referenceMonth,
            mortgagePortfolio = mortgagePortfolio,
            includeMortgages = includeMortgages,
            charityPortfolio = charityPortfolio,
            includeDonations = includeDonations,
            dailyExpensePortfolio = dailyExpensePortfolio,
            includeDailyExpenses = includeDailyExpenses,
            allDailyExpenses = dailyExpenses,
            bookkeepingAccounts = accounts,
            referenceDate = referenceDate,
            otherCharityBankLabel = otherCharityBankLabel
        )

        val hasAnyRecord = installments.isNotEmpty() ||
            (includeMortgages && mortgages.isNotEmpty()) ||
            (includeDonations && charityDonations.isNotEmpty()) ||
            dailyExpenses.isNotEmpty()
        val isAllPaidOff = hasAnyRecord &&
            summary.activeCount == 0 &&
            summary.monthlyDueTotal == 0L &&
            dailyExpensePortfolio.monthTotal == 0L
        val upcomingBanks = selectUpcomingBanks(summary.bankSummaryRows, referenceDate)

        return DreamWidgetSnapshot(
            monthlyDueTotal = summary.monthlyDueTotal,
            remainingDebtTotal = summary.remainingDebtTotal,
            overallProgress = if (isAllPaidOff) 1f else summary.overallProgress,
            estimatedPayoffMonth = summary.estimatedPayoffMonth,
            nextMonthFreedAmount = summary.nextMonthFreedAmount,
            activeCount = summary.activeCount,
            paidOffCount = summary.paidOffCount,
            upcomingBanks = upcomingBanks,
            dailyMonthTotal = dailyExpensePortfolio.monthTotal,
            dailyMonthlyBudget = dailyExpensePortfolio.monthlyBudget,
            dailyBudgetUsageRatio = dailyExpensePortfolio.budgetUsageRatio,
            dailyExpenseCount = dailyExpensePortfolio.monthExpenseCount,
            hasAnyRecord = hasAnyRecord,
            isAllPaidOff = isAllPaidOff,
            updatedTimeText = updatedTimeText
        )
    }

    /**
     * 篩選並排序「近期銀行帳單摘要」：
     * 優先列出本月有應繳金額的銀行，並依距離下一次繳款日的天數由近到遠排序；
     * 未設定繳款日者排在已設定者之後，再以本月應繳額由高到低排序。
     */
    internal fun selectUpcomingBanks(
        rows: List<BankSummaryRow>,
        today: LocalDate,
        limit: Int = 5
    ): List<DreamWidgetBankItem> {
        val activeRows = rows.filter { it.monthlyDue > 0L || it.remainingTotal > 0L }
        return activeRows
            .sortedWith(
                compareBy<BankSummaryRow> { it.monthlyDue <= 0L }
                    .thenBy { daysUntilNextDueDay(today, it.paymentDueDay) }
                    .thenByDescending { it.monthlyDue }
                    .thenByDescending { it.remainingTotal }
                    .thenBy { it.bankName }
            )
            .take(limit)
            .map { row ->
                DreamWidgetBankItem(
                    bankName = row.bankName,
                    paymentDueDay = row.paymentDueDay,
                    monthlyDue = row.monthlyDue,
                    remainingTotal = row.remainingTotal,
                    activeCount = row.activeCount
                )
            }
    }

    /**
     * 計算今天距離下一次繳款日的天數（支援月底天數收斂，例如設定 31 日於 2 月收斂為 28/29 日）。
     * 未設定繳款日時回傳較大值，使其自然排於有明確繳款日的帳單之後。
     */
    internal fun daysUntilNextDueDay(today: LocalDate, paymentDueDay: Int?): Long {
        if (paymentDueDay == null || paymentDueDay !in 1..31) return 999L
        val thisMonth = YearMonth.from(today)
        val dueThisMonth = thisMonth.atDay(paymentDueDay.coerceAtMost(thisMonth.lengthOfMonth()))
        val targetDate = if (!dueThisMonth.isBefore(today)) {
            dueThisMonth
        } else {
            val nextMonth = thisMonth.plusMonths(1)
            nextMonth.atDay(paymentDueDay.coerceAtMost(nextMonth.lengthOfMonth()))
        }
        return ChronoUnit.DAYS.between(today, targetDate)
    }

    private fun resolveActiveOwnerScope(context: Context): String {
        FirebaseStartupGuard.ensureFirebaseInitialized(context)
        val uid = FirebaseStartupGuard.safeFirebaseAuth()?.currentUser?.uid
        return uid?.takeIf { it.isNotBlank() } ?: LedgerDatabase.GUEST_SCOPE
    }
}
