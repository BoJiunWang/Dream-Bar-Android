package io.github.bojiunwang.dreambar.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.firestore.FirebaseFirestoreException
import io.github.bojiunwang.dreambar.BuildConfig
import io.github.bojiunwang.dreambar.core.CrashReporter
import io.github.bojiunwang.dreambar.data.local.PreferencesRepository
import io.github.bojiunwang.dreambar.data.remote.AppUpdateState
import io.github.bojiunwang.dreambar.data.remote.GitHubReleaseInfo
import io.github.bojiunwang.dreambar.data.remote.GitHubReleaseUpdateChecker
import io.github.bojiunwang.dreambar.data.remote.GitHubSpritePromptSyncer
import io.github.bojiunwang.dreambar.data.remote.SpritePromptSyncState
import io.github.bojiunwang.dreambar.data.repository.LedgerRepository
import io.github.bojiunwang.dreambar.domain.engine.AutoSettlementEngine
import io.github.bojiunwang.dreambar.domain.engine.CharityDonationEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
import io.github.bojiunwang.dreambar.domain.engine.IncomeEngine
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.engine.StyleValidationResult
import io.github.bojiunwang.dreambar.system.ApkInstallLaunchResult
import io.github.bojiunwang.dreambar.system.InAppUpdateDownloadState
import io.github.bojiunwang.dreambar.system.InAppUpdateManager
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import io.github.bojiunwang.dreambar.domain.model.AiInteractionLog
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CelebrationEvent
import io.github.bojiunwang.dreambar.domain.model.CelebrationMode
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.CharityStatusFilter
import io.github.bojiunwang.dreambar.domain.model.CjkFontOption
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyExpensePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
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
import io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.domain.model.SpritePromptConfig
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StatementImportCommitRequest
import io.github.bojiunwang.dreambar.domain.model.StatementImportCommitSummary
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.domain.model.TimelineRange
import io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    val charityFilter: CharityStatusFilter = CharityStatusFilter.ALL,
    val ledgerSubTab: LedgerSubTab = LedgerSubTab.INSTALLMENTS,
    val selectedExpenseMonth: YearMonth = YearMonth.now(),
    val dailyExpenseSearchQuery: String = "",
    val dailyExpenseCategoryFilter: String? = null,
    val dailyExpensePaymentFilter: DailyPaymentMethod? = null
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
    val includeDonationsInDashboard: Boolean = false,
    val incomeRecords: List<IncomeRecord> = emptyList(),
    val incomePortfolio: IncomePortfolioSummary = IncomeEngine.summarize(emptyList(), false),
    val customIncomeCategories: List<String> = emptyList(),
    val dailyExpenses: List<DailyExpense> = emptyList(),
    val recurringExpenseTemplates: List<RecurringExpenseTemplate> = emptyList(),
    val dailyExpensePortfolio: DailyExpensePortfolioSummary = DailyExpensePortfolioSummary(),
    val currentMonthDailyExpensePortfolio: DailyExpensePortfolioSummary = DailyExpensePortfolioSummary(),
    val includeDailyExpensesInDashboard: Boolean = false,
    val monthlyDailyBudget: Long? = null,
    val customExpenseCategories: List<String> = emptyList(),
    val availableBanks: List<String> = emptyList(),
    val customCategories: List<String> = emptyList(),
    val summary: FinancialSummary = FinancialSummaryCalculator.calculateSummary(emptyList(), emptyList()),
    val filters: LedgerFilterState = LedgerFilterState(),
    val guestPendingMigrationCount: Int = 0,
    val isMigrating: Boolean = false,
    val syncError: String? = null,
    val activeCelebration: CelebrationEvent? = null
)

class LedgerViewModel(
    private val currentUid: String?,
    private val repository: LedgerRepository,
    private val preferencesRepository: PreferencesRepository
) : ViewModel() {

    private val _filters = MutableStateFlow(LedgerFilterState())
    private val _guestPendingCount = MutableStateFlow(0)
    private val _isMigrating = MutableStateFlow(false)
    private val _syncError = MutableStateFlow<String?>(null)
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

    private val _spritePromptSyncState =
        MutableStateFlow<SpritePromptSyncState>(SpritePromptSyncState.Idle)
    val spritePromptSyncState: StateFlow<SpritePromptSyncState> = _spritePromptSyncState.asStateFlow()

    private var remoteSyncJob: Job? = null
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
        val recurringExpenseTemplates: List<RecurringExpenseTemplate>
    )

    val uiState: StateFlow<LedgerUiState> = combine(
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
                    recurringExpenseTemplates = emptyList()
                )
            },
            localDailyExpensesFlow,
            localRecurringExpensesFlow
        ) { base, dailyExpenses, recurringTemplates ->
            base.copy(
                dailyExpenses = dailyExpenses,
                recurringExpenseTemplates = recurringTemplates
            )
        },
        _filters,
        preferencesRepository.preferencesFlow,
        combine(_guestPendingCount, _isMigrating, _syncError, _celebrationQueue) {
                guestCount, migrating, syncErr, queue ->
            AuxState(guestCount, migrating, syncErr, queue.firstOrNull())
        }
    ) { core, filters, prefs, aux ->
        val items = core.items
        val banks = core.banks
        val mortgages = core.mortgages
        val charityDonations = core.charityDonations
        val incomeRecords = core.incomeRecords
        val dailyExpenses = core.dailyExpenses
        val recurringTemplates = core.recurringExpenseTemplates
        val mortgagePortfolio = MortgageAmortizationEngine.calculatePortfolio(mortgages)
        val charityPortfolio = CharityDonationEngine.calculatePortfolio(
            donations = charityDonations,
            bankSettings = banks
        )
        val incomePortfolio = IncomeEngine.summarize(
            records = incomeRecords,
            includeBonusInBurdenRatio = prefs.includeBonusInBurdenRatio
        )
        val dailyExpensePortfolio = DailyExpenseEngine.summarize(
            allExpenses = dailyExpenses,
            templates = recurringTemplates,
            selectedMonth = filters.selectedExpenseMonth,
            monthlyBudget = prefs.monthlyDailyBudget,
            searchQuery = filters.dailyExpenseSearchQuery,
            categoryFilter = filters.dailyExpenseCategoryFilter,
            paymentMethodFilter = filters.dailyExpensePaymentFilter
        )
        val currentMonthDailyExpensePortfolio = DailyExpenseEngine.summarize(
            allExpenses = dailyExpenses,
            templates = recurringTemplates,
            selectedMonth = YearMonth.now(),
            monthlyBudget = prefs.monthlyDailyBudget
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
            includeDailyExpenses = includeDailyExpenses
        )
        val availableBanks = (
            items.map { it.bankName } +
                banks.map { it.bankName } +
                mortgages.map { it.bankName } +
                charityDonations.map { it.bankName } +
                dailyExpenses.map { it.bankName } +
                recurringTemplates.map { it.bankName }
            )
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .sorted()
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
            includeDonationsInDashboard = includeDonations,
            incomeRecords = incomeRecords,
            incomePortfolio = incomePortfolio,
            customIncomeCategories = customIncomeCategories,
            dailyExpenses = dailyExpenses,
            recurringExpenseTemplates = recurringTemplates,
            dailyExpensePortfolio = dailyExpensePortfolio,
            currentMonthDailyExpensePortfolio = currentMonthDailyExpensePortfolio,
            includeDailyExpensesInDashboard = includeDailyExpenses,
            monthlyDailyBudget = prefs.monthlyDailyBudget,
            customExpenseCategories = customExpenseCategories,
            availableBanks = availableBanks,
            customCategories = customCategories,
            summary = summary,
            filters = filters,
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
        val syncError: String?,
        val activeCelebration: CelebrationEvent?
    )

    init {
        if (!currentUid.isNullOrBlank()) {
            startCloudSync(currentUid)
            refreshGuestMigrationCount()
        }
        runAutoSettlementOnce()
        runLegacyIncomeMigrationOnce()
        runRecurringExpenseAutoMaterializeOnce()
    }

    /**
     * 啟動已登入帳號的雲端 Firestore 即時同步監聽，並寫入本地 SQLite 快取。
     * 嚴格解包兩層 CancellationException，防止 Firestore 權限或連線錯誤導致崩潰。
     */
    private fun startCloudSync(uid: String) {
        remoteSyncJob?.cancel()
        remoteSyncJob = viewModelScope.launch {
            launch {
                repository.observeRemoteInstallmentsAndCache(uid)
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val root = firestoreError ?: error
                        CrashReporter.recordNonFatal("FirestoreInstallmentsSync", root)
                        _syncError.value = root.localizedMessage ?: "Cloud sync error"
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
                        _syncError.value = root.localizedMessage ?: "Cloud sync error"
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
                        _syncError.value = root.localizedMessage ?: "Cloud sync error"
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
                        _syncError.value = root.localizedMessage ?: "Cloud sync error"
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
                        _syncError.value = root.localizedMessage ?: "Cloud sync error"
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
                        _syncError.value = root.localizedMessage ?: "Cloud sync error"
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
                        _syncError.value = root.localizedMessage ?: "Cloud sync error"
                    }
                    .collect { syncedTemplates ->
                        if (syncedTemplates.isNotEmpty()) {
                            preferencesRepository.mergeCustomExpenseCategories(syncedTemplates.map { it.category })
                        }
                    }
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
    }

    fun stopCloudSyncForSignOut() {
        remoteSyncJob?.cancel()
        remoteSyncJob = null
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
     * 舊版單一月收入預算（`monthlyIncomeBudget`）一次性無痛自動轉移為「每月固定本業薪資」紀錄，
     * 並在新裝置同步時自動回填既有紀錄使用到的自訂收入類別，確保使用者舊設定不遺失。
     */
    private fun runLegacyIncomeMigrationOnce() {
        viewModelScope.launch {
            runCatching {
                val existingRecords = localIncomeRecordsFlow.first()
                if (existingRecords.isNotEmpty()) {
                    preferencesRepository.seedCustomIncomeCategoriesIfUnset(existingRecords.map { it.category })
                    if (!preferencesRepository.isLegacyIncomeMigrated()) {
                        preferencesRepository.markLegacyIncomeMigrated()
                    }
                    return@launch
                }
                if (preferencesRepository.isLegacyIncomeMigrated()) return@launch
                val prefs = preferencesRepository.preferencesFlow.first()
                preferencesRepository.markLegacyIncomeMigrated()
                val legacyBudget = prefs.monthlyIncomeBudget?.takeIf { it > 0L } ?: return@launch
                val migrated = IncomeEngine.createLegacyMigratedSalary(
                    legacyMonthlyBudget = legacyBudget,
                    isEnglish = prefs.language == AppLanguage.EN
                )
                repository.upsertIncomeRecord(currentUid, migrated, isNew = true)
            }.onFailure { err ->
                if (err is CancellationException) throw err
                CrashReporter.recordNonFatal("LegacyIncomeMigration", err)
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
                _syncError.value = err.localizedMessage ?: "Migration failed"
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

    fun updateCharityFilter(filter: CharityStatusFilter) {
        _filters.update { it.copy(charityFilter = filter) }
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

    /**
     * 當使用者從 AI 小精靈點擊聯動分期卡片時，清除可能遮蔽該筆項目的搜尋與銀行／狀態篩選條件。
     */
    fun clearLedgerFiltersForFocus() {
        _filters.update {
            it.copy(
                searchQuery = "",
                selectedBank = null,
                statusFilter = LedgerStatusFilter.ALL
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
                _syncError.value = it.localizedMessage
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
            res.onFailure { _syncError.value = it.localizedMessage }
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
            res.onFailure { _syncError.value = it.localizedMessage }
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
            res.onFailure { _syncError.value = it.localizedMessage }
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
            res.onFailure { _syncError.value = it.localizedMessage }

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
            val res = repository.deleteBankSetting(currentUid, settingId)
            res.onFailure { _syncError.value = it.localizedMessage }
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
                _syncError.value = it.localizedMessage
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
                            totalAmount = normalized.principalAmount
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
            res.onFailure { _syncError.value = it.localizedMessage }
        }
    }

    fun importMortgages(loans: List<MortgageLoan>, onImported: (Int) -> Unit = {}) {
        if (loans.isEmpty()) return
        viewModelScope.launch {
            val res = repository.upsertMortgages(currentUid, loans)
            res.onFailure { _syncError.value = it.localizedMessage }
            onImported(loans.size)
        }
    }

    fun addMortgagePrepayment(loan: MortgageLoan, prepayment: MortgagePrepayment, onSaved: () -> Unit = {}) {
        val nextPrepayment = prepayment.copy(
            id = prepayment.id.ifBlank { "pre_${UUID.randomUUID().toString().replace("-", "").take(10)}" }
        )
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
                        totalAmount = updated.principalAmount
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
                _syncError.value = it.localizedMessage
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
                _syncError.value = it.localizedMessage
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
            res.onFailure { _syncError.value = it.localizedMessage }
        }
    }

    fun importCharityDonations(donations: List<CharityDonation>, onImported: (Int) -> Unit = {}) {
        if (donations.isEmpty()) return
        viewModelScope.launch {
            val res = repository.upsertCharityDonations(currentUid, donations)
            res.onFailure { _syncError.value = it.localizedMessage }
            onImported(donations.size)
        }
    }

    fun setMonthlyIncomeBudget(amount: Long?) {
        viewModelScope.launch { preferencesRepository.setMonthlyIncomeBudget(amount) }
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
                notes = record.notes.trim().take(500),
                createdAt = if (isNew) now else record.createdAt,
                updatedAt = now
            )
            if (IncomeCategory.isCustom(normalizedCategory)) {
                preferencesRepository.addCustomIncomeCategory(normalizedCategory)
            }
            if (!preferencesRepository.isLegacyIncomeMigrated()) {
                preferencesRepository.markLegacyIncomeMigrated()
            }
            val res = repository.upsertIncomeRecord(currentUid, normalized, isNew = isNew)
            res.onFailure {
                CrashReporter.recordNonFatal("SaveIncomeRecord", it)
                _syncError.value = it.localizedMessage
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

    fun deleteIncomeRecord(recordId: String) {
        viewModelScope.launch {
            val res = repository.deleteIncomeRecord(currentUid, recordId)
            res.onFailure { _syncError.value = it.localizedMessage }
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
                    _syncError.value = it.localizedMessage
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
                    _syncError.value = it.localizedMessage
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
                if (!preferencesRepository.isLegacyIncomeMigrated()) {
                    preferencesRepository.markLegacyIncomeMigrated()
                }
                val res = repository.upsertIncomeRecords(currentUid, records)
                res.onFailure { _syncError.value = it.localizedMessage }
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
     * 新增或編輯單筆日常支出：自動正規化金額、分類、付款方式與信用卡銀行歸戶（非信用卡一律清空銀行欄位）。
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
            val safeBank = if (expense.paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
                expense.bankName.trim().take(60)
            } else {
                ""
            }
            val normalized = expense.copy(
                id = expense.id.ifBlank { "dexp_${UUID.randomUUID().toString().replace("-", "").take(12)}" },
                title = expense.title.trim().take(120),
                amount = expense.amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
                category = normalizedCategory,
                paymentMethod = expense.paymentMethod,
                bankName = safeBank,
                expenseDate = safeDate,
                notes = expense.notes.trim().take(500),
                createdAt = if (isNew) now else expense.createdAt,
                updatedAt = now
            )
            if (DailyExpenseCategory.isCustom(normalizedCategory)) {
                preferencesRepository.addCustomExpenseCategory(normalizedCategory)
            }
            val res = repository.upsertDailyExpense(currentUid, normalized, isNew = isNew)
            res.onFailure {
                CrashReporter.recordNonFatal("SaveDailyExpense", it)
                _syncError.value = it.localizedMessage
            }
            onSaved()
        }
    }

    fun deleteDailyExpense(expenseId: String) {
        viewModelScope.launch {
            val res = repository.deleteDailyExpense(currentUid, expenseId)
            res.onFailure { _syncError.value = it.localizedMessage }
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
                _syncError.value = it.localizedMessage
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
            res.onFailure { _syncError.value = it.localizedMessage }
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
                res.onFailure { _syncError.value = it.localizedMessage }
            }
            if (plan.updatedTemplates.isNotEmpty()) {
                val res = repository.upsertRecurringExpenses(currentUid, plan.updatedTemplates)
                res.onFailure { _syncError.value = it.localizedMessage }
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
                    _syncError.value = it.localizedMessage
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
                    _syncError.value = it.localizedMessage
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
                    _syncError.value = it.localizedMessage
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
                    _syncError.value = it.localizedMessage
                }
            }
        }
    }

    fun importDailyExpensesAndRecurring(
        expenses: List<DailyExpense>,
        templates: List<RecurringExpenseTemplate>,
        customCategories: List<String> = emptyList(),
        monthlyDailyBudget: Long? = null,
        onImported: (Int) -> Unit = {}
    ) {
        if (expenses.isEmpty() && templates.isEmpty() && customCategories.isEmpty() && monthlyDailyBudget == null) return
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
            if (expenses.isNotEmpty()) {
                val res = repository.upsertDailyExpenses(currentUid, expenses)
                res.onFailure { _syncError.value = it.localizedMessage }
            }
            if (templates.isNotEmpty()) {
                val res = repository.upsertRecurringExpenses(currentUid, templates)
                res.onFailure { _syncError.value = it.localizedMessage }
            }
            onImported(expenses.size + templates.size)
        }
    }

    /**
     * AI 辨識 PDF 帳單審核確認後的一鍵原子寫入：
     * 1. 若偵測到新銀行且使用者確認建立，優先寫入 [BankSetting]；
     * 2. 批次寫入新增與同步更新的 [InstallmentItem] 與 [DailyExpense]（保留審核後確定的期數與金額）；
     * 3. 同步合併自訂分類並透過既有 Repository 寫入 Room 與 Firestore 雲端。
     */
    fun commitStatementImport(
        request: StatementImportCommitRequest,
        onCompleted: (StatementImportCommitSummary) -> Unit = {}
    ) {
        if (request.totalActionCount <= 0) return
        viewModelScope.launch {
            var createdBankName: String? = null
            request.newBankSetting?.let { newBank ->
                val res = repository.upsertBankSetting(currentUid, newBank, isNew = true)
                res.onSuccess {
                    createdBankName = newBank.bankName
                }.onFailure {
                    CrashReporter.recordNonFatal("StatementImportBank", it)
                    _syncError.value = it.localizedMessage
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
                    _syncError.value = it.localizedMessage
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
                    _syncError.value = it.localizedMessage
                }
            }

            onCompleted(
                StatementImportCommitSummary(
                    createdBankName = createdBankName,
                    addedInstallments = addedInstallments,
                    updatedInstallments = updatedInstallments,
                    addedDailyExpenses = addedDaily,
                    updatedDailyExpenses = updatedDaily
                )
            )
        }
    }

    fun setDreamSpriteEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDreamSpriteEnabled(enabled) }
    }

    fun setAutoUpdateSpritePrompt(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setAutoUpdateSpritePrompt(enabled) }
    }

    fun syncSpritePrompt(
        silent: Boolean = false,
        onResult: ((SpritePromptSyncState) -> Unit)? = null
    ) {
        viewModelScope.launch {
            if (!silent) {
                _spritePromptSyncState.value = SpritePromptSyncState.Checking
            }
            val currentCfg = preferences.value.spritePromptConfigJson?.let {
                SpritePromptConfig.fromJsonString(it)
            }
            val result = GitHubSpritePromptSyncer.checkAndFetchLatestPrompt(
                repoSlug = GitHubReleaseUpdateChecker.DEFAULT_GITHUB_REPO,
                currentAssetName = currentCfg?.assetName,
                currentVersion = currentCfg?.version,
                appVersion = BuildConfig.VERSION_NAME
            )
            when (result) {
                is SpritePromptSyncState.Updated -> {
                    preferencesRepository.saveSpritePromptConfig(result.config)
                    _spritePromptSyncState.value = result
                }
                is SpritePromptSyncState.UpToDate -> {
                    if (!silent) {
                        _spritePromptSyncState.value = result
                    }
                }
                is SpritePromptSyncState.Error -> {
                    if (!silent) {
                        _spritePromptSyncState.value = result
                    }
                }
                else -> Unit
            }
            onResult?.invoke(result)
        }
    }

    fun resetSpritePromptToDefault() {
        viewModelScope.launch {
            preferencesRepository.clearSpritePromptConfig()
            _spritePromptSyncState.value = SpritePromptSyncState.Idle
        }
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

    fun checkForAppUpdate(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) {
                _updateState.value = AppUpdateState.Checking
            }
            val result = GitHubReleaseUpdateChecker.checkLatestRelease(
                rawRepoInput = GitHubReleaseUpdateChecker.DEFAULT_GITHUB_REPO,
                currentVersion = BuildConfig.VERSION_NAME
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
                _inAppUpdateState.value = InAppUpdateDownloadState.Error("Unable to launch installer")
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
}
