package io.github.bojiunwang.dreambar.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import io.github.bojiunwang.dreambar.BuildConfig
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.ui.model.UiText
import io.github.bojiunwang.dreambar.core.CrashReporter
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.data.remote.AppUpdateState
import io.github.bojiunwang.dreambar.data.remote.GitHubReleaseInfo
import io.github.bojiunwang.dreambar.data.remote.GitHubReleaseUpdateChecker
import io.github.bojiunwang.dreambar.data.repository.LedgerRepository
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.AutoSettlementEngine
import io.github.bojiunwang.dreambar.domain.engine.CharityDonationEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
import io.github.bojiunwang.dreambar.domain.engine.IncomeEngine
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.engine.StyleValidationResult
import io.github.bojiunwang.dreambar.system.ApkInstallLaunchResult
import io.github.bojiunwang.dreambar.system.InAppUpdateDownloadState
import io.github.bojiunwang.dreambar.system.InAppUpdateManager
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.AiInteractionLog
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BankSummarySortOption
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.CelebrationEvent
import io.github.bojiunwang.dreambar.domain.model.CelebrationMode
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.CharitySortOption
import io.github.bojiunwang.dreambar.domain.model.CharityStatusFilter
import io.github.bojiunwang.dreambar.domain.model.CjkFontOption
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyExpensePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.DailyLedgerViewMode
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets
import io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer
import io.github.bojiunwang.dreambar.domain.model.DonutDimension
import io.github.bojiunwang.dreambar.domain.model.FinancialSummary
import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.LatinFontOption
import io.github.bojiunwang.dreambar.domain.model.LedgerSortOption
import io.github.bojiunwang.dreambar.domain.model.LedgerStatusFilter
import io.github.bojiunwang.dreambar.domain.model.LedgerSubTab
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgagePaymentOverride
import io.github.bojiunwang.dreambar.domain.model.MortgagePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.MortgagePrepayment
import io.github.bojiunwang.dreambar.domain.model.MortgageRateSegment
import io.github.bojiunwang.dreambar.domain.model.ProjectedScheduledBill
import io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillMonthlyOverride
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StatementImportCommitRequest
import io.github.bojiunwang.dreambar.domain.model.StatementImportCommitSummary
import io.github.bojiunwang.dreambar.domain.model.StatementImportRule
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.domain.model.TimelineRange
import io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 檔案層級：UI / 帳本與儀表板狀態管理層（ViewModel）
 * 套用模式：MVVM + Unidirectional Data Flow (UDF) + Observer Pattern
 *
 * 為什麼這樣設計（Why）：
 * 1. ViewModel 嚴禁持有 Activity/Context，透過 Constructor Injection 注入純介面 Repository。
 * 2. 結合本地 Room Flow 與受登入狀態嚴格閘控的 Firestore 即時監聽（未登入絕不呼叫 Firestore）。
 * 3. 統一處理篩選排序、自動到期扣期演算、慶祝彈窗佇列與訪客一鍵遷移。
 */
data class LedgerFilterState(
    val searchQuery: String = "",
    val selectedBank: String? = null,
    val statusFilter: LedgerStatusFilter = LedgerStatusFilter.ALL,
    val sortOption: LedgerSortOption = LedgerSortOption.REMAINING_ASC,
    val donutDimension: DonutDimension = DonutDimension.BANK,
    val timelineRange: TimelineRange = TimelineRange.TWELVE_MONTHS,
    val bankSummarySortOption: BankSummarySortOption = BankSummarySortOption.MONTHLY_DUE_DESC,
    val charityFilter: CharityStatusFilter = CharityStatusFilter.ALL,
    val charitySortOption: CharitySortOption = CharitySortOption.DEFAULT,
    val ledgerSubTab: LedgerSubTab = LedgerSubTab.INSTALLMENTS,
    val selectedExpenseMonth: YearMonth = YearMonth.now(),
    val dailyExpenseSearchQuery: String = "",
    val dailyExpenseCategoryFilter: String? = null,
    val dailyExpensePaymentFilter: DailyPaymentMethod? = null,
    val dailyExpenseAccountFilter: String? = null,
    val dailyExpenseTagFilter: String? = null,
    val dailyLedgerViewMode: DailyLedgerViewMode = DailyLedgerViewMode.LIST,
    val selectedCalendarDateIso: String = DailyExpenseEngine.todayIsoString()
)

data class LedgerUiState(
    val installments: List<InstallmentItem> = emptyList(),
    val filteredInstallments: List<InstallmentItem> = emptyList(),
    val bankSettings: List<BankSetting> = emptyList(),
    val mortgages: List<MortgageLoan> = emptyList(),
    val mortgagePortfolio: MortgagePortfolioSummary = MortgageAmortizationEngine.calculatePortfolio(emptyList()),
    val includeMortgagesInDashboard: Boolean = false,
    val charityDonations: List<CharityDonation> = emptyList(),
    val charityPortfolio: CharityPortfolioSummary = CharityDonationEngine.calculatePortfolio(emptyList()),
    val charityFilter: CharityStatusFilter = CharityStatusFilter.ALL,
    val charitySortOption: CharitySortOption = CharitySortOption.DEFAULT,
    val includeDonationsInDashboard: Boolean = false,
    val incomeRecords: List<IncomeRecord> = emptyList(),
    val incomePortfolio: IncomePortfolioSummary = IncomeEngine.summarize(emptyList(), false),
    val customIncomeCategories: List<String> = emptyList(),
    val dailyExpenses: List<DailyExpense> = emptyList(),
    val recurringExpenseTemplates: List<RecurringExpenseTemplate> = emptyList(),
    val bookkeepingAccounts: List<BookkeepingAccount> = emptyList(),
    val accountTransfers: List<AccountTransfer> = emptyList(),
    val categoryBudgets: Map<String, Long> = emptyMap(),
    val customSubcategories: Map<String, List<String>> = emptyMap(),
    val fixedIncomeDateOverrides: Map<String, String> = emptyMap(),
    val scheduledBillOverrides: Map<String, ScheduledBillMonthlyOverride> = emptyMap(),
    val dailyExpensePortfolio: DailyExpensePortfolioSummary = DailyExpensePortfolioSummary(),
    val currentMonthDailyExpensePortfolio: DailyExpensePortfolioSummary = DailyExpensePortfolioSummary(),
    val includeDailyExpensesInDashboard: Boolean = false,
    val monthlyDailyBudget: Long? = null,
    val customExpenseCategories: List<String> = emptyList(),
    val availableBanks: List<String> = emptyList(),
    val unconfiguredCycleBanks: List<String> = emptyList(),
    val customCategories: List<String> = emptyList(),
    val summary: FinancialSummary = FinancialSummaryCalculator.calculateSummary(emptyList(), emptyList()),
    val filters: LedgerFilterState = LedgerFilterState(),
    val statementImportRules: List<StatementImportRule> = emptyList(),
    val isSyncingToCloud: Boolean = false,
    val guestPendingMigrationCount: Int = 0,
    val isMigrating: Boolean = false,
    val syncError: UiText? = null,
    val activeCelebration: CelebrationEvent? = null
)

class LedgerViewModel(
    private val currentUid: String?,
    private val repository: LedgerRepository,
    private val preferencesRepository: PreferencesRepository,
    private val onCloudSyncPolicyChanged: (ledgerEnabled: Boolean, rulesEnabled: Boolean) -> Unit = { _, _ -> }
) : ViewModel() {

    private val _filters = MutableStateFlow(LedgerFilterState())
    private val _guestPendingCount = MutableStateFlow(0)
    private val _isMigrating = MutableStateFlow(false)
    // 以並行計數器追蹤雙軌同步狀態，避免其中一條協程先結束就提前關閉 loading 狀態
    private val _activeSyncOps = MutableStateFlow(0)
    private val _syncError = MutableStateFlow<UiText?>(null)
    private val _celebrationQueue = MutableStateFlow<List<CelebrationEvent>>(emptyList())
    private var autoSettlementChecked = false
    private var autoRecurringExpenseChecked = false

    private val _updateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    private val _showUpdateDialog = MutableStateFlow(false)
    val showUpdateDialog: StateFlow<Boolean> = _showUpdateDialog.asStateFlow()

    private val _inAppUpdateState =
        MutableStateFlow<InAppUpdateDownloadState>(InAppUpdateDownloadState.Idle)
    val inAppUpdateState: StateFlow<InAppUpdateDownloadState> = _inAppUpdateState.asStateFlow()

    private var cloudSyncPolicyObserverJob: Job? = null
    private var ledgerRemoteSyncJob: Job? = null
    private var statementRulesRemoteSyncJob: Job? = null
    private var updateDownloadJob: Job? = null

    val preferences: StateFlow<AppPreferences> = preferencesRepository.preferencesFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AppPreferences()
        )

    private val localInstallmentsFlow = repository.observeLocalInstallments(currentUid)
    private val localBankSettingsFlow = repository.observeLocalBankSettings(currentUid)
    private val localMortgagesFlow = repository.observeLocalMortgages(currentUid)
    private val localCharityDonationsFlow = repository.observeLocalCharityDonations(currentUid)
    private val localIncomeRecordsFlow = repository.observeLocalIncomeRecords(currentUid)
    private val localDailyExpensesFlow = repository.observeLocalDailyExpenses(currentUid)
    private val localRecurringExpensesFlow = repository.observeLocalRecurringExpenses(currentUid)
    private val localBookkeepingAccountsFlow = repository.observeLocalBookkeepingAccounts(currentUid)
    private val localAccountTransfersFlow = repository.observeLocalAccountTransfers(currentUid)
    private val localStatementImportRulesFlow = repository.observeLocalStatementImportRules(currentUid)

    val coachProfile: StateFlow<UserFinancialCoachProfile> = repository
        .observeLocalAiCoachProfile(currentUid)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UserFinancialCoachProfile()
        )

    val aiInteractionLogs: StateFlow<List<AiInteractionLog>> = repository
        .observeLocalAiInteractionLogs(currentUid)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )

    private data class CoreDataBundle(
        val items: List<InstallmentItem>,
        val banks: List<BankSetting>,
        val mortgages: List<MortgageLoan>,
        val charityDonations: List<CharityDonation>,
        val incomeRecords: List<IncomeRecord>,
        val dailyExpenses: List<DailyExpense>,
        val recurringExpenseTemplates: List<RecurringExpenseTemplate>,
        val bookkeepingAccounts: List<BookkeepingAccount>,
        val accountTransfers: List<AccountTransfer>,
        val statementImportRules: List<StatementImportRule> = emptyList()
    )

    /**
     * 僅投影 `uiState` 財務計算實際相依的偏好欄位。
     * 避免切換字體、主題、提醒時間、精靈語氣等純 UI 偏好時，觸發主執行緒重算整份財務引擎。
     */
    private data class LedgerCalculationPreferences(
        val language: AppLanguage,
        val includeBonusInBurdenRatio: Boolean,
        val monthlyDailyBudget: Long?,
        val categoryBudgets: Map<String, Long>,
        val includeMortgagesInDashboard: Boolean,
        val includeDonationsInDashboard: Boolean,
        val includeDailyExpensesInDashboard: Boolean,
        val dismissedUnconfiguredBankKeys: Set<String>,
        val customCategories: List<String>,
        val customIncomeCategories: List<String>,
        val customExpenseCategories: List<String>,
        val customSubcategories: Map<String, List<String>>,
        val fixedIncomeDateOverrides: Map<String, String>,
        val scheduledBillOverrides: Map<String, ScheduledBillMonthlyOverride>,
        val autoBillDeductionBaselineMonth: String
    )

    private val calculationPreferencesFlow = preferencesRepository.preferencesFlow
        .map { prefs ->
            LedgerCalculationPreferences(
                language = prefs.language,
                includeBonusInBurdenRatio = prefs.includeBonusInBurdenRatio,
                monthlyDailyBudget = prefs.monthlyDailyBudget,
                categoryBudgets = prefs.categoryBudgets,
                includeMortgagesInDashboard = prefs.includeMortgagesInDashboard,
                includeDonationsInDashboard = prefs.includeDonationsInDashboard,
                includeDailyExpensesInDashboard = prefs.includeDailyExpensesInDashboard,
                dismissedUnconfiguredBankKeys = prefs.dismissedUnconfiguredBankKeys,
                customCategories = prefs.customCategories,
                customIncomeCategories = prefs.customIncomeCategories,
                customExpenseCategories = prefs.customExpenseCategories,
                customSubcategories = prefs.customSubcategories,
                fixedIncomeDateOverrides = prefs.fixedIncomeDateOverrides,
                scheduledBillOverrides = prefs.scheduledBillOverrides,
                autoBillDeductionBaselineMonth = prefs.autoBillDeductionBaselineMonth
            )
        }
        .distinctUntilChanged()

    val uiState: StateFlow<LedgerUiState> = combine(
        combine(
            combine(
                combine(
                    localInstallmentsFlow,
                    localBankSettingsFlow,
                    localMortgagesFlow,
                    localCharityDonationsFlow,
                    localIncomeRecordsFlow
                ) { items, banks, mortgages, charityDonations, incomeRecords ->
                    CoreDataBundle(
                        items = items,
                        banks = banks,
                        mortgages = mortgages,
                        charityDonations = charityDonations,
                        incomeRecords = incomeRecords,
                        dailyExpenses = emptyList(),
                        recurringExpenseTemplates = emptyList(),
                        bookkeepingAccounts = emptyList(),
                        accountTransfers = emptyList()
                    )
                },
                localDailyExpensesFlow,
                localRecurringExpensesFlow,
                localBookkeepingAccountsFlow,
                localAccountTransfersFlow
            ) { base, dailyExpenses, recurringTemplates, bookkeepingAccounts, accountTransfers ->
                base.copy(
                    dailyExpenses = dailyExpenses,
                    recurringExpenseTemplates = recurringTemplates,
                    bookkeepingAccounts = bookkeepingAccounts,
                    accountTransfers = accountTransfers
                )
            },
            localStatementImportRulesFlow
        ) { base, rules ->
            base.copy(statementImportRules = rules)
        },
        _filters,
        calculationPreferencesFlow,
        combine(
            _guestPendingCount,
            _isMigrating,
            _activeSyncOps,
            _syncError,
            _celebrationQueue
        ) { guestCount, migrating, activeSyncOps, syncErr, queue ->
            AuxState(guestCount, migrating, activeSyncOps > 0, syncErr, queue.firstOrNull())
        }
    ) { core, filters, prefs, aux ->
        val items = core.items
        val banks = core.banks
        val mortgages = core.mortgages
        val charityDonations = core.charityDonations
        val incomeRecords = core.incomeRecords
        val dailyExpenses = core.dailyExpenses
        val recurringTemplates = core.recurringExpenseTemplates
        val isEnglishLocale = prefs.language == AppLanguage.EN
        val effectiveAccounts = core.bookkeepingAccounts.ifEmpty {
            AccountBalanceEngine.defaultStarterAccounts(isEnglish = isEnglishLocale)
        }
        val accountTransfers = core.accountTransfers
        val mortgagePortfolio = MortgageAmortizationEngine.calculatePortfolio(mortgages)
        val charityPortfolio = CharityDonationEngine.calculatePortfolio(
            donations = charityDonations,
            bankSettings = banks
        )
        val incomePortfolio = IncomeEngine.summarize(
            records = incomeRecords,
            includeBonusInBurdenRatio = prefs.includeBonusInBurdenRatio
        )
        val autoBillBaselineYm = DailyExpenseEngine.parseYearMonth(prefs.autoBillDeductionBaselineMonth)
            ?: YearMonth.now()
        val dailyExpensePortfolio = DailyExpenseEngine.summarize(
            allExpenses = dailyExpenses,
            templates = recurringTemplates,
            selectedMonth = filters.selectedExpenseMonth,
            monthlyBudget = prefs.monthlyDailyBudget,
            searchQuery = filters.dailyExpenseSearchQuery,
            categoryFilter = filters.dailyExpenseCategoryFilter,
            paymentMethodFilter = filters.dailyExpensePaymentFilter,
            allIncomes = incomeRecords,
            allTransfers = accountTransfers,
            accounts = effectiveAccounts,
            categoryBudgets = prefs.categoryBudgets,
            accountFilter = filters.dailyExpenseAccountFilter,
            tagFilter = filters.dailyExpenseTagFilter,
            fixedIncomeDateOverrides = prefs.fixedIncomeDateOverrides,
            includeScheduledBills = true,
            installments = items,
            mortgages = mortgages,
            charityDonations = charityDonations,
            bankSettings = banks,
            scheduledBillOverrides = prefs.scheduledBillOverrides,
            autoBillDeductionBaselineMonth = autoBillBaselineYm
        )
        val currentMonthDailyExpensePortfolio = DailyExpenseEngine.summarize(
            allExpenses = dailyExpenses,
            templates = recurringTemplates,
            selectedMonth = YearMonth.now(),
            monthlyBudget = prefs.monthlyDailyBudget,
            allIncomes = incomeRecords,
            allTransfers = accountTransfers,
            accounts = effectiveAccounts,
            categoryBudgets = prefs.categoryBudgets,
            fixedIncomeDateOverrides = prefs.fixedIncomeDateOverrides,
            includeScheduledBills = true,
            installments = items,
            mortgages = mortgages,
            charityDonations = charityDonations,
            bankSettings = banks,
            scheduledBillOverrides = prefs.scheduledBillOverrides,
            autoBillDeductionBaselineMonth = autoBillBaselineYm
        )
        val includeMortgages = prefs.includeMortgagesInDashboard
        val includeDonations = prefs.includeDonationsInDashboard
        val includeDailyExpenses = prefs.includeDailyExpensesInDashboard
        val otherCharityBankLabel = if (prefs.language == AppLanguage.EN) "Charity" else "愛心公益"
        val summary = FinancialSummaryCalculator.calculateSummary(
            items = items,
            bankSettings = banks,
            mortgagePortfolio = mortgagePortfolio,
            includeMortgages = includeMortgages,
            charityPortfolio = charityPortfolio,
            includeDonations = includeDonations,
            otherCharityBankLabel = otherCharityBankLabel,
            dailyExpensePortfolio = currentMonthDailyExpensePortfolio,
            includeDailyExpenses = includeDailyExpenses,
            allDailyExpenses = dailyExpenses,
            bookkeepingAccounts = effectiveAccounts,
            referenceDate = LocalDate.now()
        )
        val availableBanks = io.github.bojiunwang.dreambar.domain.engine.SpriteScopeAggregationEngine
            .listCanonicalAvailableBanks(
                io.github.bojiunwang.dreambar.domain.model.SpriteRawLedgerInput(
                    allInstallments = items,
                    allDailyExpenses = dailyExpenses,
                    bankSettings = banks,
                    bookkeepingAccounts = effectiveAccounts,
                    accountTransfers = accountTransfers,
                    mortgages = mortgages,
                    charityDonations = charityDonations,
                    incomeRecords = incomeRecords
                )
            )
        // 僅將「進行中分期」與「啟用中信用卡帳戶」視為尚待設定結帳日的候選銀行，
        // 排除已設定別名銀行與使用者主動刪除過的銀行，避免刪掉後又自動冒出。
        val unconfiguredCycleBanks = computeUnconfiguredCycleBanks(
            installments = items,
            bankSettings = banks,
            accounts = effectiveAccounts,
            dismissedBankKeys = prefs.dismissedUnconfiguredBankKeys
        )
        // 統一以設定頁管理的偏好清單（prefs.customCategories）作為單一真相源，
        // 確保在「工具箱 → 自訂夢想分類」新增或刪除時，與「新增／編輯夢想計畫」的快選列即時完全連動。
        val seenCategories = LinkedHashSet<String>()
        val customCategories = buildList {
            prefs.customCategories
                .map { it.trim() }
                .filter { InstallmentCategory.isCustom(it) }
                .forEach { cat ->
                    if (seenCategories.add(cat.lowercase())) {
                        add(cat)
                    }
                }
        }
        val seenIncomeCategories = LinkedHashSet<String>()
        val customIncomeCategories = buildList {
            prefs.customIncomeCategories
                .map { it.trim() }
                .filter { IncomeCategory.isCustom(it) }
                .forEach { cat ->
                    if (seenIncomeCategories.add(cat.lowercase())) {
                        add(cat)
                    }
                }
        }
        val seenExpenseCategories = LinkedHashSet<String>()
        val customExpenseCategories = buildList {
            prefs.customExpenseCategories
                .map { it.trim() }
                .filter { DailyExpenseCategory.isCustom(it) }
                .forEach { cat ->
                    if (seenExpenseCategories.add(cat.lowercase())) {
                        add(cat)
                    }
                }
        }
        val filtered = applyFiltersAndSort(items, filters, banks)

        LedgerUiState(
            installments = items,
            filteredInstallments = filtered,
            bankSettings = banks,
            mortgages = mortgages,
            mortgagePortfolio = mortgagePortfolio,
            includeMortgagesInDashboard = includeMortgages,
            charityDonations = charityDonations,
            charityPortfolio = charityPortfolio,
            charityFilter = filters.charityFilter,
            charitySortOption = filters.charitySortOption,
            includeDonationsInDashboard = includeDonations,
            incomeRecords = incomeRecords,
            incomePortfolio = incomePortfolio,
            customIncomeCategories = customIncomeCategories,
            dailyExpenses = dailyExpenses,
            recurringExpenseTemplates = recurringTemplates,
            bookkeepingAccounts = effectiveAccounts,
            accountTransfers = accountTransfers,
            categoryBudgets = prefs.categoryBudgets,
            customSubcategories = prefs.customSubcategories,
            fixedIncomeDateOverrides = prefs.fixedIncomeDateOverrides,
            scheduledBillOverrides = prefs.scheduledBillOverrides,
            dailyExpensePortfolio = dailyExpensePortfolio,
            currentMonthDailyExpensePortfolio = currentMonthDailyExpensePortfolio,
            includeDailyExpensesInDashboard = includeDailyExpenses,
            monthlyDailyBudget = prefs.monthlyDailyBudget,
            customExpenseCategories = customExpenseCategories,
            availableBanks = availableBanks,
            unconfiguredCycleBanks = unconfiguredCycleBanks,
            customCategories = customCategories,
            summary = summary,
            filters = filters,
            statementImportRules = core.statementImportRules,
            isSyncingToCloud = aux.isSyncingToCloud,
            guestPendingMigrationCount = aux.guestCount,
            isMigrating = aux.migrating,
            syncError = aux.syncError,
            activeCelebration = aux.activeCelebration
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = LedgerUiState()
    )

    private data class AuxState(
        val guestCount: Int,
        val migrating: Boolean,
        val isSyncingToCloud: Boolean,
        val syncError: UiText?,
        val activeCelebration: CelebrationEvent?
    )

    private val seededRemoteAccountsForUids = mutableSetOf<String>()

    init {
        if (!currentUid.isNullOrBlank()) {
            observeCloudSyncPolicies(currentUid)
            refreshGuestMigrationCount()
        } else {
            onCloudSyncPolicyChanged(false, false)
            seedDefaultBookkeepingAccountsOnce()
        }
        runAutoSettlementOnce()
        // 首次啟動時鎖定自動帳單扣減活存的起始基準月份，確保歷史舊帳單不會回溯扣爆現有餘額
        // 使用 Dispatchers.IO 寫入 DataStore，避免在 Main.immediate 與測試主執行緒鎖定互相等待
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                preferencesRepository.ensureAutoBillDeductionBaselineMonth(
                    DailyExpenseEngine.formatYearMonth(YearMonth.now())
                )
            }.onFailure { err ->
                if (err is CancellationException) throw err
                CrashReporter.recordNonFatal("EnsureAutoBillBaseline", err)
            }
        }
        seedCustomIncomeCategoriesOnce()
        runRecurringExpenseAutoMaterializeOnce()
    }

    /**
     * 監聽使用者自主控制的雙軌雲端同步偏好開關（主帳本與 AI 帳單記憶規則各自獨立）：
     * - 開關關閉時：不啟動對應 Firestore 即時監聽，所有寫入僅落盤本地 Room SQLite；
     * - 開關開啟時：先執行一次無損本地→雲端補傳，再開啟即時監聽，避免離線新增資料被舊雲端快照覆寫。
     */
    private fun observeCloudSyncPolicies(uid: String) {
        cloudSyncPolicyObserverJob?.cancel()
        cloudSyncPolicyObserverJob = viewModelScope.launch {
            preferencesRepository.preferencesFlow
                .map { it.cloudSyncEnabled to it.statementRulesCloudSyncEnabled }
                .distinctUntilChanged()
                .collect { (ledgerSyncEnabled, rulesSyncEnabled) ->
                    onCloudSyncPolicyChanged(ledgerSyncEnabled, rulesSyncEnabled)
                    if (ledgerSyncEnabled) {
                        if (ledgerRemoteSyncJob == null) {
                            startLedgerCloudSync(uid)
                        }
                    } else {
                        ledgerRemoteSyncJob?.cancel()
                        ledgerRemoteSyncJob = null
                        _syncError.value = null
                        seedDefaultBookkeepingAccountsOnce()
                    }
                    if (rulesSyncEnabled) {
                        if (statementRulesRemoteSyncJob == null) {
                            startStatementRulesCloudSync(uid)
                        }
                    } else {
                        statementRulesRemoteSyncJob?.cancel()
                        statementRulesRemoteSyncJob = null
                    }
                }
        }
    }

    /** 並行安全的雲端同步計數器包裝，確保主帳本與記憶規則同時補傳時 loading 狀態正確維持。 */
    private suspend inline fun <T> withCloudSyncInProgress(block: () -> T): T {
        _activeSyncOps.update { it + 1 }
        return try {
            block()
        } finally {
            _activeSyncOps.update { (it - 1).coerceAtLeast(0) }
        }
    }

    /**
     * 啟動已登入帳號且已授權「主帳本雲端同步」的 Firestore 即時同步監聽，並寫入本地 SQLite 快取。
     * 先將停用同步期間累積在本機的資料補傳上雲；若補傳失敗則立即中止，避免具覆蓋性的快照監聽清空本機未同步資料。
     */
    private fun startLedgerCloudSync(uid: String) {
        ledgerRemoteSyncJob?.cancel()
        ledgerRemoteSyncJob = viewModelScope.launch {
            val catchUpRes = withCloudSyncInProgress {
                repository.syncLocalLedgerToCloud(uid)
            }
            if (catchUpRes.isFailure) {
                val err = catchUpRes.exceptionOrNull() ?: IllegalStateException("Cloud sync error")
                if (err is CancellationException) throw err
                CrashReporter.recordNonFatal("LedgerCatchUpSync", err)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                // 補傳失敗時不可繼續啟動 observeRemote*AndCache（內含 replace*ForScope），以免覆寫本機尚未同步的紀錄
                return@launch
            }
            launchLedgerRemoteObservers(uid)
        }
    }

    /** 啟動主帳本所有集合的 Firestore 即時監聽並同步快取至本地 Room。 */
    private fun CoroutineScope.launchLedgerRemoteObservers(uid: String) {
            launch {
                repository.observeRemoteInstallmentsAndCache(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        CrashReporter.recordNonFatal("FirestoreInstallmentsSync", root)
                        _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                    }
                    .collect {
                        _syncError.value = null
                    }
            }
            launch {
                repository.observeRemoteBankSettingsAndCache(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        CrashReporter.recordNonFatal("FirestoreBankSettingsSync", root)
                        _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                    }
                    .collect { /* synced into Room cache */ }
            }
            launch {
                repository.observeRemoteMortgagesAndCache(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        CrashReporter.recordNonFatal("FirestoreMortgagesSync", root)
                        _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                    }
                    .collect { /* synced into Room cache */ }
            }
            launch {
                repository.observeRemoteCharityDonationsAndCache(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        CrashReporter.recordNonFatal("FirestoreCharitySync", root)
                        _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                    }
                    .collect { /* synced into Room cache */ }
            }
            launch {
                repository.observeRemoteIncomeRecordsAndCache(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        CrashReporter.recordNonFatal("FirestoreIncomeSync", root)
                        _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                    }
                    .collect { syncedRecords ->
                        if (syncedRecords.isNotEmpty()) {
                            preferencesRepository.mergeCustomIncomeCategories(syncedRecords.map { it.category })
                        }
                    }
            }
            launch {
                repository.observeRemoteDailyExpensesAndCache(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        CrashReporter.recordNonFatal("FirestoreDailyExpensesSync", root)
                        _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                    }
                    .collect { syncedExpenses ->
                        if (syncedExpenses.isNotEmpty()) {
                            preferencesRepository.mergeCustomExpenseCategories(syncedExpenses.map { it.category })
                        }
                    }
            }
            launch {
                repository.observeRemoteRecurringExpensesAndCache(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        CrashReporter.recordNonFatal("FirestoreRecurringExpensesSync", root)
                        _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                    }
                    .collect { syncedTemplates ->
                        if (syncedTemplates.isNotEmpty()) {
                            preferencesRepository.mergeCustomExpenseCategories(syncedTemplates.map { it.category })
                        }
                    }
            }
            launch {
                repository.observeRemoteBookkeepingAccountsAndCache(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        CrashReporter.recordNonFatal("FirestoreBookkeepingAccountsSync", root)
                        _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                    }
                    .collect { cloudAccounts ->
                        // 僅在首次收到雲端快照且雲端確實無任何帳戶時，以 Create-If-Absent 安全種入預設帳戶，
                        // 避免新裝置登入時在雲端資料抵達前誤將預設餘額覆寫回 Firestore。
                        if (seededRemoteAccountsForUids.add(uid) && cloudAccounts.isEmpty()) {
                            runCatching {
                                val isEnglish = preferencesRepository.preferencesFlow.first().language == AppLanguage.EN
                                val defaults = AccountBalanceEngine.defaultStarterAccounts(isEnglish = isEnglish)
                                repository.seedDefaultBookkeepingAccountsIfCloudEmpty(uid, defaults)
                            }.onFailure { err ->
                                if (err is CancellationException) throw err
                                CrashReporter.recordNonFatal("SeedDefaultBookkeepingAccounts", err)
                            }
                        }
                    }
            }
            launch {
                repository.observeRemoteAccountTransfersAndCache(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        CrashReporter.recordNonFatal("FirestoreAccountTransfersSync", root)
                        _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                    }
                    .collect { /* synced into Room cache */ }
            }
            launch {
                repository.observeRemoteAiInteractionLogsAndCache(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        CrashReporter.recordNonFatal("FirestoreAiLogsSync", firestoreError ?: error)
                    }
                    .collect { /* synced into Room cache */ }
            }
            launch {
                repository.observeRemoteAiCoachProfileAndCache(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        CrashReporter.recordNonFatal("FirestoreAiCoachProfileSync", firestoreError ?: error)
                    }
                    .collect { /* synced into Room cache */ }
            }
    }

    /**
     * 獨立啟動「AI 帳單記憶規則」的雲端補傳與 Firestore 即時監聽，與主帳本同步完全解耦。
     * 若補傳失敗則立即中止，避免遠端快照覆蓋尚未同步至雲端的本機記憶規則。
     */
    private fun startStatementRulesCloudSync(uid: String) {
        statementRulesRemoteSyncJob?.cancel()
        statementRulesRemoteSyncJob = viewModelScope.launch {
            val catchUpRes = withCloudSyncInProgress {
                repository.syncLocalStatementRulesToCloud(uid)
            }
            if (catchUpRes.isFailure) {
                val err = catchUpRes.exceptionOrNull() ?: IllegalStateException("Cloud sync error")
                if (err is CancellationException) throw err
                CrashReporter.recordNonFatal("StatementRulesCatchUpSync", err)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                return@launch
            }
            launchStatementRulesRemoteObservers(uid)
        }
    }

    /** 啟動 AI 帳單記憶規則集合的 Firestore 即時監聽。 */
    private fun CoroutineScope.launchStatementRulesRemoteObservers(uid: String) {
        launch {
            repository.observeRemoteStatementImportRulesAndCache(uid)
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val root = firestoreError ?: error
                    CrashReporter.recordNonFatal("FirestoreStatementRulesSync", root)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
                .collect { /* synced into Room cache */ }
        }
    }

    fun stopCloudSyncForSignOut() {
        cloudSyncPolicyObserverJob?.cancel()
        cloudSyncPolicyObserverJob = null
        ledgerRemoteSyncJob?.cancel()
        ledgerRemoteSyncJob = null
        statementRulesRemoteSyncJob?.cancel()
        statementRulesRemoteSyncJob = null
        onCloudSyncPolicyChanged(false, false)
    }

    /** 切換「主帳本雲端同步」自主開關（預設關閉；開啟時自動補傳本地資料並啟動同步）。 */
    fun setCloudSyncEnabled(enabled: Boolean) {
        onCloudSyncPolicyChanged(enabled, preferences.value.statementRulesCloudSyncEnabled)
        viewModelScope.launch {
            preferencesRepository.setCloudSyncEnabled(enabled)
        }
    }

    /** 切換「AI 帳單記憶規則雲端同步」自主開關（預設關閉；開啟時自動補傳記憶規則並啟動同步）。 */
    fun setStatementRulesCloudSyncEnabled(enabled: Boolean) {
        onCloudSyncPolicyChanged(preferences.value.cloudSyncEnabled, enabled)
        viewModelScope.launch {
            preferencesRepository.setStatementRulesCloudSyncEnabled(enabled)
        }
    }

    /** 手動觸發「立即同步至雲端」，僅同步使用者已開啟的軌道（主帳本與／或記憶規則），成功後自動補啟先前因補傳失敗而中止的即時監聽。 */
    fun syncNowToCloud(onCompleted: (Result<Int>) -> Unit = {}) {
        val uid = currentUid
        if (uid.isNullOrBlank()) {
            onCompleted(Result.success(0))
            return
        }
        viewModelScope.launch {
            withCloudSyncInProgress {
                val prefs = preferencesRepository.preferencesFlow.first()
                var totalUploaded = 0
                if (prefs.cloudSyncEnabled) {
                    val ledgerRes = repository.syncLocalLedgerToCloud(uid)
                    if (ledgerRes.isFailure) {
                        val err = ledgerRes.exceptionOrNull() ?: IllegalStateException("Sync failed")
                        _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                        onCompleted(Result.failure(err))
                        return@withCloudSyncInProgress
                    }
                    totalUploaded += ledgerRes.getOrDefault(0)
                    if (ledgerRemoteSyncJob?.isActive != true) {
                        ledgerRemoteSyncJob = viewModelScope.launch {
                            launchLedgerRemoteObservers(uid)
                        }
                    }
                }
                if (prefs.statementRulesCloudSyncEnabled) {
                    val rulesRes = repository.syncLocalStatementRulesToCloud(uid)
                    if (rulesRes.isFailure) {
                        val err = rulesRes.exceptionOrNull() ?: IllegalStateException("Sync failed")
                        _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                        onCompleted(Result.failure(err))
                        return@withCloudSyncInProgress
                    }
                    totalUploaded += rulesRes.getOrDefault(0)
                    if (statementRulesRemoteSyncJob?.isActive != true) {
                        statementRulesRemoteSyncJob = viewModelScope.launch {
                            launchStatementRulesRemoteObservers(uid)
                        }
                    }
                }
                _syncError.value = null
                onCompleted(Result.success(totalUploaded))
            }
        }
    }

    /** 單筆刪除（遺忘）AI 帳單記憶規則；若已啟用記憶雲端同步則同步刪除雲端文件。 */
    fun deleteStatementImportRule(ruleId: String) {
        if (ruleId.isBlank()) return
        viewModelScope.launch {
            repository.deleteStatementImportRule(currentUid, ruleId).onFailure {
                CrashReporter.recordNonFatal("DeleteStatementImportRule", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
        }
    }

    /** 清空當前使用者的所有 AI 帳單記憶規則；若已啟用記憶雲端同步則同步清空雲端。 */
    fun clearAllStatementImportRules(onCompleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.clearAllStatementImportRules(currentUid).onFailure {
                CrashReporter.recordNonFatal("ClearStatementImportRules", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
            onCompleted()
        }
    }

    /** JSON 備份還原時批次匯入 AI 帳單記憶規則。 */
    fun importStatementImportRules(
        rules: List<StatementImportRule>,
        onImported: (Int) -> Unit = {}
    ) {
        if (rules.isEmpty()) return
        viewModelScope.launch {
            repository.upsertStatementImportRules(currentUid, rules).onFailure {
                CrashReporter.recordNonFatal("ImportStatementImportRules", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
            onImported(rules.size)
        }
    }

    private fun refreshGuestMigrationCount() {
        viewModelScope.launch {
            _guestPendingCount.value = repository.getGuestInstallmentCount()
        }
    }

    private fun runAutoSettlementOnce() {
        viewModelScope.launch {
            combine(localInstallmentsFlow, localBankSettingsFlow) { items, banks -> items to banks }
                .collect { (items, banks) ->
                    if (!autoSettlementChecked && items.isNotEmpty()) {
                        autoSettlementChecked = true
                        // 首次載入或新裝置同步時，若使用者尚未設定自訂分類，一次性回填既有帳本中的自訂分類
                        preferencesRepository.seedCustomCategoriesIfUnset(items.map { it.category })
                        val result = AutoSettlementEngine.evaluate(items, banks)
                        if (result.updatedItems.isNotEmpty()) {
                            repository.upsertInstallments(currentUid, result.updatedItems)
                            enqueueCelebrations(result.celebrationEvents)
                        }
                    }
                }
        }
    }

    /**
     * 新裝置同步或啟動時，將既有多元收入紀錄中出現的自訂收入類別一次性回填至偏好清單（若尚未初始化）。
     */
    private fun seedCustomIncomeCategoriesOnce() {
        viewModelScope.launch {
            runCatching {
                val existingRecords = localIncomeRecordsFlow.first()
                if (existingRecords.isNotEmpty()) {
                    preferencesRepository.seedCustomIncomeCategoriesIfUnset(existingRecords.map { it.category })
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                CrashReporter.recordNonFatal("SeedCustomIncomeCategories", err)
            }
        }
    }

    /**
     * 啟動時冪等檢查所有啟用中的固定日常開銷範本：
     * 若當月已達入帳日且尚未產生過該月日常支出，便自動帶入並更新範本的 lastGeneratedCycle。
     */
    private fun runRecurringExpenseAutoMaterializeOnce() {
        viewModelScope.launch {
            combine(localRecurringExpensesFlow, localDailyExpensesFlow) { templates, expenses ->
                templates to expenses
            }.collect { (templates, expenses) ->
                if (!autoRecurringExpenseChecked && (templates.isNotEmpty() || expenses.isNotEmpty())) {
                    autoRecurringExpenseChecked = true
                    preferencesRepository.seedCustomExpenseCategoriesIfUnset(
                        expenses.map { it.category } + templates.map { it.category }
                    )
                    if (templates.isNotEmpty()) {
                        val plan = DailyExpenseEngine.planAutoMaterialization(
                            templates = templates,
                            existingExpenses = expenses,
                            targetMonth = YearMonth.now()
                        )
                        if (plan.newExpenses.isNotEmpty()) {
                            repository.upsertDailyExpenses(currentUid, plan.newExpenses)
                        }
                        if (plan.updatedTemplates.isNotEmpty()) {
                            repository.upsertRecurringExpenses(currentUid, plan.updatedTemplates)
                        }
                    }
                }
            }
        }
    }

    /**
     * 首次進入記帳模組且尚無任何帳戶資料時，冪等初始化 4 個主流預設帳戶
     * （現金錢包／主力銀行／電子支付／預設信用卡），採用固定確定性 ID 避免跨裝置重複建立。
     */
    private fun seedDefaultBookkeepingAccountsOnce() {
        viewModelScope.launch {
            runCatching {
                val existing = localBookkeepingAccountsFlow.first()
                if (existing.isEmpty()) {
                    val isEnglish = preferencesRepository.preferencesFlow.first().language == AppLanguage.EN
                    val defaults = AccountBalanceEngine.defaultStarterAccounts(isEnglish = isEnglish)
                    repository.upsertBookkeepingAccounts(currentUid, defaults)
                }
            }.onFailure { err ->
                if (err is CancellationException) throw err
                CrashReporter.recordNonFatal("SeedDefaultBookkeepingAccounts", err)
            }
        }
    }

    fun migrateGuestData(onComplete: (Int) -> Unit) {
        val uid = currentUid?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            _isMigrating.value = true
            val res = repository.migrateGuestDataToCloud(uid)
            _isMigrating.value = false
            res.onSuccess { count ->
                _guestPendingCount.value = 0
                _syncError.value = null
                onComplete(count)
            }.onFailure { err ->
                CrashReporter.recordNonFatal("GuestDataMigration", err)
                _syncError.value = UiText.StringResource(R.string.sync_err_migration_generic)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _filters.update { it.copy(searchQuery = query) }
    }

    fun updateSelectedBank(bank: String?) {
        _filters.update { it.copy(selectedBank = bank) }
    }

    fun updateStatusFilter(filter: LedgerStatusFilter) {
        _filters.update { it.copy(statusFilter = filter) }
    }

    fun updateSortOption(option: LedgerSortOption) {
        _filters.update { it.copy(sortOption = option) }
    }

    fun updateDonutDimension(dim: DonutDimension) {
        _filters.update { it.copy(donutDimension = dim) }
    }

    fun updateTimelineRange(range: TimelineRange) {
        _filters.update { it.copy(timelineRange = range) }
    }

    /**
     * 更新總覽頁「各銀行本期帳單」排序方式（保留於本次工作階段記憶體中，與愛心／夢想清單排序行為一致）。
     */
    fun updateBankSummarySortOption(option: BankSummarySortOption) {
        _filters.update { it.copy(bankSummarySortOption = option) }
    }

    fun updateCharityFilter(filter: CharityStatusFilter) {
        _filters.update { it.copy(charityFilter = filter) }
    }

    /**
     * 更新愛心公益清單排序方式（僅保留於本次工作階段記憶體中，重開 App 自動回復預設排序）。
     */
    fun updateCharitySortOption(option: CharitySortOption) {
        _filters.update { it.copy(charitySortOption = option) }
    }

    fun setLedgerSubTab(subTab: LedgerSubTab) {
        _filters.update { it.copy(ledgerSubTab = subTab) }
    }

    fun setSelectedExpenseMonth(yearMonth: YearMonth) {
        _filters.update { it.copy(selectedExpenseMonth = yearMonth) }
    }

    fun updateDailyExpenseSearchQuery(query: String) {
        _filters.update { it.copy(dailyExpenseSearchQuery = query) }
    }

    fun updateDailyExpenseCategoryFilter(category: String?) {
        _filters.update { it.copy(dailyExpenseCategoryFilter = category) }
    }

    fun updateDailyExpensePaymentFilter(method: DailyPaymentMethod?) {
        _filters.update { it.copy(dailyExpensePaymentFilter = method) }
    }

    fun updateDailyExpenseAccountFilter(accountId: String?) {
        _filters.update { it.copy(dailyExpenseAccountFilter = accountId?.takeIf { id -> id.isNotBlank() }) }
    }

    fun updateDailyExpenseTagFilter(tag: String?) {
        _filters.update { it.copy(dailyExpenseTagFilter = tag?.takeIf { t -> t.isNotBlank() }) }
    }

    fun setDailyLedgerViewMode(mode: DailyLedgerViewMode) {
        _filters.update { it.copy(dailyLedgerViewMode = mode) }
    }

    fun setSelectedCalendarDateIso(dateIso: String) {
        if (DailyExpenseEngine.parseLocalDate(dateIso) != null) {
            _filters.update { it.copy(selectedCalendarDateIso = dateIso) }
        }
    }

    fun clearDailyExpenseFilters() {
        _filters.update {
            it.copy(
                dailyExpenseSearchQuery = "",
                dailyExpenseCategoryFilter = null,
                dailyExpensePaymentFilter = null,
                dailyExpenseAccountFilter = null,
                dailyExpenseTagFilter = null
            )
        }
    }

    /**
     * 從統計頁／帳戶頁點擊分類、帳戶或專案標籤下鑽回「明細」分頁，精準帶入對應篩選條件。
     */
    fun drillDownToDailyList(
        category: String? = null,
        accountId: String? = null,
        tag: String? = null
    ) {
        _filters.update {
            it.copy(
                dailyLedgerViewMode = DailyLedgerViewMode.LIST,
                dailyExpenseSearchQuery = "",
                dailyExpenseCategoryFilter = category,
                dailyExpensePaymentFilter = null,
                dailyExpenseAccountFilter = accountId,
                dailyExpenseTagFilter = tag
            )
        }
    }

    /**
     * 當使用者從 AI 小精靈點擊聯動分期卡片時，清除可能遮蔽該筆項目的搜尋與銀行／狀態篩選條件。
     */
    fun clearLedgerFiltersForFocus() {
        _filters.update {
            it.copy(
                ledgerSubTab = LedgerSubTab.INSTALLMENTS,
                searchQuery = "",
                selectedBank = null,
                statusFilter = LedgerStatusFilter.ALL
            )
        }
    }

    /**
     * 從圓夢小精靈互動晶片或亮點卡跳轉記帳主分頁時，切回明細檢視並重設當月未篩選狀態，避免目標遭舊篩選隱藏。
     */
    fun focusDailyExpensesFromAi() {
        _filters.update {
            it.copy(
                ledgerSubTab = LedgerSubTab.DAILY_EXPENSES,
                dailyLedgerViewMode = DailyLedgerViewMode.LIST,
                selectedExpenseMonth = YearMonth.now(),
                dailyExpenseSearchQuery = "",
                dailyExpenseCategoryFilter = null,
                dailyExpensePaymentFilter = null,
                dailyExpenseAccountFilter = null,
                dailyExpenseTagFilter = null
            )
        }
    }

    fun dismissSyncError() {
        _syncError.value = null
    }

    fun dismissCelebration() {
        _celebrationQueue.update { queue -> if (queue.size <= 1) emptyList() else queue.drop(1) }
    }

    private fun enqueueCelebrations(events: List<CelebrationEvent>) {
        if (events.isEmpty()) return
        _celebrationQueue.update { it + events }
    }

    fun previewCelebration(mode: CelebrationMode) {
        val sample = uiState.value.installments.firstOrNull()
        val itemName = sample?.itemName ?: "MacBook Pro 14\""
        val bankName = sample?.bankName ?: "玉山銀行"
        val totalPeriods = sample?.totalPeriods ?: 12
        val totalAmount = sample?.totalAmount ?: 54000L
        val amountPerPeriod = sample?.amountPerPeriod ?: 4500L
        val paidPeriods = when (mode) {
            CelebrationMode.NEW_INSTALLMENT -> 0
            CelebrationMode.SINGLE_PERIOD -> (totalPeriods / 2).coerceIn(1, totalPeriods)
            CelebrationMode.PAID_OFF -> totalPeriods
        }
        enqueueCelebrations(
            listOf(
                CelebrationEvent(
                    mode = mode,
                    itemName = itemName,
                    bankName = bankName,
                    totalPeriods = totalPeriods,
                    paidPeriods = paidPeriods,
                    amountPerPeriod = amountPerPeriod,
                    totalAmount = totalAmount
                )
            )
        )
    }

    fun saveInstallment(item: InstallmentItem, isNew: Boolean, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val normalizedCategory = InstallmentCategory.normalizeForStorage(item.category)
            val safeTotalPeriods = item.totalPeriods.coerceIn(1, 360)
            val safePerPeriod = item.amountPerPeriod.coerceAtLeast(0L)
            val safeFirstPeriod = if (item.firstPeriodAmount > 0L) item.firstPeriodAmount else safePerPeriod
            val matchedBank = AutoSettlementEngine.findBankSetting(
                item.bankName,
                uiState.value.bankSettings
            )
            val effectiveDueDay = AutoSettlementEngine.effectiveDueDay(item.billingDay, matchedBank)
            val initialProgress = if (isNew && item.lastAutoSettledCycle == null) {
                AutoSettlementEngine.calculateInitialProgress(
                    purchaseDateStr = item.purchaseDate,
                    totalPeriods = safeTotalPeriods,
                    bankSetting = matchedBank,
                    fallbackBillingDay = effectiveDueDay
                )
            } else {
                null
            }
            val safeRemaining = (initialProgress?.remainingPeriods ?: item.remainingPeriods)
                .coerceIn(0, safeTotalPeriods)
            val normalizedBase = item.copy(
                id = item.id.ifBlank { "inst_${UUID.randomUUID().toString().replace("-", "").take(12)}" },
                totalPeriods = safeTotalPeriods,
                remainingPeriods = safeRemaining,
                amountPerPeriod = safePerPeriod,
                firstPeriodAmount = safeFirstPeriod,
                interestRate = item.interestRate.coerceIn(0.0, 100.0),
                billingDay = effectiveDueDay,
                category = normalizedCategory,
                updatedAt = now,
                createdAt = if (isNew) now else item.createdAt
            )
            val safeCycle = initialProgress?.lastAutoSettledCycle
                ?: AutoSettlementEngine.safeCycleBaseline(normalizedBase, matchedBank)
            val normalized = normalizedBase.copy(lastAutoSettledCycle = safeCycle)
            if (InstallmentCategory.isCustom(normalizedCategory)) {
                preferencesRepository.addCustomCategory(normalizedCategory)
            }
            val result = repository.upsertInstallment(currentUid, normalized, isNew = isNew)
            result.onFailure {
                CrashReporter.recordNonFatal("SaveInstallment", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
            if (isNew) {
                enqueueCelebrations(
                    listOf(
                        CelebrationEvent(
                            mode = CelebrationMode.NEW_INSTALLMENT,
                            itemName = normalized.itemName,
                            bankName = normalized.bankName,
                            totalPeriods = normalized.totalPeriods,
                            paidPeriods = normalized.paidPeriods,
                            amountPerPeriod = normalized.currentPeriodAmount,
                            totalAmount = normalized.totalPayableAmount
                        )
                    )
                )
            }
            onSaved()
        }
    }

    fun importInstallments(items: List<InstallmentItem>, onImported: (Int) -> Unit) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            val normalizedItems = items.map { item ->
                val normCat = InstallmentCategory.normalizeForStorage(item.category)
                if (InstallmentCategory.isCustom(normCat)) {
                    preferencesRepository.addCustomCategory(normCat)
                }
                item.copy(category = normCat)
            }
            val res = repository.upsertInstallments(currentUid, normalizedItems)
            res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
            onImported(normalizedItems.size)
        }
    }

    fun adjustRemainingPeriods(item: InstallmentItem, delta: Int) {
        val nextRemaining = (item.remainingPeriods + delta).coerceIn(0, item.totalPeriods)
        if (nextRemaining == item.remainingPeriods) return
        viewModelScope.launch {
            val matchedBank = AutoSettlementEngine.findBankSetting(
                item.bankName,
                uiState.value.bankSettings
            )
            val updatedBase = item.copy(
                remainingPeriods = nextRemaining,
                billingDay = AutoSettlementEngine.effectiveDueDay(item.billingDay, matchedBank),
                updatedAt = System.currentTimeMillis()
            )
            val safeCycle = AutoSettlementEngine.safeCycleBaseline(updatedBase, matchedBank)
            val updated = updatedBase.copy(lastAutoSettledCycle = safeCycle)
            val res = repository.upsertInstallment(currentUid, updated, isNew = false)
            res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
            if (delta < 0) {
                val mode = if (nextRemaining == 0) {
                    CelebrationMode.PAID_OFF
                } else {
                    CelebrationMode.SINGLE_PERIOD
                }
                enqueueCelebrations(
                    listOf(
                        CelebrationEvent(
                            mode = mode,
                            itemName = updated.itemName,
                            bankName = updated.bankName,
                            totalPeriods = updated.totalPeriods,
                            paidPeriods = updated.paidPeriods,
                            amountPerPeriod = updated.currentPeriodAmount,
                            totalAmount = updated.totalPayableAmount
                        )
                    )
                )
            }
        }
    }

    fun deleteInstallment(itemId: String) {
        viewModelScope.launch {
            val res = repository.deleteInstallment(currentUid, itemId)
            res.onSuccess {
                preferencesRepository.removeScheduledBillOverridesForSource(ScheduledBillKind.INSTALLMENT, itemId)
            }.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
        }
    }

    fun saveBankSetting(setting: BankSetting, isNew: Boolean) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val normalized = setting.copy(
                id = setting.id.ifBlank { "bank_${UUID.randomUUID().toString().replace("-", "").take(12)}" },
                statementClosingDay = setting.statementClosingDay.coerceIn(1, 31),
                paymentDueDay = setting.paymentDueDay.coerceIn(1, 31),
                updatedAt = now,
                createdAt = if (isNew) now else setting.createdAt
            )
            val res = repository.upsertBankSetting(currentUid, normalized, isNew = isNew)
            res.onSuccess {
                // 使用者主動新增或重新設定該銀行時，解除先前的「已刪除隱藏」標記
                val bankKey = StatementReconciliationEngine.normalizeBankKey(normalized.bankName)
                if (bankKey.isNotBlank()) {
                    preferencesRepository.removeDismissedUnconfiguredBankKey(bankKey)
                }
            }.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }

            // 若該銀行已綁定「信用卡常態愛心捐款」，同步將該些捐款的扣款日更新為最新銀行信用卡繳款日
            val affectedCharityDonations = uiState.value.charityDonations
                .filter { donation ->
                    donation.isRecurring &&
                        donation.paymentMethod == io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod.CREDIT_CARD &&
                        donation.bankName.trim().equals(normalized.bankName.trim(), ignoreCase = true) &&
                        donation.deductionDay != normalized.paymentDueDay
                }
                .map { donation ->
                    donation.copy(
                        deductionDay = normalized.paymentDueDay,
                        updatedAt = now
                    )
                }
            if (affectedCharityDonations.isNotEmpty()) {
                repository.upsertCharityDonations(currentUid, affectedCharityDonations)
            }
        }
    }

    fun deleteBankSetting(settingId: String) {
        viewModelScope.launch {
            val targetBankName = uiState.value.bankSettings
                .firstOrNull { it.id == settingId }
                ?.bankName
                .orEmpty()
            val res = repository.deleteBankSetting(currentUid, settingId)
            res.onSuccess {
                // 刪除銀行後記錄正規化鍵值，避免它再次跳回「尚待設定結帳日」提醒區
                val bankKey = StatementReconciliationEngine.normalizeBankKey(targetBankName)
                if (bankKey.isNotBlank()) {
                    preferencesRepository.addDismissedUnconfiguredBankKey(bankKey)
                }
            }.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
        }
    }

    fun saveMortgage(loan: MortgageLoan, isNew: Boolean, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val safeMonths = loan.totalMonths.coerceIn(
                MortgageAmortizationEngine.MIN_MONTHS,
                MortgageAmortizationEngine.MAX_MONTHS
            )
            val safeGrace = loan.gracePeriodMonths.coerceIn(0, (safeMonths - 1).coerceAtLeast(0))
            val normalized = loan.copy(
                id = loan.id.ifBlank { "mort_${UUID.randomUUID().toString().replace("-", "").take(12)}" },
                loanName = loan.loanName.trim().take(120),
                bankName = loan.bankName.trim().take(60),
                principalAmount = loan.principalAmount.coerceIn(1L, MortgageAmortizationEngine.MAX_PRINCIPAL),
                totalMonths = safeMonths,
                gracePeriodMonths = safeGrace,
                paymentDay = loan.paymentDay.coerceIn(1, 31),
                initialAnnualRate = loan.initialAnnualRate.coerceIn(0.0, 30.0),
                rateSegments = loan.rateSegments.sortedBy { it.effectiveFromPeriod },
                prepayments = loan.prepayments.sortedBy { it.targetPeriod },
                paymentOverrides = loan.paymentOverrides.sortedBy { it.period },
                bankActualMonthlyPayment = loan.bankActualMonthlyPayment?.takeIf { it > 0L },
                notes = loan.notes.trim().take(500),
                createdAt = if (isNew) now else loan.createdAt,
                updatedAt = now
            )
            val res = repository.upsertMortgage(currentUid, normalized, isNew = isNew)
            res.onFailure {
                CrashReporter.recordNonFatal("SaveMortgage", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
            if (isNew) {
                val schedule = MortgageAmortizationEngine.calculateSchedule(normalized)
                enqueueCelebrations(
                    listOf(
                        CelebrationEvent(
                            mode = CelebrationMode.NEW_INSTALLMENT,
                            itemName = normalized.loanName,
                            bankName = normalized.bankName,
                            totalPeriods = normalized.totalMonths,
                            paidPeriods = schedule.paidPeriods,
                            // 尚未撥款之計畫於慶祝卡仍顯示預計首期月付金，避免誤顯示 $0
                            amountPerPeriod = schedule.upcomingPeriodPayment,
                            totalAmount = normalized.principalAmount,
                            isCastleTheme = true,
                            beforeProgress = 0f,
                            afterProgress = schedule.ownershipProgress
                        )
                    )
                )
            }
            onSaved()
        }
    }

    fun deleteMortgage(loanId: String) {
        viewModelScope.launch {
            val res = repository.deleteMortgage(currentUid, loanId)
            res.onSuccess {
                preferencesRepository.removeScheduledBillOverridesForSource(ScheduledBillKind.MORTGAGE, loanId)
            }.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
        }
    }

    fun importMortgages(loans: List<MortgageLoan>, onImported: (Int) -> Unit = {}) {
        if (loans.isEmpty()) return
        viewModelScope.launch {
            val res = repository.upsertMortgages(currentUid, loans)
            res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
            onImported(loans.size)
        }
    }

    fun addMortgagePrepayment(loan: MortgageLoan, prepayment: MortgagePrepayment, onSaved: () -> Unit = {}) {
        val nextPrepayment = prepayment.copy(
            id = prepayment.id.ifBlank { "pre_${UUID.randomUUID().toString().replace("-", "").take(10)}" }
        )
        val beforeProgress = MortgageAmortizationEngine.calculateSchedule(loan).ownershipProgress
        val updated = loan.copy(prepayments = (loan.prepayments + nextPrepayment).sortedBy { it.targetPeriod })
        saveMortgage(updated, isNew = false) {
            val schedule = MortgageAmortizationEngine.calculateSchedule(updated)
            enqueueCelebrations(
                listOf(
                    CelebrationEvent(
                        mode = if (schedule.isPaidOff) CelebrationMode.PAID_OFF else CelebrationMode.SINGLE_PERIOD,
                        itemName = updated.loanName,
                        bankName = updated.bankName,
                        totalPeriods = schedule.actualPayoffPeriods,
                        paidPeriods = schedule.paidPeriods.coerceAtLeast(1),
                        amountPerPeriod = nextPrepayment.amount,
                        totalAmount = updated.principalAmount,
                        isCastleTheme = true,
                        beforeProgress = beforeProgress,
                        afterProgress = schedule.ownershipProgress
                    )
                )
            )
            onSaved()
        }
    }

    fun removeMortgagePrepayment(loan: MortgageLoan, prepaymentId: String) {
        val updated = loan.copy(prepayments = loan.prepayments.filterNot { it.id == prepaymentId })
        saveMortgage(updated, isNew = false)
    }

    fun upsertMortgageRateSegment(loan: MortgageLoan, segment: MortgageRateSegment, onSaved: () -> Unit = {}) {
        val segId = segment.id.ifBlank { "rate_${UUID.randomUUID().toString().replace("-", "").take(10)}" }
        val cleaned = segment.copy(id = segId)
        // 資料層二次防呆：拒絕寫入與既有段落（或第 1 期起始利率）完全相同的期數與年利率
        if (loan.hasDuplicateRateSegment(cleaned.effectiveFromPeriod, cleaned.annualRatePercent, excludeSegmentId = segId)) {
            return
        }
        val nextList = (loan.rateSegments.filterNot { it.id == segId } + cleaned)
            .sortedBy { it.effectiveFromPeriod }
        saveMortgage(loan.copy(rateSegments = nextList), isNew = false, onSaved = onSaved)
    }

    fun removeMortgageRateSegment(loan: MortgageLoan, segmentId: String) {
        val updated = loan.copy(rateSegments = loan.rateSegments.filterNot { it.id == segmentId })
        saveMortgage(updated, isNew = false)
    }

    fun updateMortgageBankReconciliation(
        loan: MortgageLoan,
        bankActualMonthlyPayment: Long?,
        periodOverride: MortgagePaymentOverride?,
        removePeriodOverrideFor: Int? = null,
        onSaved: () -> Unit = {}
    ) {
        val nextOverrides = loan.paymentOverrides
            .filterNot { ov ->
                ov.period == periodOverride?.period || ov.period == removePeriodOverrideFor
            }
            .let { list -> if (periodOverride != null) list + periodOverride else list }
            .sortedBy { it.period }
        val updated = loan.copy(
            bankActualMonthlyPayment = bankActualMonthlyPayment?.takeIf { it > 0L },
            paymentOverrides = nextOverrides
        )
        saveMortgage(updated, isNew = false, onSaved = onSaved)
    }

    /**
     * Phase 3 缺口補齊回寫：記錄房貸綁約月數與違約金比率（同步 Room + Firestore）。
     */
    fun updateMortgageLockIn(
        loanId: String,
        lockInPeriodMonths: Int?,
        earlyPrepaymentPenaltyRate: Double
    ) {
        val target = uiState.value.mortgages.firstOrNull { it.id == loanId } ?: return
        val updated = target.copy(
            lockInPeriodMonths = lockInPeriodMonths?.coerceIn(0, 240),
            earlyPrepaymentPenaltyRate = earlyPrepaymentPenaltyRate.coerceIn(0.0, 20.0),
            lockInConfirmed = true
        )
        saveMortgage(updated, isNew = false)
    }

    /**
     * Phase 3 缺口補齊回寫：記錄分期項目是否確認為真 0 利率（同步 Room + Firestore）。
     */
    fun updateInstallmentZeroAprConfirmation(
        itemId: String,
        isTrueZeroApr: Boolean,
        handlingFeeAmount: Long = 0L
    ) {
        val target = uiState.value.installments.firstOrNull { it.id == itemId } ?: return
        val updated = target.copy(
            trueZeroAprConfirmed = isTrueZeroApr,
            handlingFeeAmount = handlingFeeAmount.coerceAtLeast(0L)
        )
        saveInstallment(updated, isNew = false)
    }

    /**
     * 一鍵重設 AI 陪跑學習歷程：清除本地 Room 與雲端 Firestore 互動紀錄／畫像，
     * 同時完整保留今日已使用的分析次數與語錄池，避免重設學習導致當日配額歸零。
     */
    fun resetAiLearning(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.resetAiLearning(currentUid)
            res.onFailure {
                CrashReporter.recordNonFatal("ResetAiLearning", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
            onComplete()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { preferencesRepository.setLanguage(language) }
    }

    fun setDynamicColorEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDynamicColorEnabled(enabled) }
    }

    fun setLatinFont(font: LatinFontOption) {
        viewModelScope.launch { preferencesRepository.setLatinFont(font) }
    }

    fun setCjkFont(font: CjkFontOption) {
        viewModelScope.launch { preferencesRepository.setCjkFont(font) }
    }

    fun setGlobalReminderEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setGlobalReminderEnabled(enabled) }
    }

    /**
     * 更新工具箱全域多選提醒時機（前 3 天／前 1 天／當天），交由 DataStore 持久化。
     */
    fun setReminderLeadDays(days: Set<ReminderLeadDay>) {
        if (days.isEmpty()) return
        viewModelScope.launch { preferencesRepository.setReminderLeadDays(days) }
    }

    /**
     * 更新工具箱每日提醒時間（24 小時制時／分），交由 DataStore 持久化並由 MainActivity 同步重排 WorkManager。
     */
    fun setReminderTime(hour: Int, minute: Int) {
        viewModelScope.launch { preferencesRepository.setReminderTime(hour, minute) }
    }

    fun addCustomCategory(name: String) {
        viewModelScope.launch { preferencesRepository.addCustomCategory(name) }
    }

    fun removeCustomCategory(name: String) {
        viewModelScope.launch { preferencesRepository.removeCustomCategory(name) }
    }

    fun setAutoCheckUpdates(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoCheckUpdates(enabled) }
    }

    fun setIncludeMortgagesInDashboard(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setIncludeMortgagesInDashboard(enabled) }
    }

    fun setIncludeDonationsInDashboard(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setIncludeDonationsInDashboard(enabled) }
    }

    /**
     * 新增或更新愛心公益捐款紀錄（自動正規化金額、扣款日、狀態與起迄區間，並同步本地與雲端）。
     */
    fun saveCharityDonation(
        donation: CharityDonation,
        isNew: Boolean,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val safeStatus = when (donation.kind) {
                CharityDonationKind.ONE_TIME -> CharityDonationStatus.COMPLETED
                CharityDonationKind.RECURRING -> if (donation.status == CharityDonationStatus.PAUSED) {
                    CharityDonationStatus.PAUSED
                } else {
                    CharityDonationStatus.ACTIVE
                }
            }
            val trimmedBank = donation.bankName.trim().take(60)
            val effectiveDeductionDay = if (donation.kind == CharityDonationKind.RECURRING) {
                CharityDonationEngine.resolveBankLinkedDeductionDay(
                    paymentMethod = donation.paymentMethod,
                    bankName = trimmedBank,
                    fallbackDeductionDay = donation.deductionDay,
                    bankSettings = uiState.value.bankSettings
                )
            } else {
                donation.deductionDay.coerceIn(1, 31)
            }
            val safeCustomMonths = if (donation.kind == CharityDonationKind.RECURRING &&
                donation.frequency == io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency.CUSTOM_MONTHS
            ) {
                val fallbackMonth = CharityDonationEngine.parseLocalDate(donation.startDate)?.monthValue
                    ?: java.time.LocalDate.now().monthValue
                CharityDonationEngine.effectiveCustomMonths(donation, fallbackMonth)
            } else {
                emptyList()
            }
            val normalized = donation.copy(
                id = donation.id.ifBlank { "chr_${UUID.randomUUID().toString().replace("-", "").take(12)}" },
                organizationName = donation.organizationName.trim().take(120),
                amount = donation.amount.coerceIn(1L, CharityDonationEngine.MAX_AMOUNT),
                deductionDay = effectiveDeductionDay,
                status = safeStatus,
                pausedSince = if (safeStatus == CharityDonationStatus.PAUSED) donation.pausedSince else null,
                bankName = trimmedBank,
                customMonths = safeCustomMonths,
                notes = donation.notes.trim().take(500),
                reminderEnabled = if (donation.kind == CharityDonationKind.RECURRING) donation.reminderEnabled else false,
                createdAt = if (isNew) now else donation.createdAt,
                updatedAt = now
            )
            val res = repository.upsertCharityDonation(currentUid, normalized, isNew = isNew)
            res.onFailure {
                CrashReporter.recordNonFatal("SaveCharityDonation", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
            onSaved()
        }
    }

    /**
     * 調整常態定額捐款金額：保留既有歷史金額紀錄，僅從指定的生效年月起套用新金額。
     */
    fun adjustCharityDonationAmount(
        donation: CharityDonation,
        newAmount: Long,
        effectiveYearMonth: YearMonth,
        note: String = "",
        onSaved: () -> Unit = {}
    ) {
        val updated = CharityDonationEngine.applyAmountAdjustment(
            donation = donation,
            newAmount = newAmount,
            effectiveYearMonth = effectiveYearMonth,
            note = note
        )
        saveCharityDonation(updated, isNew = false, onSaved = onSaved)
    }

    /**
     * 切換常態定額捐款的「暫停／重啟」狀態，並完整保留暫停區間紀錄避免過去捐款被抹除。
     */
    fun togglePauseCharityDonation(
        donation: CharityDonation,
        onToggled: (isNowPaused: Boolean) -> Unit = {}
    ) {
        if (!donation.isRecurring) return
        val isNowPaused = donation.status != CharityDonationStatus.PAUSED
        val updated = if (isNowPaused) {
            CharityDonationEngine.pauseDonation(donation)
        } else {
            CharityDonationEngine.resumeDonation(donation)
        }
        saveCharityDonation(updated, isNew = false) {
            onToggled(isNowPaused)
        }
    }

    fun deleteCharityDonation(donationId: String) {
        viewModelScope.launch {
            val res = repository.deleteCharityDonation(currentUid, donationId)
            res.onSuccess {
                preferencesRepository.removeScheduledBillOverridesForSource(ScheduledBillKind.CHARITY, donationId)
            }.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
        }
    }

    fun importCharityDonations(donations: List<CharityDonation>, onImported: (Int) -> Unit = {}) {
        if (donations.isEmpty()) return
        viewModelScope.launch {
            val res = repository.upsertCharityDonations(currentUid, donations)
            res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
            onImported(donations.size)
        }
    }

    fun setIncludeBonusInBurdenRatio(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setIncludeBonusInBurdenRatio(enabled) }
    }

    /**
     * 新增或更新單筆收入紀錄（每月固定收入／單筆不定期獎金），並自動正規化欄位與同步自訂收入類別。
     */
    fun saveIncomeRecord(
        record: IncomeRecord,
        isNew: Boolean,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val normalizedCategory = IncomeCategory.normalizeForStorage(record.category)
            val normalized = record.copy(
                id = record.id.ifBlank { "inc_${UUID.randomUUID().toString().replace("-", "").take(12)}" },
                title = record.title.trim().take(120),
                amount = record.amount.coerceIn(1L, IncomeEngine.MAX_AMOUNT),
                kind = record.kind,
                category = normalizedCategory,
                receivedDate = record.receivedDate.takeIf { IncomeEngine.parseLocalDateOrNull(it) != null }
                    ?: IncomeEngine.todayIsoString(),
                active = if (record.kind == IncomeKind.FIXED_MONTHLY) record.active else true,
                accountId = record.accountId.trim().take(128),
                counterpartyName = record.counterpartyName.trim().take(60),
                counterpartyBank = record.counterpartyBank.trim().take(60),
                notes = record.notes.trim().take(500),
                createdAt = if (isNew) now else record.createdAt,
                updatedAt = now
            )
            if (IncomeCategory.isCustom(normalizedCategory)) {
                preferencesRepository.addCustomIncomeCategory(normalizedCategory)
            }
            val res = repository.upsertIncomeRecord(currentUid, normalized, isNew = isNew)
            res.onFailure {
                CrashReporter.recordNonFatal("SaveIncomeRecord", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
            onSaved()
        }
    }

    /**
     * 快速切換每月固定收入的啟用／暫停狀態（例如暫時停掉打工兼職時，保留紀錄但不計入目前月收入）。
     */
    fun toggleIncomeRecordActive(record: IncomeRecord, active: Boolean) {
        if (!record.isFixedMonthly) return
        saveIncomeRecord(record.copy(active = active), isNew = false)
    }

    /**
     * 儲存固定收入在單一月份（cycleYearMonth）的實際入帳日覆寫，不影響其他月份的預設入帳日。
     * 若名稱／金額／分類／帳戶／備註同時有修改，也會一併更新主紀錄（保留原預設 receivedDate）。
     */
    fun saveFixedIncomeMonthlyAdjustment(
        originalRecord: IncomeRecord,
        updatedRecord: IncomeRecord,
        cycleYearMonth: String,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val cycleYm = DailyExpenseEngine.parseYearMonth(cycleYearMonth)
            val defaultDay = DailyExpenseEngine.parseLocalDate(originalRecord.receivedDate)?.dayOfMonth ?: 1
            val defaultDateIso = cycleYm?.let {
                DailyExpenseEngine.effectiveDayDate(it, defaultDay).toString()
            }
            val nextDateIso = updatedRecord.receivedDate.takeIf { DailyExpenseEngine.parseLocalDate(it) != null }
                ?: defaultDateIso
                ?: originalRecord.receivedDate
            if (defaultDateIso != null && nextDateIso == defaultDateIso) {
                preferencesRepository.setFixedIncomeDateOverride(originalRecord.id, cycleYearMonth, null)
            } else {
                preferencesRepository.setFixedIncomeDateOverride(originalRecord.id, cycleYearMonth, nextDateIso)
            }

            val hasMasterFieldChanges = updatedRecord.title.trim() != originalRecord.title.trim() ||
                updatedRecord.amount != originalRecord.amount ||
                !IncomeCategory.isSameCategory(updatedRecord.category, originalRecord.category) ||
                updatedRecord.accountId.trim() != originalRecord.accountId.trim() ||
                updatedRecord.notes.trim() != originalRecord.notes.trim() ||
                updatedRecord.counterpartyName.trim() != originalRecord.counterpartyName.trim() ||
                updatedRecord.counterpartyBank.trim() != originalRecord.counterpartyBank.trim()
            if (hasMasterFieldChanges) {
                saveIncomeRecord(
                    record = updatedRecord.copy(receivedDate = originalRecord.receivedDate),
                    isNew = false,
                    onSaved = onSaved
                )
            } else {
                onSaved()
            }
        }
    }

    /** 清除單筆固定收入於指定月份的入帳日覆寫，恢復原預設入帳日。 */
    fun resetFixedIncomeDateOverride(incomeId: String, cycleYearMonth: String) {
        viewModelScope.launch {
            preferencesRepository.setFixedIncomeDateOverride(incomeId, cycleYearMonth, null)
        }
    }

    /** 儲存自動帶入帳單在單一月份的編輯覆寫（日期／金額／扣款帳戶／備註／略過）。 */
    fun saveScheduledBillOverride(
        bill: ProjectedScheduledBill,
        override: ScheduledBillMonthlyOverride,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            preferencesRepository.setScheduledBillOverride(
                overrideKey = bill.overrideKey,
                override = override.takeUnless { it.isEmpty }
            )
            onSaved()
        }
    }

    /** 清除自動帶入帳單於單一月份的覆寫，恢復系統預設試算。 */
    fun resetScheduledBillOverride(
        overrideKey: String,
        onReset: () -> Unit = {}
    ) {
        viewModelScope.launch {
            preferencesRepository.setScheduledBillOverride(overrideKey, null)
            onReset()
        }
    }

    /** 還原 JSON 備份時合併自動帶入帳單覆寫與固定收入入帳日覆寫。 */
    fun importMonthlyProjectionOverrides(
        fixedIncomeDateOverrides: Map<String, String>,
        scheduledBillOverrides: Map<String, ScheduledBillMonthlyOverride>
    ) {
        viewModelScope.launch {
            if (fixedIncomeDateOverrides.isNotEmpty()) {
                preferencesRepository.mergeFixedIncomeDateOverrides(fixedIncomeDateOverrides)
            }
            if (scheduledBillOverrides.isNotEmpty()) {
                preferencesRepository.mergeScheduledBillOverrides(scheduledBillOverrides)
            }
        }
    }

    fun deleteIncomeRecord(recordId: String) {
        viewModelScope.launch {
            val res = repository.deleteIncomeRecord(currentUid, recordId)
            res.onSuccess {
                preferencesRepository.removeFixedIncomeDateOverridesForIncome(recordId)
            }.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
        }
    }

    fun restoreIncomeRecord(record: IncomeRecord) {
        viewModelScope.launch {
            val res = repository.upsertIncomeRecord(currentUid, record, isNew = true)
            res.onFailure {
                CrashReporter.recordNonFatal("RestoreIncomeRecord", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
        }
    }

    fun addCustomIncomeCategory(rawName: String) {
        val cleaned = rawName.trim().take(IncomeCategory.MAX_CATEGORY_LENGTH)
        if (!IncomeCategory.isCustom(cleaned)) return
        viewModelScope.launch {
            preferencesRepository.addCustomIncomeCategory(cleaned)
        }
    }

    /**
     * 重新命名自訂收入類別，並原子性地連帶更新所有引用舊類別名稱的收入紀錄。
     */
    fun renameCustomIncomeCategory(oldName: String, newName: String) {
        val cleanedOld = oldName.trim()
        val cleanedNew = newName.trim().take(IncomeCategory.MAX_CATEGORY_LENGTH)
        if (cleanedOld.isEmpty() || !IncomeCategory.isCustom(cleanedNew)) return
        viewModelScope.launch {
            preferencesRepository.renameCustomIncomeCategory(cleanedOld, cleanedNew)
            val affected = IncomeEngine.recordsAffectedByCategoryRename(
                records = uiState.value.incomeRecords,
                oldCategory = cleanedOld,
                newCategory = cleanedNew
            )
            if (affected.isNotEmpty()) {
                val res = repository.upsertIncomeRecords(currentUid, affected)
                res.onFailure {
                    CrashReporter.recordNonFatal("RenameCustomIncomeCategory", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }
        }
    }

    /**
     * 刪除自訂收入類別，並安全將引用此類別的歷史收入紀錄歸類回預設「其他收入」，不遺失任何金額。
     */
    fun removeCustomIncomeCategory(name: String) {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            preferencesRepository.removeCustomIncomeCategory(cleaned)
            val affected = IncomeEngine.recordsAffectedByCategoryDelete(
                records = uiState.value.incomeRecords,
                deletedCategory = cleaned
            )
            if (affected.isNotEmpty()) {
                val res = repository.upsertIncomeRecords(currentUid, affected)
                res.onFailure {
                    CrashReporter.recordNonFatal("DeleteCustomIncomeCategory", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }
        }
    }

    fun importIncomeRecords(
        records: List<IncomeRecord>,
        customCategories: List<String> = emptyList(),
        onImported: (Int) -> Unit = {}
    ) {
        if (records.isEmpty() && customCategories.isEmpty()) return
        viewModelScope.launch {
            val allCustomCats = buildList {
                addAll(customCategories)
                records.forEach { add(it.category) }
            }
            if (allCustomCats.isNotEmpty()) {
                preferencesRepository.mergeCustomIncomeCategories(allCustomCats)
            }
            if (records.isNotEmpty()) {
                val res = repository.upsertIncomeRecords(currentUid, records)
                res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
            }
            onImported(records.size)
        }
    }

    fun setIncludeDailyExpensesInDashboard(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setIncludeDailyExpensesInDashboard(enabled) }
    }

    fun setMonthlyDailyBudget(amount: Long?) {
        viewModelScope.launch { preferencesRepository.setMonthlyDailyBudget(amount) }
    }

    /**
     * 新增或編輯單筆日常支出：自動正規化金額、主分類／子分類、帳戶歸屬、標籤、發票號碼與信用卡銀行歸戶，
     * 並記住此次選用的帳戶與付款方式，讓下次開啟記一筆計算機時自動預帶。
     */
    fun saveDailyExpense(
        expense: DailyExpense,
        isNew: Boolean,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val normalizedCategory = DailyExpenseCategory.normalizeForStorage(expense.category)
            val safeDate = expense.expenseDate.takeIf { DailyExpenseEngine.parseLocalDate(it) != null }
                ?: DailyExpenseEngine.todayIsoString()
            val safeAccountId = expense.accountId.trim().take(128)
            val matchedAccount = uiState.value.bookkeepingAccounts.firstOrNull { it.id == safeAccountId }
            val resolvedMethod = matchedAccount?.type?.toDefaultPaymentMethod() ?: expense.paymentMethod
            val safeBank = when (resolvedMethod) {
                DailyPaymentMethod.CREDIT_CARD -> {
                    val cardLinkedBank = matchedAccount?.linkedBankName.orEmpty().trim()
                    if (cardLinkedBank.isNotEmpty()) {
                        cardLinkedBank.take(60)
                    } else {
                        expense.bankName.trim().take(60)
                    }
                }
                DailyPaymentMethod.MOBILE_PAY,
                DailyPaymentMethod.BANK_TRANSFER -> {
                    expense.bankName.trim().ifBlank { matchedAccount?.linkedBankName.orEmpty().trim() }.take(60)
                }
                else -> ""
            }
            val safeSubcategory = DailySubcategoryPresets.normalizeSubcategory(expense.subcategory)
            val safeTags = DailyTagNormalizer.normalizeTags(expense.tags)
            val safeInvoice = expense.invoiceNumber.trim().uppercase().take(20)
            val safeBillingCycle = if (resolvedMethod == DailyPaymentMethod.CREDIT_CARD) {
                FinancialSummaryCalculator.normalizeBillingCycle(expense.billingCycle)
            } else {
                null
            }
            val sanitizedAmount = DailyExpenseEngine.sanitizeSignedAmount(expense.amount)
            if (sanitizedAmount == 0L) return@launch
            val safeTransferFee = if (sanitizedAmount > 0L && resolvedMethod.supportsExternalTransfer()) {
                expense.transferFee.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT)
            } else {
                0L
            }
            val normalized = expense.copy(
                id = expense.id.ifBlank { "dexp_${UUID.randomUUID().toString().replace("-", "").take(12)}" },
                title = expense.title.trim().take(120),
                amount = sanitizedAmount,
                category = normalizedCategory,
                subcategory = safeSubcategory,
                paymentMethod = resolvedMethod,
                bankName = safeBank,
                accountId = safeAccountId,
                tags = safeTags,
                invoiceNumber = safeInvoice,
                cardBillSettled = resolvedMethod == DailyPaymentMethod.CREDIT_CARD && expense.cardBillSettled,
                billingCycle = safeBillingCycle,
                transferFee = safeTransferFee,
                counterpartyName = expense.counterpartyName.trim().take(60),
                counterpartyBank = expense.counterpartyBank.trim().take(60),
                expenseDate = safeDate,
                notes = expense.notes.trim().take(500),
                createdAt = if (isNew) now else expense.createdAt,
                updatedAt = now
            )
            if (DailyExpenseCategory.isCustom(normalizedCategory)) {
                preferencesRepository.addCustomExpenseCategory(normalizedCategory)
            }
            if (normalized.accountId.isNotBlank()) {
                preferencesRepository.setLastDailyAccountSelection(
                    accountId = normalized.accountId,
                    paymentMethod = normalized.paymentMethod,
                    bankName = normalized.bankName
                )
            }
            val res = repository.upsertDailyExpense(currentUid, normalized, isNew = isNew)
            res.onFailure {
                CrashReporter.recordNonFatal("SaveDailyExpense", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
            onSaved()
        }
    }

    fun deleteDailyExpense(expenseId: String) {
        viewModelScope.launch {
            val res = repository.deleteDailyExpense(currentUid, expenseId)
            res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
        }
    }

    /** 滑動快速刪除後的 Snackbar「復原」操作，完整還原原本的日常支出紀錄。 */
    fun restoreDailyExpense(expense: DailyExpense) {
        viewModelScope.launch {
            val res = repository.upsertDailyExpense(currentUid, expense, isNew = true)
            res.onFailure {
                CrashReporter.recordNonFatal("RestoreDailyExpense", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
        }
    }

    /** 新增或編輯記帳帳戶（現金／銀行／電子支付／信用卡／投資帳戶）。 */
    fun saveBookkeepingAccount(
        account: BookkeepingAccount,
        isNew: Boolean,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val normalized = account.copy(
                id = account.id.ifBlank { "acct_${UUID.randomUUID().toString().replace("-", "").take(12)}" },
                name = account.name.trim().take(60),
                linkedBankName = if (
                    account.type == BookkeepingAccountType.CREDIT_CARD ||
                    account.type == BookkeepingAccountType.BANK ||
                    account.type == BookkeepingAccountType.E_WALLET
                ) {
                    account.linkedBankName.trim().take(60)
                } else {
                    ""
                },
                initialBalance = account.initialBalance.coerceIn(-1_000_000_000L, 1_000_000_000L),
                sortOrder = account.sortOrder.coerceIn(0, 999),
                createdAt = if (isNew) now else account.createdAt,
                updatedAt = now
            )
            if (normalized.name.isBlank()) return@launch
            val res = repository.upsertBookkeepingAccount(currentUid, normalized, isNew = isNew)
            res.onFailure {
                CrashReporter.recordNonFatal("SaveBookkeepingAccount", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
            onSaved()
        }
    }

    fun deleteBookkeepingAccount(accountId: String) {
        viewModelScope.launch {
            val res = repository.deleteBookkeepingAccount(currentUid, accountId)
            res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
            if (_filters.value.dailyExpenseAccountFilter == accountId) {
                _filters.update { it.copy(dailyExpenseAccountFilter = null) }
            }
        }
    }

    /**
     * 新增或編輯帳戶間轉帳紀錄（含手續費）：
     * 確保轉出與轉入帳戶不重複，轉帳本金只影響雙方餘額、不計入月支出膨脹。
     */
    fun saveAccountTransfer(
        transfer: AccountTransfer,
        isNew: Boolean,
        onSaved: () -> Unit = {}
    ) {
        if (transfer.fromAccountId.isBlank() ||
            transfer.toAccountId.isBlank() ||
            transfer.fromAccountId == transfer.toAccountId
        ) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val safeDate = transfer.transferDate.takeIf { DailyExpenseEngine.parseLocalDate(it) != null }
                ?: DailyExpenseEngine.todayIsoString()
            val normalized = transfer.copy(
                id = transfer.id.ifBlank { "xfer_${UUID.randomUUID().toString().replace("-", "").take(12)}" },
                fromAccountId = transfer.fromAccountId.trim().take(128),
                toAccountId = transfer.toAccountId.trim().take(128),
                amount = transfer.amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
                fee = transfer.fee.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT),
                transferDate = safeDate,
                tags = DailyTagNormalizer.normalizeTags(transfer.tags),
                notes = transfer.notes.trim().take(500),
                createdAt = if (isNew) now else transfer.createdAt,
                updatedAt = now
            )
            val res = repository.upsertAccountTransfer(currentUid, normalized, isNew = isNew)
            res.onFailure {
                CrashReporter.recordNonFatal("SaveAccountTransfer", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
            onSaved()
        }
    }

    fun deleteAccountTransfer(transferId: String) {
        viewModelScope.launch {
            val res = repository.deleteAccountTransfer(currentUid, transferId)
            res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
        }
    }

    /** 滑動快速刪除轉帳後的 Snackbar「復原」操作。 */
    fun restoreAccountTransfer(transfer: AccountTransfer) {
        viewModelScope.launch {
            val res = repository.upsertAccountTransfer(currentUid, transfer, isNew = true)
            res.onFailure {
                CrashReporter.recordNonFatal("RestoreAccountTransfer", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
        }
    }

    fun setCategoryBudget(category: String, amount: Long?) {
        viewModelScope.launch {
            preferencesRepository.setCategoryBudget(category, amount)
        }
    }

    fun addCustomSubcategory(category: String, subcategory: String) {
        viewModelScope.launch {
            preferencesRepository.addCustomSubcategory(category, subcategory)
        }
    }

    fun removeCustomSubcategory(category: String, subcategory: String) {
        viewModelScope.launch {
            preferencesRepository.removeCustomSubcategory(category, subcategory)
        }
    }

    /**
     * 新增或編輯每月固定日常開銷範本；若為新建立且啟用並已達當月入帳日，立即冪等帶入一筆本月日常支出。
     */
    fun saveRecurringExpenseTemplate(
        template: RecurringExpenseTemplate,
        isNew: Boolean,
        onSaved: (autoLoggedCount: Int) -> Unit = {}
    ) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val normalizedCategory = DailyExpenseCategory.normalizeForStorage(template.category)
            val safeStartDate = template.startDate.takeIf { DailyExpenseEngine.parseLocalDate(it) != null }
                ?: DailyExpenseEngine.todayIsoString()
            val safeBank = if (template.paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
                template.bankName.trim().take(60)
            } else {
                ""
            }
            val normalized = template.copy(
                id = template.id.ifBlank { "drec_${UUID.randomUUID().toString().replace("-", "").take(12)}" },
                title = template.title.trim().take(120),
                amount = template.amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
                category = normalizedCategory,
                paymentMethod = template.paymentMethod,
                bankName = safeBank,
                dayOfMonth = template.dayOfMonth.coerceIn(1, 31),
                startDate = safeStartDate,
                active = template.active,
                notes = template.notes.trim().take(500),
                createdAt = if (isNew) now else template.createdAt,
                updatedAt = now
            )
            if (DailyExpenseCategory.isCustom(normalizedCategory)) {
                preferencesRepository.addCustomExpenseCategory(normalizedCategory)
            }
            val res = repository.upsertRecurringExpense(currentUid, normalized, isNew = isNew)
            res.onFailure {
                CrashReporter.recordNonFatal("SaveRecurringExpenseTemplate", it)
                _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
            }
            var autoLogged = 0
            if (normalized.active) {
                val plan = DailyExpenseEngine.planAutoMaterialization(
                    templates = listOf(normalized),
                    existingExpenses = uiState.value.dailyExpenses,
                    targetMonth = YearMonth.now()
                )
                if (plan.newExpenses.isNotEmpty()) {
                    repository.upsertDailyExpenses(currentUid, plan.newExpenses)
                    autoLogged = plan.newExpenses.size
                }
                if (plan.updatedTemplates.isNotEmpty()) {
                    repository.upsertRecurringExpenses(currentUid, plan.updatedTemplates)
                }
            }
            onSaved(autoLogged)
        }
    }

    fun toggleRecurringExpenseActive(template: RecurringExpenseTemplate, active: Boolean) {
        saveRecurringExpenseTemplate(template.copy(active = active), isNew = false)
    }

    fun deleteRecurringExpenseTemplate(templateId: String) {
        viewModelScope.launch {
            val res = repository.deleteRecurringExpense(currentUid, templateId)
            res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
        }
    }

    /**
     * 手動觸發指定月份之固定開銷冪等補帶（可選擇是否忽略入帳日門檻立即帶入整月固定開銷）。
     */
    fun materializeRecurringExpensesForMonth(
        targetMonth: YearMonth = YearMonth.now(),
        ignoreDayCutoff: Boolean = true,
        onCompleted: (Int) -> Unit = {}
    ) {
        viewModelScope.launch {
            val plan = DailyExpenseEngine.planAutoMaterialization(
                templates = uiState.value.recurringExpenseTemplates,
                existingExpenses = uiState.value.dailyExpenses,
                targetMonth = targetMonth,
                ignoreDayCutoff = ignoreDayCutoff
            )
            if (plan.newExpenses.isNotEmpty()) {
                val res = repository.upsertDailyExpenses(currentUid, plan.newExpenses)
                res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
            }
            if (plan.updatedTemplates.isNotEmpty()) {
                val res = repository.upsertRecurringExpenses(currentUid, plan.updatedTemplates)
                res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
            }
            onCompleted(plan.newExpenses.size)
        }
    }

    fun addCustomExpenseCategory(rawName: String) {
        val cleaned = rawName.trim().take(DailyExpenseCategory.MAX_CATEGORY_LENGTH)
        if (!DailyExpenseCategory.isCustom(cleaned)) return
        viewModelScope.launch {
            preferencesRepository.addCustomExpenseCategory(cleaned)
        }
    }

    /**
     * 重新命名自訂日常支出分類，並原子性地連帶更新所有引用舊名稱的日常支出與固定開銷範本。
     */
    fun renameCustomExpenseCategory(oldName: String, newName: String) {
        val cleanedOld = oldName.trim()
        val cleanedNew = newName.trim().take(DailyExpenseCategory.MAX_CATEGORY_LENGTH)
        if (cleanedOld.isEmpty() || !DailyExpenseCategory.isCustom(cleanedNew)) return
        viewModelScope.launch {
            preferencesRepository.renameCustomExpenseCategory(cleanedOld, cleanedNew)
            val affectedExpenses = DailyExpenseEngine.expensesAffectedByCategoryRename(
                expenses = uiState.value.dailyExpenses,
                oldCategory = cleanedOld,
                newCategory = cleanedNew
            )
            if (affectedExpenses.isNotEmpty()) {
                val res = repository.upsertDailyExpenses(currentUid, affectedExpenses)
                res.onFailure {
                    CrashReporter.recordNonFatal("RenameCustomExpenseCategory", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }
            val affectedTemplates = DailyExpenseEngine.templatesAffectedByCategoryRename(
                templates = uiState.value.recurringExpenseTemplates,
                oldCategory = cleanedOld,
                newCategory = cleanedNew
            )
            if (affectedTemplates.isNotEmpty()) {
                val res = repository.upsertRecurringExpenses(currentUid, affectedTemplates)
                res.onFailure {
                    CrashReporter.recordNonFatal("RenameCustomExpenseCategoryTemplates", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }
        }
    }

    /**
     * 刪除自訂日常支出分類，並安全將引用此分類的歷史紀錄與固定開銷歸類回預設「其他日常」。
     */
    fun removeCustomExpenseCategory(name: String) {
        val cleaned = name.trim()
        if (cleaned.isEmpty()) return
        viewModelScope.launch {
            preferencesRepository.removeCustomExpenseCategory(cleaned)
            val affectedExpenses = DailyExpenseEngine.expensesAffectedByCategoryDelete(
                expenses = uiState.value.dailyExpenses,
                deletedCategory = cleaned
            )
            if (affectedExpenses.isNotEmpty()) {
                val res = repository.upsertDailyExpenses(currentUid, affectedExpenses)
                res.onFailure {
                    CrashReporter.recordNonFatal("DeleteCustomExpenseCategory", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }
            val affectedTemplates = DailyExpenseEngine.templatesAffectedByCategoryDelete(
                templates = uiState.value.recurringExpenseTemplates,
                deletedCategory = cleaned
            )
            if (affectedTemplates.isNotEmpty()) {
                val res = repository.upsertRecurringExpenses(currentUid, affectedTemplates)
                res.onFailure {
                    CrashReporter.recordNonFatal("DeleteCustomExpenseCategoryTemplates", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }
        }
    }

    fun importDailyExpensesAndRecurring(
        expenses: List<DailyExpense>,
        templates: List<RecurringExpenseTemplate>,
        customCategories: List<String> = emptyList(),
        monthlyDailyBudget: Long? = null,
        bookkeepingAccounts: List<BookkeepingAccount> = emptyList(),
        accountTransfers: List<AccountTransfer> = emptyList(),
        categoryBudgets: Map<String, Long> = emptyMap(),
        customSubcategories: Map<String, List<String>> = emptyMap(),
        onImported: (Int) -> Unit = {}
    ) {
        if (expenses.isEmpty() &&
            templates.isEmpty() &&
            customCategories.isEmpty() &&
            monthlyDailyBudget == null &&
            bookkeepingAccounts.isEmpty() &&
            accountTransfers.isEmpty() &&
            categoryBudgets.isEmpty() &&
            customSubcategories.isEmpty()
        ) return
        viewModelScope.launch {
            val allCustomCats = buildList {
                addAll(customCategories)
                expenses.forEach { add(it.category) }
                templates.forEach { add(it.category) }
            }
            if (allCustomCats.isNotEmpty()) {
                preferencesRepository.mergeCustomExpenseCategories(allCustomCats)
            }
            if (monthlyDailyBudget != null && monthlyDailyBudget > 0L) {
                preferencesRepository.setMonthlyDailyBudget(monthlyDailyBudget)
            }
            if (categoryBudgets.isNotEmpty()) {
                preferencesRepository.mergeCategoryBudgets(categoryBudgets)
            }
            if (customSubcategories.isNotEmpty()) {
                preferencesRepository.mergeCustomSubcategories(customSubcategories)
            }
            if (bookkeepingAccounts.isNotEmpty()) {
                val res = repository.upsertBookkeepingAccounts(currentUid, bookkeepingAccounts)
                res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
            }
            if (expenses.isNotEmpty()) {
                val res = repository.upsertDailyExpenses(currentUid, expenses)
                res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
            }
            if (templates.isNotEmpty()) {
                val res = repository.upsertRecurringExpenses(currentUid, templates)
                res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
            }
            if (accountTransfers.isNotEmpty()) {
                val res = repository.upsertAccountTransfers(currentUid, accountTransfers)
                res.onFailure { _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic) }
            }
            onImported(expenses.size + templates.size + bookkeepingAccounts.size + accountTransfers.size)
        }
    }

    /**
     * AI 辨識 PDF 帳單與房貸通知單審核確認後的一鍵四合一原子寫入：
     * 1. 若偵測到新銀行或專屬信用卡帳戶且使用者確認建立，優先寫入；
     * 2. 批次寫入新增與同步更新的 [InstallmentItem]、[DailyExpense]、[CharityDonation] 與 [MortgageLoan]；
     * 3. 同步合併自訂分類並透過既有 Repository 寫入 Room 與 Firestore 雲端。
     */
    fun commitStatementImport(
        request: StatementImportCommitRequest,
        onCompleted: (StatementImportCommitSummary) -> Unit = {}
    ) {
        if (request.totalActionCount <= 0 &&
            request.learnedRulesToUpsert.isEmpty() &&
            request.accountToUpdateLink == null
        ) return
        viewModelScope.launch {
            var createdBankName: String? = null
            request.newBankSetting?.let { newBank ->
                val res = repository.upsertBankSetting(currentUid, newBank, isNew = true)
                res.onSuccess {
                    createdBankName = newBank.bankName
                    val bankKey = StatementReconciliationEngine.normalizeBankKey(newBank.bankName)
                    if (bankKey.isNotBlank()) {
                        preferencesRepository.removeDismissedUnconfiguredBankKey(bankKey)
                    }
                }.onFailure {
                    CrashReporter.recordNonFatal("StatementImportBank", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }

            var createdAccountName: String? = null
            request.newBookkeepingAccount?.let { newAccount ->
                val res = repository.upsertBookkeepingAccount(currentUid, newAccount, isNew = true)
                res.onSuccess {
                    createdAccountName = newAccount.name
                }.onFailure {
                    CrashReporter.recordNonFatal("StatementImportAccount", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }

            // 若使用者選用尚未填寫歸屬銀行的自訂信用卡帳戶，匯入時自動回補 linkedBankName 以完成 1:N 綁定
            request.accountToUpdateLink?.let { linkedAccount ->
                val res = repository.upsertBookkeepingAccount(currentUid, linkedAccount, isNew = false)
                res.onFailure {
                    CrashReporter.recordNonFatal("StatementImportAccountLink", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }

            val customInstCats = request.installmentUpserts
                .map { InstallmentCategory.normalizeForStorage(it.item.category) }
                .filter { InstallmentCategory.isCustom(it) }
                .distinct()
            customInstCats.forEach { preferencesRepository.addCustomCategory(it) }

            val customDailyCats = request.dailyExpenseUpserts
                .map { DailyExpenseCategory.normalizeForStorage(it.expense.category) }
                .filter { DailyExpenseCategory.isCustom(it) }
                .distinct()
            if (customDailyCats.isNotEmpty()) {
                preferencesRepository.mergeCustomExpenseCategories(customDailyCats)
            }

            var addedInstallments = 0
            var updatedInstallments = 0
            request.installmentUpserts.forEach { upsert ->
                val res = repository.upsertInstallment(currentUid, upsert.item, isNew = upsert.isNew)
                res.onSuccess {
                    if (upsert.isNew) addedInstallments++ else updatedInstallments++
                }.onFailure {
                    CrashReporter.recordNonFatal("StatementImportInstallment", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }

            var addedDaily = 0
            var updatedDaily = 0
            request.dailyExpenseUpserts.forEach { upsert ->
                val res = repository.upsertDailyExpense(currentUid, upsert.expense, isNew = upsert.isNew)
                res.onSuccess {
                    if (upsert.isNew) addedDaily++ else updatedDaily++
                }.onFailure {
                    CrashReporter.recordNonFatal("StatementImportDailyExpense", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }

            var addedCharities = 0
            var updatedCharities = 0
            request.charityUpserts.forEach { upsert ->
                val res = repository.upsertCharityDonation(currentUid, upsert.donation, isNew = upsert.isNew)
                res.onSuccess {
                    if (upsert.isNew) addedCharities++ else updatedCharities++
                }.onFailure {
                    CrashReporter.recordNonFatal("StatementImportCharity", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }

            var addedMortgages = 0
            var updatedMortgages = 0
            request.mortgageUpserts.forEach { upsert ->
                val res = repository.upsertMortgage(currentUid, upsert.loan, isNew = upsert.isNew)
                res.onSuccess {
                    if (upsert.isNew) addedMortgages++ else updatedMortgages++
                }.onFailure {
                    CrashReporter.recordNonFatal("StatementImportMortgage", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }

            var learnedRuleCount = 0
            if (request.learnedRulesToUpsert.isNotEmpty()) {
                val res = repository.upsertStatementImportRules(
                    uid = currentUid,
                    rules = request.learnedRulesToUpsert
                )
                res.onSuccess {
                    learnedRuleCount = request.learnedRulesToUpsert.size
                }.onFailure {
                    CrashReporter.recordNonFatal("StatementImportLearnedRules", it)
                    _syncError.value = UiText.StringResource(R.string.sync_err_cloud_generic)
                }
            }

            onCompleted(
                StatementImportCommitSummary(
                    createdBankName = createdBankName,
                    addedInstallments = addedInstallments,
                    updatedInstallments = updatedInstallments,
                    addedDailyExpenses = addedDaily,
                    updatedDailyExpenses = updatedDaily,
                    createdAccountName = createdAccountName,
                    addedCharities = addedCharities,
                    updatedCharities = updatedCharities,
                    addedMortgages = addedMortgages,
                    updatedMortgages = updatedMortgages,
                    learnedRuleCount = learnedRuleCount
                )
            )
        }
    }

    fun setDreamSpriteEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDreamSpriteEnabled(enabled) }
    }

    fun setSpriteVoiceStyle(style: SpriteVoiceStyle) {
        viewModelScope.launch { preferencesRepository.setSpriteVoiceStyle(style) }
    }

    fun saveCustomSpriteStyleNote(
        rawNote: String,
        onResult: (StyleValidationResult) -> Unit
    ) {
        viewModelScope.launch {
            val res = preferencesRepository.setCustomSpriteStyleNote(rawNote)
            onResult(res)
        }
    }

    fun checkForAppUpdate(silent: Boolean = false, context: Context? = null) {
        viewModelScope.launch {
            if (!silent) {
                _updateState.value = AppUpdateState.Checking
            }
            val fingerprint = context?.applicationContext?.let { appCtx ->
                InAppUpdateManager.computeInstalledApkFingerprint(appCtx)
            }
            val result = GitHubReleaseUpdateChecker.checkLatestRelease(
                rawRepoInput = GitHubReleaseUpdateChecker.DEFAULT_GITHUB_REPO,
                currentVersion = BuildConfig.VERSION_NAME,
                installedApkSha256 = fingerprint?.apkSha256,
                installedSigningCertSha256 = fingerprint?.signingCertSha256
            )
            when (result) {
                is AppUpdateState.UpdateAvailable -> {
                    _updateState.value = result
                    _showUpdateDialog.value = true
                }
                else -> {
                    if (!silent) {
                        _updateState.value = result
                    }
                }
            }
        }
    }

    fun openUpdateDialog() {
        if (_updateState.value is AppUpdateState.UpdateAvailable) {
            _showUpdateDialog.value = true
        }
    }

    fun dismissUpdateDialog() {
        _showUpdateDialog.value = false
    }

    fun startInAppUpdateDownload(context: Context, release: GitHubReleaseInfo) {
        val appContext = context.applicationContext
        updateDownloadJob?.cancel()
        updateDownloadJob = viewModelScope.launch {
            val downloadedFile = InAppUpdateManager.downloadApk(
                appContext = appContext,
                release = release,
                onStateChange = { state -> _inAppUpdateState.value = state }
            )
            if (downloadedFile != null) {
                triggerApkInstall(appContext, downloadedFile)
            }
        }
    }

    fun cancelInAppUpdateDownload() {
        updateDownloadJob?.cancel()
        updateDownloadJob = null
        _inAppUpdateState.value = InAppUpdateDownloadState.Idle
    }

    fun triggerReadyApkInstall(context: Context) {
        val appContext = context.applicationContext
        val path = when (val current = _inAppUpdateState.value) {
            is InAppUpdateDownloadState.ReadyToInstall -> current.apkFilePath
            is InAppUpdateDownloadState.PermissionRequired -> current.apkFilePath
            else -> return
        }
        triggerApkInstall(appContext, File(path))
    }

    private fun triggerApkInstall(appContext: Context, apkFile: File) {
        when (InAppUpdateManager.launchApkInstaller(appContext, apkFile)) {
            ApkInstallLaunchResult.LAUNCHED -> {
                _inAppUpdateState.value = InAppUpdateDownloadState.ReadyToInstall(
                    apkFilePath = apkFile.absolutePath,
                    fileName = apkFile.name
                )
            }
            ApkInstallLaunchResult.PERMISSION_REQUIRED -> {
                _inAppUpdateState.value = InAppUpdateDownloadState.PermissionRequired(
                    apkFilePath = apkFile.absolutePath,
                    fileName = apkFile.name
                )
            }
            ApkInstallLaunchResult.FAILED -> {
                _inAppUpdateState.value = InAppUpdateDownloadState.Error(UiText.StringResource(R.string.update_err_launch_installer))
            }
        }
    }

    private fun applyFiltersAndSort(
        items: List<InstallmentItem>,
        filters: LedgerFilterState,
        bankSettings: List<BankSetting>
    ): List<InstallmentItem> {
        val bankMap = bankSettings
            .filter { it.bankName.isNotBlank() }
            .associateBy { it.bankName.trim().lowercase() }
        val query = filters.searchQuery.trim().lowercase()
        val filtered = items.filter { item ->
            val matchesQuery = query.isEmpty() ||
                item.itemName.lowercase().contains(query) ||
                item.bankName.lowercase().contains(query) ||
                item.notes.lowercase().contains(query) ||
                InstallmentCategory.displayLabel(item.category, isEnglish = false).lowercase().contains(query) ||
                InstallmentCategory.displayLabel(item.category, isEnglish = true).lowercase().contains(query)
            val matchesBank = filters.selectedBank == null || item.bankName == filters.selectedBank
            val matchesStatus = when (filters.statusFilter) {
                LedgerStatusFilter.ALL -> true
                LedgerStatusFilter.ACTIVE -> !item.isPaidOff
                LedgerStatusFilter.ALMOST_DONE -> item.isAlmostDone
                LedgerStatusFilter.PAID_OFF -> item.isPaidOff
            }
            matchesQuery && matchesBank && matchesStatus
        }

        return when (filters.sortOption) {
            LedgerSortOption.REMAINING_ASC -> filtered.sortedWith(
                compareBy<InstallmentItem> { it.isPaidOff }.thenBy { it.remainingPeriods }
            )
            LedgerSortOption.REMAINING_DESC -> filtered.sortedWith(
                compareBy<InstallmentItem> { it.isPaidOff }.thenByDescending { it.remainingPeriods }
            )
            LedgerSortOption.MONTHLY_DESC -> filtered.sortedByDescending { it.currentPeriodAmount }
            LedgerSortOption.BILLING_DAY_ASC -> filtered.sortedBy {
                AutoSettlementEngine.effectiveDueDay(it.billingDay, bankMap[it.bankName.trim().lowercase()])
            }
            LedgerSortOption.PURCHASE_DATE_DESC -> filtered.sortedByDescending { it.purchaseDate }
        }
    }

    companion object {
        /**
         * 計算「尚待設定結帳日」的信用卡銀行清單：
         * 1. 僅納入「進行中分期（remainingPeriods > 0）」與「啟用中信用卡帳戶」的歸屬銀行，
         *    排除歷史日常支出、已繳清分期、活存／行動支付等非信用卡帳單週期來源。
         * 2. 透過 [StatementReconciliationEngine.isSameBank] 比對銀行別名，避免全稱／簡稱重複提醒。
         * 3. 排除使用者在設定中主動刪除並寫入 [dismissedBankKeys] 的銀行。
         */
        fun computeUnconfiguredCycleBanks(
            installments: List<InstallmentItem>,
            bankSettings: List<BankSetting>,
            accounts: List<BookkeepingAccount>,
            dismissedBankKeys: Set<String>
        ): List<String> {
            val candidates = (
                installments
                    .filter { !it.isPaidOff && it.remainingPeriods > 0 }
                    .map { it.bankName } +
                    accounts
                        .filter { it.active && it.type == BookkeepingAccountType.CREDIT_CARD }
                        .map { it.linkedBankName }
                )
                .map { it.trim() }
                .filter { it.isNotEmpty() }

            val seenCanonicalKeys = LinkedHashSet<String>()
            val result = mutableListOf<String>()
            candidates.forEach { bankName ->
                val normalizedKey = StatementReconciliationEngine.normalizeBankKey(bankName)
                if (normalizedKey.isBlank()) return@forEach
                val alreadyConfigured = bankSettings.any { setting ->
                    StatementReconciliationEngine.isSameBank(bankName, setting.bankName)
                }
                val isDismissed = dismissedBankKeys.any { dismissedKey ->
                    dismissedKey.equals(normalizedKey, ignoreCase = true) ||
                        StatementReconciliationEngine.isSameBank(bankName, dismissedKey)
                }
                val alreadyAddedAlias = result.any { existing ->
                    StatementReconciliationEngine.isSameBank(existing, bankName)
                }
                if (!alreadyConfigured && !isDismissed && !alreadyAddedAlias && seenCanonicalKeys.add(normalizedKey)) {
                    result.add(bankName)
                }
            }
            return result.sorted()
        }
    }
}
