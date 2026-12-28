package io.github.bojiunwang.dreambar.domain.model

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.Immutable
import org.json.JSONObject
import kotlin.math.roundToLong

/**
 * 檔案層級：Domain / AI 辨識 PDF 信用卡帳單核心領域模型與介面層
 * 套用模式：Value Object Pattern + Sealed State Pattern + Dependency Inversion Principle (DIP)
 *
 * 為什麼這樣設計（Why）：
 * 1. 將 PDF 解鎖讀頁（[StatementPdfReader]）與 AI 結構化解析（[StatementAiParser]）抽象為純介面，
 *    讓 ViewModel 與比對引擎完全不直接依賴 Android `PdfRenderer` 或 Firebase SDK，便於單元測試與日後擴充。
 * 2. 所有審核草稿皆採 `@Immutable` 資料類別，搭配 Sealed State 狀態機驅動 Compose 精靈流程
 *    （選檔 → 密碼解鎖 → 頁碼多選 → AI 解析 → 審核微調 → 一鍵寫入），確保單向資料流清晰無副作用。
 */

/** AI 從帳單辨識出的原始消費型態：單筆一般刷卡 或 分期項目。 */
enum class StatementLineKind {
    SINGLE,
    INSTALLMENT
}

/** 使用者在審核階段決定的入帳歸屬：預設單筆進「日常小帳」、分期進「圓夢分期」，且單筆可隨時改轉分期。 */
enum class StatementTargetDestination {
    DAILY_EXPENSE,
    INSTALLMENT
}

/** 審核清單中每筆辨識項目的處置決策：新增、同步更新既有項目、或略過。 */
enum class StatementItemDecision {
    ADD_NEW,
    UPDATE_EXISTING,
    SKIP
}

/** 發卡銀行的整合模式：綁定現有銀行設定，或於確認匯入時一併建立新銀行。 */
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
}

/**
 * AI 從 PDF 帳單單筆明細解析出的結構化原始列（尚未與本地帳本比對）。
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
    val rawLineNote: String = ""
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
    val warnings: List<String> = emptyList()
) {
    companion object {
        /**
         * 直接解析 Firebase AI Logic `responseSchema` 回傳的標準 JSON 字串。
         * 防禦性處理空值、負數退款列（自動略過）與非標準數字格式，絕不因單列異常中斷整份帳單解析。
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
                            val amount = obj.optPositiveLong("amount") ?: continue
                            if (merchant.isEmpty()) continue

                            val rawKind = obj.optString("kind").trim().uppercase()
                            val totalPeriods = obj.optIntOrNull("totalPeriods")?.takeIf { it in 2..360 }
                            val currentPeriod = obj.optIntOrNull("currentPeriod")?.takeIf { it in 1..360 }
                            val kind = if (rawKind == "INSTALLMENT" || totalPeriods != null) {
                                StatementLineKind.INSTALLMENT
                            } else {
                                StatementLineKind.SINGLE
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
                                    rawLineNote = note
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

        private fun JSONObject.optPositiveLong(key: String): Long? {
            if (!has(key) || isNull(key)) return null
            val v = opt(key)
            val parsed = when (v) {
                is Number -> v.toDouble().roundToLong()
                is String -> v.replace(",", "").replace("NT$", "", ignoreCase = true)
                    .trim().toDoubleOrNull()?.roundToLong()
                else -> null
            }
            return parsed?.takeIf { it > 0L }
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
 * 審核清單中的單一可編輯明細草稿。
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
    val accountIdOverride: String? = null
) {
    val isMatchedExisting: Boolean
        get() = matchInfo !is StatementMatchInfo.NewItem

    val activeCategory: String
        get() = when (targetDestination) {
            StatementTargetDestination.DAILY_EXPENSE -> dailyCategory
            StatementTargetDestination.INSTALLMENT -> installmentCategory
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

/** 使用者按下「確認匯入」後組裝而成的原子寫入請求。 */
@Immutable
data class StatementImportCommitRequest(
    val newBankSetting: BankSetting?,
    val installmentUpserts: List<StatementInstallmentUpsert>,
    val dailyExpenseUpserts: List<StatementDailyExpenseUpsert>,
    /** 若使用者選擇或系統自動建議新建該銀行專屬信用卡記帳帳戶，於寫入消費前同步建立。 */
    val newBookkeepingAccount: BookkeepingAccount? = null
) {
    val totalActionCount: Int
        get() = (if (newBankSetting != null) 1 else 0) +
            (if (newBookkeepingAccount != null) 1 else 0) +
            installmentUpserts.size +
            dailyExpenseUpserts.size
}

/** 批次寫入完成後的結果摘要（用於正向慶祝 Toast）。 */
@Immutable
data class StatementImportCommitSummary(
    val createdBankName: String?,
    val addedInstallments: Int,
    val updatedInstallments: Int,
    val addedDailyExpenses: Int,
    val updatedDailyExpenses: Int,
    val createdAccountName: String? = null
) {
    val totalWrittenItems: Int
        get() = addedInstallments + updatedInstallments + addedDailyExpenses + updatedDailyExpenses

    val totalAddedItems: Int
        get() = addedInstallments + addedDailyExpenses

    val totalUpdatedItems: Int
        get() = updatedInstallments + updatedDailyExpenses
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
        val isSettlementStatusManual: Boolean = false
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
