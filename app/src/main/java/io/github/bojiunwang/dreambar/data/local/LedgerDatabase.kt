package io.github.bojiunwang.dreambar.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * 檔案層級：Data / Room SQLite 資料庫單例
 * 套用模式：Singleton Pattern + Explicit Schema Migration
 *
 * 為什麼這樣設計（Why）：
 * 全應用程式共享單一 RoomDatabase 連線池，避免重複開啟 SQLite 檔案造成資源浪費或鎖定競爭，
 * 同時讓 WorkManager 背景提醒任務與前景 UI 共享同一份本地資料。
 * 版本升級皆透過明確的 Migration SQL 腳本保留既有帳本資料，絕不破壞性重建。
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
        RecurringExpenseEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class LedgerDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        const val GUEST_SCOPE = "guest"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE installments ADD COLUMN firstPeriodAmount INTEGER NOT NULL DEFAULT 0"
                )
                db.execSQL(
                    "ALTER TABLE installments ADD COLUMN interestRate REAL NOT NULL DEFAULT 0.0"
                )
                db.execSQL(
                    "UPDATE installments SET firstPeriodAmount = amountPerPeriod WHERE firstPeriodAmount = 0"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `mortgages` (
                        `id` TEXT NOT NULL,
                        `loanName` TEXT NOT NULL,
                        `bankName` TEXT NOT NULL,
                        `principalAmount` INTEGER NOT NULL,
                        `totalMonths` INTEGER NOT NULL,
                        `gracePeriodMonths` INTEGER NOT NULL,
                        `repaymentMethod` TEXT NOT NULL,
                        `startDate` TEXT NOT NULL,
                        `paymentDay` INTEGER NOT NULL,
                        `initialAnnualRate` REAL NOT NULL,
                        `rateSegmentsJson` TEXT NOT NULL,
                        `prepaymentsJson` TEXT NOT NULL,
                        `paymentOverridesJson` TEXT NOT NULL,
                        `bankActualMonthlyPayment` INTEGER,
                        `notes` TEXT NOT NULL,
                        `reminderEnabled` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `ownerScope` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE installments ADD COLUMN trueZeroAprConfirmed INTEGER")
                db.execSQL("ALTER TABLE installments ADD COLUMN handlingFeeAmount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE mortgages ADD COLUMN lockInPeriodMonths INTEGER")
                db.execSQL("ALTER TABLE mortgages ADD COLUMN earlyPrepaymentPenaltyRate REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE mortgages ADD COLUMN lockInConfirmed INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_interaction_logs` (
                        `id` TEXT NOT NULL,
                        `type` TEXT NOT NULL,
                        `triggerType` TEXT,
                        `targetRecordType` TEXT NOT NULL,
                        `targetRecordId` TEXT,
                        `questionKey` TEXT NOT NULL,
                        `selectedOptionKey` TEXT NOT NULL,
                        `selectedOptionLabel` TEXT NOT NULL,
                        `contextMetricsJson` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `ownerScope` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ai_coach_profiles` (
                        `ownerScope` TEXT NOT NULL,
                        `totalInteractions` INTEGER NOT NULL,
                        `preferEmergencyFundCount` INTEGER NOT NULL,
                        `preferPrepayMortgageCount` INTEGER NOT NULL,
                        `preferClearInstallmentCount` INTEGER NOT NULL,
                        `preferTreatSelfCount` INTEGER NOT NULL,
                        `preferShortenTermCount` INTEGER NOT NULL,
                        `preferReducePaymentCount` INTEGER NOT NULL,
                        `preferredVoiceStyle` TEXT NOT NULL,
                        `recentDecisionBulletsJson` TEXT NOT NULL,
                        `learningVersion` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`ownerScope`)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `charity_donations` (
                        `id` TEXT NOT NULL,
                        `organizationName` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `frequency` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `startDate` TEXT NOT NULL,
                        `deductionDay` INTEGER NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `bankName` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `pausedSince` TEXT,
                        `amountHistoryJson` TEXT NOT NULL,
                        `pauseIntervalsJson` TEXT NOT NULL,
                        `reminderEnabled` INTEGER NOT NULL,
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

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `income_records` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `kind` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `receivedDate` TEXT NOT NULL,
                        `active` INTEGER NOT NULL,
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

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE charity_donations ADD COLUMN customMonthsJson TEXT NOT NULL DEFAULT '[]'"
                )
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `daily_expenses` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `category` TEXT NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `bankName` TEXT NOT NULL,
                        `expenseDate` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `recurringTemplateId` TEXT,
                        `generatedCycle` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `ownerScope` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recurring_expenses` (
                        `id` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `amount` INTEGER NOT NULL,
                        `category` TEXT NOT NULL,
                        `paymentMethod` TEXT NOT NULL,
                        `bankName` TEXT NOT NULL,
                        `dayOfMonth` INTEGER NOT NULL,
                        `startDate` TEXT NOT NULL,
                        `active` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL,
                        `lastGeneratedCycle` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `ownerScope` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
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
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8
                    )
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
