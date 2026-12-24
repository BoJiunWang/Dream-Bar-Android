package io.github.bojiunwang.dreambar.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 檔案層級：Data / Room SQLite 資料庫單例
 * 套用模式：Singleton Pattern + Clean Schema Baseline（v8）
 *
 * 為什麼這樣設計（Why）：
 * 1. 全應用程式共享單一 RoomDatabase 連線池，避免重複開啟 SQLite 檔案造成資源浪費或鎖定競爭，
 *    同時讓 WorkManager 背景提醒任務與前景 UI 共享同一份本地資料。
 * 2. 自 1.1.0 基準版本起，以 Schema v8 作為乾淨起點，已移除 v1–v7 歷史遷移腳本；
 *    既裝裝置（v8）升級時可 100% 保留現有資料，極端過舊版本則透過 `fallbackToDestructiveMigration` 安全重建。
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

        @Volatile
        private var INSTANCE: LedgerDatabase? = null

        fun getInstance(context: Context): LedgerDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LedgerDatabase::class.java,
                    "installment_ledger.db"
                )
                    // 維持 v8 基準結構不變；若遇無法相容之過舊本地庫則安全重建避免啟動崩潰
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
