package io.github.bojiunwang.dreambar.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import io.github.bojiunwang.dreambar.domain.engine.CharityDonationEngine
import io.github.bojiunwang.dreambar.domain.engine.CharityDonationJsonCodec
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.IncomeEngine
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.engine.MortgageJsonCodec
import io.github.bojiunwang.dreambar.domain.model.AiInteractionLog
import io.github.bojiunwang.dreambar.domain.model.AiInteractionType
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DebtTriggerType
import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.TargetRecordType
import io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile
import org.json.JSONArray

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
    val trueZeroAprConfirmed: Boolean? = null,
    val handlingFeeAmount: Long = 0L,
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
    val lockInPeriodMonths: Int? = null,
    val earlyPrepaymentPenaltyRate: Double = 0.0,
    val lockInConfirmed: Boolean = false,
    val notes: String,
    val reminderEnabled: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val ownerScope: String
)

@Entity(tableName = "ai_interaction_logs")
data class AiInteractionLogEntity(
    @PrimaryKey val id: String,
    val type: String,
    val triggerType: String?,
    val targetRecordType: String,
    val targetRecordId: String?,
    val questionKey: String,
    val selectedOptionKey: String,
    val selectedOptionLabel: String,
    val contextMetricsJson: String,
    val createdAt: Long,
    val ownerScope: String
)

@Entity(tableName = "ai_coach_profiles")
data class AiCoachProfileEntity(
    @PrimaryKey val ownerScope: String,
    val totalInteractions: Int,
    val preferEmergencyFundCount: Int,
    val preferPrepayMortgageCount: Int,
    val preferClearInstallmentCount: Int,
    val preferTreatSelfCount: Int,
    val preferShortenTermCount: Int,
    val preferReducePaymentCount: Int,
    val preferredVoiceStyle: String,
    val recentDecisionBulletsJson: String,
    val learningVersion: Int,
    val updatedAt: Long
)

@Entity(tableName = "charity_donations")
data class CharityDonationEntity(
    @PrimaryKey val id: String,
    val organizationName: String,
    val kind: String,
    val frequency: String,
    val amount: Long,
    val startDate: String,
    val deductionDay: Int,
    val paymentMethod: String,
    val bankName: String,
    val status: String,
    val pausedSince: String?,
    val amountHistoryJson: String,
    val pauseIntervalsJson: String,
    val customMonthsJson: String = "[]",
    val reminderEnabled: Boolean,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
    val ownerScope: String
)

@Entity(tableName = "income_records")
data class IncomeRecordEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val kind: String,
    val amount: Long,
    val receivedDate: String,
    val active: Boolean,
    val notes: String,
    val accountId: String = "",
    val counterpartyName: String = "",
    val counterpartyBank: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val ownerScope: String
)

@Entity(tableName = "daily_expenses")
data class DailyExpenseEntity(
    @PrimaryKey val id: String,
    val title: String,
    val amount: Long,
    val category: String,
    val paymentMethod: String,
    val bankName: String,
    val expenseDate: String,
    val notes: String,
    val recurringTemplateId: String?,
    val generatedCycle: String?,
    val accountId: String = "",
    val subcategory: String = "",
    val tagsJson: String = "[]",
    val invoiceNumber: String = "",
    val cardBillSettled: Boolean = false,
    val billingCycle: String? = null,
    val transferFee: Long = 0L,
    val counterpartyName: String = "",
    val counterpartyBank: String = "",
    val createdAt: Long,
    val updatedAt: Long,
    val ownerScope: String
)

@Entity(
    tableName = "bookkeeping_accounts",
    primaryKeys = ["id", "ownerScope"]
)
data class BookkeepingAccountEntity(
    val id: String,
    val name: String,
    val type: String,
    val initialBalance: Long,
    val linkedBankName: String,
    val includeInNetWorth: Boolean,
    val active: Boolean,
    val sortOrder: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val ownerScope: String
)

@Entity(tableName = "account_transfers")
data class AccountTransferEntity(
    @PrimaryKey val id: String,
    val fromAccountId: String,
    val toAccountId: String,
    val amount: Long,
    val fee: Long,
    val transferDate: String,
    val tagsJson: String,
    val notes: String,
    val createdAt: Long,
    val updatedAt: Long,
    val ownerScope: String
)

@Entity(tableName = "recurring_expenses")
data class RecurringExpenseEntity(
    @PrimaryKey val id: String,
    val title: String,
    val amount: Long,
    val category: String,
    val paymentMethod: String,
    val bankName: String,
    val dayOfMonth: Int,
    val startDate: String,
    val active: Boolean,
    val notes: String,
    val lastGeneratedCycle: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val ownerScope: String
)

@Entity(
    tableName = "statement_import_rules",
    primaryKeys = ["id", "ownerScope"]
)
data class StatementImportRuleEntity(
    val id: String,
    val merchantKey: String,
    val sampleMerchantName: String,
    val bankKey: String,
    val sourceLineKind: String,
    val signatureTotalPeriods: Int?,
    val signatureAmountPerPeriod: Long?,
    val targetDestination: String,
    val preferredDecision: String,
    val hasExplicitExistingDecision: Boolean,
    val customTitle: String,
    val dailyCategory: String,
    val subcategory: String,
    val tagsJson: String,
    val preferredAccountId: String?,
    val installmentCategory: String,
    val charityKind: String,
    val charityFrequency: String,
    val charityPaymentMethod: String,
    val linkedRecordType: String,
    val linkedRecordId: String?,
    val hitCount: Int,
    val lastUsedAt: Long,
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
    trueZeroAprConfirmed = trueZeroAprConfirmed,
    handlingFeeAmount = handlingFeeAmount.coerceAtLeast(0L),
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
    trueZeroAprConfirmed = trueZeroAprConfirmed,
    handlingFeeAmount = handlingFeeAmount.coerceAtLeast(0L),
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
        lockInPeriodMonths = lockInPeriodMonths?.coerceIn(0, 120),
        earlyPrepaymentPenaltyRate = earlyPrepaymentPenaltyRate.coerceIn(0.0, 10.0),
        lockInConfirmed = lockInConfirmed,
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
        lockInPeriodMonths = lockInPeriodMonths?.coerceIn(0, 120),
        earlyPrepaymentPenaltyRate = earlyPrepaymentPenaltyRate.coerceIn(0.0, 10.0),
        lockInConfirmed = lockInConfirmed,
        notes = notes,
        reminderEnabled = reminderEnabled,
        createdAt = createdAt,
        updatedAt = updatedAt,
        ownerScope = ownerScope
    )
}

fun AiInteractionLogEntity.toDomain(): AiInteractionLog = AiInteractionLog(
    id = id,
    type = AiInteractionType.entries.firstOrNull { it.name == type } ?: AiInteractionType.MICRO_DECISION,
    triggerType = triggerType?.let { raw -> DebtTriggerType.entries.firstOrNull { it.name == raw } },
    targetRecordType = TargetRecordType.entries.firstOrNull { it.name == targetRecordType }
        ?: TargetRecordType.NONE,
    targetRecordId = targetRecordId?.takeIf { it.isNotBlank() },
    questionKey = questionKey,
    selectedOptionKey = selectedOptionKey,
    selectedOptionLabel = selectedOptionLabel,
    contextMetricsJson = contextMetricsJson.ifBlank { "{}" },
    createdAt = createdAt
)

fun AiInteractionLog.toEntity(ownerScope: String): AiInteractionLogEntity = AiInteractionLogEntity(
    id = id,
    type = type.name,
    triggerType = triggerType?.name,
    targetRecordType = targetRecordType.name,
    targetRecordId = targetRecordId?.takeIf { it.isNotBlank() },
    questionKey = questionKey.take(80),
    selectedOptionKey = selectedOptionKey.take(80),
    selectedOptionLabel = selectedOptionLabel.take(120),
    contextMetricsJson = contextMetricsJson.take(1024),
    createdAt = createdAt,
    ownerScope = ownerScope
)

fun AiCoachProfileEntity.toDomain(): UserFinancialCoachProfile {
    val bullets = runCatching {
        val arr = JSONArray(recentDecisionBulletsJson)
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i, "").trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    }.getOrDefault(emptyList())
    val style = SpriteVoiceStyle.entries.firstOrNull { it.name == preferredVoiceStyle }
        ?: SpriteVoiceStyle.WARM_HUMOR
    return UserFinancialCoachProfile(
        totalInteractions = totalInteractions.coerceAtLeast(0),
        preferEmergencyFundCount = preferEmergencyFundCount.coerceAtLeast(0),
        preferPrepayMortgageCount = preferPrepayMortgageCount.coerceAtLeast(0),
        preferClearInstallmentCount = preferClearInstallmentCount.coerceAtLeast(0),
        preferTreatSelfCount = preferTreatSelfCount.coerceAtLeast(0),
        preferShortenTermCount = preferShortenTermCount.coerceAtLeast(0),
        preferReducePaymentCount = preferReducePaymentCount.coerceAtLeast(0),
        preferredVoiceStyle = style,
        recentDecisionBullets = bullets,
        learningVersion = learningVersion.coerceAtLeast(0),
        updatedAt = updatedAt
    )
}

fun UserFinancialCoachProfile.toEntity(ownerScope: String): AiCoachProfileEntity {
    val encodedBullets = JSONArray().apply {
        recentDecisionBullets.take(8).forEach { put(it.take(80)) }
    }.toString()
    return AiCoachProfileEntity(
        ownerScope = ownerScope,
        totalInteractions = totalInteractions.coerceAtLeast(0),
        preferEmergencyFundCount = preferEmergencyFundCount.coerceAtLeast(0),
        preferPrepayMortgageCount = preferPrepayMortgageCount.coerceAtLeast(0),
        preferClearInstallmentCount = preferClearInstallmentCount.coerceAtLeast(0),
        preferTreatSelfCount = preferTreatSelfCount.coerceAtLeast(0),
        preferShortenTermCount = preferShortenTermCount.coerceAtLeast(0),
        preferReducePaymentCount = preferReducePaymentCount.coerceAtLeast(0),
        preferredVoiceStyle = preferredVoiceStyle.name,
        recentDecisionBulletsJson = encodedBullets,
        learningVersion = learningVersion.coerceAtLeast(0),
        updatedAt = updatedAt
    )
}

fun CharityDonationEntity.toDomain(): CharityDonation {
    val parsedKind = CharityDonationKind.entries.firstOrNull { it.name == kind }
        ?: CharityDonationKind.RECURRING
    val parsedFreq = CharityDonationFrequency.entries.firstOrNull { it.name == frequency }
        ?: if (parsedKind == CharityDonationKind.ONE_TIME) {
            CharityDonationFrequency.ONE_TIME
        } else {
            CharityDonationFrequency.MONTHLY
        }
    val parsedMethod = CharityPaymentMethod.entries.firstOrNull { it.name == paymentMethod }
        ?: CharityPaymentMethod.CREDIT_CARD
    val parsedStatus = CharityDonationStatus.entries.firstOrNull { it.name == status }
        ?: if (parsedKind == CharityDonationKind.ONE_TIME) {
            CharityDonationStatus.COMPLETED
        } else {
            CharityDonationStatus.ACTIVE
        }
    return CharityDonation(
        id = id,
        organizationName = organizationName,
        kind = parsedKind,
        frequency = if (parsedKind == CharityDonationKind.ONE_TIME) {
            CharityDonationFrequency.ONE_TIME
        } else if (parsedFreq == CharityDonationFrequency.ONE_TIME) {
            CharityDonationFrequency.MONTHLY
        } else {
            parsedFreq
        },
        amount = amount.coerceIn(1L, CharityDonationEngine.MAX_AMOUNT),
        startDate = startDate,
        deductionDay = deductionDay.coerceIn(1, 31),
        paymentMethod = parsedMethod,
        bankName = bankName,
        status = if (parsedKind == CharityDonationKind.ONE_TIME) {
            CharityDonationStatus.COMPLETED
        } else if (parsedStatus == CharityDonationStatus.COMPLETED) {
            CharityDonationStatus.ACTIVE
        } else {
            parsedStatus
        },
        pausedSince = pausedSince?.takeIf { it.isNotBlank() },
        amountHistory = CharityDonationJsonCodec.decodeAmountHistory(amountHistoryJson),
        pauseIntervals = CharityDonationJsonCodec.decodePauseIntervals(pauseIntervalsJson),
        customMonths = if (parsedKind == CharityDonationKind.RECURRING && parsedFreq == CharityDonationFrequency.CUSTOM_MONTHS) {
            CharityDonationJsonCodec.decodeCustomMonths(customMonthsJson)
        } else {
            emptyList()
        },
        reminderEnabled = reminderEnabled,
        notes = notes,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

fun CharityDonation.toEntity(ownerScope: String): CharityDonationEntity {
    val safeFrequency = if (kind == CharityDonationKind.ONE_TIME) {
        CharityDonationFrequency.ONE_TIME
    } else if (frequency == CharityDonationFrequency.ONE_TIME) {
        CharityDonationFrequency.MONTHLY
    } else {
        frequency
    }
    val safeStatus = if (kind == CharityDonationKind.ONE_TIME) {
        CharityDonationStatus.COMPLETED
    } else if (status == CharityDonationStatus.COMPLETED) {
        CharityDonationStatus.ACTIVE
    } else {
        status
    }
    return CharityDonationEntity(
        id = id,
        organizationName = organizationName.trim().take(120),
        kind = kind.name,
        frequency = safeFrequency.name,
        amount = amount.coerceIn(1L, CharityDonationEngine.MAX_AMOUNT),
        startDate = startDate.trim().take(20),
        deductionDay = deductionDay.coerceIn(1, 31),
        paymentMethod = paymentMethod.name,
        bankName = bankName.trim().take(60),
        status = safeStatus.name,
        pausedSince = if (safeStatus == CharityDonationStatus.PAUSED) {
            pausedSince?.trim()?.take(20)?.ifEmpty { null }
        } else {
            null
        },
        amountHistoryJson = CharityDonationJsonCodec.encodeAmountHistory(amountHistory),
        pauseIntervalsJson = CharityDonationJsonCodec.encodePauseIntervals(pauseIntervals),
        customMonthsJson = if (kind == CharityDonationKind.RECURRING && safeFrequency == CharityDonationFrequency.CUSTOM_MONTHS) {
            CharityDonationJsonCodec.encodeCustomMonths(customMonths)
        } else {
            "[]"
        },
        reminderEnabled = reminderEnabled,
        notes = notes.trim().take(500),
        createdAt = createdAt,
        updatedAt = updatedAt,
        ownerScope = ownerScope
    )
}

fun IncomeRecordEntity.toDomain(): IncomeRecord {
    val parsedKind = IncomeKind.entries.firstOrNull { it.name == kind } ?: IncomeKind.FIXED_MONTHLY
    return IncomeRecord(
        id = id,
        title = title,
        category = IncomeCategory.normalizeForStorage(category),
        kind = parsedKind,
        amount = amount.coerceIn(1L, IncomeEngine.MAX_AMOUNT),
        receivedDate = receivedDate.ifBlank { IncomeEngine.todayIsoString() },
        active = active,
        notes = notes,
        accountId = accountId,
        counterpartyName = counterpartyName.trim().take(60),
        counterpartyBank = counterpartyBank.trim().take(60),
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

fun IncomeRecord.toEntity(ownerScope: String): IncomeRecordEntity = IncomeRecordEntity(
    id = id,
    title = title.trim().take(120).ifEmpty { IncomeCategory.displayLabel(category, isEnglish = false) },
    category = IncomeCategory.normalizeForStorage(category),
    kind = kind.name,
    amount = amount.coerceIn(1L, IncomeEngine.MAX_AMOUNT),
    receivedDate = receivedDate.trim().take(20).ifEmpty { IncomeEngine.todayIsoString() },
    active = active,
    notes = notes.trim().take(500),
    accountId = accountId.trim().take(128),
    counterpartyName = counterpartyName.trim().take(60),
    counterpartyBank = counterpartyBank.trim().take(60),
    createdAt = createdAt,
    updatedAt = updatedAt,
    ownerScope = ownerScope
)

fun DailyExpenseEntity.toDomain(): DailyExpense {
    val parsedMethod = DailyPaymentMethod.entries.firstOrNull { it.name == paymentMethod }
        ?: DailyPaymentMethod.CASH
    val safeAmount = DailyExpenseEngine.sanitizeSignedAmount(amount)
    val safeFee = if (safeAmount > 0L && parsedMethod.supportsExternalTransfer()) {
        transferFee.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT)
    } else {
        0L
    }
    return DailyExpense(
        id = id,
        title = title,
        amount = safeAmount,
        category = DailyExpenseCategory.normalizeForStorage(category),
        paymentMethod = parsedMethod,
        bankName = if (parsedMethod.supportsBankAssociation()) bankName else "",
        expenseDate = expenseDate.ifBlank { DailyExpenseEngine.todayIsoString() },
        notes = notes,
        recurringTemplateId = recurringTemplateId?.takeIf { it.isNotBlank() },
        generatedCycle = generatedCycle?.takeIf { it.isNotBlank() },
        accountId = accountId,
        subcategory = subcategory,
        tags = io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.decodeTagsJson(tagsJson),
        invoiceNumber = invoiceNumber,
        cardBillSettled = parsedMethod == DailyPaymentMethod.CREDIT_CARD && cardBillSettled,
        billingCycle = if (parsedMethod == DailyPaymentMethod.CREDIT_CARD) {
            io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator.normalizeBillingCycle(billingCycle)
        } else {
            null
        },
        transferFee = safeFee,
        counterpartyName = counterpartyName.trim().take(60),
        counterpartyBank = counterpartyBank.trim().take(60),
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

fun DailyExpense.toEntity(ownerScope: String): DailyExpenseEntity {
    val normalizedCategory = DailyExpenseCategory.normalizeForStorage(category)
    val safeAmount = DailyExpenseEngine.sanitizeSignedAmount(amount).takeIf { it != 0L } ?: 1L
    val safeFee = if (safeAmount > 0L && paymentMethod.supportsExternalTransfer()) {
        transferFee.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT)
    } else {
        0L
    }
    return DailyExpenseEntity(
        id = id,
        title = title.trim().take(120).ifEmpty { DailyExpenseCategory.displayLabel(normalizedCategory, isEnglish = false) },
        amount = safeAmount,
        category = normalizedCategory,
        paymentMethod = paymentMethod.name,
        bankName = if (paymentMethod.supportsBankAssociation()) bankName.trim().take(60) else "",
        expenseDate = expenseDate.trim().take(20).ifEmpty { DailyExpenseEngine.todayIsoString() },
        notes = notes.trim().take(500),
        recurringTemplateId = recurringTemplateId?.trim()?.take(128)?.ifEmpty { null },
        generatedCycle = generatedCycle?.trim()?.take(20)?.ifEmpty { null },
        accountId = accountId.trim().take(128),
        subcategory = io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets.normalizeSubcategory(subcategory),
        tagsJson = io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.encodeTagsJson(tags),
        invoiceNumber = invoiceNumber.trim().uppercase().take(16),
        cardBillSettled = paymentMethod == DailyPaymentMethod.CREDIT_CARD && cardBillSettled,
        billingCycle = if (paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
            io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator.normalizeBillingCycle(billingCycle)
        } else {
            null
        },
        transferFee = safeFee,
        counterpartyName = counterpartyName.trim().take(60),
        counterpartyBank = counterpartyBank.trim().take(60),
        createdAt = createdAt,
        updatedAt = updatedAt,
        ownerScope = ownerScope
    )
}

fun BookkeepingAccountEntity.toDomain(): io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount {
    val parsedType = io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.entries
        .firstOrNull { it.name == type }
        ?: io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.CASH
    return io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount(
        id = id,
        name = name,
        type = parsedType,
        initialBalance = initialBalance.coerceIn(
            -io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.MAX_BALANCE_ABS,
            io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.MAX_BALANCE_ABS
        ),
        linkedBankName = linkedBankName,
        includeInNetWorth = includeInNetWorth,
        active = active,
        sortOrder = sortOrder,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

fun io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount.toEntity(ownerScope: String): BookkeepingAccountEntity =
    BookkeepingAccountEntity(
        id = id,
        name = name.trim().take(60).ifEmpty { type.zhLabel },
        type = type.name,
        initialBalance = initialBalance.coerceIn(
            -io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.MAX_BALANCE_ABS,
            io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.MAX_BALANCE_ABS
        ),
        linkedBankName = linkedBankName.trim().take(60),
        includeInNetWorth = includeInNetWorth,
        active = active,
        sortOrder = sortOrder.coerceIn(0, 999),
        createdAt = createdAt,
        updatedAt = updatedAt,
        ownerScope = ownerScope
    )

fun AccountTransferEntity.toDomain(): io.github.bojiunwang.dreambar.domain.model.AccountTransfer =
    io.github.bojiunwang.dreambar.domain.model.AccountTransfer(
        id = id,
        fromAccountId = fromAccountId,
        toAccountId = toAccountId,
        amount = amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
        fee = fee.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT),
        transferDate = transferDate.ifBlank { DailyExpenseEngine.todayIsoString() },
        tags = io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.decodeTagsJson(tagsJson),
        notes = notes,
        createdAt = createdAt,
        updatedAt = updatedAt
    )

fun io.github.bojiunwang.dreambar.domain.model.AccountTransfer.toEntity(ownerScope: String): AccountTransferEntity =
    AccountTransferEntity(
        id = id,
        fromAccountId = fromAccountId.trim().take(128),
        toAccountId = toAccountId.trim().take(128),
        amount = amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
        fee = fee.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT),
        transferDate = transferDate.trim().take(20).ifEmpty { DailyExpenseEngine.todayIsoString() },
        tagsJson = io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.encodeTagsJson(tags),
        notes = notes.trim().take(500),
        createdAt = createdAt,
        updatedAt = updatedAt,
        ownerScope = ownerScope
    )

fun RecurringExpenseEntity.toDomain(): RecurringExpenseTemplate {
    val parsedMethod = DailyPaymentMethod.entries.firstOrNull { it.name == paymentMethod }
        ?: DailyPaymentMethod.BANK_TRANSFER
    return RecurringExpenseTemplate(
        id = id,
        title = title,
        amount = amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
        category = DailyExpenseCategory.normalizeForStorage(category),
        paymentMethod = parsedMethod,
        bankName = if (parsedMethod.supportsBankAssociation()) bankName else "",
        dayOfMonth = dayOfMonth.coerceIn(1, 31),
        startDate = startDate.ifBlank { DailyExpenseEngine.todayIsoString() },
        active = active,
        notes = notes,
        lastGeneratedCycle = lastGeneratedCycle?.takeIf { it.isNotBlank() },
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

fun RecurringExpenseTemplate.toEntity(ownerScope: String): RecurringExpenseEntity {
    val normalizedCategory = DailyExpenseCategory.normalizeForStorage(category)
    return RecurringExpenseEntity(
        id = id,
        title = title.trim().take(120).ifEmpty { DailyExpenseCategory.displayLabel(normalizedCategory, isEnglish = false) },
        amount = amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
        category = normalizedCategory,
        paymentMethod = paymentMethod.name,
        bankName = if (paymentMethod.supportsBankAssociation()) bankName.trim().take(60) else "",
        dayOfMonth = dayOfMonth.coerceIn(1, 31),
        startDate = startDate.trim().take(20).ifEmpty { DailyExpenseEngine.todayIsoString() },
        active = active,
        notes = notes.trim().take(500),
        lastGeneratedCycle = lastGeneratedCycle?.trim()?.take(20)?.ifEmpty { null },
        createdAt = createdAt,
        updatedAt = updatedAt,
        ownerScope = ownerScope
    )
}

fun StatementImportRuleEntity.toDomain(): io.github.bojiunwang.dreambar.domain.model.StatementImportRule {
    val parsedKind = io.github.bojiunwang.dreambar.domain.model.StatementLineKind.entries
        .firstOrNull { it.name == sourceLineKind }
        ?: io.github.bojiunwang.dreambar.domain.model.StatementLineKind.SINGLE
    val parsedDest = io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination.entries
        .firstOrNull { it.name == targetDestination }
        ?: io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination.DAILY_EXPENSE
    val parsedDecision = io.github.bojiunwang.dreambar.domain.model.StatementItemDecision.entries
        .firstOrNull { it.name == preferredDecision }
        ?: io.github.bojiunwang.dreambar.domain.model.StatementItemDecision.ADD_NEW
    val parsedCharityKind = CharityDonationKind.entries
        .firstOrNull { it.name == charityKind }
        ?: CharityDonationKind.RECURRING
    val parsedCharityFreq = CharityDonationFrequency.entries
        .firstOrNull { it.name == charityFrequency }
        ?: if (parsedCharityKind == CharityDonationKind.ONE_TIME) {
            CharityDonationFrequency.ONE_TIME
        } else {
            CharityDonationFrequency.MONTHLY
        }
    val parsedCharityMethod = CharityPaymentMethod.entries
        .firstOrNull { it.name == charityPaymentMethod }
        ?: CharityPaymentMethod.CREDIT_CARD
    val parsedLinkedType = io.github.bojiunwang.dreambar.domain.model.StatementLinkedRecordType.entries
        .firstOrNull { it.name == linkedRecordType }
        ?: io.github.bojiunwang.dreambar.domain.model.StatementLinkedRecordType.NONE
    return io.github.bojiunwang.dreambar.domain.model.StatementImportRule(
        id = id,
        merchantKey = merchantKey,
        sampleMerchantName = sampleMerchantName,
        bankKey = bankKey,
        sourceLineKind = parsedKind,
        signatureTotalPeriods = signatureTotalPeriods?.takeIf { it in 2..360 },
        signatureAmountPerPeriod = signatureAmountPerPeriod?.takeIf { it > 0L },
        targetDestination = parsedDest,
        preferredDecision = parsedDecision,
        hasExplicitExistingDecision = hasExplicitExistingDecision,
        customTitle = customTitle,
        dailyCategory = DailyExpenseCategory.normalizeForStorage(dailyCategory),
        subcategory = io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets.normalizeSubcategory(subcategory),
        tags = io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.decodeTagsJson(tagsJson),
        preferredAccountId = preferredAccountId?.takeIf { it.isNotBlank() },
        installmentCategory = InstallmentCategory.normalizeForStorage(installmentCategory),
        charityKind = parsedCharityKind,
        charityFrequency = parsedCharityFreq,
        charityPaymentMethod = parsedCharityMethod,
        linkedRecordType = parsedLinkedType,
        linkedRecordId = linkedRecordId?.takeIf { it.isNotBlank() },
        hitCount = hitCount.coerceAtLeast(1),
        lastUsedAt = lastUsedAt,
        createdAt = createdAt,
        updatedAt = updatedAt
    )
}

fun io.github.bojiunwang.dreambar.domain.model.StatementImportRule.toEntity(ownerScope: String): StatementImportRuleEntity =
    StatementImportRuleEntity(
        id = id,
        merchantKey = merchantKey.trim().take(80),
        sampleMerchantName = sampleMerchantName.trim().take(120),
        bankKey = bankKey.trim().take(60),
        sourceLineKind = sourceLineKind.name,
        signatureTotalPeriods = signatureTotalPeriods?.takeIf { it in 2..360 },
        signatureAmountPerPeriod = signatureAmountPerPeriod?.takeIf { it > 0L },
        targetDestination = targetDestination.name,
        preferredDecision = preferredDecision.name,
        hasExplicitExistingDecision = hasExplicitExistingDecision,
        customTitle = customTitle.trim().take(120),
        dailyCategory = DailyExpenseCategory.normalizeForStorage(dailyCategory),
        subcategory = io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets.normalizeSubcategory(subcategory),
        tagsJson = io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.encodeTagsJson(tags),
        preferredAccountId = preferredAccountId?.trim()?.take(64)?.ifEmpty { null },
        installmentCategory = InstallmentCategory.normalizeForStorage(installmentCategory),
        charityKind = charityKind.name,
        charityFrequency = charityFrequency.name,
        charityPaymentMethod = charityPaymentMethod.name,
        linkedRecordType = linkedRecordType.name,
        linkedRecordId = linkedRecordId?.trim()?.take(64)?.ifEmpty { null },
        hitCount = hitCount.coerceAtLeast(1),
        lastUsedAt = lastUsedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
        ownerScope = ownerScope
    )




