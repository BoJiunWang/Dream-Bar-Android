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
import io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * 檔案層級：Data / 混合式帳本儲存庫（Room SQLite + Cloud Firestore）
 * 套用模式：Repository Pattern + Facade Pattern
 *
 * 為什麼這樣設計（Why）：
 * 統一協調本地 SQLite（離線訪客模式與本地快取）與 Cloud Firestore（登入後多裝置同步）：
 * - 未登入（uid == null）或 `remote == null`（未配置 Firebase 時的防呆降級）時完全不接觸 Firestore，所有讀寫只在 Room 完成。
 * - 已登入（uid != null 且 `remote != null`）時優先讀寫該 UID 之 Room 快取並同步至 Firestore，且提供一鍵將訪客資料遷移至雲端。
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
    suspend fun getAiInteractionLogsOnce(uid: String?): List<AiInteractionLog>
    suspend fun getAiCoachProfileOnce(uid: String?): UserFinancialCoachProfile
    suspend fun recordAiInteraction(
        uid: String?,
        log: AiInteractionLog,
        updatedProfile: UserFinancialCoachProfile
    ): Result<Unit>
    suspend fun resetAiLearning(uid: String?): Result<Unit>
    suspend fun migrateGuestDataToCloud(uid: String): Result<Int>
}

class HybridLedgerRepository(
    private val dao: LedgerDao,
    private val remote: FirestoreLedgerDataSource? = null
) : LedgerRepository {

    private fun scopeFor(uid: String?): String = uid?.takeIf { it.isNotBlank() } ?: LedgerDatabase.GUEST_SCOPE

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

    override suspend fun getGuestInstallmentCount(): Int {
        return dao.getInstallmentsOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getMortgagesOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getCharityDonationsOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getIncomeRecordsOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getDailyExpensesOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getRecurringExpensesOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getAccountTransfersOnce(LedgerDatabase.GUEST_SCOPE).size
    }

    override suspend fun upsertInstallment(
        uid: String?,
        item: InstallmentItem,
        isNew: Boolean
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertInstallment(item.toEntity(scope))
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
            return remoteSource.upsertBankSetting(setting, isNewHint = isNew)
        }
        return Result.success(Unit)
    }

    override suspend fun deleteBankSetting(uid: String?, settingId: String): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteBankSetting(settingId, scope)
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote ?: return Result.success(Unit)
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
            return remoteSource.deleteAccountTransfer(transferId)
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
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
        val remoteSource = remote
        if (!uid.isNullOrBlank() && remoteSource != null) {
            return remoteSource.resetAiLearningData()
        }
        return Result.success(Unit)
    }

    /**
     * 一鍵將本地訪客模式的分期、房貸、公益、多元收入、日常記帳、固定開銷、記帳帳戶、轉帳、銀行設定與 AI 學習歷程遷移至已登入使用者的雲端 Firestore，並清除訪客待遷移清單。
     */
    override suspend fun migrateGuestDataToCloud(uid: String): Result<Int> {
        val remoteSource = remote
            ?: return Result.failure(IllegalStateException("Cloud sync is unavailable without Firebase configuration."))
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

            var migratedCount = 0
            for (bank in guestBanks) {
                val res = remoteSource.upsertBankSetting(bank, isNewHint = false)
                if (res.isSuccess) {
                    dao.upsertBankSetting(bank.toEntity(uid))
                }
            }
            for (acc in guestAccounts) {
                val res = if (acc.id.startsWith("acc_default_")) {
                    remoteSource.createBookkeepingAccountIfAbsent(acc).map { created ->
                        if (created) {
                            dao.upsertBookkeepingAccount(acc.toEntity(uid))
                        }
                    }
                } else {
                    remoteSource.upsertBookkeepingAccount(acc, isNewHint = false).onSuccess {
                        dao.upsertBookkeepingAccount(acc.toEntity(uid))
                    }
                }
                if (res.isFailure) {
                    return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Bookkeeping account migration failed"))
                }
            }
            for (item in guestInstallments) {
                val res = remoteSource.upsertInstallment(item, isNewHint = false)
                if (res.isFailure) {
                    return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Migration failed"))
                }
                dao.upsertInstallment(item.toEntity(uid))
                migratedCount++
            }
            for (loan in guestMortgages) {
                val res = remoteSource.upsertMortgage(loan, isNewHint = false)
                if (res.isFailure) {
                    return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Mortgage migration failed"))
                }
                dao.upsertMortgage(loan.toEntity(uid))
                migratedCount++
            }
            for (donation in guestDonations) {
                val res = remoteSource.upsertCharityDonation(donation, isNewHint = false)
                if (res.isFailure) {
                    return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Charity donation migration failed"))
                }
                dao.upsertCharityDonation(donation.toEntity(uid))
                migratedCount++
            }
            for (income in guestIncomes) {
                val res = remoteSource.upsertIncomeRecord(income, isNewHint = false)
                if (res.isFailure) {
                    return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Income record migration failed"))
                }
                dao.upsertIncomeRecord(income.toEntity(uid))
                migratedCount++
            }
            for (expense in guestDailyExpenses) {
                val res = remoteSource.upsertDailyExpense(expense, isNewHint = false)
                if (res.isFailure) {
                    return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Daily expense migration failed"))
                }
                dao.upsertDailyExpense(expense.toEntity(uid))
                migratedCount++
            }
            for (template in guestRecurringExpenses) {
                val res = remoteSource.upsertRecurringExpense(template, isNewHint = false)
                if (res.isFailure) {
                    return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Recurring expense migration failed"))
                }
                dao.upsertRecurringExpense(template.toEntity(uid))
                migratedCount++
            }
            for (transfer in guestTransfers) {
                val res = remoteSource.upsertAccountTransfer(transfer, isNewHint = false)
                if (res.isFailure) {
                    return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Account transfer migration failed"))
                }
                dao.upsertAccountTransfer(transfer.toEntity(uid))
                migratedCount++
            }
            for (log in guestAiLogs) {
                val res = remoteSource.upsertAiInteractionLog(log)
                if (res.isSuccess) {
                    dao.upsertAiInteractionLog(log.toEntity(uid))
                }
            }
            if (guestCoachProfile != null && guestCoachProfile.hasLearnedHistory) {
                val res = remoteSource.upsertAiCoachProfile(guestCoachProfile)
                if (res.isSuccess) {
                    dao.upsertAiCoachProfile(guestCoachProfile.toEntity(uid))
                }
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
            Result.success(migratedCount)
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
