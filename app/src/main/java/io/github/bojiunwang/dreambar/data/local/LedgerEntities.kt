package io.github.bojiunwang.dreambar.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.engine.MortgageJsonCodec
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod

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

@Entity(tableName = "mortgages")
data class MortgageEntity(
    @PrimaryKey val id: String,
    val loanName: String,
    val bankName: String,
    val principalAmount: Long,
    val totalMonths: Int,
    val gracePeriodMonths: Int,
    val repaymentMethod: String,
    val startDate: String,
    val paymentDay: Int,
    val initialAnnualRate: Double,
    val rateSegmentsJson: String,
    val prepaymentsJson: String,
    val paymentOverridesJson: String,
    val bankActualMonthlyPayment: Long?,
    val notes: String,
    val reminderEnabled: Boolean,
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

fun MortgageEntity.toDomain(): MortgageLoan {
    val safeMonths = totalMonths.coerceIn(MortgageAmortizationEngine.MIN_MONTHS, MortgageAmortizationEngine.MAX_MONTHS)
    val safeGrace = gracePeriodMonths.coerceIn(0, (safeMonths - 1).coerceAtLeast(0))
    val method = MortgageRepaymentMethod.entries.firstOrNull { it.name == repaymentMethod }
        ?: MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT
    return MortgageLoan(
        id = id,
        loanName = loanName,
        bankName = bankName,
        principalAmount = principalAmount.coerceIn(1L, MortgageAmortizationEngine.MAX_PRINCIPAL),
        totalMonths = safeMonths,
        gracePeriodMonths = safeGrace,
        repaymentMethod = method,
        startDate = startDate,
        paymentDay = paymentDay.coerceIn(1, 31),
        initialAnnualRate = initialAnnualRate.coerceIn(0.0, 30.0),
        rateSegments = MortgageJsonCodec.decodeRateSegments(rateSegmentsJson),
        prepayments = MortgageJsonCodec.decodePrepayments(prepaymentsJson),
        paymentOverrides = MortgageJsonCodec.decodePaymentOverrides(paymentOverridesJson),
        bankActualMonthlyPayment = bankActualMonthlyPayment?.takeIf { it > 0L },
        notes = notes,
        reminderEnabled = reminderEnabled,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

fun MortgageLoan.toEntity(ownerScope: String): MortgageEntity {
    val safeMonths = totalMonths.coerceIn(MortgageAmortizationEngine.MIN_MONTHS, MortgageAmortizationEngine.MAX_MONTHS)
    val safeGrace = gracePeriodMonths.coerceIn(0, (safeMonths - 1).coerceAtLeast(0))
    return MortgageEntity(
        id = id,
        loanName = loanName,
        bankName = bankName,
        principalAmount = principalAmount.coerceIn(1L, MortgageAmortizationEngine.MAX_PRINCIPAL),
        totalMonths = safeMonths,
        gracePeriodMonths = safeGrace,
        repaymentMethod = repaymentMethod.name,
        startDate = startDate,
        paymentDay = paymentDay.coerceIn(1, 31),
        initialAnnualRate = initialAnnualRate.coerceIn(0.0, 30.0),
        rateSegmentsJson = MortgageJsonCodec.encodeRateSegments(rateSegments),
        prepaymentsJson = MortgageJsonCodec.encodePrepayments(prepayments),
        paymentOverridesJson = MortgageJsonCodec.encodePaymentOverrides(paymentOverrides),
        bankActualMonthlyPayment = bankActualMonthlyPayment?.takeIf { it > 0L },
        notes = notes,
        reminderEnabled = reminderEnabled,
        createdAt = createdAt,
        updatedAt = updatedAt,
        ownerScope = ownerScope
    )
}
