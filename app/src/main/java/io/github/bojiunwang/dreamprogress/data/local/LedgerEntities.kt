package io.github.bojiunwang.dreamprogress.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.bojiunwang.dreamprogress.domain.model.BankSetting
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentCategory
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentItem

/**
 * 檔案層級：Data / Room SQLite 本地實體與映射層
 * 套用模式：Mapper Pattern（隔離 Room 表格結構與 Domain 模型）
 * 原生 API：Android Jetpack Room（SQLite ORM）
 *
 * 為什麼這樣設計（Why）：
 * 本地 SQLite 負責訪客模式離線儲存與登入後的本地即時快取，
 * 透過獨立 Entity 與雙向轉換函式避免資料庫欄位異動直接影響 UI 與 Domain 層。
 */
@Entity(tableName = "installments")
data class InstallmentEntity(
    @PrimaryKey val id: String,
    val itemName: String,
    val bankName: String,
    val totalAmount: Long,
    val totalPeriods: Int,
    val remainingPeriods: Int,
    val amountPerPeriod: Long,
    val firstPeriodAmount: Long = 0L,
    val interestRate: Double = 0.0,
    val billingDay: Int,
    val purchaseDate: String,
    val category: String,
    val notes: String,
    val reminderEnabled: Boolean,
    val lastAutoSettledCycle: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val ownerScope: String // "guest" 或 Firebase Auth UID，確保多帳號本地隔離
)

@Entity(tableName = "bank_settings")
data class BankSettingEntity(
    @PrimaryKey val id: String,
    val bankName: String,
    val statementClosingDay: Int,
    val paymentDueDay: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val ownerScope: String
)

fun InstallmentEntity.toDomain(): InstallmentItem = InstallmentItem(
    id = id,
    itemName = itemName,
    bankName = bankName,
    totalAmount = totalAmount,
    totalPeriods = totalPeriods,
    remainingPeriods = remainingPeriods,
    amountPerPeriod = amountPerPeriod,
    firstPeriodAmount = if (firstPeriodAmount > 0L) firstPeriodAmount else amountPerPeriod,
    interestRate = interestRate.coerceIn(0.0, 100.0),
    billingDay = billingDay,
    purchaseDate = purchaseDate,
    category = InstallmentCategory.normalizeForStorage(category),
    notes = notes,
    reminderEnabled = reminderEnabled,
    lastAutoSettledCycle = lastAutoSettledCycle,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun InstallmentItem.toEntity(ownerScope: String): InstallmentEntity = InstallmentEntity(
    id = id,
    itemName = itemName,
    bankName = bankName,
    totalAmount = totalAmount,
    totalPeriods = totalPeriods,
    remainingPeriods = remainingPeriods,
    amountPerPeriod = amountPerPeriod,
    firstPeriodAmount = effectiveFirstPeriodAmount,
    interestRate = interestRate.coerceIn(0.0, 100.0),
    billingDay = billingDay,
    purchaseDate = purchaseDate,
    category = InstallmentCategory.normalizeForStorage(category),
    notes = notes,
    reminderEnabled = reminderEnabled,
    lastAutoSettledCycle = lastAutoSettledCycle,
    createdAt = createdAt,
    updatedAt = updatedAt,
    ownerScope = ownerScope
)

fun BankSettingEntity.toDomain(): BankSetting = BankSetting(
    id = id,
    bankName = bankName,
    statementClosingDay = statementClosingDay,
    paymentDueDay = paymentDueDay,
    createdAt = createdAt,
    updatedAt = updatedAt
)

fun BankSetting.toEntity(ownerScope: String): BankSettingEntity = BankSettingEntity(
    id = id,
    bankName = bankName,
    statementClosingDay = statementClosingDay,
    paymentDueDay = paymentDueDay,
    createdAt = createdAt,
    updatedAt = updatedAt,
    ownerScope = ownerScope
)
