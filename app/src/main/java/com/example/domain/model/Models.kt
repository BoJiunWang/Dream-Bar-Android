package com.example.domain.model

import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import com.example.R

/**
 * 檔案層級：Domain / 核心領域模型層
 * 套用模式：Value Objects & Sealed State Models
 *
 * 為什麼這樣設計（Why）：
 * 領域模型保持純粹不可變（@Immutable），不直接耦合 Room Entity 或 Firestore 註解，
 * 讓 UI 重組最佳化更有效率，並方便 Domain 計算引擎進行單元測試與擴充。
 */

enum class InstallmentCategory(
    @StringRes val labelRes: Int,
    val zhLabel: String,
    val enLabel: String
) {
    ELECTRONICS(R.string.cat_electronics, "3C電子", "Electronics"),
    APPLIANCES(R.string.cat_appliances, "家電家具", "Home & Appliances"),
    TRAVEL(R.string.cat_travel, "交通旅遊", "Travel & Transit"),
    INSURANCE_MEDICAL(R.string.cat_insurance_medical, "保險醫療", "Insurance & Medical"),
    EDUCATION(R.string.cat_education, "教育進修", "Education"),
    SHOPPING(R.string.cat_shopping, "購物消費", "Shopping"),
    OTHER(R.string.cat_other, "其他", "Other");

    companion object {
        /**
         * 安全解析分類名稱（支援英文 Enum 名稱或繁中標籤），避免資料庫演進造成崩潰。
         */
        fun fromRaw(raw: String?): InstallmentCategory {
            if (raw.isNullOrBlank()) return OTHER
            val trimmed = raw.trim()
            return entries.firstOrNull {
                it.name.equals(trimmed, ignoreCase = true) ||
                    it.zhLabel == trimmed ||
                    it.enLabel.equals(trimmed, ignoreCase = true)
            } ?: when {
                trimmed.contains("3C") || trimmed.contains("電子") || trimmed.contains("科技") -> ELECTRONICS
                trimmed.contains("家電") || trimmed.contains("家具") -> APPLIANCES
                trimmed.contains("交通") || trimmed.contains("旅遊") || trimmed.contains("機票") -> TRAVEL
                trimmed.contains("保險") || trimmed.contains("醫療") -> INSURANCE_MEDICAL
                trimmed.contains("教育") || trimmed.contains("進修") || trimmed.contains("課程") -> EDUCATION
                trimmed.contains("購物") || trimmed.contains("消費") || trimmed.contains("百貨") -> SHOPPING
                else -> OTHER
            }
        }
    }
}

@Immutable
data class InstallmentItem(
    val id: String,
    val itemName: String,
    val bankName: String,
    val totalAmount: Long,
    val totalPeriods: Int,
    val remainingPeriods: Int,
    val amountPerPeriod: Long,
    val billingDay: Int,
    val purchaseDate: String,
    val category: InstallmentCategory,
    val notes: String = "",
    val reminderEnabled: Boolean = true,
    val lastAutoSettledCycle: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    val paidPeriods: Int get() = (totalPeriods - remainingPeriods).coerceAtLeast(0)
    val remainingAmount: Long get() = if (remainingPeriods <= 0) 0L else amountPerPeriod * remainingPeriods
    val paidAmount: Long get() = (totalAmount - remainingAmount).coerceAtLeast(0L)
    val progressRatio: Float
        get() = if (totalPeriods <= 0) 1f else (paidPeriods.toFloat() / totalPeriods.toFloat()).coerceIn(0f, 1f)
    val isPaidOff: Boolean get() = remainingPeriods <= 0
    val isAlmostDone: Boolean get() = remainingPeriods in 1..2
}

@Immutable
data class BankSetting(
    val id: String,
    val bankName: String,
    val statementClosingDay: Int,
    val paymentDueDay: Int,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

enum class AppLanguage(val tag: String) {
    ZH_TW("zh-TW"),
    EN("en");

    companion object {
        fun fromTag(tag: String?): AppLanguage =
            if (tag.equals("en", ignoreCase = true)) EN else ZH_TW
    }
}

@Immutable
data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val language: AppLanguage = AppLanguage.ZH_TW,
    val globalReminderEnabled: Boolean = true
)

enum class LedgerStatusFilter { ALL, ACTIVE, ALMOST_DONE, PAID_OFF }

enum class LedgerSortOption {
    REMAINING_ASC,
    REMAINING_DESC,
    MONTHLY_DESC,
    BILLING_DAY_ASC,
    PURCHASE_DATE_DESC
}

enum class DonutDimension { BANK, CATEGORY, ITEM }

enum class TimelineRange { TWELVE_MONTHS, FULL_HORIZON }

enum class CelebrationMode { NEW_INSTALLMENT, SINGLE_PERIOD, PAID_OFF }

@Immutable
data class CelebrationEvent(
    val mode: CelebrationMode,
    val itemName: String,
    val bankName: String,
    val totalPeriods: Int,
    val paidPeriods: Int,
    val amountPerPeriod: Long,
    val totalAmount: Long
)

@Immutable
data class DonutSlice(
    val label: String,
    val amount: Long,
    val percentage: Float,
    val colorIndex: Int
)

@Immutable
data class BalancePoint(
    val monthIndex: Int,
    val monthLabel: String,
    val remainingBalance: Long,
    val monthlyPayment: Long,
    val milestoneItems: List<String> = emptyList()
)

@Immutable
data class BankSummaryRow(
    val bankName: String,
    val activeCount: Int,
    val monthlyDue: Long,
    val remainingTotal: Long,
    val statementClosingDay: Int?,
    val paymentDueDay: Int?
)

@Immutable
data class FinancialSummary(
    val monthlyDueTotal: Long,
    val remainingDebtTotal: Long,
    val totalOriginalAmount: Long,
    val totalPaidAmount: Long,
    val overallProgress: Float,
    val estimatedPayoffMonth: String?,
    val nextMonthFreedAmount: Long,
    val activeCount: Int,
    val paidOffCount: Int,
    val bankSummaryRows: List<BankSummaryRow>
)

@Immutable
data class ExtractedInstallmentDraft(
    val draftId: String,
    val selected: Boolean = true,
    val itemName: String,
    val bankName: String,
    val totalAmount: Long,
    val totalPeriods: Int,
    val remainingPeriods: Int,
    val amountPerPeriod: Long,
    val billingDay: Int,
    val purchaseDate: String,
    val category: InstallmentCategory,
    val notes: String = ""
)

@Immutable
data class DocumentAnalysisResult(
    val fileName: String,
    val documentTitle: String,
    val documentType: String,
    val summary: String,
    val keyHighlights: List<String>,
    val suggestedQuestions: List<String>,
    val extractedInstallments: List<ExtractedInstallmentDraft>
)

@Immutable
data class DocumentChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false
)
