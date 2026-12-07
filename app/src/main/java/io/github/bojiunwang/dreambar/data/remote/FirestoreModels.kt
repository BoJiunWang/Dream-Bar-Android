package io.github.bojiunwang.dreambar.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.engine.MortgageJsonCodec
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod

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
    return mapOf(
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
        "notes" to notes.trim().take(500),
        "reminderEnabled" to reminderEnabled,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

fun MortgageLoan.toFirestoreUpdateMap(): Map<String, Any> {
    val safeMonths = totalMonths.coerceIn(MortgageAmortizationEngine.MIN_MONTHS, MortgageAmortizationEngine.MAX_MONTHS)
    val safeGrace = gracePeriodMonths.coerceIn(0, (safeMonths - 1).coerceAtLeast(0))
    return mapOf(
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
        "notes" to notes.trim().take(500),
        "reminderEnabled" to reminderEnabled,
        "updatedAt" to FieldValue.serverTimestamp()
    )
}
