package io.github.bojiunwang.dreambar.domain.model

import androidx.compose.runtime.Immutable

/**
 * 檔案層級：Domain / 同銀行彙整繳款提醒通知資料模型
 * 套用模式：Immutable Value Object + Aggregate Model（依銀行＋提醒時機彙整子項目）
 *
 * 為什麼這樣設計（Why）：
 * 1. 同銀行在同一個繳款日往往有多筆分期或愛心常態扣款，若逐筆推播會洗版通知列。
 * 2. 透過 `BankReminderGroup` 將同銀行同提醒時機的子項目彙整為單一通知聚合根，
 *    既可讓 Android 通知列以「銀行為標題、子項目放內文」呈現，也可完整序列化至 PendingIntent，
 *    點擊通知進入 App 時直接於 Dialog 呈現該銀行本次所有提醒子項目清單與總額。
 */
enum class ReminderEntryType {
    /** 信用卡／圓夢分期項目 */
    INSTALLMENT,

    /** 愛心公益常態定額捐款 */
    CHARITY_DONATION
}

/**
 * 單筆提醒通知子項目快照（供通知列內文列舉與點擊通知後的 App 內 Dialog 清單顯示）。
 */
@Immutable
data class ReminderNotificationEntry(
    val id: String,
    val type: ReminderEntryType,
    val title: String,
    val amount: Long,
    val remainingPeriods: Int? = null,
    val totalPeriods: Int? = null,
    val dueDateIso: String = "",
    val subtitle: String = ""
)

/**
 * 同銀行＋同提醒時機的彙整通知群組。
 */
@Immutable
data class BankReminderGroup(
    val bankName: String,
    val leadDay: ReminderLeadDay,
    val dueDateIso: String,
    val entries: List<ReminderNotificationEntry>,
    val isTestPreview: Boolean = false
) {
    /** 本次該銀行所有到期子項目的合計金額 */
    val totalAmount: Long
        get() = entries.sumOf { it.amount.coerceAtLeast(0L) }

    /** 子項目筆數 */
    val entryCount: Int
        get() = entries.size

    /** 正規化銀行去重鍵（忽略前後空白與大小寫） */
    val normalizedBankKey: String
        get() = bankName.trim().lowercase()

    /** 是否包含至少一筆分期項目（決定 Dialog 是否顯示「前往該銀行帳單」快捷按鈕） */
    val hasInstallments: Boolean
        get() = entries.any { it.type == ReminderEntryType.INSTALLMENT }
}
