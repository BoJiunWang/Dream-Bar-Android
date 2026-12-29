package io.github.bojiunwang.dreambar.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/**
 * 檔案層級：Data / Room DAO 資料存取層
 * 套用模式：Data Access Object (DAO) Pattern
 * 原生 API：Jetpack Room + Kotlin Flow
 *
 * 為什麼這樣設計（Why）：
 * 所有查詢回傳 Flow 供 Compose 層響應式觀察，所有寫入皆為 suspend 函式於背景執行，
 * 並以 ownerScope 區隔訪客資料與不同 Google 帳號的本地快取，確保切換帳號零資料污染。
 */
@Dao
interface LedgerDao {

    @Query("SELECT * FROM installments WHERE ownerScope = :ownerScope ORDER BY updatedAt DESC")
    fun observeInstallments(ownerScope: String): Flow<List<InstallmentEntity>>

    @Query("SELECT * FROM installments WHERE ownerScope = :ownerScope ORDER BY updatedAt DESC")
    suspend fun getInstallmentsOnce(ownerScope: String): List<InstallmentEntity>

    @Query("SELECT * FROM installments ORDER BY updatedAt DESC")
    suspend fun getAllInstallmentsForReminder(): List<InstallmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInstallment(entity: InstallmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInstallments(entities: List<InstallmentEntity>)

    @Query("DELETE FROM installments WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun deleteInstallment(id: String, ownerScope: String)

    @Query("DELETE FROM installments WHERE ownerScope = :ownerScope")
    suspend fun deleteAllInstallmentsForScope(ownerScope: String)

    @Transaction
    suspend fun replaceInstallmentsForScope(ownerScope: String, entities: List<InstallmentEntity>) {
        deleteAllInstallmentsForScope(ownerScope)
        if (entities.isNotEmpty()) {
            upsertInstallments(entities)
        }
    }

    @Query("SELECT * FROM bank_settings WHERE ownerScope = :ownerScope ORDER BY bankName ASC")
    fun observeBankSettings(ownerScope: String): Flow<List<BankSettingEntity>>

    @Query("SELECT * FROM bank_settings WHERE ownerScope = :ownerScope ORDER BY bankName ASC")
    suspend fun getBankSettingsOnce(ownerScope: String): List<BankSettingEntity>

    @Query("SELECT * FROM bank_settings ORDER BY bankName ASC")
    suspend fun getAllBankSettingsForReminder(): List<BankSettingEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBankSetting(entity: BankSettingEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBankSettings(entities: List<BankSettingEntity>)

    @Query("DELETE FROM bank_settings WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun deleteBankSetting(id: String, ownerScope: String)

    @Query("DELETE FROM bank_settings WHERE ownerScope = :ownerScope")
    suspend fun deleteAllBankSettingsForScope(ownerScope: String)

    @Transaction
    suspend fun replaceBankSettingsForScope(ownerScope: String, entities: List<BankSettingEntity>) {
        deleteAllBankSettingsForScope(ownerScope)
        if (entities.isNotEmpty()) {
            upsertBankSettings(entities)
        }
    }

    @Query("SELECT * FROM mortgages WHERE ownerScope = :ownerScope ORDER BY updatedAt DESC")
    fun observeMortgages(ownerScope: String): Flow<List<MortgageEntity>>

    @Query("SELECT * FROM mortgages WHERE ownerScope = :ownerScope ORDER BY updatedAt DESC")
    suspend fun getMortgagesOnce(ownerScope: String): List<MortgageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMortgage(entity: MortgageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMortgages(entities: List<MortgageEntity>)

    @Query("DELETE FROM mortgages WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun deleteMortgage(id: String, ownerScope: String)

    @Query("DELETE FROM mortgages WHERE ownerScope = :ownerScope")
    suspend fun deleteAllMortgagesForScope(ownerScope: String)

    @Transaction
    suspend fun replaceMortgagesForScope(ownerScope: String, entities: List<MortgageEntity>) {
        deleteAllMortgagesForScope(ownerScope)
        if (entities.isNotEmpty()) {
            upsertMortgages(entities)
        }
    }

    @Query("SELECT * FROM ai_interaction_logs WHERE ownerScope = :ownerScope ORDER BY createdAt DESC LIMIT 120")
    fun observeAiInteractionLogs(ownerScope: String): Flow<List<AiInteractionLogEntity>>

    @Query("SELECT * FROM ai_interaction_logs WHERE ownerScope = :ownerScope ORDER BY createdAt DESC LIMIT 120")
    suspend fun getAiInteractionLogsOnce(ownerScope: String): List<AiInteractionLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiInteractionLog(entity: AiInteractionLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiInteractionLogs(entities: List<AiInteractionLogEntity>)

    @Query("DELETE FROM ai_interaction_logs WHERE ownerScope = :ownerScope")
    suspend fun deleteAllAiInteractionLogsForScope(ownerScope: String)

    @Transaction
    suspend fun replaceAiInteractionLogsForScope(
        ownerScope: String,
        entities: List<AiInteractionLogEntity>
    ) {
        deleteAllAiInteractionLogsForScope(ownerScope)
        if (entities.isNotEmpty()) {
            upsertAiInteractionLogs(entities)
        }
    }

    @Query("SELECT * FROM ai_coach_profiles WHERE ownerScope = :ownerScope LIMIT 1")
    fun observeAiCoachProfile(ownerScope: String): Flow<AiCoachProfileEntity?>

    @Query("SELECT * FROM ai_coach_profiles WHERE ownerScope = :ownerScope LIMIT 1")
    suspend fun getAiCoachProfileOnce(ownerScope: String): AiCoachProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAiCoachProfile(entity: AiCoachProfileEntity)

    @Query("DELETE FROM ai_coach_profiles WHERE ownerScope = :ownerScope")
    suspend fun deleteAiCoachProfileForScope(ownerScope: String)

    @Query("SELECT * FROM charity_donations WHERE ownerScope = :ownerScope ORDER BY updatedAt DESC")
    fun observeCharityDonations(ownerScope: String): Flow<List<CharityDonationEntity>>

    @Query("SELECT * FROM charity_donations WHERE ownerScope = :ownerScope ORDER BY updatedAt DESC")
    suspend fun getCharityDonationsOnce(ownerScope: String): List<CharityDonationEntity>

    @Query("SELECT * FROM charity_donations ORDER BY updatedAt DESC")
    suspend fun getAllCharityDonationsForReminder(): List<CharityDonationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCharityDonation(entity: CharityDonationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCharityDonations(entities: List<CharityDonationEntity>)

    @Query("DELETE FROM charity_donations WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun deleteCharityDonation(id: String, ownerScope: String)

    @Query("DELETE FROM charity_donations WHERE ownerScope = :ownerScope")
    suspend fun deleteAllCharityDonationsForScope(ownerScope: String)

    @Transaction
    suspend fun replaceCharityDonationsForScope(
        ownerScope: String,
        entities: List<CharityDonationEntity>
    ) {
        deleteAllCharityDonationsForScope(ownerScope)
        if (entities.isNotEmpty()) {
            upsertCharityDonations(entities)
        }
    }

    @Query("SELECT * FROM income_records WHERE ownerScope = :ownerScope ORDER BY updatedAt DESC")
    fun observeIncomeRecords(ownerScope: String): Flow<List<IncomeRecordEntity>>

    @Query("SELECT * FROM income_records WHERE ownerScope = :ownerScope ORDER BY updatedAt DESC")
    suspend fun getIncomeRecordsOnce(ownerScope: String): List<IncomeRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncomeRecord(entity: IncomeRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncomeRecords(entities: List<IncomeRecordEntity>)

    @Query("DELETE FROM income_records WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun deleteIncomeRecord(id: String, ownerScope: String)

    @Query("DELETE FROM income_records WHERE ownerScope = :ownerScope")
    suspend fun deleteAllIncomeRecordsForScope(ownerScope: String)

    @Transaction
    suspend fun replaceIncomeRecordsForScope(
        ownerScope: String,
        entities: List<IncomeRecordEntity>
    ) {
        deleteAllIncomeRecordsForScope(ownerScope)
        if (entities.isNotEmpty()) {
            upsertIncomeRecords(entities)
        }
    }

    @Query("SELECT * FROM daily_expenses WHERE ownerScope = :ownerScope ORDER BY expenseDate DESC, updatedAt DESC")
    fun observeDailyExpenses(ownerScope: String): Flow<List<DailyExpenseEntity>>

    @Query("SELECT * FROM daily_expenses WHERE ownerScope = :ownerScope ORDER BY expenseDate DESC, updatedAt DESC")
    suspend fun getDailyExpensesOnce(ownerScope: String): List<DailyExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyExpense(entity: DailyExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDailyExpenses(entities: List<DailyExpenseEntity>)

    @Query("DELETE FROM daily_expenses WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun deleteDailyExpense(id: String, ownerScope: String)

    @Query("DELETE FROM daily_expenses WHERE ownerScope = :ownerScope")
    suspend fun deleteAllDailyExpensesForScope(ownerScope: String)

    @Transaction
    suspend fun replaceDailyExpensesForScope(
        ownerScope: String,
        entities: List<DailyExpenseEntity>
    ) {
        deleteAllDailyExpensesForScope(ownerScope)
        if (entities.isNotEmpty()) {
            upsertDailyExpenses(entities)
        }
    }

    @Query("SELECT * FROM recurring_expenses WHERE ownerScope = :ownerScope ORDER BY active DESC, dayOfMonth ASC, updatedAt DESC")
    fun observeRecurringExpenses(ownerScope: String): Flow<List<RecurringExpenseEntity>>

    @Query("SELECT * FROM recurring_expenses WHERE ownerScope = :ownerScope ORDER BY active DESC, dayOfMonth ASC, updatedAt DESC")
    suspend fun getRecurringExpensesOnce(ownerScope: String): List<RecurringExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringExpense(entity: RecurringExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecurringExpenses(entities: List<RecurringExpenseEntity>)

    @Query("DELETE FROM recurring_expenses WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun deleteRecurringExpense(id: String, ownerScope: String)

    @Query("DELETE FROM recurring_expenses WHERE ownerScope = :ownerScope")
    suspend fun deleteAllRecurringExpensesForScope(ownerScope: String)

    @Transaction
    suspend fun replaceRecurringExpensesForScope(
        ownerScope: String,
        entities: List<RecurringExpenseEntity>
    ) {
        deleteAllRecurringExpensesForScope(ownerScope)
        if (entities.isNotEmpty()) {
            upsertRecurringExpenses(entities)
        }
    }

    @Query("SELECT * FROM bookkeeping_accounts WHERE ownerScope = :ownerScope ORDER BY active DESC, sortOrder ASC, createdAt ASC")
    fun observeBookkeepingAccounts(ownerScope: String): Flow<List<BookkeepingAccountEntity>>

    @Query("SELECT * FROM bookkeeping_accounts WHERE ownerScope = :ownerScope ORDER BY active DESC, sortOrder ASC, createdAt ASC")
    suspend fun getBookkeepingAccountsOnce(ownerScope: String): List<BookkeepingAccountEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookkeepingAccount(entity: BookkeepingAccountEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBookkeepingAccounts(entities: List<BookkeepingAccountEntity>)

    @Query("DELETE FROM bookkeeping_accounts WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun deleteBookkeepingAccount(id: String, ownerScope: String)

    @Query("DELETE FROM bookkeeping_accounts WHERE ownerScope = :ownerScope")
    suspend fun deleteAllBookkeepingAccountsForScope(ownerScope: String)

    @Transaction
    suspend fun replaceBookkeepingAccountsForScope(
        ownerScope: String,
        entities: List<BookkeepingAccountEntity>
    ) {
        deleteAllBookkeepingAccountsForScope(ownerScope)
        if (entities.isNotEmpty()) {
            upsertBookkeepingAccounts(entities)
        }
    }

    @Query("SELECT * FROM account_transfers WHERE ownerScope = :ownerScope ORDER BY transferDate DESC, updatedAt DESC")
    fun observeAccountTransfers(ownerScope: String): Flow<List<AccountTransferEntity>>

    @Query("SELECT * FROM account_transfers WHERE ownerScope = :ownerScope ORDER BY transferDate DESC, updatedAt DESC")
    suspend fun getAccountTransfersOnce(ownerScope: String): List<AccountTransferEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccountTransfer(entity: AccountTransferEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAccountTransfers(entities: List<AccountTransferEntity>)

    @Query("DELETE FROM account_transfers WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun deleteAccountTransfer(id: String, ownerScope: String)

    @Query("DELETE FROM account_transfers WHERE ownerScope = :ownerScope")
    suspend fun deleteAllAccountTransfersForScope(ownerScope: String)

    @Transaction
    suspend fun replaceAccountTransfersForScope(
        ownerScope: String,
        entities: List<AccountTransferEntity>
    ) {
        deleteAllAccountTransfersForScope(ownerScope)
        if (entities.isNotEmpty()) {
            upsertAccountTransfers(entities)
        }
    }

    @Query("SELECT * FROM statement_import_rules WHERE ownerScope = :ownerScope ORDER BY lastUsedAt DESC, hitCount DESC")
    fun observeStatementImportRules(ownerScope: String): Flow<List<StatementImportRuleEntity>>

    @Query("SELECT * FROM statement_import_rules WHERE ownerScope = :ownerScope ORDER BY lastUsedAt DESC, hitCount DESC")
    suspend fun getStatementImportRulesOnce(ownerScope: String): List<StatementImportRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStatementImportRule(entity: StatementImportRuleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertStatementImportRules(entities: List<StatementImportRuleEntity>)

    @Query("DELETE FROM statement_import_rules WHERE id = :id AND ownerScope = :ownerScope")
    suspend fun deleteStatementImportRule(id: String, ownerScope: String)

    @Query("DELETE FROM statement_import_rules WHERE ownerScope = :ownerScope")
    suspend fun deleteAllStatementImportRulesForScope(ownerScope: String)

    @Transaction
    suspend fun replaceStatementImportRulesForScope(
        ownerScope: String,
        entities: List<StatementImportRuleEntity>
    ) {
        deleteAllStatementImportRulesForScope(ownerScope)
        if (entities.isNotEmpty()) {
            upsertStatementImportRules(entities)
        }
    }
}




