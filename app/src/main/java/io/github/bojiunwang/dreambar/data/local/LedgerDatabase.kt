package io.github.bojiunwang.dreambar.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 檔案層級：Data / Room SQLite 資料庫單例
 * 套用模式：Singleton Pattern + Explicit Non-Destructive Migration（v8 -> v9 -> v10 -> v11）
 *
 * 為什麼這樣設計（Why）：
 * 1. 全應用程式共享單一 RoomDatabase 連線池，避免重複開啟 SQLite 檔案造成資源浪費或鎖定競爭，
 *    同時讓 WorkManager 背景提醒任務與前景 UI 共享同一份本地資料。
 * 2. 自 v9 起正式支援主流多帳戶記帳、帳戶間轉帳、子分類、專案標籤與電子發票號碼；
 *    v10 再為 `daily_expenses` 新增 `cardBillSettled` 欄位，區分已繳清與未繳信用卡消費；
 *    v11 透過無損重建表遷移 [MIGRATION_10_11] 將 `bookkeeping_accounts` 收斂為 `(id, ownerScope)`
 *    複合主鍵、`account_transfers` 收斂為單欄 `id` 主鍵，確保舊版 v8、AI Studio v10 與 v1.1.2/v1.1.3
 *    安裝裝置覆蓋升級時皆 100% 通過 schema 驗證且零資料遺失。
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
        AccountTransferEntity::class,
        StatementImportRuleEntity::class,
        SpriteDailySessionEntity::class
    ],
    version = 15,
    exportSchema = false
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao
    abstract fun spriteSessionDao(): SpriteSessionDao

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
                        PRIMARY KEY(`id`)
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

        /**
         * 顯式非破壞性遷移（v10 -> v11）：
         * 修復已安裝 AI Studio v10（`bookkeeping_accounts` 單欄主鍵 `id`）或
         * v1.1.2/v1.1.3（`account_transfers` 誤設複合主鍵）裝置覆蓋升級時的
         * `IllegalStateException: Room cannot verify the data integrity` 閃退。
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `bookkeeping_accounts_v11` (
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
                    INSERT OR REPLACE INTO `bookkeeping_accounts_v11` (
                        `id`, `name`, `type`, `initialBalance`, `linkedBankName`,
                        `includeInNetWorth`, `active`, `sortOrder`, `createdAt`, `updatedAt`, `ownerScope`
                    )
                    SELECT
                        `id`, `name`, `type`, `initialBalance`, `linkedBankName`,
                        `includeInNetWorth`, `active`, `sortOrder`, `createdAt`, `updatedAt`, `ownerScope`
                    FROM `bookkeeping_accounts`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `bookkeeping_accounts`")
                db.execSQL("ALTER TABLE `bookkeeping_accounts_v11` RENAME TO `bookkeeping_accounts`")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `account_transfers_v11` (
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
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `account_transfers_v11` (
                        `id`, `fromAccountId`, `toAccountId`, `amount`, `fee`,
                        `transferDate`, `tagsJson`, `notes`, `createdAt`, `updatedAt`, `ownerScope`
                    )
                    SELECT
                        `id`, `fromAccountId`, `toAccountId`, `amount`, `fee`,
                        `transferDate`, `tagsJson`, `notes`, `createdAt`, `updatedAt`, `ownerScope`
                    FROM `account_transfers`
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE `account_transfers`")
                db.execSQL("ALTER TABLE `account_transfers_v11` RENAME TO `account_transfers`")
            }
        }

        /**
         * 顯式非破壞性遷移（v11 -> v12）：
         * 新增 `statement_import_rules` 資料表（採 `(id, ownerScope)` 複合主鍵），
         * 儲存 AI PDF 帳單學習記憶規則，保留既有 11 張資料表完整不動。
         */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `statement_import_rules` (
                        `id` TEXT NOT NULL,
                        `merchantKey` TEXT NOT NULL,
                        `sampleMerchantName` TEXT NOT NULL,
                        `bankKey` TEXT NOT NULL,
                        `sourceLineKind` TEXT NOT NULL,
                        `signatureTotalPeriods` INTEGER,
                        `signatureAmountPerPeriod` INTEGER,
                        `targetDestination` TEXT NOT NULL,
                        `preferredDecision` TEXT NOT NULL,
                        `hasExplicitExistingDecision` INTEGER NOT NULL,
                        `customTitle` TEXT NOT NULL,
                        `dailyCategory` TEXT NOT NULL,
                        `subcategory` TEXT NOT NULL,
                        `tagsJson` TEXT NOT NULL,
                        `preferredAccountId` TEXT,
                        `installmentCategory` TEXT NOT NULL,
                        `charityKind` TEXT NOT NULL,
                        `charityFrequency` TEXT NOT NULL,
                        `charityPaymentMethod` TEXT NOT NULL,
                        `linkedRecordType` TEXT NOT NULL,
                        `linkedRecordId` TEXT,
                        `hitCount` INTEGER NOT NULL,
                        `lastUsedAt` INTEGER NOT NULL,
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
         * 顯式非破壞性遷移（v12 -> v13）：
         * - 既有 `daily_expenses` 新增可選欄位 `billingCycle`（預設 NULL），
         *   供信用卡延遲請款（如結帳日前一天消費被歸入下期帳單）或 PDF 帳單匯入顯式指定帳單期別。
         */
        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_expenses ADD COLUMN billingCycle TEXT")
            }
        }

        /**
         * 顯式非破壞性遷移（v13 -> v14）：
         * - `daily_expenses` 新增對外轉帳欄位：`transferFee`、`counterpartyName`、`counterpartyBank`。
         * - `income_records` 新增對外轉入欄位：`counterpartyName`、`counterpartyBank`。
         */
        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE daily_expenses ADD COLUMN transferFee INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE daily_expenses ADD COLUMN counterpartyName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE daily_expenses ADD COLUMN counterpartyBank TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE income_records ADD COLUMN counterpartyName TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE income_records ADD COLUMN counterpartyBank TEXT NOT NULL DEFAULT ''")
            }
        }

        /**
         * 顯式非破壞性遷移（v14 -> v15）：
         * 新增僅存本機的單表 `sprite_daily_sessions`，以 `ownerScope` 隔離當日圓夢小精靈多輪對話與共享額度。
         */
        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `sprite_daily_sessions` (
                        `ownerScope` TEXT NOT NULL,
                        `dateKey` TEXT NOT NULL,
                        `aiCallsUsed` INTEGER NOT NULL,
                        `threadsJson` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`ownerScope`)
                    )
                    """.trimIndent()
                )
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
                    .addMigrations(
                        MIGRATION_8_9,
                        MIGRATION_9_10,
                        MIGRATION_10_11,
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15
                    )
                    // 僅在遇無法相容之極舊版本時安全重建，v8->v15 永遠走顯式非破壞性遷移
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
