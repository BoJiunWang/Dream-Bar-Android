package io.github.bojiunwang.dreamprogress.data.local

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
    entities = [InstallmentEntity::class, BankSettingEntity::class],
    version = 2,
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

        @Volatile
        private var INSTANCE: LedgerDatabase? = null

        fun getInstance(context: Context): LedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LedgerDatabase::class.java,
                    "installment_ledger.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
