package io.github.bojiunwang.dreambar.data.repository

import io.github.bojiunwang.dreambar.data.local.LedgerDao
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.toDomain
import io.github.bojiunwang.dreambar.data.local.toEntity
import io.github.bojiunwang.dreambar.data.remote.FirestoreLedgerDataSource
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach

/**
 * 檔案層級：Data / 混合式帳本儲存庫（Room SQLite + Cloud Firestore）
 * 套用模式：Repository Pattern + Facade Pattern
 *
 * 為什麼這樣設計（Why）：
 * 統一協調本地 SQLite（離線訪客模式與本地快取）與 Cloud Firestore（登入後多裝置同步）：
 * - 未登入（uid == null）時完全不接觸 Firestore，所有讀寫只在 Room GUEST_SCOPE 完成。
 * - 已登入（uid != null）時優先讀寫該 UID 之 Room 快取並同步至 Firestore，且提供一鍵將訪客資料遷移至雲端。
 */
interface LedgerRepository {
    fun observeLocalInstallments(uid: String?): Flow<List<InstallmentItem>>
    fun observeLocalBankSettings(uid: String?): Flow<List<BankSetting>>
    fun observeLocalMortgages(uid: String?): Flow<List<MortgageLoan>>
    fun observeRemoteInstallmentsAndCache(uid: String): Flow<List<InstallmentItem>>
    fun observeRemoteBankSettingsAndCache(uid: String): Flow<List<BankSetting>>
    fun observeRemoteMortgagesAndCache(uid: String): Flow<List<MortgageLoan>>
    suspend fun getGuestInstallmentCount(): Int
    suspend fun upsertInstallment(uid: String?, item: InstallmentItem, isNew: Boolean = false): Result<Unit>
    suspend fun upsertInstallments(uid: String?, items: List<InstallmentItem>): Result<Unit>
    suspend fun deleteInstallment(uid: String?, itemId: String): Result<Unit>
    suspend fun upsertBankSetting(uid: String?, setting: BankSetting, isNew: Boolean = false): Result<Unit>
    suspend fun deleteBankSetting(uid: String?, settingId: String): Result<Unit>
    suspend fun upsertMortgage(uid: String?, loan: MortgageLoan, isNew: Boolean = false): Result<Unit>
    suspend fun upsertMortgages(uid: String?, loans: List<MortgageLoan>): Result<Unit>
    suspend fun deleteMortgage(uid: String?, loanId: String): Result<Unit>
    suspend fun migrateGuestDataToCloud(uid: String): Result<Int>
}

class HybridLedgerRepository(
    private val dao: LedgerDao,
    private val remote: FirestoreLedgerDataSource
) : LedgerRepository {

    private fun scopeFor(uid: String?): String = uid?.takeIf { it.isNotBlank() } ?: LedgerDatabase.GUEST_SCOPE

    override fun observeLocalInstallments(uid: String?): Flow<List<InstallmentItem>> =
        dao.observeInstallments(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeLocalBankSettings(uid: String?): Flow<List<BankSetting>> =
        dao.observeBankSettings(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeLocalMortgages(uid: String?): Flow<List<MortgageLoan>> =
        dao.observeMortgages(scopeFor(uid)).map { list -> list.map { it.toDomain() } }

    override fun observeRemoteInstallmentsAndCache(uid: String): Flow<List<InstallmentItem>> =
        remote.observeInstallments(uid).onEach { cloudItems ->
            dao.replaceInstallmentsForScope(uid, cloudItems.map { it.toEntity(uid) })
        }

    override fun observeRemoteBankSettingsAndCache(uid: String): Flow<List<BankSetting>> =
        remote.observeBankSettings(uid).onEach { cloudBanks ->
            dao.replaceBankSettingsForScope(uid, cloudBanks.map { it.toEntity(uid) })
        }

    override fun observeRemoteMortgagesAndCache(uid: String): Flow<List<MortgageLoan>> =
        remote.observeMortgages(uid).onEach { cloudLoans ->
            dao.replaceMortgagesForScope(uid, cloudLoans.map { it.toEntity(uid) })
        }

    override suspend fun getGuestInstallmentCount(): Int {
        return dao.getInstallmentsOnce(LedgerDatabase.GUEST_SCOPE).size +
            dao.getMortgagesOnce(LedgerDatabase.GUEST_SCOPE).size
    }

    override suspend fun upsertInstallment(
        uid: String?,
        item: InstallmentItem,
        isNew: Boolean
    ): Result<Unit> {
        val scope = scopeFor(uid)
        dao.upsertInstallment(item.toEntity(scope))
        if (!uid.isNullOrBlank()) {
            return remote.upsertInstallment(item, isNewHint = isNew)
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
        if (!uid.isNullOrBlank()) {
            var lastFailure: Throwable? = null
            for (item in items) {
                val res = remote.upsertInstallment(item, isNewHint = false)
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
        if (!uid.isNullOrBlank()) {
            return remote.deleteInstallment(itemId)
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
        if (!uid.isNullOrBlank()) {
            return remote.upsertBankSetting(setting, isNewHint = isNew)
        }
        return Result.success(Unit)
    }

    override suspend fun deleteBankSetting(uid: String?, settingId: String): Result<Unit> {
        val scope = scopeFor(uid)
        dao.deleteBankSetting(settingId, scope)
        if (!uid.isNullOrBlank()) {
            return remote.deleteBankSetting(settingId)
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
        if (!uid.isNullOrBlank()) {
            return remote.upsertMortgage(loan, isNewHint = isNew)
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
        if (!uid.isNullOrBlank()) {
            var lastFailure: Throwable? = null
            for (loan in loans) {
                val res = remote.upsertMortgage(loan, isNewHint = false)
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
        if (!uid.isNullOrBlank()) {
            return remote.deleteMortgage(loanId)
        }
        return Result.success(Unit)
    }

    /**
     * 一鍵將本地訪客模式的分期、房貸與銀行設定遷移至已登入使用者的雲端 Firestore，並清除訪客待遷移清單。
     */
    override suspend fun migrateGuestDataToCloud(uid: String): Result<Int> {
        return try {
            val guestInstallments = dao.getInstallmentsOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }
            val guestBanks = dao.getBankSettingsOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }
            val guestMortgages = dao.getMortgagesOnce(LedgerDatabase.GUEST_SCOPE).map { it.toDomain() }

            var migratedCount = 0
            for (bank in guestBanks) {
                val res = remote.upsertBankSetting(bank, isNewHint = false)
                if (res.isSuccess) {
                    dao.upsertBankSetting(bank.toEntity(uid))
                }
            }
            for (item in guestInstallments) {
                val res = remote.upsertInstallment(item, isNewHint = false)
                if (res.isFailure) {
                    return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Migration failed"))
                }
                dao.upsertInstallment(item.toEntity(uid))
                migratedCount++
            }
            for (loan in guestMortgages) {
                val res = remote.upsertMortgage(loan, isNewHint = false)
                if (res.isFailure) {
                    return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Mortgage migration failed"))
                }
                dao.upsertMortgage(loan.toEntity(uid))
                migratedCount++
            }
            dao.deleteAllInstallmentsForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAllBankSettingsForScope(LedgerDatabase.GUEST_SCOPE)
            dao.deleteAllMortgagesForScope(LedgerDatabase.GUEST_SCOPE)
            Result.success(migratedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
