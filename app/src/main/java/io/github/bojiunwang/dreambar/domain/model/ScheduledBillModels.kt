package io.github.bojiunwang.dreambar.domain.model

import androidx.compose.runtime.Immutable

/**
 * 檔案層級：Domain / 記帳自動帶入週期帳單領域模型層
 * 套用模式：Value Object Pattern + Immutable Domain Model + Projection Pattern
 *
 * 為什麼這樣設計（Why）：
 * 1. 比照固定月收入（`IncomeEntry` + `fixedIncomeDateOverrides`）的設計哲學，將房貸月付金、
 *    信用卡分期、愛心定期扣款與銀行信用卡帳單扣款，透過純函式投影進記帳明細、月曆與帳戶餘額，
 *    避免直接寫死多筆重複的 `DailyExpense` 而與原模組不同步。
 * 2. 提供單月粒度的 [ScheduledBillMonthlyOverride]，讓使用者可針對任意月份單獨調整實際扣款日
 *    （含遇假日跨月順延／提前）、實扣金額、扣款活存帳戶、備註或「本月略過」，絕不污染其他月份或原主設定。
 */
enum class ScheduledBillKind {
    /** 築巢房貸每月月付金扣款 */
    MORTGAGE,

    /** 圓夢清單信用卡分期當月期款 */
    INSTALLMENT,

    /** 愛心公益常態定期扣款（信用卡或轉帳） */
    CHARITY,

    /** 銀行信用卡當期帳單自動扣款（活存 → 信用卡清償，不重複計入本月支出） */
    CREDIT_CARD_BILL
}

/**
 * 單筆自動帳單在單一月份（`cycleYearMonth`）的使用者編輯覆寫。
 *
 * 為什麼每個欄位皆為可空預設值：
 * 只紀錄與預設推算值不同的差異（Delta），當使用者修改房貸利率、分期金額或銀行扣款日時，
 * 未被覆寫的欄位會自動即時跟隨最新試算結果，不會變成過時快照。
 */
@Immutable
data class ScheduledBillMonthlyOverride(
    val overrideDateIso: String? = null,
    val overrideAmount: Long? = null,
    val overrideAccountId: String? = null,
    val overrideNote: String? = null,
    val skipped: Boolean = false
) {
    val isEmpty: Boolean
        get() = overrideDateIso.isNullOrBlank() &&
            overrideAmount == null &&
            overrideAccountId.isNullOrBlank() &&
            overrideNote.isNullOrBlank() &&
            !skipped
}

/**
 * 投影至記帳明細、月曆與帳戶餘額引擎的單筆自動帳單項目（不可變值物件）。
 *
 * 會計防重複核心原則：
 * - [countsAsExpense]：`MORTGAGE`、`INSTALLMENT`、`CHARITY`（未略過時）計入記帳「本月支出」，
 *   `CREDIT_CARD_BILL` 屬於「活存 → 信用卡」清償負債，永遠不重複計入「本月支出」。
 * - [deductsBankDirectly]：`MORTGAGE`、`CREDIT_CARD_BILL` 以及「非信用卡愛心扣款」直接由活存／資產帳戶扣款；
 *   `INSTALLMENT` 與「信用卡愛心扣款」則計入該銀行信用卡待繳並彙整於 `CREDIT_CARD_BILL` 統一扣活存，
 *   保證活存餘額、信用卡待繳與總淨值分毫不差。
 */
@Immutable
data class ProjectedScheduledBill(
    val kind: ScheduledBillKind,
    val sourceId: String,
    val cycleYearMonth: String,
    val overrideKey: String,
    val title: String,
    val bankName: String = "",
    val amount: Long,
    val defaultAmount: Long,
    val dateIso: String,
    val defaultDateIso: String,
    val paymentAccountId: String = "",
    val defaultPaymentAccountId: String = "",
    val targetCreditCardAccountId: String = "",
    val isViaCreditCard: Boolean = false,
    val periodIndex: Int? = null,
    val totalPeriods: Int? = null,
    val cardDailyAmount: Long = 0L,
    val cardInstallmentAmount: Long = 0L,
    val cardCharityAmount: Long = 0L,
    val cardManualPaidAmount: Long = 0L,
    val notes: String = "",
    val isDateOverridden: Boolean = false,
    val isAmountOverridden: Boolean = false,
    val isAccountOverridden: Boolean = false,
    val isSkipped: Boolean = false
) {
    /** 是否計入記帳「本月支出」（卡費扣款屬負債清償，絕不重複計入支出）。 */
    val countsAsExpense: Boolean
        get() = !isSkipped && kind != ScheduledBillKind.CREDIT_CARD_BILL && amount > 0L

    /** 是否直接自活存／資產帳戶扣款（刷卡類項目改併入銀行卡費統一扣款，防止活存被雙重扣除）。 */
    val deductsBankDirectly: Boolean
        get() = !isSkipped && amount > 0L && (
            kind == ScheduledBillKind.MORTGAGE ||
                kind == ScheduledBillKind.CREDIT_CARD_BILL ||
                (kind == ScheduledBillKind.CHARITY && !isViaCreditCard)
            )

    /** 是否計入信用卡待繳餘額（分期與刷卡愛心於扣款日計入信用卡，隨後由卡費扣款轉帳沖銷歸零）。 */
    val chargesCreditCardLiability: Boolean
        get() = !isSkipped && amount > 0L && (
            kind == ScheduledBillKind.INSTALLMENT ||
                (kind == ScheduledBillKind.CHARITY && isViaCreditCard)
            )

    /** 是否有任何單月使用者覆寫（供 UI 顯示「已調整」或恢復預設按鈕）。 */
    val hasAnyOverride: Boolean
        get() = isDateOverridden || isAmountOverridden || isAccountOverridden || isSkipped || notes.isNotBlank()
}
