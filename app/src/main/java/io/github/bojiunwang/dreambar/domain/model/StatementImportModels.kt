package io.github.bojiunwang.dreambar.domain.model

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Immutable
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * 檔案層級：Domain / AI 辨識 PDF 信用卡帳單與房貸通知單核心領域模型與介面層
 * 套用模式：Value Object Pattern + Sealed State Pattern + Dependency Inversion Principle (DIP)
 *
 * 為什麼這樣設計（Why）：
 * 1. 將 PDF 解鎖讀頁（[StatementPdfReader]）與 AI 結構化解析（[StatementAiParser]）抽象為純介面，
 *    讓 ViewModel 與比對引擎完全不直接依賴 Android `PdfRenderer` 或 Firebase SDK，便於單元測試與日後擴充。
 * 2. 所有審核草稿皆採 `@Immutable` 資料類別，搭配 Sealed State 狀態機驅動 Compose 精靈流程
 *    （選檔 → 密碼解鎖 → 頁碼多選 → AI 解析 → 四合一審核微調 → 一鍵原子寫入），支援日常小帳、
 *    圓夢分期、愛心公益與築巢房貸四種帳本歸屬。
 */

/** AI 從帳單或繳款通知單辨識出的原始項目型態：一般刷卡、分期、愛心捐款或房貸扣款。 */
enum class StatementLineKind {
    SINGLE,
    INSTALLMENT,
    CHARITY,
    MORTGAGE
}

/** 使用者在審核階段決定的入帳歸屬：支援日常小帳、圓夢分期、愛心公益、築巢房貸四合一自由切換。 */
enum class StatementTargetDestination {
    DAILY_EXPENSE,
    INSTALLMENT,
    CHARITY,
    MORTGAGE
}

/** 審核清單中每筆辨識項目的處置決策：新增、同步更新既有項目、或略過。 */
enum class StatementItemDecision {
    ADD_NEW,
    UPDATE_EXISTING,
    SKIP
}

/** 發卡／扣款銀行的整合模式：綁定現有銀行設定，或於確認匯入時一併建立新銀行。 */
enum class StatementBankMode {
    USE_EXISTING,
    CREATE_NEW
}

/** 帳單非分期刷卡對應到「記帳帳戶」的綁定模式：綁定既有帳戶，或同步新建該銀行專屬信用卡帳戶。 */
enum class StatementAccountBindingMode {
    USE_EXISTING,
    CREATE_NEW_CARD
}

/**
 * 帳單本期分期扣款狀態：
 * - [PENDING_PAYMENT]：帳單已出帳但尚未到達銀行繳款／扣款日，本期分期仍計入剩餘期數（例如 12/12 剩 1 期）。
 * - [PAID]：已到達或已繳納本期帳單，剩餘期數扣除本期（例如 12/12 剩 0 期）。
 */
enum class StatementSettlementStatus {
    PENDING_PAYMENT,
    PAID
}

/** 辨識結果是否命中現有帳本紀錄的詳細比對結果（純領域狀態）。 */
sealed interface StatementMatchInfo {
    /** 帳本內尚無對應項目，預設為「新增」。 */
    data object NewItem : StatementMatchInfo

    /** 命中現有「圓夢分期」項目，預設為「略過」，可手動改選「更新既有」或「仍要新增」。 */
    @Immutable
    data class ExistingInstallment(
        val existing: InstallmentItem,
        val suggestedRemainingPeriods: Int,
        val suggestedAmountPerPeriod: Long
    ) : StatementMatchInfo

    /** 命中現有「日常小帳」項目，預設為「略過」，可手動改選「更新既有」或「仍要新增」。 */
    @Immutable
    data class ExistingDailyExpense(
        val existing: DailyExpense
    ) : StatementMatchInfo

    /**
     * 命中現有「愛心公益」捐款紀錄：
     * - 金額相同時預設「略過」避免重複入帳；
     * - 常態捐款金額異動時預設「更新既有」，確認匯入時自動保留歷史並寫入金額異動歷程。
     */
    @Immutable
    data class ExistingCharity(
        val existing: CharityDonation,
        val amountChanged: Boolean = false
    ) : StatementMatchInfo

    /**
     * 命中現有「築巢房貸」紀錄：
     * - 預設為「更新既有」，將當期實繳總額／本金／利息寫入該期 [MortgagePaymentOverride] 進行帳單差異診斷；
     * - 若該期已寫入完全相同實繳資料，預設「略過」避免重複覆寫。
     */
    @Immutable
    data class ExistingMortgage(
        val existing: MortgageLoan,
        val matchedPeriod: Int,
        val formulaPayment: Long,
        val alreadyRecordedSamePayment: Boolean = false
    ) : StatementMatchInfo
}

/**
 * AI 從 PDF 帳單或房貸通知單單筆明細解析出的結構化原始列（尚未與本地帳本比對）。
 */
@Immutable
data class ParsedStatementLine(
    val merchantName: String,
    val transactionDate: String,
    val amount: Long,
    val kind: StatementLineKind,
    val currentPeriod: Int? = null,
    val totalPeriods: Int? = null,
    val totalInstallmentAmount: Long? = null,
    val suggestedDailyCategory: String = DailyExpenseCategory.OTHER.name,
    val suggestedInstallmentCategory: String = InstallmentCategory.OTHER.name,
    val rawLineNote: String = "",
    /** 僅供愛心公益項目使用：AI 推測為常態定額或單筆捐款（v1 舊模板未提供時為 null）。 */
    val suggestedCharityKind: CharityDonationKind? = null,
    /** 僅供房貸通知單／扣款列使用：本期償還本金。 */
    val mortgagePrincipal: Long? = null,
    /** 僅供房貸通知單／扣款列使用：本期繳納利息。 */
    val mortgageInterest: Long? = null,
    /** 僅供房貸通知單／扣款列使用：扣款後期末剩餘本金。 */
    val mortgageEndingPrincipal: Long? = null,
    /** 僅供房貸通知單／扣款列使用：帳單列示年利率（%）。 */
    val mortgageAnnualRate: Double? = null,
    /** 僅供新建房貸參考：原始核貸總本金（若通知單有列印）。 */
    val mortgageLoanPrincipal: Long? = null,
    /** 僅供新建房貸參考：總貸款期數（月數，若通知單有列印）。 */
    val mortgageTotalMonths: Int? = null
)

/**
 * AI 對整份已選頁碼帳單的結構化 JSON 辨識結果。
 */
@Immutable
data class ParsedStatementDocument(
    val bankName: String?,
    val statementMonth: String?,
    val statementClosingDay: Int?,
    val paymentDueDay: Int?,
    val items: List<ParsedStatementLine>,
    val warnings: List<String> = emptyList(),
    /** 由 PDF 原生提取的文字提示合併快照，供本機引擎於舊版 v1 模板時輔助拆解房貸本金與利息。 */
    val rawExtractedTextHint: String = ""
) {
    companion object {
        /**
         * 直接解析 Firebase AI Logic `responseSchema` 回傳的標準 JSON 字串。
         * 保留單筆消費折抵、現金回饋與刷退的負數整數金額，交由後續 [StatementReconciliationEngine]
         * 濾除上期繳款並執行同日配對合併，並完整相容 v1 與 v2 輸出結構。
         */
        fun fromJsonString(rawJson: String): ParsedStatementDocument? {
            val trimmed = rawJson.trim()
            if (trimmed.isEmpty()) return null
            return runCatching {
                val root = JSONObject(trimmed)
                val bankName = root.optNullableString("bankName")?.take(60)
                val statementMonth = root.optNullableString("statementMonth")?.take(16)
                val closingDay = root.optIntOrNull("statementClosingDay")?.takeIf { it in 1..31 }
                val dueDay = root.optIntOrNull("paymentDueDay")?.takeIf { it in 1..31 }

                val warnings = buildList {
                    val arr = root.optJSONArray("warnings")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val w = arr.optString(i).trim()
                            if (w.isNotEmpty()) add(w.take(200))
                        }
                    }
                }

                val items = buildList {
                    val arr = root.optJSONArray("items")
                    if (arr != null) {
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val merchant = obj.optString("merchantName").trim().take(120)
                            if (merchant.isEmpty()) continue

                            val mortgagePrincipal = obj.optNonNegativeLong("mortgagePrincipal")
                            val mortgageInterest = obj.optNonNegativeLong("mortgageInterest")
                            val mortgageEnding = obj.optNonNegativeLong("mortgageEndingPrincipal")
                            val mortgageAnnualRate = obj.optPositiveDouble("mortgageAnnualRate")
                                ?.takeIf { it in 0.05..30.0 }
                            val mortgageLoanPrincipal = obj.optPositiveLong("mortgageLoanPrincipal")
                            val mortgageTotalMonths = obj.optIntOrNull("mortgageTotalMonths")
                                ?.takeIf { it in 1..480 }

                            val rawAmount = obj.optSignedNonZeroLong("amount")
                            val derivedMortgageAmount = if (
                                rawAmount == null &&
                                (mortgagePrincipal != null || mortgageInterest != null)
                            ) {
                                ((mortgagePrincipal ?: 0L) + (mortgageInterest ?: 0L)).takeIf { it > 0L }
                            } else {
                                null
                            }
                            val amount = rawAmount ?: derivedMortgageAmount ?: continue

                            val rawKind = obj.optString("kind").trim().uppercase()
                            val totalPeriods = obj.optIntOrNull("totalPeriods")?.takeIf { it in 2..360 }
                            val currentPeriod = obj.optIntOrNull("currentPeriod")?.takeIf { it in 1..480 }
                            // 負數折抵／現金回饋／刷退一律歸類為 SINGLE，不誤判為分期、捐款或房貸
                            val kind = when {
                                amount < 0L -> StatementLineKind.SINGLE
                                rawKind == "MORTGAGE" -> StatementLineKind.MORTGAGE
                                rawKind == "CHARITY" -> StatementLineKind.CHARITY
                                rawKind == "INSTALLMENT" || totalPeriods != null -> StatementLineKind.INSTALLMENT
                                mortgagePrincipal != null && mortgageInterest != null -> StatementLineKind.MORTGAGE
                                else -> StatementLineKind.SINGLE
                            }
                            val suggestedCharityKind = when (
                                obj.optNullableString("suggestedCharityKind")?.uppercase()
                            ) {
                                "RECURRING" -> CharityDonationKind.RECURRING
                                "ONE_TIME" -> CharityDonationKind.ONE_TIME
                                else -> null
                            }
                            val totalInstAmount = obj.optPositiveLong("totalInstallmentAmount")
                            val txDate = obj.optString("transactionDate").trim().take(20)
                            val dailyCat = DailyExpenseCategory.normalizeForStorage(
                                obj.optNullableString("suggestedDailyCategory")
                            )
                            val instCat = InstallmentCategory.normalizeForStorage(
                                obj.optNullableString("suggestedInstallmentCategory")
                            )
                            val note = obj.optString("rawLineNote").trim().take(240)

                            add(
                                ParsedStatementLine(
                                    merchantName = merchant,
                                    transactionDate = txDate,
                                    amount = amount,
                                    kind = kind,
                                    currentPeriod = currentPeriod,
                                    totalPeriods = totalPeriods,
                                    totalInstallmentAmount = totalInstAmount,
                                    suggestedDailyCategory = dailyCat,
                                    suggestedInstallmentCategory = instCat,
                                    rawLineNote = note,
                                    suggestedCharityKind = suggestedCharityKind,
                                    mortgagePrincipal = mortgagePrincipal,
                                    mortgageInterest = mortgageInterest,
                                    mortgageEndingPrincipal = mortgageEnding,
                                    mortgageAnnualRate = mortgageAnnualRate,
                                    mortgageLoanPrincipal = mortgageLoanPrincipal,
                                    mortgageTotalMonths = mortgageTotalMonths
                                )
                            )
                        }
                    }
                }

                ParsedStatementDocument(
                    bankName = bankName,
                    statementMonth = statementMonth,
                    statementClosingDay = closingDay,
                    paymentDueDay = dueDay,
                    items = items,
                    warnings = warnings
                )
            }.getOrNull()
        }

        private fun JSONObject.optNullableString(key: String): String? {
            if (!has(key) || isNull(key)) return null
            val v = optString(key).trim()
            return v.takeIf { it.isNotEmpty() && !it.equals("null", ignoreCase = true) }
        }

        private fun JSONObject.optIntOrNull(key: String): Int? {
            if (!has(key) || isNull(key)) return null
            val v = opt(key)
            return when (v) {
                is Number -> v.toInt()
                is String -> v.trim().toIntOrNull()
                else -> null
            }
        }

        /** 解析有號非零整數（相容全形負號、Unicode 減號與幣別符號，用於單筆折抵與現金回饋）。 */
        private fun JSONObject.optSignedNonZeroLong(key: String): Long? {
            if (!has(key) || isNull(key)) return null
            val v = opt(key)
            val parsed = when (v) {
                is Number -> v.toDouble().roundToLong()
                is String -> v
                    .replace("−", "-")
                    .replace("－", "-")
                    .replace(",", "")
                    .replace("NT$", "", ignoreCase = true)
                    .replace("NTD", "", ignoreCase = true)
                    .replace("$", "")
                    .replace(Regex("\\s+"), "")
                    .toDoubleOrNull()
                    ?.roundToLong()
                else -> null
            }
            return parsed?.takeIf { it != 0L }
        }

        private fun JSONObject.optPositiveLong(key: String): Long? {
            val parsed = optNonNegativeLong(key) ?: return null
            return parsed.takeIf { it > 0L }
        }

        private fun JSONObject.optNonNegativeLong(key: String): Long? {
            if (!has(key) || isNull(key)) return null
            val v = opt(key)
            val parsed = when (v) {
                is Number -> v.toDouble().roundToLong()
                is String -> v.replace(",", "").replace("NT$", "", ignoreCase = true)
                    .trim().toDoubleOrNull()?.roundToLong()
                else -> null
            }
            return parsed?.takeIf { it >= 0L }
        }

        private fun JSONObject.optPositiveDouble(key: String): Double? {
            if (!has(key) || isNull(key)) return null
            val v = opt(key)
            val parsed = when (v) {
                is Number -> v.toDouble()
                is String -> v.replace("%", "").trim().toDoubleOrNull()
                else -> null
            }
            return parsed?.takeIf { it.isFinite() && it > 0.0 }
        }
    }
}

/**
 * 審核畫面頂部的銀行配對與建檔草稿：
 * - 若自動配對既有銀行，預設綁定該銀行；
 * - 若屬於新銀行，預填 AI 辨識到的銀行名稱與結帳／繳款日，確認匯入時一併建立。
 */
@Immutable
data class StatementBankResolution(
    val detectedBankName: String,
    val matchedExistingBank: BankSetting?,
    val mode: StatementBankMode,
    val selectedExistingBankName: String,
    val newBankName: String,
    val statementClosingDay: Int,
    val paymentDueDay: Int,
    /** 自動比對到的既有信用卡記帳帳戶 ID（找不到同銀行卡時為 null）。 */
    val matchedAccountId: String? = null,
    /** 記帳帳戶綁定策略：綁定現有帳戶或自動建立該銀行的專屬信用卡帳戶。 */
    val accountBindingMode: StatementAccountBindingMode = StatementAccountBindingMode.USE_EXISTING,
    /** 當 [accountBindingMode] 為 USE_EXISTING 時選定的目標帳戶 ID。 */
    val selectedAccountId: String = "",
    /** 當 [accountBindingMode] 為 CREATE_NEW_CARD 時預填的新信用卡帳戶名稱。 */
    val newCardAccountName: String = ""
) {
    /** 本次匯入最終套用到所有項目的銀行名稱。 */
    val effectiveBankName: String
        get() = when (mode) {
            StatementBankMode.USE_EXISTING -> selectedExistingBankName.trim().ifEmpty { newBankName.trim() }
            StatementBankMode.CREATE_NEW -> newBankName.trim()
        }

    /** 本次匯入最終套用到分期項目的繳款日（優先採用既有銀行設定）。 */
    val effectivePaymentDueDay: Int
        get() = paymentDueDay.coerceIn(1, 31)

    /** 若選擇同步新建信用卡帳戶，回傳最終顯示與儲存名稱（自動帶入銀行名避免空白）。 */
    fun effectiveNewCardAccountName(isEnglish: Boolean = false): String {
        val explicit = newCardAccountName.trim()
        if (explicit.isNotEmpty()) return explicit.take(40)
        val bank = effectiveBankName.trim()
        return if (bank.isNotEmpty()) {
            val suffix = if (isEnglish) " Card" else "信用卡"
            if (bank.contains("信用卡") || bank.contains("card", ignoreCase = true)) {
                bank.take(40)
            } else {
                "$bank$suffix".take(40)
            }
        } else {
            if (isEnglish) "Credit Card" else "信用卡"
        }
    }
}

/**
 * 審核清單中的單一可編輯明細草稿（支援日常小帳、圓夢分期、愛心公益、築巢房貸四種歸屬）。
 */
@Immutable
data class ReviewableStatementItem(
    val id: String,
    val title: String,
    val amount: Long,
    val transactionDate: String,
    val originalKind: StatementLineKind,
    val targetDestination: StatementTargetDestination,
    val currentPeriod: Int,
    val totalPeriods: Int,
    val remainingPeriods: Int,
    val totalInstallmentAmount: Long,
    val dailyCategory: String,
    val installmentCategory: String,
    val notes: String,
    val matchInfo: StatementMatchInfo,
    val decision: StatementItemDecision,
    /** 審核階段可補填的記帳次分類（僅日常支出使用）。 */
    val subcategory: String = "",
    /** 審核階段可補填的專案／事件標籤清單（僅日常支出使用）。 */
    val tags: List<String> = emptyList(),
    /** 單筆日常支出若手動改綁其他記帳帳戶時填入其 ID；為 null 代表跟隨整份帳單的目標信用卡帳戶。 */
    val accountIdOverride: String? = null,
    /** 愛心公益歸屬設定：常態定額或單筆捐款。 */
    val charityKind: CharityDonationKind = CharityDonationKind.RECURRING,
    /** 愛心公益常態週期（單筆捐款時忽略）。 */
    val charityFrequency: CharityDonationFrequency = CharityDonationFrequency.MONTHLY,
    /** 愛心公益扣款方式（信用卡帳單預設為 CREDIT_CARD）。 */
    val charityPaymentMethod: CharityPaymentMethod = CharityPaymentMethod.CREDIT_CARD,
    /** 愛心公益每月扣款日（1..31）。 */
    val charityDeductionDay: Int = 15,
    /** 築巢房貸歸屬目標：非空代表核對該筆既有房貸（寫入實繳覆寫）；為 null 代表新建房貸。 */
    val mortgageTargetLoanId: String? = null,
    /** 核對既有房貸時對應的攤還期數（1-based）。 */
    val mortgagePeriod: Int = 1,
    /** 房貸本期實繳本金（選填，房貸通知單拆解或手填）。 */
    val mortgageActualPrincipal: Long? = null,
    /** 房貸本期實繳利息（選填，房貸通知單拆解或手填）。 */
    val mortgageActualInterest: Long? = null,
    /** 房貸扣款後期末剩餘本金（選填，房貸通知單拆解或手填）。 */
    val mortgageEndingPrincipal: Long? = null,
    /** 建立新房貸時之總貸款本金（元）。 */
    val mortgageNewLoanPrincipal: Long = 0L,
    /** 建立新房貸時之總貸款期數（月數，預設 30 年 = 360 期）。 */
    val mortgageNewTotalMonths: Int = 360,
    /** 建立新房貸時之初始年利率（%）。 */
    val mortgageNewAnnualRate: Double = 2.185,
    /** 建立新房貸時之寬限期月數。 */
    val mortgageNewGraceMonths: Int = 0,
    /** 建立新房貸時之還款方式。 */
    val mortgageNewRepaymentMethod: MortgageRepaymentMethod = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT,
    /** 建立新房貸時之每月扣款日（1..31）。 */
    val mortgageNewPaymentDay: Int = 15,
    /** AI 原始辨識的商戶字串（即使使用者後續改名仍完整保留，供學習規則指紋比對使用）。 */
    val rawMerchantName: String = title,
    /** 若此項目自動套用了過往記憶規則，記錄命中的規則 ID（用於顯示「已記憶」與單筆忘記）。 */
    val appliedRuleId: String? = null,
    /** 套用記憶規則的原因（用於提示使用者為何自動套用）。 */
    val appliedRuleReason: StatementRuleAppliedReason? = null,
    /** 若使用者剛按下「忘記此記憶」且未再手動改動此筆，本次提交時暫不重新學習，避免立刻重建剛忘記的規則。 */
    val suppressLearning: Boolean = false
) {
    val isMatchedExisting: Boolean
        get() = matchInfo !is StatementMatchInfo.NewItem

    /** 是否處於「築巢房貸 → 建立全新房貸」模式（非核對既有房貸）。 */
    val isNewMortgageMode: Boolean
        get() = targetDestination == StatementTargetDestination.MORTGAGE &&
            (decision == StatementItemDecision.ADD_NEW || mortgageTargetLoanId.isNullOrBlank())

    /** 是否為獨立負數折抵／現金回饋／刷退項目（僅能歸屬於日常小帳並扣減當期銀行帳單）。 */
    val isRebateOrRefund: Boolean
        get() = amount < 0L

    /** 驗證此筆欲寫入草稿是否具備完整必要欄位（日常小帳支援負數折抵，分期／公益／房貸維持正數）。 */
    val isDraftValidForCommit: Boolean
        get() {
            if (decision == StatementItemDecision.SKIP) return true
            if (title.trim().isEmpty()) return false
            if (targetDestination == StatementTargetDestination.DAILY_EXPENSE) {
                if (amount == 0L || abs(amount) > 100_000_000L) return false
            } else {
                if (amount <= 0L || amount > 100_000_000L) return false
            }
            if (targetDestination == StatementTargetDestination.MORTGAGE && isNewMortgageMode) {
                return mortgageNewLoanPrincipal > 0L &&
                    mortgageNewTotalMonths in 1..480 &&
                    mortgageNewAnnualRate > 0.0 &&
                    mortgageNewAnnualRate <= 30.0
            }
            return true
        }

    val activeCategory: String
        get() = when (targetDestination) {
            StatementTargetDestination.DAILY_EXPENSE -> dailyCategory
            StatementTargetDestination.INSTALLMENT -> installmentCategory
            StatementTargetDestination.CHARITY -> charityKind.name
            StatementTargetDestination.MORTGAGE -> mortgageNewRepaymentMethod.name
        }
}

/** 寫入單筆分期的批次規格（區分新增或更新既有）。 */
@Immutable
data class StatementInstallmentUpsert(
    val item: InstallmentItem,
    val isNew: Boolean
)

/** 寫入單筆日常支出的批次規格（區分新增或更新既有）。 */
@Immutable
data class StatementDailyExpenseUpsert(
    val expense: DailyExpense,
    val isNew: Boolean
)

/** 寫入單筆愛心公益捐款的批次規格（區分新增或更新既有調額歷程）。 */
@Immutable
data class StatementCharityUpsert(
    val donation: CharityDonation,
    val isNew: Boolean
)

/** 寫入單筆築巢房貸的批次規格（區分建立新房貸或核對寫入既有房貸實繳覆寫）。 */
@Immutable
data class StatementMortgageUpsert(
    val loan: MortgageLoan,
    val isNew: Boolean
)

/** 使用者按下「確認匯入」後組裝而成的四合一原子寫入請求。 */
@Immutable
data class StatementImportCommitRequest(
    val newBankSetting: BankSetting?,
    val installmentUpserts: List<StatementInstallmentUpsert>,
    val dailyExpenseUpserts: List<StatementDailyExpenseUpsert>,
    /** 若使用者選擇或系統自動建議新建該銀行專屬信用卡記帳帳戶，於寫入消費前同步建立。 */
    val newBookkeepingAccount: BookkeepingAccount? = null,
    /** 若使用者綁定既有但尚未設定所屬銀行的自訂信用卡，確認匯入時自動回寫其 `linkedBankName`。 */
    val accountToUpdateLink: BookkeepingAccount? = null,
    /** 愛心公益批次新增／更新清單。 */
    val charityUpserts: List<StatementCharityUpsert> = emptyList(),
    /** 築巢房貸批次新建／實繳覆寫清單。 */
    val mortgageUpserts: List<StatementMortgageUpsert> = emptyList(),
    /** 本次確認匯入所學習／更新的帳單記憶規則清單。 */
    val learnedRulesToUpsert: List<StatementImportRule> = emptyList()
) {
    val totalActionCount: Int
        get() = (if (newBankSetting != null) 1 else 0) +
            (if (newBookkeepingAccount != null) 1 else 0) +
            installmentUpserts.size +
            dailyExpenseUpserts.size +
            charityUpserts.size +
            mortgageUpserts.size
}

/** 批次寫入完成後的結果摘要（用於正向慶祝 Toast）。 */
@Immutable
data class StatementImportCommitSummary(
    val createdBankName: String?,
    val addedInstallments: Int,
    val updatedInstallments: Int,
    val addedDailyExpenses: Int,
    val updatedDailyExpenses: Int,
    val createdAccountName: String? = null,
    val addedCharities: Int = 0,
    val updatedCharities: Int = 0,
    val addedMortgages: Int = 0,
    val updatedMortgages: Int = 0,
    val learnedRuleCount: Int = 0
) {
    val totalWrittenItems: Int
        get() = totalAddedItems + totalUpdatedItems

    val totalAddedItems: Int
        get() = addedInstallments + addedDailyExpenses + addedCharities + addedMortgages

    val totalUpdatedItems: Int
        get() = updatedInstallments + updatedDailyExpenses + updatedCharities + updatedMortgages
}

/** 頁碼多選網格中每一頁的預覽縮圖模型。 */
@Immutable
data class StatementPdfPagePreview(
    val pageIndex: Int,
    val widthPx: Int,
    val heightPx: Int,
    val thumbnail: Bitmap?
) {
    /** 面向使用者顯示的 1-based 頁碼。 */
    val pageNumber: Int get() = pageIndex + 1
}

/** 高解析度頁圖＋原生提取文字提示，作為 Gemini 多模態輸入荷載。 */
data class RenderedStatementPage(
    val pageIndex: Int,
    val bitmap: Bitmap,
    val extractedTextHint: String
) {
    val pageNumber: Int get() = pageIndex + 1
}

/** PDF 讀取、解鎖或 AI 辨識過程中的型別化錯誤原因，交由 UI 層依目前語系呈現正向友善提示。 */
enum class StatementImportErrorReason {
    CANNOT_READ_FILE,
    FILE_TOO_LARGE,
    CACHE_EXPIRED,
    EMPTY_PDF,
    CORRUPTED_PDF,
    RENDER_FAILED,
    AI_FORMAT_INVALID,
    AI_TIMEOUT,
    AI_TEMPLATE_NOT_FOUND,
    AI_TEMPORARILY_PAUSED,
    AI_FAILED,
    NO_TRANSACTIONS_FOUND,
    UNLOCK_FAILED
}

/** 攜帶型別化錯誤原因的領域例外，讓 Data 層不直接依賴 Android Context 或語系字串。 */
class StatementImportException(
    val reason: StatementImportErrorReason,
    cause: Throwable? = null
) : Exception(reason.name, cause)

/** PDF 開啟探測結果（區分成功、需要密碼、密碼錯誤或檔案異常）。 */
sealed interface PdfOpenResult {
    data class Opened(
        val fileName: String,
        val pageCount: Int,
        val thumbnails: List<StatementPdfPagePreview>
    ) : PdfOpenResult

    data class PasswordRequired(
        val fileName: String,
        val wrongPasswordAttempt: Boolean
    ) : PdfOpenResult

    data class Failed(
        val reason: StatementImportErrorReason,
        val detail: String? = null
    ) : PdfOpenResult
}

/** AI 解析階段提示（供 UI 顯示對應雙語進度文字）。 */
enum class StatementAnalyzeStage {
    RENDERING_PAGES,
    CALLING_AI,
    RECONCILING_LEDGER
}

/**
 * AI 帳單辨識工作流的單向狀態機（State Pattern）。
 */
sealed interface StatementImportSessionState {
    data object Idle : StatementImportSessionState

    data class LoadingDocument(
        val fileName: String? = null
    ) : StatementImportSessionState

    data class PasswordRequired(
        val fileName: String,
        val isWrongPassword: Boolean = false,
        val isUnlocking: Boolean = false
    ) : StatementImportSessionState

    data class PageSelection(
        val fileName: String,
        val pageCount: Int,
        val thumbnails: List<StatementPdfPagePreview>,
        val selectedPages: Set<Int>
    ) : StatementImportSessionState

    data class Analyzing(
        val fileName: String,
        val selectedPages: Set<Int>,
        val stage: StatementAnalyzeStage
    ) : StatementImportSessionState

    data class ReviewReady(
        val fileName: String,
        val statementMonth: String?,
        val bankResolution: StatementBankResolution,
        val items: List<ReviewableStatementItem>,
        val warnings: List<String> = emptyList(),
        val settlementStatus: StatementSettlementStatus = StatementSettlementStatus.PENDING_PAYMENT,
        val inferredDueDateIso: String? = null,
        val isSettlementStatusManual: Boolean = false,
        val billingCycle: String? = null,
        val isBillingCycleManual: Boolean = false
    ) : StatementImportSessionState

    data class Importing(
        val fileName: String
    ) : StatementImportSessionState

    data class Error(
        val fileName: String?,
        val reason: StatementImportErrorReason,
        val detail: String? = null,
        val isEmptyResult: Boolean = false,
        val canReturnToPageSelection: Boolean = false
    ) : StatementImportSessionState
}

/**
 * Data 層 PDF 讀取與解鎖介面（Adapter Pattern + DIP）。
 */
interface StatementPdfReader {
    suspend fun loadDocumentFromUri(uri: Uri): PdfOpenResult
    suspend fun unlockWithPassword(password: String): PdfOpenResult
    suspend fun renderPagesForAi(pageIndices: List<Int>): List<RenderedStatementPage>
    fun clearSession()
}

/**
 * Data 層 AI 帳單結構化解析介面（Adapter Pattern + DIP）。
 */
interface StatementAiParser {
    suspend fun parseStatementPages(
        pages: List<RenderedStatementPage>,
        knownBanks: List<String>,
        customDailyCategories: List<String>,
        customInstallmentCategories: List<String>,
        isEnglish: Boolean
    ): ParsedStatementDocument
}
