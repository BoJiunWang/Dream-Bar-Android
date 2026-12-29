package io.github.bojiunwang.dreambar.data.repository

import io.github.bojiunwang.dreambar.data.local.LedgerDao
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.toDomain
import io.github.bojiunwang.dreambar.data.local.toEntity
import io.github.bojiunwang.dreambar.data.remote.FirestoreLedgerDataSource
import io.github.bojiunwang.dreambar.domain.model.AiInteractionLog
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CoachLearningStore
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate
import io.github.bojiunwang.dreambar.domain.model.StatementImportRule
import io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * 檔案層級：Data / 混合式帳本儲存庫（Room SQLite + 選擇性 Cloud Firestore）
 * 套用模式：Repository Pattern + Facade Pattern + Strategy Gate（雙開關選擇性雲端同步）
 *
 * 為什麼這樣設計（Why）：
 * 統一協調本地 SQLite（離線訪客與已登入本機儲存）與 Cloud Firestore（由使用者自主決定的選擇性雲端同步）：
 * 1. 未登入（`uid == null`）或未配置 Firebase（`remote == null`）時，所有讀寫皆僅落於本機 Room SQLite。
 * 2. 已登入後仍保有本機 `ownerScope = uid` 的完整資料，並透過「主帳本雲端同步」與「AI 帳單記憶規則雲端同步」
 *    兩組獨立閘道（[isLedgerCloudSyncEnabled] / [isStatementRulesCloudSyncEnabled]）決定是否對 Firestore 寫入；
 *    即使關閉同步，本機 Room 資料依然完整保留且持續運作，再次開啟時可透過 [syncLocalLedgerToCloud] 與
 *    [syncLocalStatementRulesToCloud] 將本機累積資料補傳至雲端。
 */
interface LedgerRepository {
    fun observeLocalInstallments(uid: String?): Flow<List<InstallmentItem>>
    fun observeLocalBankSettings(uid: String?): Flow<List<BankSetting>>
    fun observeLocalMortgages(uid: String?): Flow<List<MortgageLoan>>
    fun observeLocalCharityDonations(uid: String?): Flow<List<CharityDonation>>
    fun observeLocalIncomeRecords(uid: String?): Flow<List<IncomeRecord>>
    fun observeLocalDailyExpenses(uid: String?): Flow<List<DailyExpense>>
    fun observeLocalRecurringExpenses(uid: String?): Flow<List<RecurringExpenseTemplate>>
    fun observeLocalBookkeepingAccounts(uid: String?): Flow<List<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount>>
    fun observeLocalAccountTransfers(uid: String?): Flow<List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer>>
    fun observeLocalAiInteractionLogs(uid: String?): Flow<List<AiInteractionLog>>
    fun observeLocalAiCoachProfile(uid: String?): Flow<UserFinancialCoachProfile>
    fun observeLocalStatementImportRules(uid: String?): Flow<List<StatementImportRule>>
    fun observeRemoteInstallmentsAndCache(uid: String): Flow<List<InstallmentItem>>
    fun observeRemoteBankSettingsAndCache(uid: String): Flow<List<BankSetting>>
    fun observeRemoteMortgagesAndCache(uid: String): Flow<List<MortgageLoan>>
    fun observeRemoteCharityDonationsAndCache(uid: String): Flow<List<CharityDonation>>
    fun observeRemoteIncomeRecordsAndCache(uid: String): Flow<List<IncomeRecord>>
    fun observeRemoteDailyExpensesAndCache(uid: String): Flow<List<DailyExpense>>
    fun observeRemoteRecurringExpensesAndCache(uid: String): Flow<List<RecurringExpenseTemplate>>
    fun observeRemoteBookkeepingAccountsAndCache(uid: String): Flow<List<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount>>
    fun observeRemoteAccountTransfersAndCache(uid: String): Flow<List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer>>
    fun observeRemoteAiInteractionLogsAndCache(uid: String): Flow<List<AiInteractionLog>>
    fun observeRemoteAiCoachProfileAndCache(uid: String): Flow<UserFinancialCoachProfile?>
    fun observeRemoteStatementImportRulesAndCache(uid: String): Flow<List<StatementImportRule>>
    suspend fun getGuestInstallmentCount(): Int
    suspend fun upsertInstallment(uid: String?, item: InstallmentItem, isNew: Boolean = false): Result<Unit>
    suspend fun upsertInstallments(uid: String?, items: List<InstallmentItem>): Result<Unit>
    suspend fun deleteInstallment(uid: String?, itemId: String): Result<Unit>
    suspend fun upsertBankSetting(uid: String?, setting: BankSetting, isNew: Boolean = false): Result<Unit>
    suspend fun deleteBankSetting(uid: String?, settingId: String): Result<Unit>
    suspend fun upsertMortgage(uid: String?, loan: MortgageLoan, isNew: Boolean = false): Result<Unit>
    suspend fun upsertMortgages(uid: String?, loans: List<MortgageLoan>): Result<Unit>
    suspend fun deleteMortgage(uid: String?, loanId: String): Result<Unit>
    suspend fun upsertCharityDonation(uid: String?, donation: CharityDonation, isNew: Boolean = false): Result<Unit>
    suspend fun upsertCharityDonations(uid: String?, donations: List<CharityDonation>): Result<Unit>
    suspend fun deleteCharityDonation(uid: String?, donationId: String): Result<Unit>
    suspend fun upsertIncomeRecord(uid: String?, record: IncomeRecord, isNew: Boolean = false): Result<Unit>
    suspend fun upsertIncomeRecords(uid: String?, records: List<IncomeRecord>): Result<Unit>
    suspend fun deleteIncomeRecord(uid: String?, recordId: String): Result<Unit>
    suspend fun upsertDailyExpense(uid: String?, expense: DailyExpense, isNew: Boolean = false): Result<Unit>
    suspend fun upsertDailyExpenses(uid: String?, expenses: List<DailyExpense>): Result<Unit>
    suspend fun deleteDailyExpense(uid: String?, expenseId: String): Result<Unit>
    suspend fun upsertRecurringExpense(uid: String?, template: RecurringExpenseTemplate, isNew: Boolean = false): Result<Unit>
    suspend fun upsertRecurringExpenses(uid: String?, templates: List<RecurringExpenseTemplate>): Result<Unit>
    suspend fun deleteRecurringExpense(uid: String?, templateId: String): Result<Unit>
    suspend fun upsertBookkeepingAccount(uid: String?, account: io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount, isNew: Boolean = false): Result<Unit>
    suspend fun upsertBookkeepingAccounts(uid: String?, accounts: List<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount>): Result<Unit>
    suspend fun seedDefaultBookkeepingAccountsIfCloudEmpty(uid: String, defaults: List<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount>): Result<Unit>
    suspend fun deleteBookkeepingAccount(uid: String?, accountId: String): Result<Unit>
    suspend fun upsertAccountTransfer(uid: String?, transfer: io.github.bojiunwang.dreambar.domain.model.AccountTransfer, isNew: Boolean = false): Result<Unit>
    suspend fun upsertAccountTransfers(uid: String?, transfers: List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer>): Result<Unit>
    suspend fun deleteAccountTransfer(uid: String?, transferId: String): Result<Unit>
    suspend fun upsertStatementImportRule(uid: String?, rule: StatementImportRule, isNew: Boolean = false): Result<Unit>
    suspend fun upsertStatementImportRules(uid: String?, rules: List<StatementImportRule>): Result<Unit>
    suspend fun deleteStatementImportRule(uid: String?, ruleId: String): Result<Unit>
    suspend fun clearAllStatementImportRules(uid: String?): Result<Unit>
    suspend fun getAiInteractionLogsOnce(uid: String?): List<AiInteractionLog>
    suspend fun getAiCoachProfileOnce(uid: String?): UserFinancialCoachProfile
    suspend fun recordAiInteraction(
        uid: String?,
        log: AiInteractionLog,
        updatedProfile: UserFinancialCoachProfile
    ): Result<Unit>
    suspend fun resetAiLearning(uid: String?): Result<Unit>
    suspend fun migrateGuestDataToCloud(uid: String): Result<Int>
    suspend fun syncLocalLedgerToCloud(uid: String): Result<Int>
    suspend fun syncLocalStatementRulesToCloud(uid: String): Result<Int>
}

class HybridLedgerRepository(
    private val dao: LedgerDao,
    private val remote: FirestoreLedgerDataSource? = null,
    private val isLedgerCloudSyncEnabled: () -> Boolean = { true },
    private val isStatementRulesCloudSyncEnabled: () -> Boolean = { false }
) : LedgerRepository {

    private fun scopeFor(uid: String?): String = uid?.takeIf { it.isNotBlank() } ?: LedgerDatabase.GUEST_SCOPE

    /** 主帳本是否允許對 Firestore 寫入（須同時滿足已登入、已初始化 Firebase 且使用者開啟主帳本雲端同步）。 */
    private fun remoteLedgerIfEnabled(uid: String?): FirestoreLedgerDataSource? =
        if (!uid.isNullOrBlank() && isLedgerCloudSyncEnabled()) remote else null

    /** AI 帳單記憶規則是否允許對 Firestore 寫入（獨立開關控制）。 */
    private fun remoteRulesIfEnabled(uid: String?): FirestoreLedgerDataSource? =
        if (!uid.isNullOrBlank() && isStatementRulesCloudSyncEnabled()) remote else null

    override fun observeLocalInstallments(uid: String?): Flow<List<InstallmentItem>> =
        dao.observeInstallments(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeLocalBankSettings(uid: String?): Flow<List<BankSetting>> =
        dao.observeBankSettings(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeLocalMortgages(uid: String?): Flow<List<MortgageLoan>> =
        dao.observeMortgages(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeLocalCharityDonations(uid: String?): Flow<List<CharityDonation>> =
        dao.observeCharityDonations(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeLocalIncomeRecords(uid: String?): Flow<List<IncomeRecord>> =
        dao.observeIncomeRecords(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeLocalDailyExpenses(uid: String?): Flow<List<DailyExpense>> =
        dao.observeDailyExpenses(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeLocalRecurringExpenses(uid: String?): Flow<List<RecurringExpenseTemplate>> =
        dao.observeRecurringExpenses(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeLocalBookkeepingAccounts(uid: String?): Flow<List<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount>> =
        dao.observeBookkeepingAccounts(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeLocalAccountTransfers(uid: String?): Flow<List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer>> =
        dao.observeAccountTransfers(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeLocalAiInteractionLogs(uid: String?): Flow<List<AiInteractionLog>> =
        dao.observeAiInteractionLogs(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeLocalAiCoachProfile(uid: String?): Flow<UserFinancialCoachProfile> =
        dao.observeAiCoachProfile(scopeFor(uid)).map { it?.toDomain() ?: UserFinancialCoachProfile() }

    override fun observeLocalStatementImportRules(uid: String?): Flow<List<StatementImportRule>> =
        dao.observeStatementImportRules(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeRemoteInstallmentsAndCache(uid: String): Flow<List<InstallmentItem>> {
        val remoteSource = remote ?: return emptyFlow()
        return remoteSource.observeInstallments(uid).onEach { cloudItems ->
            dao.replaceInstallmentsForScope(uid, cloudItems.map { it.toEntity(uid) })
        }
    }

    override fun observeRemoteBankSettingsAndCache(uid: String): Flow<List<BankSetting>> {
        val remoteSource = remote ?: return emptyFlow()
        return remoteSource.observeBankSettings(uid).onEach { cloudBanks ->
            dao.replaceBankSettingsForScope(uid, cloudBanks.map { it.toEntity(uid) })
        }
    }

    override fun observeRemoteMortgagesAndCache(uid: String): Flow<List<MortgageLoan>> {
        val remoteSource = remote ?: return emptyFlow()
        return remoteSource.observeMortgages(uid).onEach { cloudLoans ->
            dao.replaceMortgagesForScope(uid, cloudLoans.map { it.toEntity(uid) })
        }
    }

    override fun observeRemoteCharityDonationsAndCache(uid: String): Flow<List<CharityDonation>> {
        val remoteSource = remote ?: return emptyFlow()
        return remoteSource.observeCharityDonations(uid).onEach { cloudDonations ->
            dao.replaceCharityDonationsForScope(uid, cloudDonations.map { it.toEntity(uid) })
        }
    }

    override fun observeRemoteIncomeRecordsAndCache(uid: String): Flow<List<IncomeRecord>> {
        val remoteSource = remote ?: return emptyFlow()
        return remoteSource.observeIncomeRecords(uid).onEach { cloudRecords ->
            dao.replaceIncomeRecordsForScope(uid, cloudRecords.map { it.toEntity(uid) })
        }
    }

    override fun observeRemoteDailyExpensesAndCache(uid: String): Flow<List<DailyExpense>> {
        val remoteSource = remote ?: return emptyFlow()
        return remoteSource.observeDailyExpenses(uid).onEach { cloudExpenses ->
            dao.replaceDailyExpensesForScope(uid, cloudExpenses.map { it.toEntity(uid) })
        }
    }

    override fun observeRemoteRecurringExpensesAndCache(uid: String): Flow<List<RecurringExpenseTemplate>> {
        val remoteSource = remote ?: return emptyFlow()
        return remoteSource.observeRecurringExpenses(uid).onEach { cloudTemplates ->
            dao.replaceRecurringExpensesForScope(uid, cloudTemplates.map { it.toEntity(uid) })
        }
    }

    override fun observeRemoteBookkeepingAccountsAndCache(uid: String): Flow<List<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount>> {
        val remoteSource = remote ?: return emptyFlow()
        return remoteSource.observeBookkeepingAccounts(uid).onEach { cloudAccounts ->
            dao.replaceBookkeepingAccountsForScope(uid, cloudAccounts.map { it.toEntity(uid) })
        }
    }

    override fun observeRemoteAccountTransfersAndCache(uid: String): Flow<List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer>> {
        val remoteSource = remote ?: return emptyFlow()
        return remoteSource.observeAccountTransfers(uid).onEach { cloudTransfers ->
            dao.replaceAccountTransfersForScope(uid, cloudTransfers.map { it.toEntity(uid) })
        }
    }

    override fun observeRemoteAiInteractionLogsAndCache(uid: String): Flow<List<AiInteractionLog>> {
        val remoteSource = remote ?: return emptyFlow()
        return remoteSource.observeAiInteractionLogs(uid).onEach { cloudLogs ->
            dao.replaceAiInteractionLogsForScope(uid, cloudLogs.map { it.toEntity(uid) })
        }
    }

    override fun observeRemoteAiCoachProfileAndCache(uid: String): Flow<UserFinancialCoachProfile?> {
        val remoteSource = remote ?: return emptyFlow()
        return remoteSource.observeAiCoachProfile(uid).onEach { cloudProfile ->
            if (cloudProfile == null) {
                dao.deleteAiCoachProfileForScope(uid)
            } else {
                dao.upsertAiCoachProfile(cloudProfile.toEntity(uid))
            }
        }
    }

    override fun observeRemoteStatementImportRulesAndCache(uid: String): Flow<List<StatementImportRule>> {
        val remoteSource = remote ?: return emptyFlow()
        return remoteSource.observeStatementImportRules(uid).onEach { cloudRules ->
            dao.replaceStatementImportRulesForScope(uid, cloudRules.map { it.toEntity(uid) })
        }
    }

    override suspend fun getGuestInstallmentCount(): Int {
        return dao.getInstallmentsOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getMortgagesOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getCharityDonationsOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getIncomeRecordsOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getDailyExpensesOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getRecurringExpensesOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getAccountTransfersOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getStatementImportRulesOnce(LedgerDatabase.GUEST_SCOPE).size
    }

    override suspend fun upsertInstallment(
        uid: String?,
        item: InstallmentItem,
        isNew: Boolean
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertInstallment(item.toEntity(scope))
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.upsertInstallment(item, isNewHint = isNew)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertInstallments(
        uid: String?,
        items: List<InstallmentItem>
    ): Result<Unit> {
        if (items.isEmpty()) return Result.success(Unit)
        val scope = scopeFor(uid)
        dao.upsertInstallments(items.map { it.toEntity(scope) })
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            var lastFailure: Throwable? = null
            for (item in items) {
                val res = remoteSource.upsertInstallment(item, isNewHint = false)
                if (res.isFailure) {
                    lastFailure = res.exceptionOrNull()
                }
            }
            if (lastFailure != null) return Result.failure(lastFailure)
        }
        return Result.success(Unit)
    }

    override suspend fun deleteInstallment(uid: String?, itemId: String): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteInstallment(itemId, scope)
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.deleteInstallment(itemId)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertBankSetting(
        uid: String?,
        setting: BankSetting,
        isNew: Boolean
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertBankSetting(setting.toEntity(scope))
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.upsertBankSetting(setting, isNewHint = isNew)
        }
        return Result.success(Unit)
    }

    override suspend fun deleteBankSetting(uid: String?, settingId: String): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteBankSetting(settingId, scope)
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.deleteBankSetting(settingId)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertMortgage(
        uid: String?,
        loan: MortgageLoan,
        isNew: Boolean
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertMortgage(loan.toEntity(scope))
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.upsertMortgage(loan, isNewHint = isNew)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertMortgages(
        uid: String?,
        loans: List<MortgageLoan>
    ): Result<Unit> {
        if (loans.isEmpty()) return Result.success(Unit)
        val scope = scopeFor(uid)
        dao.upsertMortgages(loans.map { it.toEntity(scope) })
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            var lastFailure: Throwable? = null
            for (loan in loans) {
                val res = remoteSource.upsertMortgage(loan, isNewHint = false)
                if (res.isFailure) {
                    lastFailure = res.exceptionOrNull()
                }
            }
            if (lastFailure != null) return Result.failure(lastFailure)
        }
        return Result.success(Unit)
    }

    override suspend fun deleteMortgage(uid: String?, loanId: String): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteMortgage(loanId, scope)
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.deleteMortgage(loanId)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertCharityDonation(
        uid: String?,
        donation: CharityDonation,
        isNew: Boolean
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertCharityDonation(donation.toEntity(scope))
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.upsertCharityDonation(donation, isNewHint = isNew)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertCharityDonations(
        uid: String?,
        donations: List<CharityDonation>
    ): Result<Unit> {
        if (donations.isEmpty()) return Result.success(Unit)
        val scope = scopeFor(uid)
        dao.upsertCharityDonations(donations.map { it.toEntity(scope) })
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            var lastFailure: Throwable? = null
            for (donation in donations) {
                val res = remoteSource.upsertCharityDonation(donation, isNewHint = false)
                if (res.isFailure) {
                    lastFailure = res.exceptionOrNull()
                }
            }
            if (lastFailure != null) return Result.failure(lastFailure)
        }
        return Result.success(Unit)
    }

    override suspend fun deleteCharityDonation(uid: String?, donationId: String): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteCharityDonation(donationId, scope)
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.deleteCharityDonation(donationId)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertIncomeRecord(
        uid: String?,
        record: IncomeRecord,
        isNew: Boolean
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertIncomeRecord(record.toEntity(scope))
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.upsertIncomeRecord(record, isNewHint = isNew)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertIncomeRecords(
        uid: String?,
        records: List<IncomeRecord>
    ): Result<Unit> {
        if (records.isEmpty()) return Result.success(Unit)
        val scope = scopeFor(uid)
        dao.upsertIncomeRecords(records.map { it.toEntity(scope) })
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            var lastFailure: Throwable? = null
            for (record in records) {
                val res = remoteSource.upsertIncomeRecord(record, isNewHint = false)
                if (res.isFailure) {
                    lastFailure = res.exceptionOrNull()
                }
            }
            if (lastFailure != null) return Result.failure(lastFailure)
        }
        return Result.success(Unit)
    }

    override suspend fun deleteIncomeRecord(uid: String?, recordId: String): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteIncomeRecord(recordId, scope)
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.deleteIncomeRecord(recordId)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertDailyExpense(
        uid: String?,
        expense: DailyExpense,
        isNew: Boolean
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertDailyExpense(expense.toEntity(scope))
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.upsertDailyExpense(expense, isNewHint = isNew)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertDailyExpenses(
        uid: String?,
        expenses: List<DailyExpense>
    ): Result<Unit> {
        if (expenses.isEmpty()) return Result.success(Unit)
        val scope = scopeFor(uid)
        dao.upsertDailyExpenses(expenses.map { it.toEntity(scope) })
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            var lastFailure: Throwable? = null
            for (expense in expenses) {
                val res = remoteSource.upsertDailyExpense(expense, isNewHint = false)
                if (res.isFailure) {
                    lastFailure = res.exceptionOrNull()
                }
            }
            if (lastFailure != null) return Result.failure(lastFailure)
        }
        return Result.success(Unit)
    }

    override suspend fun deleteDailyExpense(uid: String?, expenseId: String): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteDailyExpense(expenseId, scope)
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.deleteDailyExpense(expenseId)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertRecurringExpense(
        uid: String?,
        template: RecurringExpenseTemplate,
        isNew: Boolean
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertRecurringExpense(template.toEntity(scope))
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.upsertRecurringExpense(template, isNewHint = isNew)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertRecurringExpenses(
        uid: String?,
        templates: List<RecurringExpenseTemplate>
    ): Result<Unit> {
        if (templates.isEmpty()) return Result.success(Unit)
        val scope = scopeFor(uid)
        dao.upsertRecurringExpenses(templates.map { it.toEntity(scope) })
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            var lastFailure: Throwable? = null
            for (template in templates) {
                val res = remoteSource.upsertRecurringExpense(template, isNewHint = false)
                if (res.isFailure) {
                    lastFailure = res.exceptionOrNull()
                }
            }
            if (lastFailure != null) return Result.failure(lastFailure)
        }
        return Result.success(Unit)
    }

    override suspend fun deleteRecurringExpense(uid: String?, templateId: String): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteRecurringExpense(templateId, scope)
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.deleteRecurringExpense(templateId)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertBookkeepingAccount(
        uid: String?,
        account: io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount,
        isNew: Boolean
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertBookkeepingAccount(account.toEntity(scope))
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.upsertBookkeepingAccount(account, isNewHint = isNew)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertBookkeepingAccounts(
        uid: String?,
        accounts: List<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount>
    ): Result<Unit> {
        if (accounts.isEmpty()) return Result.success(Unit)
        val scope = scopeFor(uid)
        dao.upsertBookkeepingAccounts(accounts.map { it.toEntity(scope) })
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            var lastFailure: Throwable? = null
            for (acc in accounts) {
                val res = remoteSource.upsertBookkeepingAccount(acc, isNewHint = false)
                if (res.isFailure) lastFailure = res.exceptionOrNull()
            }
            if (lastFailure != null) return Result.failure(lastFailure)
        }
        return Result.success(Unit)
    }

    override suspend fun seedDefaultBookkeepingAccountsIfCloudEmpty(
        uid: String,
        defaults: List<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount>
    ): Result<Unit> {
        if (defaults.isEmpty() || uid.isBlank()) return Result.success(Unit)
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource == null) {
            // 本機模式或雲端同步關閉時：僅於本地尚無帳戶時種入預設帳戶
            if (dao.getBookkeepingAccountsOnce(uid).isEmpty()) {
                dao.upsertBookkeepingAccounts(defaults.map { it.toEntity(uid) })
            }
            return Result.success(Unit)
        }
        var lastFailure: Throwable? = null
        for (acc in defaults) {
            val res = remoteSource.createBookkeepingAccountIfAbsent(acc)
            if (res.isSuccess && res.getOrDefault(false)) {
                dao.upsertBookkeepingAccount(acc.toEntity(uid))
            } else if (res.isFailure) {
                lastFailure = res.exceptionOrNull()
            }
        }
        return if (lastFailure != null) Result.failure(lastFailure) else Result.success(Unit)
    }

    override suspend fun deleteBookkeepingAccount(uid: String?, accountId: String): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteBookkeepingAccount(accountId, scope)
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.deleteBookkeepingAccount(accountId)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertAccountTransfer(
        uid: String?,
        transfer: io.github.bojiunwang.dreambar.domain.model.AccountTransfer,
        isNew: Boolean
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertAccountTransfer(transfer.toEntity(scope))
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.upsertAccountTransfer(transfer, isNewHint = isNew)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertAccountTransfers(
        uid: String?,
        transfers: List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer>
    ): Result<Unit> {
        if (transfers.isEmpty()) return Result.success(Unit)
        val scope = scopeFor(uid)
        dao.upsertAccountTransfers(transfers.map { it.toEntity(scope) })
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            var lastFailure: Throwable? = null
            for (tr in transfers) {
                val res = remoteSource.upsertAccountTransfer(tr, isNewHint = false)
                if (res.isFailure) lastFailure = res.exceptionOrNull()
            }
            if (lastFailure != null) return Result.failure(lastFailure)
        }
        return Result.success(Unit)
    }

    override suspend fun deleteAccountTransfer(uid: String?, transferId: String): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteAccountTransfer(transferId, scope)
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.deleteAccountTransfer(transferId)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertStatementImportRule(
        uid: String?,
        rule: StatementImportRule,
        isNew: Boolean
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertStatementImportRule(rule.toEntity(scope))
        val remoteSource = remoteRulesIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.upsertStatementImportRule(rule, isNewHint = isNew)
        }
        return Result.success(Unit)
    }

    override suspend fun upsertStatementImportRules(
        uid: String?,
        rules: List<StatementImportRule>
    ): Result<Unit> {
        if (rules.isEmpty()) return Result.success(Unit)
        val scope = scopeFor(uid)
        dao.upsertStatementImportRules(rules.map { it.toEntity(scope) })
        val remoteSource = remoteRulesIfEnabled(uid)
        if (remoteSource != null) {
            var lastFailure: Throwable? = null
            for (rule in rules) {
                val res = remoteSource.upsertStatementImportRule(rule, isNewHint = false)
                if (res.isFailure) lastFailure = res.exceptionOrNull()
            }
            if (lastFailure != null) return Result.failure(lastFailure)
        }
        return Result.success(Unit)
    }

    override suspend fun deleteStatementImportRule(uid: String?, ruleId: String): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteStatementImportRule(ruleId, scope)
        val remoteSource = remoteRulesIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.deleteStatementImportRule(ruleId)
        }
        return Result.success(Unit)
    }

    override suspend fun clearAllStatementImportRules(uid: String?): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteAllStatementImportRulesForScope(scope)
        val remoteSource = remoteRulesIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.clearStatementImportRules()
        }
        return Result.success(Unit)
    }

    override suspend fun getAiInteractionLogsOnce(uid: String?): List<AiInteractionLog> =
        dao.getAiInteractionLogsOnce(scopeFor(uid)).map { it.toDomain() }

    override suspend fun getAiCoachProfileOnce(uid: String?): UserFinancialCoachProfile =
        dao.getAiCoachProfileOnce(scopeFor(uid))?.toDomain() ?: UserFinancialCoachProfile()

    override suspend fun recordAiInteraction(
        uid: String?,
        log: AiInteractionLog,
        updatedProfile: UserFinancialCoachProfile
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertAiInteractionLog(log.toEntity(scope))
        dao.upsertAiCoachProfile(updatedProfile.toEntity(scope))
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            val logRes = remoteSource.upsertAiInteractionLog(log)
            val profileRes = remoteSource.upsertAiCoachProfile(updatedProfile)
            if (logRes.isFailure) return logRes
            if (profileRes.isFailure) return profileRes
        }
        return Result.success(Unit)
    }

    override suspend fun resetAiLearning(uid: String?): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteAllAiInteractionLogsForScope(scope)
        dao.deleteAiCoachProfileForScope(scope)
        val remoteSource = remoteLedgerIfEnabled(uid)
        if (remoteSource != null) {
            return remoteSource.resetAiLearningData()
        }
        return Result.success(Unit)
    }

    /**
     * 一鍵將本地訪客模式的全部帳本與 AI 帳單記憶規則遷移至已登入使用者的 `uid` 範圍；
     * 若對應雲端同步開關為開啟則一併上傳至 Firestore，若關閉則安全留存於本機 `uid` 空間不遺失。
     */
    override suspend fun migrateGuestDataToCloud(uid: String): Result<Int> {
        val remoteLedger = remoteLedgerIfEnabled(uid)
        val remoteRules = remoteRulesIfEnabled(uid)
        return try {
            val guestInstallments = dao.getInstallmentsOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }
            val guestBanks = dao.getBankSettingsOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }
            val guestMortgages = dao.getMortgagesOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }
            val guestDonations = dao.getCharityDonationsOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }
            val guestIncomes = dao.getIncomeRecordsOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }
            val guestDailyExpenses = dao.getDailyExpensesOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }
            val guestRecurringExpenses = dao.getRecurringExpensesOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }
            val guestAccounts = dao.getBookkeepingAccountsOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }
            val guestTransfers = dao.getAccountTransfersOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }
            val guestAiLogs = dao.getAiInteractionLogsOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }
            val guestCoachProfile = dao.getAiCoachProfileOnce(LedgerDatabase.GUEST_SCOPE)?.toDomain()
            val guestStatementRules = dao.getStatementImportRulesOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }

            var migratedCount = 0
            for (bank in guestBanks) {
                if (remoteLedger != null) {
                    val res = remoteLedger.upsertBankSetting(bank, isNewHint = false)
                    if (res.isSuccess) dao.upsertBankSetting(bank.toEntity(uid))
                } else {
                    dao.upsertBankSetting(bank.toEntity(uid))
                }
            }
            for (acc in guestAccounts) {
                if (remoteLedger != null) {
                    val res = if (acc.id.startsWith("acc_default_")) {
                        remoteLedger.createBookkeepingAccountIfAbsent(acc).map { created ->
                            if (created) dao.upsertBookkeepingAccount(acc.toEntity(uid))
                        }
                    } else {
                        remoteLedger.upsertBookkeepingAccount(acc, isNewHint = false).onSuccess {
                            dao.upsertBookkeepingAccount(acc.toEntity(uid))
                        }
                    }
                    if (res.isFailure) {
                        return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Bookkeeping account migration failed"))
                    }
                } else {
                    dao.upsertBookkeepingAccount(acc.toEntity(uid))
                }
            }
            for (item in guestInstallments) {
                if (remoteLedger != null) {
                    val res = remoteLedger.upsertInstallment(item, isNewHint = false)
                    if (res.isFailure) {
                        return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Migration failed"))
                    }
                }
                dao.upsertInstallment(item.toEntity(uid))
                migratedCount++
            }
            for (loan in guestMortgages) {
                if (remoteLedger != null) {
                    val res = remoteLedger.upsertMortgage(loan, isNewHint = false)
                    if (res.isFailure) {
                        return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Mortgage migration failed"))
                    }
                }
                dao.upsertMortgage(loan.toEntity(uid))
                migratedCount++
            }
            for (donation in guestDonations) {
                if (remoteLedger != null) {
                    val res = remoteLedger.upsertCharityDonation(donation, isNewHint = false)
                    if (res.isFailure) {
                        return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Charity donation migration failed"))
                    }
                }
                dao.upsertCharityDonation(donation.toEntity(uid))
                migratedCount++
            }
            for (income in guestIncomes) {
                if (remoteLedger != null) {
                    val res = remoteLedger.upsertIncomeRecord(income, isNewHint = false)
                    if (res.isFailure) {
                        return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Income record migration failed"))
                    }
                }
                dao.upsertIncomeRecord(income.toEntity(uid))
                migratedCount++
            }
            for (expense in guestDailyExpenses) {
                if (remoteLedger != null) {
                    val res = remoteLedger.upsertDailyExpense(expense, isNewHint = false)
                    if (res.isFailure) {
                        return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Daily expense migration failed"))
                    }
                }
                dao.upsertDailyExpense(expense.toEntity(uid))
                migratedCount++
            }
            for (template in guestRecurringExpenses) {
                if (remoteLedger != null) {
                    val res = remoteLedger.upsertRecurringExpense(template, isNewHint = false)
                    if (res.isFailure) {
                        return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Recurring expense migration failed"))
                    }
                }
                dao.upsertRecurringExpense(template.toEntity(uid))
                migratedCount++
            }
            for (transfer in guestTransfers) {
                if (remoteLedger != null) {
                    val res = remoteLedger.upsertAccountTransfer(transfer, isNewHint = false)
                    if (res.isFailure) {
                        return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Account transfer migration failed"))
                    }
                }
                dao.upsertAccountTransfer(transfer.toEntity(uid))
                migratedCount++
            }
            for (log in guestAiLogs) {
                if (remoteLedger != null) {
                    val res = remoteLedger.upsertAiInteractionLog(log)
                    if (res.isSuccess) dao.upsertAiInteractionLog(log.toEntity(uid))
                } else {
                    dao.upsertAiInteractionLog(log.toEntity(uid))
                }
            }
            if (guestCoachProfile != null && guestCoachProfile.hasLearnedHistory) {
                if (remoteLedger != null) {
                    val res = remoteLedger.upsertAiCoachProfile(guestCoachProfile)
                    if (res.isSuccess) dao.upsertAiCoachProfile(guestCoachProfile.toEntity(uid))
                } else {
                    dao.upsertAiCoachProfile(guestCoachProfile.toEntity(uid))
                }
            }
            for (rule in guestStatementRules) {
                if (remoteRules != null) {
                    val res = remoteRules.upsertStatementImportRule(rule, isNewHint = false)
                    if (res.isFailure) {
                        return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Statement rule migration failed"))
                    }
                }
                dao.upsertStatementImportRule(rule.toEntity(uid))
                migratedCount++
            }
            dao.deleteAllInstallmentsForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAllBankSettingsForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAllMortgagesForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAllCharityDonationsForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAllIncomeRecordsForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAllDailyExpensesForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAllRecurringExpensesForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAllBookkeepingAccountsForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAllAccountTransfersForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAllAiInteractionLogsForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAiCoachProfileForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAllStatementImportRulesForScope(LedgerDatabase.GUEST_SCOPE)
            Result.success(migratedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 當使用者將「帳本雲端同步」從關閉切換為開啟（或點擊立即同步）時，
     * 將本機 Room `uid` 範圍內已累積的所有主帳本資料非破壞性補傳至 Firestore，確保離線新增資料不會被雲端快照覆蓋。
     */
    override suspend fun syncLocalLedgerToCloud(uid: String): Result<Int> {
        if (uid.isBlank()) return Result.success(0)
        val remoteSource = remote
            ?: return Result.failure(IllegalStateException("Cloud sync is unavailable without Firebase configuration."))
        return try {
            var syncedCount = 0
            for (bank in dao.getBankSettingsOnce(uid).map { it.toDomain() }) {
                val res = remoteSource.upsertBankSetting(bank, isNewHint = false)
                if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Bank sync failed"))
                syncedCount++
            }
            for (acc in dao.getBookkeepingAccountsOnce(uid).map { it.toDomain() }) {
                val res = if (acc.id.startsWith("acc_default_")) {
                    remoteSource.createBookkeepingAccountIfAbsent(acc).map { Unit }
                } else {
                    remoteSource.upsertBookkeepingAccount(acc, isNewHint = false)
                }
                if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Account sync failed"))
                syncedCount++
            }
            for (item in dao.getInstallmentsOnce(uid).map { it.toDomain() }) {
                val res = remoteSource.upsertInstallment(item, isNewHint = false)
                if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Installment sync failed"))
                syncedCount++
            }
            for (loan in dao.getMortgagesOnce(uid).map { it.toDomain() }) {
                val res = remoteSource.upsertMortgage(loan, isNewHint = false)
                if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Mortgage sync failed"))
                syncedCount++
            }
            for (donation in dao.getCharityDonationsOnce(uid).map { it.toDomain() }) {
                val res = remoteSource.upsertCharityDonation(donation, isNewHint = false)
                if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Charity sync failed"))
                syncedCount++
            }
            for (income in dao.getIncomeRecordsOnce(uid).map { it.toDomain() }) {
                val res = remoteSource.upsertIncomeRecord(income, isNewHint = false)
                if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Income sync failed"))
                syncedCount++
            }
            for (expense in dao.getDailyExpensesOnce(uid).map { it.toDomain() }) {
                val res = remoteSource.upsertDailyExpense(expense, isNewHint = false)
                if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Daily expense sync failed"))
                syncedCount++
            }
            for (template in dao.getRecurringExpensesOnce(uid).map { it.toDomain() }) {
                val res = remoteSource.upsertRecurringExpense(template, isNewHint = false)
                if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Recurring sync failed"))
                syncedCount++
            }
            for (transfer in dao.getAccountTransfersOnce(uid).map { it.toDomain() }) {
                val res = remoteSource.upsertAccountTransfer(transfer, isNewHint = false)
                if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Transfer sync failed"))
                syncedCount++
            }
            for (log in dao.getAiInteractionLogsOnce(uid).map { it.toDomain() }) {
                remoteSource.upsertAiInteractionLog(log)
            }
            val coachProfile = dao.getAiCoachProfileOnce(uid)?.toDomain()
            if (coachProfile != null && coachProfile.hasLearnedHistory) {
                remoteSource.upsertAiCoachProfile(coachProfile)
            }
            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * 當使用者將「AI 帳單記憶規則雲端同步」切換為開啟（或點擊立即同步）時，
     * 將本機 Room `uid` 範圍內的記憶規則補傳至 Firestore。
     */
    override suspend fun syncLocalStatementRulesToCloud(uid: String): Result<Int> {
        if (uid.isBlank()) return Result.success(0)
        val remoteSource = remote
            ?: return Result.failure(IllegalStateException("Cloud sync is unavailable without Firebase configuration."))
        return try {
            var syncedCount = 0
            for (rule in dao.getStatementImportRulesOnce(uid).map { it.toDomain() }) {
                val res = remoteSource.upsertStatementImportRule(rule, isNewHint = false)
                if (res.isFailure) return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Statement rule sync failed"))
                syncedCount++
            }
            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

/**
 * Adapter Pattern：將混合式帳本 Repository 適配為純 Domain 層的 CoachLearningStore 介面，
 * 讓 DreamSpriteViewModel 無須依賴 Room/Firestore 即可完成完整學習歷程記錄與一鍵重設。
 */
class RepositoryCoachLearningStore(
    private val repository: LedgerRepository,
    private val uidProvider: () -> String?
) : CoachLearningStore {
    override suspend fun loadLogs(): List<AiInteractionLog> =
        repository.getAiInteractionLogsOnce(uidProvider())

    override suspend fun loadProfile(): UserFinancialCoachProfile =
        repository.getAiCoachProfileOnce(uidProvider())

    override suspend fun recordInteraction(
        log: AiInteractionLog,
        updatedProfile: UserFinancialCoachProfile
    ): Result<Unit> = repository.recordAiInteraction(uidProvider(), log, updatedProfile)

    override suspend fun resetAllLearning(): Result<Unit> =
        repository.resetAiLearning(uidProvider())
}
