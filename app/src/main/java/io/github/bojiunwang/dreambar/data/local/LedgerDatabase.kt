package io.github.bojiunwang.dreambar.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 檔案層級：Data / Room SQLite 資料庫單例
 * 套用模式：Singleton Pattern + Explicit Non-Destructive Migration（v8 -> v9 -> v10）
 *
 * 為什麼這樣設計（Why）：
 * 1. 全應用程式共享單一 RoomDatabase 連線池，避免重複開啟 SQLite 檔案造成資源浪費或鎖定競爭，
 *    同時讓 WorkManager 背景提醒任務與前景 UI 共享同一份本地資料。
 * 2. 自 v9 起正式支援主流多帳戶記帳、帳戶間轉帳、子分類、專案標籤與電子發票號碼，
 *    `bookkeeping_accounts` 採 `(id, ownerScope)` 複合主鍵防止訪客與登入帳號的預設帳戶 ID 互相覆蓋；
 *    v10 再為 `daily_expenses` 新增 `cardBillSettled` 欄位，區分已繳清與未繳信用卡消費。
 *    皆透過顯式 [MIGRATION_8_9] / [MIGRATION_9_10] 純加法升級，確保既有 v8 裝置 100% 保留歷史資料。
 */
@Database(
    entities = [
        InstallmentEntity::class,
        BankSettingEntity::class,
        MortgageEntity::class,
        AiInteractionLogEntity::class,
        AiCoachProfileEntity::class,
        CharityDonationEntity::class,
        IncomeRecordEntity::class,
        DailyExpenseEntity::class,
        RecurringExpenseEntity::class,
        BookkeepingAccountEntity::class,
        AccountTransferEntity::class
    ],
    version = 10,
    exportSchema = false
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        const val GUEST_SCOPE = "guest"

        /**
         * 顯式非破壞性遷移（v8 -> v9）：
         * - 既有 `daily_expenses` 新增 `accountId`、`subcategory`、`tagsJson`、`invoiceNumber` 欄位（帶安全預設值）。
         * - 既有 `income_records` 新增 `accountId` 欄位（帶安全預設值）。
         * - 新增 `bookkeeping_accounts` 與 `account_transfers` 兩張資料表。
         */
        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_expenses ADD COLUMN accountId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE daily_expenses ADD COLUMN subcategory TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE daily_expenses ADD COLUMN tagsJson TEXT NOT NULL DEFAULT '[]'")
                db.execSQL("ALTER TABLE daily_expenses ADD COLUMN invoiceNumber TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE income_records ADD COLUMN accountId TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bookkeeping_accounts` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `initialBalance` INTEGER NOT NULL,
                        `linkedBankName` TEXT NOT NULL,
                        `includeInNetWorth` INTEGER NOT NULL,
                        `active` INTEGER NOT NULL,
                        `sortOrder` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `ownerScope` TEXT NOT NULL,
                        PRIMARY KEY(`id`, `ownerScope`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `account_transfers` (
                        `id` TEXT NOT NULL,
                        `fromAccountId` TEXT NOT NULL,
                        `toAccountId` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `fee` INTEGER NOT NULL,
                        `transferDate` TEXT NOT NULL,
                        `tagsJson` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `ownerScope` TEXT NOT NULL,
                        PRIMARY KEY(`id`, `ownerScope`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * 顯式非破壞性遷移（v9 -> v10）：
         * - 既有 `daily_expenses` 新增 `cardBillSettled` 欄位（預設 0 = false），
         *   供已繳清信用卡帳單匯入與手動標記區分未繳卡費與已結清消費。
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_expenses ADD COLUMN cardBillSettled INTEGER NOT NULL DEFAULT 0")
            }
        }

        @Volatile
        private var INSTANCE: LedgerDatabase? = null

        fun getInstance(context: Context): LedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LedgerDatabase::class.java,
                    "installment_ledger.db"
                )
                    .addMigrations(MIGRATION_8_9, MIGRATION_9_10)
                    // 僅在遇無法相容之極舊版本時安全重建，v8->v9->v10 永遠走顯式非破壞性遷移
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
