package io.github.bojiunwang.dreambar.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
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
 * 檔案層級：Data / Cloud Firestore DTO 與序列化映射層
 * 套用模式：Data Transfer Object (DTO) & Mapper Pattern
 *
 * 為什麼這樣設計（Why）：
 * Firestore 反序列化要求具備無參數建構子（所有欄位給預設值）、@Keep（防 R8 混淆移除）、
 * @IgnoreExtraProperties（容忍舊版或新增欄位）以及 @DocumentId（自動映射文件 ID 且絕不寫入欄位 Map）。
 * 所有建立／更新 Map 皆嚴格對齊 firestore.rules 的必填欄位、範圍限制與 FieldValue.serverTimestamp()。
 */
@Keep
@IgnoreExtraProperties
data class FirestoreInstallment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemName: String = "",
    val bankName: String = "",
    val totalAmount: Long = 0L,
    val totalPeriods: Int = 1,
    val remainingPeriods: Int = 0,
    val amountPerPeriod: Long = 0L,
    val firstPeriodAmount: Long = 0L,
    val interestRate: Double = 0.0,
    val trueZeroAprConfirmed: Boolean? = null,
    val handlingFeeAmount: Long = 0L,
    val billingDay: Int = 15,
    val purchaseDate: String = "",
    val category: String = InstallmentCategory.OTHER.name,
    val notes: String = "",
    val reminderEnabled: Boolean = true,
    val lastAutoSettledCycle: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): InstallmentItem {
        val safeTotalPeriods = totalPeriods.coerceIn(1, 360)
        val safePerPeriod = amountPerPeriod.coerceAtLeast(0L)
        val safeFirstPeriod = if (firstPeriodAmount > 0L) firstPeriodAmount else safePerPeriod
        return InstallmentItem(
            id = id,
            itemName = itemName,
            bankName = bankName,
            totalAmount = totalAmount.coerceAtLeast(1L),
            totalPeriods = safeTotalPeriods,
            remainingPeriods = remainingPeriods.coerceIn(0, safeTotalPeriods),
            amountPerPeriod = safePerPeriod,
            firstPeriodAmount = safeFirstPeriod,
            interestRate = interestRate.coerceIn(0.0, 100.0),
            trueZeroAprConfirmed = trueZeroAprConfirmed,
            handlingFeeAmount = handlingFeeAmount.coerceAtLeast(0L),
            billingDay = billingDay.coerceIn(1, 31),
            purchaseDate = purchaseDate,
            category = InstallmentCategory.normalizeForStorage(category),
            notes = notes,
            reminderEnabled = reminderEnabled,
            lastAutoSettledCycle = lastAutoSettledCycle,
            createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
    }
}

@Keep
@IgnoreExtraProperties
data class FirestoreBankSetting(
    @DocumentId val id: String = "",
    val userId: String = "",
    val bankName: String = "",
    val statementClosingDay: Int = 15,
    val paymentDueDay: Int = 28,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): BankSetting = BankSetting(
        id = id,
        bankName = bankName,
        statementClosingDay = statementClosingDay.coerceIn(1, 31),
        paymentDueDay = paymentDueDay.coerceIn(1, 31),
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
        updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

/**
 * 轉換為符合 firestore.rules create 規則之寫入 Map（不含 "id"，過濾 null 選填鍵）。
 */
fun InstallmentItem.toFirestoreCreateMap(userId: String): Map<String, Any> {
    val safeTotalPeriods = totalPeriods.coerceIn(1, 360)
    val safeRemaining = remainingPeriods.coerceIn(0, safeTotalPeriods)
    return mapOf<String, Any?>(
        "userId" to userId,
        "itemName" to itemName.trim().take(120).ifEmpty { "Installment" },
        "bankName" to bankName.trim().take(60).ifEmpty { "Bank" },
        "totalAmount" to totalAmount.coerceIn(1L, 100_000_000L),
        "totalPeriods" to safeTotalPeriods,
        "remainingPeriods" to safeRemaining,
        "amountPerPeriod" to amountPerPeriod.coerceIn(0L, 100_000_000L),
        "firstPeriodAmount" to effectiveFirstPeriodAmount.coerceIn(0L, 100_000_000L),
        "interestRate" to interestRate.coerceIn(0.0, 100.0),
        "trueZeroAprConfirmed" to trueZeroAprConfirmed,
        "handlingFeeAmount" to handlingFeeAmount.coerceIn(0L, 100_000_000L),
        "billingDay" to billingDay.coerceIn(1, 31),
        "purchaseDate" to purchaseDate.trim().take(20).ifEmpty { "2026-01-01" },
        "category" to InstallmentCategory.normalizeForStorage(category),
        "notes" to notes.trim().take(500),
        "reminderEnabled" to reminderEnabled,
        "lastAutoSettledCycle" to lastAutoSettledCycle?.trim()?.take(20)?.ifEmpty { null },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

/**
 * 轉換為符合 firestore.rules update 規則之局部更新 Map（保留不可變的 userId 與 createdAt）。
 */
fun InstallmentItem.toFirestoreUpdateMap(): Map<String, Any> {
    val safeTotalPeriods = totalPeriods.coerceIn(1, 360)
    val safeRemaining = remainingPeriods.coerceIn(0, safeTotalPeriods)
    return mapOf<String, Any?>(
        "itemName" to itemName.trim().take(120).ifEmpty { "Installment" },
        "bankName" to bankName.trim().take(60).ifEmpty { "Bank" },
        "totalAmount" to totalAmount.coerceIn(1L, 100_000_000L),
        "totalPeriods" to safeTotalPeriods,
        "remainingPeriods" to safeRemaining,
        "amountPerPeriod" to amountPerPeriod.coerceIn(0L, 100_000_000L),
        "firstPeriodAmount" to effectiveFirstPeriodAmount.coerceIn(0L, 100_000_000L),
        "interestRate" to interestRate.coerceIn(0.0, 100.0),
        "trueZeroAprConfirmed" to trueZeroAprConfirmed,
        "handlingFeeAmount" to handlingFeeAmount.coerceIn(0L, 100_000_000L),
        "billingDay" to billingDay.coerceIn(1, 31),
        "purchaseDate" to purchaseDate.trim().take(20).ifEmpty { "2026-01-01" },
        "category" to InstallmentCategory.normalizeForStorage(category),
        "notes" to notes.trim().take(500),
        "reminderEnabled" to reminderEnabled,
        "lastAutoSettledCycle" to lastAutoSettledCycle?.trim()?.take(20)?.ifEmpty { null },
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

fun BankSetting.toFirestoreCreateMap(userId: String): Map<String, Any> = mapOf(
    "userId" to userId,
    "bankName" to bankName.trim().take(60).ifEmpty { "Bank" },
    "statementClosingDay" to statementClosingDay.coerceIn(1, 31),
    "paymentDueDay" to paymentDueDay.coerceIn(1, 31),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

fun BankSetting.toFirestoreUpdateMap(): Map<String, Any> = mapOf(
    "bankName" to bankName.trim().take(60).ifEmpty { "Bank" },
    "statementClosingDay" to statementClosingDay.coerceIn(1, 31),
    "paymentDueDay" to paymentDueDay.coerceIn(1, 31),
    "updatedAt" to FieldValue.serverTimestamp()
)

@Keep
@IgnoreExtraProperties
data class FirestoreMortgage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val loanName: String = "",
    val bankName: String = "",
    val principalAmount: Long = 1L,
    val totalMonths: Int = 360,
    val gracePeriodMonths: Int = 0,
    val repaymentMethod: String = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT.name,
    val startDate: String = "2026-01-01",
    val paymentDay: Int = 15,
    val initialAnnualRate: Double = 2.0,
    val rateSegmentsJson: String = "[]",
    val prepaymentsJson: String = "[]",
    val paymentOverridesJson: String = "[]",
    val bankActualMonthlyPayment: Long = 0L,
    val lockInPeriodMonths: Int? = null,
    val earlyPrepaymentPenaltyRate: Double = 0.0,
    val lockInConfirmed: Boolean = false,
    val notes: String = "",
    val reminderEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): MortgageLoan {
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
            startDate = startDate.ifBlank { "2026-01-01" },
            paymentDay = paymentDay.coerceIn(1, 31),
            initialAnnualRate = initialAnnualRate.coerceIn(0.0, 30.0),
            rateSegments = MortgageJsonCodec.decodeRateSegments(rateSegmentsJson),
            prepayments = MortgageJsonCodec.decodePrepayments(prepaymentsJson),
            paymentOverrides = MortgageJsonCodec.decodePaymentOverrides(paymentOverridesJson),
            bankActualMonthlyPayment = bankActualMonthlyPayment.takeIf { it > 0L },
            lockInPeriodMonths = lockInPeriodMonths?.coerceIn(0, 120),
            earlyPrepaymentPenaltyRate = earlyPrepaymentPenaltyRate.coerceIn(0.0, 10.0),
            lockInConfirmed = lockInConfirmed,
            notes = notes,
            reminderEnabled = reminderEnabled,
            createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
    }
}

fun MortgageLoan.toFirestoreCreateMap(userId: String): Map<String, Any> {
    val safeMonths = totalMonths.coerceIn(MortgageAmortizationEngine.MIN_MONTHS, MortgageAmortizationEngine.MAX_MONTHS)
    val safeGrace = gracePeriodMonths.coerceIn(0, (safeMonths - 1).coerceAtLeast(0))
    return mapOf<String, Any?>(
        "userId" to userId,
        "loanName" to loanName.trim().take(120).ifEmpty { "Dream Nest" },
        "bankName" to bankName.trim().take(60).ifEmpty { "Bank" },
        "principalAmount" to principalAmount.coerceIn(1L, MortgageAmortizationEngine.MAX_PRINCIPAL),
        "totalMonths" to safeMonths,
        "gracePeriodMonths" to safeGrace,
        "repaymentMethod" to repaymentMethod.name,
        "startDate" to startDate.trim().take(20).ifEmpty { "2026-01-01" },
        "paymentDay" to paymentDay.coerceIn(1, 31),
        "initialAnnualRate" to initialAnnualRate.coerceIn(0.0, 30.0),
        "rateSegmentsJson" to MortgageJsonCodec.encodeRateSegments(rateSegments).take(32768),
        "prepaymentsJson" to MortgageJsonCodec.encodePrepayments(prepayments).take(32768),
        "paymentOverridesJson" to MortgageJsonCodec.encodePaymentOverrides(paymentOverrides).take(32768),
        "bankActualMonthlyPayment" to (bankActualMonthlyPayment ?: 0L).coerceIn(0L, MortgageAmortizationEngine.MAX_PRINCIPAL),
        "lockInPeriodMonths" to lockInPeriodMonths?.coerceIn(0, 120),
        "earlyPrepaymentPenaltyRate" to earlyPrepaymentPenaltyRate.coerceIn(0.0, 10.0),
        "lockInConfirmed" to lockInConfirmed,
        "notes" to notes.trim().take(500),
        "reminderEnabled" to reminderEnabled,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

fun MortgageLoan.toFirestoreUpdateMap(): Map<String, Any> {
    val safeMonths = totalMonths.coerceIn(MortgageAmortizationEngine.MIN_MONTHS, MortgageAmortizationEngine.MAX_MONTHS)
    val safeGrace = gracePeriodMonths.coerceIn(0, (safeMonths - 1).coerceAtLeast(0))
    return mapOf<String, Any?>(
        "loanName" to loanName.trim().take(120).ifEmpty { "Dream Nest" },
        "bankName" to bankName.trim().take(60).ifEmpty { "Bank" },
        "principalAmount" to principalAmount.coerceIn(1L, MortgageAmortizationEngine.MAX_PRINCIPAL),
        "totalMonths" to safeMonths,
        "gracePeriodMonths" to safeGrace,
        "repaymentMethod" to repaymentMethod.name,
        "startDate" to startDate.trim().take(20).ifEmpty { "2026-01-01" },
        "paymentDay" to paymentDay.coerceIn(1, 31),
        "initialAnnualRate" to initialAnnualRate.coerceIn(0.0, 30.0),
        "rateSegmentsJson" to MortgageJsonCodec.encodeRateSegments(rateSegments).take(32768),
        "prepaymentsJson" to MortgageJsonCodec.encodePrepayments(prepayments).take(32768),
        "paymentOverridesJson" to MortgageJsonCodec.encodePaymentOverrides(paymentOverrides).take(32768),
        "bankActualMonthlyPayment" to (bankActualMonthlyPayment ?: 0L).coerceIn(0L, MortgageAmortizationEngine.MAX_PRINCIPAL),
        "lockInPeriodMonths" to lockInPeriodMonths?.coerceIn(0, 120),
        "earlyPrepaymentPenaltyRate" to earlyPrepaymentPenaltyRate.coerceIn(0.0, 10.0),
        "lockInConfirmed" to lockInConfirmed,
        "notes" to notes.trim().take(500),
        "reminderEnabled" to reminderEnabled,
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class FirestoreAiInteractionLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = AiInteractionType.MICRO_DECISION.name,
    val triggerType: String? = null,
    val targetRecordType: String = TargetRecordType.NONE.name,
    val targetRecordId: String? = null,
    val questionKey: String = "",
    val selectedOptionKey: String = "",
    val selectedOptionLabel: String = "",
    val contextMetricsJson: String = "{}",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(): AiInteractionLog = AiInteractionLog(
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
        createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis()
    )
}

fun AiInteractionLog.toFirestoreCreateMap(userId: String): Map<String, Any> = mapOf<String, Any?>(
    "userId" to userId,
    "type" to type.name,
    "triggerType" to triggerType?.name,
    "targetRecordType" to targetRecordType.name,
    "targetRecordId" to targetRecordId?.trim()?.take(128)?.ifEmpty { null },
    "questionKey" to questionKey.trim().take(80).ifEmpty { "general" },
    "selectedOptionKey" to selectedOptionKey.trim().take(80).ifEmpty { "selected" },
    "selectedOptionLabel" to selectedOptionLabel.trim().take(120).ifEmpty { "Selected" },
    "contextMetricsJson" to contextMetricsJson.take(1024).ifBlank { "{}" },
    "createdAt" to FieldValue.serverTimestamp()
).filterValues { it != null }.mapValues { it.value!! }

@Keep
@IgnoreExtraProperties
data class FirestoreAiCoachProfile(
    @DocumentId val id: String = "default",
    val userId: String = "",
    val totalInteractions: Int = 0,
    val preferEmergencyFundCount: Int = 0,
    val preferPrepayMortgageCount: Int = 0,
    val preferClearInstallmentCount: Int = 0,
    val preferTreatSelfCount: Int = 0,
    val preferShortenTermCount: Int = 0,
    val preferReducePaymentCount: Int = 0,
    val preferredVoiceStyle: String = SpriteVoiceStyle.WARM_HUMOR.name,
    val recentDecisionBulletsJson: String = "[]",
    val learningVersion: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): UserFinancialCoachProfile {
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
            updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
    }
}

fun UserFinancialCoachProfile.toFirestoreCreateMap(userId: String): Map<String, Any> {
    val encodedBullets = JSONArray().apply {
        recentDecisionBullets.take(8).forEach { put(it.take(80)) }
    }.toString().take(2048)
    return mapOf(
        "userId" to userId,
        "totalInteractions" to totalInteractions.coerceIn(0, 100_000),
        "preferEmergencyFundCount" to preferEmergencyFundCount.coerceIn(0, 100_000),
        "preferPrepayMortgageCount" to preferPrepayMortgageCount.coerceIn(0, 100_000),
        "preferClearInstallmentCount" to preferClearInstallmentCount.coerceIn(0, 100_000),
        "preferTreatSelfCount" to preferTreatSelfCount.coerceIn(0, 100_000),
        "preferShortenTermCount" to preferShortenTermCount.coerceIn(0, 100_000),
        "preferReducePaymentCount" to preferReducePaymentCount.coerceIn(0, 100_000),
        "preferredVoiceStyle" to preferredVoiceStyle.name,
        "recentDecisionBulletsJson" to encodedBullets,
        "learningVersion" to learningVersion.coerceIn(0, 1_000_000),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

fun UserFinancialCoachProfile.toFirestoreUpdateMap(): Map<String, Any> {
    val encodedBullets = JSONArray().apply {
        recentDecisionBullets.take(8).forEach { put(it.take(80)) }
    }.toString().take(2048)
    return mapOf(
        "totalInteractions" to totalInteractions.coerceIn(0, 100_000),
        "preferEmergencyFundCount" to preferEmergencyFundCount.coerceIn(0, 100_000),
        "preferPrepayMortgageCount" to preferPrepayMortgageCount.coerceIn(0, 100_000),
        "preferClearInstallmentCount" to preferClearInstallmentCount.coerceIn(0, 100_000),
        "preferTreatSelfCount" to preferTreatSelfCount.coerceIn(0, 100_000),
        "preferShortenTermCount" to preferShortenTermCount.coerceIn(0, 100_000),
        "preferReducePaymentCount" to preferReducePaymentCount.coerceIn(0, 100_000),
        "preferredVoiceStyle" to preferredVoiceStyle.name,
        "recentDecisionBulletsJson" to encodedBullets,
        "learningVersion" to learningVersion.coerceIn(0, 1_000_000),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreCharityDonation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val organizationName: String = "",
    val kind: String = CharityDonationKind.RECURRING.name,
    val frequency: String = CharityDonationFrequency.MONTHLY.name,
    val amount: Long = 1L,
    val startDate: String = "2026-01-01",
    val deductionDay: Int = 15,
    val paymentMethod: String = CharityPaymentMethod.CREDIT_CARD.name,
    val bankName: String = "",
    val status: String = CharityDonationStatus.ACTIVE.name,
    val pausedSince: String = "",
    val amountHistoryJson: String = "[]",
    val pauseIntervalsJson: String = "[]",
    val customMonthsJson: String = "[]",
    val reminderEnabled: Boolean = true,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): CharityDonation {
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
        val safeFreq = if (parsedKind == CharityDonationKind.ONE_TIME) {
            CharityDonationFrequency.ONE_TIME
        } else if (parsedFreq == CharityDonationFrequency.ONE_TIME) {
            CharityDonationFrequency.MONTHLY
        } else {
            parsedFreq
        }
        val safeStatus = if (parsedKind == CharityDonationKind.ONE_TIME) {
            CharityDonationStatus.COMPLETED
        } else if (parsedStatus == CharityDonationStatus.COMPLETED) {
            CharityDonationStatus.ACTIVE
        } else {
            parsedStatus
        }
        return CharityDonation(
            id = id,
            organizationName = organizationName,
            kind = parsedKind,
            frequency = safeFreq,
            amount = amount.coerceIn(1L, CharityDonationEngine.MAX_AMOUNT),
            startDate = startDate.ifBlank { "2026-01-01" },
            deductionDay = deductionDay.coerceIn(1, 31),
            paymentMethod = parsedMethod,
            bankName = bankName,
            status = safeStatus,
            pausedSince = if (safeStatus == CharityDonationStatus.PAUSED) {
                pausedSince.trim().takeIf { it.isNotEmpty() }
            } else {
                null
            },
            amountHistory = CharityDonationJsonCodec.decodeAmountHistory(amountHistoryJson),
            pauseIntervals = CharityDonationJsonCodec.decodePauseIntervals(pauseIntervalsJson),
            customMonths = if (parsedKind == CharityDonationKind.RECURRING && safeFreq == CharityDonationFrequency.CUSTOM_MONTHS) {
                CharityDonationJsonCodec.decodeCustomMonths(customMonthsJson)
            } else {
                emptyList()
            },
            reminderEnabled = reminderEnabled,
            notes = notes,
            createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
    }
}

fun CharityDonation.toFirestoreCreateMap(userId: String): Map<String, Any> {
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
    val safePausedSince = if (safeStatus == CharityDonationStatus.PAUSED) {
        pausedSince?.trim()?.take(20).orEmpty()
    } else {
        ""
    }
    return mapOf(
        "userId" to userId,
        "organizationName" to organizationName.trim().take(120).ifEmpty { "Charity" },
        "kind" to kind.name,
        "frequency" to safeFrequency.name,
        "amount" to amount.coerceIn(1L, CharityDonationEngine.MAX_AMOUNT),
        "startDate" to startDate.trim().take(20).ifEmpty { "2026-01-01" },
        "deductionDay" to deductionDay.coerceIn(1, 31),
        "paymentMethod" to paymentMethod.name,
        "bankName" to bankName.trim().take(60),
        "status" to safeStatus.name,
        "pausedSince" to safePausedSince,
        "amountHistoryJson" to CharityDonationJsonCodec.encodeAmountHistory(amountHistory).take(16384),
        "pauseIntervalsJson" to CharityDonationJsonCodec.encodePauseIntervals(pauseIntervals).take(16384),
        "customMonthsJson" to if (kind == CharityDonationKind.RECURRING && safeFrequency == CharityDonationFrequency.CUSTOM_MONTHS) {
            CharityDonationJsonCodec.encodeCustomMonths(customMonths).take(128)
        } else {
            "[]"
        },
        "reminderEnabled" to reminderEnabled,
        "notes" to notes.trim().take(500),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

fun CharityDonation.toFirestoreUpdateMap(): Map<String, Any> {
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
    val safePausedSince = if (safeStatus == CharityDonationStatus.PAUSED) {
        pausedSince?.trim()?.take(20).orEmpty()
    } else {
        ""
    }
    return mapOf(
        "organizationName" to organizationName.trim().take(120).ifEmpty { "Charity" },
        "kind" to kind.name,
        "frequency" to safeFrequency.name,
        "amount" to amount.coerceIn(1L, CharityDonationEngine.MAX_AMOUNT),
        "startDate" to startDate.trim().take(20).ifEmpty { "2026-01-01" },
        "deductionDay" to deductionDay.coerceIn(1, 31),
        "paymentMethod" to paymentMethod.name,
        "bankName" to bankName.trim().take(60),
        "status" to safeStatus.name,
        "pausedSince" to safePausedSince,
        "amountHistoryJson" to CharityDonationJsonCodec.encodeAmountHistory(amountHistory).take(16384),
        "pauseIntervalsJson" to CharityDonationJsonCodec.encodePauseIntervals(pauseIntervals).take(16384),
        "customMonthsJson" to if (kind == CharityDonationKind.RECURRING && safeFrequency == CharityDonationFrequency.CUSTOM_MONTHS) {
            CharityDonationJsonCodec.encodeCustomMonths(customMonths).take(128)
        } else {
            "[]"
        },
        "reminderEnabled" to reminderEnabled,
        "notes" to notes.trim().take(500),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreIncomeRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = IncomeCategory.OTHER.name,
    val kind: String = IncomeKind.FIXED_MONTHLY.name,
    val amount: Long = 1L,
    val receivedDate: String = "2026-01-01",
    val active: Boolean = true,
    val notes: String = "",
    val accountId: String = "",
    val counterpartyName: String = "",
    val counterpartyBank: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): IncomeRecord {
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
            createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
    }
}

fun IncomeRecord.toFirestoreCreateMap(userId: String): Map<String, Any> {
    val normalizedCategory = IncomeCategory.normalizeForStorage(category)
    return mapOf<String, Any>(
        "userId" to userId,
        "title" to title.trim().take(120).ifEmpty { IncomeCategory.displayLabel(normalizedCategory, isEnglish = false) },
        "category" to normalizedCategory,
        "kind" to kind.name,
        "amount" to amount.coerceIn(1L, IncomeEngine.MAX_AMOUNT),
        "receivedDate" to receivedDate.trim().take(20).ifEmpty { IncomeEngine.todayIsoString() },
        "active" to active,
        "notes" to notes.trim().take(500),
        "accountId" to accountId.trim().take(128),
        "counterpartyName" to counterpartyName.trim().take(60),
        "counterpartyBank" to counterpartyBank.trim().take(60),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

fun IncomeRecord.toFirestoreUpdateMap(): Map<String, Any> {
    val normalizedCategory = IncomeCategory.normalizeForStorage(category)
    return mapOf<String, Any>(
        "title" to title.trim().take(120).ifEmpty { IncomeCategory.displayLabel(normalizedCategory, isEnglish = false) },
        "category" to normalizedCategory,
        "kind" to kind.name,
        "amount" to amount.coerceIn(1L, IncomeEngine.MAX_AMOUNT),
        "receivedDate" to receivedDate.trim().take(20).ifEmpty { IncomeEngine.todayIsoString() },
        "active" to active,
        "notes" to notes.trim().take(500),
        "accountId" to accountId.trim().take(128),
        "counterpartyName" to counterpartyName.trim().take(60),
        "counterpartyBank" to counterpartyBank.trim().take(60),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class FirestoreDailyExpense(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amount: Long = 1L,
    val category: String = DailyExpenseCategory.OTHER.name,
    val paymentMethod: String = DailyPaymentMethod.CASH.name,
    val bankName: String = "",
    val expenseDate: String = "2026-01-01",
    val notes: String = "",
    val recurringTemplateId: String? = null,
    val generatedCycle: String? = null,
    val accountId: String = "",
    val subcategory: String = "",
    val tagsJson: String = "[]",
    val invoiceNumber: String = "",
    val cardBillSettled: Boolean = false,
    val billingCycle: String? = null,
    val transferFee: Long = 0L,
    val counterpartyName: String = "",
    val counterpartyBank: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): DailyExpense {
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
            createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
    }
}

fun DailyExpense.toFirestoreCreateMap(userId: String): Map<String, Any> {
    val normalizedCategory = DailyExpenseCategory.normalizeForStorage(category)
    val safeAmount = DailyExpenseEngine.sanitizeSignedAmount(amount).takeIf { it != 0L } ?: 1L
    val safeFee = if (safeAmount > 0L && paymentMethod.supportsExternalTransfer()) {
        transferFee.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT)
    } else {
        0L
    }
    val safeBillingCycle = if (paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
        io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator.normalizeBillingCycle(billingCycle)
    } else {
        null
    }
    return mapOf<String, Any?>(
        "userId" to userId,
        "title" to title.trim().take(120).ifEmpty { DailyExpenseCategory.displayLabel(normalizedCategory, isEnglish = false) },
        "amount" to safeAmount,
        "category" to normalizedCategory,
        "paymentMethod" to paymentMethod.name,
        "bankName" to if (paymentMethod.supportsBankAssociation()) bankName.trim().take(60) else "",
        "expenseDate" to expenseDate.trim().take(20).ifEmpty { DailyExpenseEngine.todayIsoString() },
        "notes" to notes.trim().take(500),
        "recurringTemplateId" to recurringTemplateId?.trim()?.take(128)?.ifEmpty { null },
        "generatedCycle" to generatedCycle?.trim()?.take(20)?.ifEmpty { null },
        "accountId" to accountId.trim().take(128),
        "subcategory" to io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets.normalizeSubcategory(subcategory),
        "tagsJson" to io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.encodeTagsJson(tags),
        "invoiceNumber" to invoiceNumber.trim().uppercase().take(16),
        "cardBillSettled" to (paymentMethod == DailyPaymentMethod.CREDIT_CARD && cardBillSettled),
        "billingCycle" to safeBillingCycle,
        "transferFee" to safeFee,
        "counterpartyName" to counterpartyName.trim().take(60),
        "counterpartyBank" to counterpartyBank.trim().take(60),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

fun DailyExpense.toFirestoreUpdateMap(): Map<String, Any> {
    val normalizedCategory = DailyExpenseCategory.normalizeForStorage(category)
    val safeAmount = DailyExpenseEngine.sanitizeSignedAmount(amount).takeIf { it != 0L } ?: 1L
    val safeFee = if (safeAmount > 0L && paymentMethod.supportsExternalTransfer()) {
        transferFee.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT)
    } else {
        0L
    }
    val safeBillingCycle = if (paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
        io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator.normalizeBillingCycle(billingCycle).orEmpty()
    } else {
        ""
    }
    return mapOf<String, Any?>(
        "title" to title.trim().take(120).ifEmpty { DailyExpenseCategory.displayLabel(normalizedCategory, isEnglish = false) },
        "amount" to safeAmount,
        "category" to normalizedCategory,
        "paymentMethod" to paymentMethod.name,
        "bankName" to if (paymentMethod.supportsBankAssociation()) bankName.trim().take(60) else "",
        "expenseDate" to expenseDate.trim().take(20).ifEmpty { DailyExpenseEngine.todayIsoString() },
        "notes" to notes.trim().take(500),
        "recurringTemplateId" to recurringTemplateId?.trim()?.take(128)?.ifEmpty { null },
        "generatedCycle" to generatedCycle?.trim()?.take(20)?.ifEmpty { null },
        "accountId" to accountId.trim().take(128),
        "subcategory" to io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets.normalizeSubcategory(subcategory),
        "tagsJson" to io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.encodeTagsJson(tags),
        "invoiceNumber" to invoiceNumber.trim().uppercase().take(16),
        "cardBillSettled" to (paymentMethod == DailyPaymentMethod.CREDIT_CARD && cardBillSettled),
        "billingCycle" to safeBillingCycle,
        "transferFee" to safeFee,
        "counterpartyName" to counterpartyName.trim().take(60),
        "counterpartyBank" to counterpartyBank.trim().take(60),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class FirestoreRecurringExpenseTemplate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amount: Long = 1L,
    val category: String = DailyExpenseCategory.HOUSING_BILLS.name,
    val paymentMethod: String = DailyPaymentMethod.BANK_TRANSFER.name,
    val bankName: String = "",
    val dayOfMonth: Int = 1,
    val startDate: String = "2026-01-01",
    val active: Boolean = true,
    val notes: String = "",
    val lastGeneratedCycle: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): RecurringExpenseTemplate {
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
            createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
    }
}

fun RecurringExpenseTemplate.toFirestoreCreateMap(userId: String): Map<String, Any> {
    val normalizedCategory = DailyExpenseCategory.normalizeForStorage(category)
    return mapOf<String, Any?>(
        "userId" to userId,
        "title" to title.trim().take(120).ifEmpty { DailyExpenseCategory.displayLabel(normalizedCategory, isEnglish = false) },
        "amount" to amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
        "category" to normalizedCategory,
        "paymentMethod" to paymentMethod.name,
        "bankName" to if (paymentMethod.supportsBankAssociation()) bankName.trim().take(60) else "",
        "dayOfMonth" to dayOfMonth.coerceIn(1, 31),
        "startDate" to startDate.trim().take(20).ifEmpty { DailyExpenseEngine.todayIsoString() },
        "active" to active,
        "notes" to notes.trim().take(500),
        "lastGeneratedCycle" to lastGeneratedCycle?.trim()?.take(20)?.ifEmpty { null },
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

fun RecurringExpenseTemplate.toFirestoreUpdateMap(): Map<String, Any> {
    val normalizedCategory = DailyExpenseCategory.normalizeForStorage(category)
    return mapOf<String, Any?>(
        "title" to title.trim().take(120).ifEmpty { DailyExpenseCategory.displayLabel(normalizedCategory, isEnglish = false) },
        "amount" to amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
        "category" to normalizedCategory,
        "paymentMethod" to paymentMethod.name,
        "bankName" to if (paymentMethod.supportsBankAssociation()) bankName.trim().take(60) else "",
        "dayOfMonth" to dayOfMonth.coerceIn(1, 31),
        "startDate" to startDate.trim().take(20).ifEmpty { DailyExpenseEngine.todayIsoString() },
        "active" to active,
        "notes" to notes.trim().take(500),
        "lastGeneratedCycle" to lastGeneratedCycle?.trim()?.take(20)?.ifEmpty { null },
        "updatedAt" to FieldValue.serverTimestamp()
    ).filterValues { it != null }.mapValues { it.value!! }
}

@Keep
@IgnoreExtraProperties
data class FirestoreBookkeepingAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val type: String = io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.CASH.name,
    val initialBalance: Long = 0L,
    val linkedBankName: String = "",
    val includeInNetWorth: Boolean = true,
    val active: Boolean = true,
    val sortOrder: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount {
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
            sortOrder = sortOrder.coerceIn(0, 999),
            createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
    }
}

fun io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount.toFirestoreCreateMap(userId: String): Map<String, Any> = mapOf(
    "userId" to userId,
    "name" to name.trim().take(60).ifEmpty { type.zhLabel },
    "type" to type.name,
    "initialBalance" to initialBalance.coerceIn(
        -io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.MAX_BALANCE_ABS,
        io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.MAX_BALANCE_ABS
    ),
    "linkedBankName" to linkedBankName.trim().take(60),
    "includeInNetWorth" to includeInNetWorth,
    "active" to active,
    "sortOrder" to sortOrder.coerceIn(0, 999),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

fun io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount.toFirestoreUpdateMap(): Map<String, Any> = mapOf(
    "name" to name.trim().take(60).ifEmpty { type.zhLabel },
    "type" to type.name,
    "initialBalance" to initialBalance.coerceIn(
        -io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.MAX_BALANCE_ABS,
        io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine.MAX_BALANCE_ABS
    ),
    "linkedBankName" to linkedBankName.trim().take(60),
    "includeInNetWorth" to includeInNetWorth,
    "active" to active,
    "sortOrder" to sortOrder.coerceIn(0, 999),
    "updatedAt" to FieldValue.serverTimestamp()
)

@Keep
@IgnoreExtraProperties
data class FirestoreAccountTransfer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fromAccountId: String = "",
    val toAccountId: String = "",
    val amount: Long = 1L,
    val fee: Long = 0L,
    val transferDate: String = "2026-01-01",
    val tagsJson: String = "[]",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): io.github.bojiunwang.dreambar.domain.model.AccountTransfer =
        io.github.bojiunwang.dreambar.domain.model.AccountTransfer(
            id = id,
            fromAccountId = fromAccountId,
            toAccountId = toAccountId,
            amount = amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
            fee = fee.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT),
            transferDate = transferDate.ifBlank { DailyExpenseEngine.todayIsoString() },
            tags = io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.decodeTagsJson(tagsJson),
            notes = notes,
            createdAt = createdAt?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAt = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
}

fun io.github.bojiunwang.dreambar.domain.model.AccountTransfer.toFirestoreCreateMap(userId: String): Map<String, Any> = mapOf(
    "userId" to userId,
    "fromAccountId" to fromAccountId.trim().take(128),
    "toAccountId" to toAccountId.trim().take(128),
    "amount" to amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
    "fee" to fee.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT),
    "transferDate" to transferDate.trim().take(20).ifEmpty { DailyExpenseEngine.todayIsoString() },
    "tagsJson" to io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.encodeTagsJson(tags).take(512),
    "notes" to notes.trim().take(500),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

fun io.github.bojiunwang.dreambar.domain.model.AccountTransfer.toFirestoreUpdateMap(): Map<String, Any> = mapOf(
    "fromAccountId" to fromAccountId.trim().take(128),
    "toAccountId" to toAccountId.trim().take(128),
    "amount" to amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
    "fee" to fee.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT),
    "transferDate" to transferDate.trim().take(20).ifEmpty { DailyExpenseEngine.todayIsoString() },
    "tagsJson" to io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.encodeTagsJson(tags).take(512),
    "notes" to notes.trim().take(500),
    "updatedAt" to FieldValue.serverTimestamp()
)

@Keep
@IgnoreExtraProperties
data class FirestoreStatementImportRule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val merchantKey: String = "",
    val sampleMerchantName: String = "",
    val bankKey: String = "",
    val sourceLineKind: String = io.github.bojiunwang.dreambar.domain.model.StatementLineKind.SINGLE.name,
    val signatureTotalPeriods: Int? = null,
    val signatureAmountPerPeriod: Long? = null,
    val targetDestination: String = io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination.DAILY_EXPENSE.name,
    val preferredDecision: String = io.github.bojiunwang.dreambar.domain.model.StatementItemDecision.ADD_NEW.name,
    val hasExplicitExistingDecision: Boolean = false,
    val customTitle: String = "",
    val dailyCategory: String = DailyExpenseCategory.OTHER.name,
    val subcategory: String = "",
    val tagsJson: String = "[]",
    val preferredAccountId: String? = null,
    val installmentCategory: String = InstallmentCategory.OTHER.name,
    val charityKind: String = CharityDonationKind.RECURRING.name,
    val charityFrequency: String = CharityDonationFrequency.MONTHLY.name,
    val charityPaymentMethod: String = CharityPaymentMethod.CREDIT_CARD.name,
    val linkedRecordType: String = io.github.bojiunwang.dreambar.domain.model.StatementLinkedRecordType.NONE.name,
    val linkedRecordId: String? = null,
    val hitCount: Int = 1,
    val lastUsedAt: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toDomain(): io.github.bojiunwang.dreambar.domain.model.StatementImportRule {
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
        val fallbackNow = System.currentTimeMillis()
        val resolvedCreatedAt = createdAt?.toDate()?.time ?: fallbackNow
        val resolvedUpdatedAt = updatedAt?.toDate()?.time ?: fallbackNow
        return io.github.bojiunwang.dreambar.domain.model.StatementImportRule(
            id = id,
            merchantKey = merchantKey,
            sampleMerchantName = sampleMerchantName,
            bankKey = bankKey,
            sourceLineKind = parsedKind,
            signatureTotalPeriods = signatureTotalPeriods?.takeIf { it in 2..360 },
            signatureAmountPerPeriod = signatureAmountPerPeriod?.takeIf { it in 1L..DailyExpenseEngine.MAX_AMOUNT },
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
            hitCount = hitCount.coerceIn(1, 100_000),
            lastUsedAt = if (lastUsedAt > 0L) lastUsedAt else resolvedUpdatedAt,
            createdAt = resolvedCreatedAt,
            updatedAt = resolvedUpdatedAt
        )
    }
}

fun io.github.bojiunwang.dreambar.domain.model.StatementImportRule.toFirestoreCreateMap(userId: String): Map<String, Any> {
    val safeMerchantKey = merchantKey.trim().take(80).ifEmpty { "merchant" }
    val safeSampleName = sampleMerchantName.trim().take(120).ifEmpty { safeMerchantKey }
    val safeCharityFreq = if (charityKind == CharityDonationKind.ONE_TIME) {
        CharityDonationFrequency.ONE_TIME
    } else if (charityFrequency == CharityDonationFrequency.ONE_TIME) {
        CharityDonationFrequency.MONTHLY
    } else {
        charityFrequency
    }
    return buildMap {
        put("userId", userId)
        put("merchantKey", safeMerchantKey)
        put("sampleMerchantName", safeSampleName)
        put("bankKey", bankKey.trim().take(60))
        put("sourceLineKind", sourceLineKind.name)
        signatureTotalPeriods?.takeIf { it in 2..360 }?.let { put("signatureTotalPeriods", it) }
        signatureAmountPerPeriod?.takeIf { it in 1L..DailyExpenseEngine.MAX_AMOUNT }?.let {
            put("signatureAmountPerPeriod", it)
        }
        put("targetDestination", targetDestination.name)
        put("preferredDecision", preferredDecision.name)
        put("hasExplicitExistingDecision", hasExplicitExistingDecision)
        put("customTitle", customTitle.trim().take(120))
        put("dailyCategory", DailyExpenseCategory.normalizeForStorage(dailyCategory))
        put("subcategory", io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets.normalizeSubcategory(subcategory))
        put("tagsJson", io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.encodeTagsJson(tags).take(512))
        preferredAccountId?.trim()?.take(64)?.takeIf { it.isNotEmpty() }?.let {
            put("preferredAccountId", it)
        }
        put("installmentCategory", InstallmentCategory.normalizeForStorage(installmentCategory))
        put("charityKind", charityKind.name)
        put("charityFrequency", safeCharityFreq.name)
        put("charityPaymentMethod", charityPaymentMethod.name)
        put("linkedRecordType", linkedRecordType.name)
        linkedRecordId?.trim()?.take(64)?.takeIf { it.isNotEmpty() }?.let {
            put("linkedRecordId", it)
        }
        put("hitCount", hitCount.coerceIn(1, 100_000))
        put("lastUsedAt", lastUsedAt.coerceAtLeast(0L))
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }
}

fun io.github.bojiunwang.dreambar.domain.model.StatementImportRule.toFirestoreUpdateMap(): Map<String, Any> {
    val safeMerchantKey = merchantKey.trim().take(80).ifEmpty { "merchant" }
    val safeSampleName = sampleMerchantName.trim().take(120).ifEmpty { safeMerchantKey }
    val safeCharityFreq = if (charityKind == CharityDonationKind.ONE_TIME) {
        CharityDonationFrequency.ONE_TIME
    } else if (charityFrequency == CharityDonationFrequency.ONE_TIME) {
        CharityDonationFrequency.MONTHLY
    } else {
        charityFrequency
    }
    return buildMap {
        put("merchantKey", safeMerchantKey)
        put("sampleMerchantName", safeSampleName)
        put("bankKey", bankKey.trim().take(60))
        put("sourceLineKind", sourceLineKind.name)
        put("signatureTotalPeriods", signatureTotalPeriods?.takeIf { it in 2..360 } ?: FieldValue.delete())
        put(
            "signatureAmountPerPeriod",
            signatureAmountPerPeriod?.takeIf { it in 1L..DailyExpenseEngine.MAX_AMOUNT } ?: FieldValue.delete()
        )
        put("targetDestination", targetDestination.name)
        put("preferredDecision", preferredDecision.name)
        put("hasExplicitExistingDecision", hasExplicitExistingDecision)
        put("customTitle", customTitle.trim().take(120))
        put("dailyCategory", DailyExpenseCategory.normalizeForStorage(dailyCategory))
        put("subcategory", io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets.normalizeSubcategory(subcategory))
        put("tagsJson", io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.encodeTagsJson(tags).take(512))
        put(
            "preferredAccountId",
            preferredAccountId?.trim()?.take(64)?.takeIf { it.isNotEmpty() } ?: FieldValue.delete()
        )
        put("installmentCategory", InstallmentCategory.normalizeForStorage(installmentCategory))
        put("charityKind", charityKind.name)
        put("charityFrequency", safeCharityFreq.name)
        put("charityPaymentMethod", charityPaymentMethod.name)
        put("linkedRecordType", linkedRecordType.name)
        put(
            "linkedRecordId",
            linkedRecordId?.trim()?.take(64)?.takeIf { it.isNotEmpty() } ?: FieldValue.delete()
        )
        put("hitCount", hitCount.coerceIn(1, 100_000))
        put("lastUsedAt", lastUsedAt.coerceAtLeast(0L))
        put("updatedAt", FieldValue.serverTimestamp())
    }
}




