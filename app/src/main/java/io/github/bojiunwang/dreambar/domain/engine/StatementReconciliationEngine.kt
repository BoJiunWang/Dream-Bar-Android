package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.CharityAmountChange
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets
import io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgagePaymentOverride
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementDocument
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementLine
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementAccountBindingMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankResolution
import io.github.bojiunwang.dreambar.domain.model.StatementCharityUpsert
import io.github.bojiunwang.dreambar.domain.model.StatementDailyExpenseUpsert
import io.github.bojiunwang.dreambar.domain.model.StatementImportCommitRequest
import io.github.bojiunwang.dreambar.domain.model.StatementImportRule
import io.github.bojiunwang.dreambar.domain.model.StatementInstallmentUpsert
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementMatchInfo
import io.github.bojiunwang.dreambar.domain.model.StatementMortgageUpsert
import io.github.bojiunwang.dreambar.domain.model.StatementSettlementStatus
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import java.text.Normalizer
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * 檔案層級：Domain / PDF 帳單銀行配對、重複偵測、扣款日判定與批次寫入轉換引擎
 * 套用模式：Pure Domain Service（零 Android／SDK 依賴，100% 可單元測試）
 *
 * 為什麼這樣設計（Why）：
 * 1. 不讓 LLM 猜測帳本內是否已有重複項目（容易產生幻覺且須上傳整份歷史明細），而是把 AI 結構化解析出的
 *    純帳單明細交由本機確定性演算法比對現有銀行設定、分期帳本與日常小帳，既省 Token 又保護隱私。
 * 2. 明確區分四種真實帳單情境：單筆刷卡（預設進日常小帳，可改轉分期）、分期（進圓夢分期）、
 *    已存在項目（標記並預設略過，可改選更新或仍要新增）、以及新銀行（預填結帳與繳款日一併建立）。
 * 3. 與 [AutoSettlementEngine] 共用同一套「結帳日入帳、繳款日完成」時間軸：
 *    當銀行於結帳日寄出帳單、尚未到達繳款日時，自動將本期計入剩餘期數（如 12/12 剩 1 期），
 *    並於寫入時精準對齊 `lastAutoSettledCycle`，確保到達扣款日才準時扣減且永不重複扣期。
 */

/** 帳單比對完成後的完整結果（含銀行設定、明細草稿、自動判定扣款狀態、推算繳款日與統一歸屬帳單期別）。 */
data class StatementReconciliationResult(
    val bankResolution: StatementBankResolution,
    val items: List<ReviewableStatementItem>,
    val settlementStatus: StatementSettlementStatus,
    val inferredDueDate: LocalDate?,
    val billingCycle: String? = null
)

object StatementReconciliationEngine {

    const val MAX_SELECTABLE_PAGES = 8
    const val DEFAULT_CLOSING_DAY = 10
    const val DEFAULT_DUE_DAY = 25

    private val CYCLE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)
    private val YEAR_MONTH_SEP_REGEX = Regex("^(\\d{3,4})\\D+(\\d{1,2})(?:\\D.*)?$")
    private val YEAR_MONTH_COMPACT_REGEX = Regex("^(\\d{3,4})(\\d{2})$")

    private val BANK_SUFFIXES = listOf(
        "國際商業銀行", "商業銀行", "銀行信用卡", "信用卡中心", "信用卡",
        "商業", "銀行", "商銀", "國際商銀",
        "commercial bank", "credit card", "bank", "co., ltd.", "ltd."
    )

    /** 台灣常見發卡銀行別名群組（任一別名彼此視為同一銀行核心鍵）。 */
    private val BANK_ALIAS_GROUPS = listOf(
        setOf("玉山", "esun", "e.sun"),
        setOf("國泰世華", "國泰", "cathay", "cube"),
        setOf("中國信託", "中信", "ctbc"),
        setOf("台新", "taishin", "richart"),
        setOf("台北富邦", "富邦", "fubon"),
        setOf("永豐", "sinopac", "dawho"),
        setOf("星展", "dbs"),
        setOf("聯邦", "ubot", "union"),
        setOf("第一", "firstbank", "一銀"),
        setOf("華南", "hncb", "華銀"),
        setOf("兆豐", "mega"),
        setOf("合作金庫", "合庫", "tcb"),
        setOf("彰化", "彰銀", "chb"),
        setOf("上海", "上海商銀", "scsb"),
        setOf("遠東", "遠銀", "feib"),
        setOf("凱基", "kgi"),
        setOf("元大", "yuanta"),
        setOf("新光", "skbank"),
        setOf("樂天", "rakuten"),
        setOf("匯豐", "hsbc"),
        setOf("渣打", "sc", "standardchartered"),
        setOf("美國運通", "amex", "americanexpress"),
        setOf("陽信", "sunny"),
        setOf("台灣企銀", "臺灣企銀", "台企銀", "臺企銀", "tbb"),
        setOf("台灣", "臺灣", "台銀", "臺銀", "bot"),
        setOf("土地", "土銀", "landbank")
    )

    private val NON_ALNUM_CJK_REGEX = Regex("[^\\p{IsHan}a-z0-9]")
    private val INSTALLMENT_NOISE_REGEX = Regex(
        "(分期|零利率|0利率|特店|商店|第?\\d+/\\d+期?|\\(\\d+/\\d+\\)|\\d+期)",
        RegexOption.IGNORE_CASE
    )

    /** 本機確定性慈善／愛心捐款辨識關鍵字（支援台灣常見公益機構與中英文捐款字樣，與 AI 輸出相輔相成）。 */
    private val CHARITY_KEYWORDS = listOf(
        "基金會", "公益", "慈善", "捐款", "捐贈", "勸募", "聯合勸募",
        "展望會", "世界展望會", "家扶", "兒福", "兒童福利", "紅十字", "慈濟",
        "創世", "伊甸", "勵馨", "門諾", "陽光", "瑪利亞", "喜憨兒", "華山",
        "弘道", "芥菜種會", "博幼", "善牧", "畢嘉士", "荒野保護", "動物保護",
        "台灣之心", "愛盲", "心路", "育成", "自閉症", "罕見疾病", "癌症希望",
        "兒童癌症", "無國界醫生", "慈善協會", "公益協會", "關懷協會", "愛心協會",
        "福利協會", "保護協會", "救援協會", "助學協會",
        "charity", "donation", "foundation", "unicef", "red cross", "world vision",
        "greenpeace", "msf"
    )

    /** 本機確定性房貸扣款／房貸通知單辨識關鍵字。 */
    private val MORTGAGE_KEYWORDS = listOf(
        "房貸", "房屋貸款", "購屋貸款", "住宅貸款", "購置住宅", "房屋擔保",
        "房屋借款", "青安", "新青安", "青年安心成家", "本息攤還", "房貸扣款",
        "貸款本息", "房貸本金", "房貸利息", "房屋放款",
        "mortgage", "housing loan", "home loan"
    )

    private val MORTGAGE_PRINCIPAL_REGEX = Regex(
        "(?:本期|償還|應繳|實繳|扣繳)?本金\\s*[:：]?\\s*(?:NT\\$|NTD|\\$)?\\s*([\\d,]+)",
        RegexOption.IGNORE_CASE
    )
    private val MORTGAGE_INTEREST_REGEX = Regex(
        "(?:本期|繳納|應繳|實繳|扣繳)?利息\\s*[:：]?\\s*(?:NT\\$|NTD|\\$)?\\s*([\\d,]+)",
        RegexOption.IGNORE_CASE
    )
    private val MORTGAGE_ENDING_REGEX = Regex(
        "(?:剩餘本金|期末本金|貸款餘額|借款餘額|尚欠本金|放款餘額)\\s*[:：]?\\s*(?:NT\\$|NTD|\\$)?\\s*([\\d,]+)",
        RegexOption.IGNORE_CASE
    )
    private val MORTGAGE_RATE_REGEX = Regex(
        "(?:年利率|適用利率|目前利率|計息利率|利率)\\s*[:：]?\\s*(\\d+(?:\\.\\d+)?)\\s*%",
        RegexOption.IGNORE_CASE
    )

    /** 應強制排除的「上期帳單繳款／自動扣繳」關鍵字（比對前會經 NFKC 與去空白小寫處理）。 */
    private val PREVIOUS_PAYMENT_KEYWORDS = listOf(
        "自動轉帳扣繳", "自動扣繳", "帳戶扣繳", "轉帳扣繳", "扣繳信用卡款",
        "扣繳台新信用卡款", "扣繳卡款", "信用卡款扣繳", "自扣信用卡",
        "已繳款", "繳納卡款", "繳款金額", "繳信用卡款", "信用卡繳款",
        "網銀繳款", "超商繳款", "atm繳款", "ach扣繳", "全國繳費網",
        "臨櫃繳款", "轉帳繳款", "郵局繳款", "劃撥繳款", "語音繳款",
        "autodebit", "auto-debit", "autopay", "autopayment",
        "paymentthankyou", "paymentreceived", "cardpayment", "statementpayment", "billpayment"
    )

    /** 應強制排除的帳單結算彙總列關鍵字（非實際消費明細）。 */
    private val STATEMENT_SUMMARY_KEYWORDS = listOf(
        "上期應繳", "上期帳單", "前期結欠", "前期應繳", "前月結欠", "前期餘額",
        "本期應繳", "本期總計", "應繳總額", "最低應繳",
        "previousbalance", "totalamountdue", "minimumpaymentdue"
    )

    /** 明確代表「消費折抵／現金回饋／退貨刷退」的字詞，用於避免誤殺單筆或獨立回饋列。 */
    private val REBATE_OR_REFUND_KEYWORDS = listOf(
        "折抵", "回饋", "現金折抵", "刷卡金", "退貨", "退款", "刷退",
        "rebate", "cashback", "refund", "discount", "creditback"
    )

    /** 單筆消費折抵常見前綴（剝除後可與同日原始正數消費商戶名稱精準比對）。 */
    private val REBATE_PREFIX_REGEX = Regex(
        "^(?:信用卡消費折抵|刷卡消費折抵|消費折抵|點數折抵|紅利折抵|刷卡金折抵|回饋折抵|現金折抵|活動折抵|折抵|rebate|cashback|discount)[_\\-－:：／/\\s]*",
        RegexOption.IGNORE_CASE
    )

    /** PDF 原生提取文字中用於切分交易列的日期開頭樣式（支援民國年 `115/11/17`、西元年與 `MM/DD`）。 */
    private val RAW_LINE_LEADING_DATE_REGEX = Regex(
        "^\\s*(\\d{3,4}[/-]\\d{1,2}[/-]\\d{1,2}|\\d{1,2}/\\d{1,2})(?=\\s|$)"
    )
    private val RAW_DATE_ONLY_LINE_REGEX = Regex(
        "^\\s*(\\d{3,4}[/-]\\d{1,2}[/-]\\d{1,2}|\\d{1,2}/\\d{1,2})\\s*$"
    )
    /** 擷取以空白分隔的負數新台幣整數金額（避開 `7-11` 或連字號門市代碼）。 */
    private val RAW_NEGATIVE_AMOUNT_REGEX = Regex(
        "(?:^|\\s)[−－-]\\s*([1-9]\\d{0,2}(?:,\\d{3})*|[1-9]\\d*)(?:\\.00)?(?=\\s|$)"
    )
    private val TRAILING_REGION_CURRENCY_REGEX = Regex(
        "\\s+(?:TW|TWD|NTD|USD|JPY|EUR|GBP|HKD|KRW|CNY|US|JP)\\s*$",
        RegexOption.IGNORE_CASE
    )

    /** 房貸通知單本機文字備援拆解結果（供舊版 v1 模板尚未回傳本息拆解欄位時自動補齊）。 */
    data class MortgageBreakdownFallback(
        val principal: Long? = null,
        val interest: Long? = null,
        val endingPrincipal: Long? = null,
        val annualRate: Double? = null
    )

    /** 判斷此筆帳單明細是否帶有明顯的慈善公益捐款特徵。 */
    fun looksLikeCharityLine(line: ParsedStatementLine): Boolean {
        if (line.kind == StatementLineKind.CHARITY) return true
        val combined = "${line.merchantName} ${line.rawLineNote}".lowercase(Locale.ROOT)
        return CHARITY_KEYWORDS.any { keyword -> combined.contains(keyword) }
    }

    /** 判斷此筆帳單明細是否帶有明顯的房屋貸款扣款特徵。 */
    fun looksLikeMortgageLine(line: ParsedStatementLine): Boolean {
        if (line.amount < 0L) return false
        if (line.kind == StatementLineKind.MORTGAGE) return true
        if (line.mortgagePrincipal != null && line.mortgageInterest != null) return true
        val combined = "${line.merchantName} ${line.rawLineNote}".lowercase(Locale.ROOT)
        return MORTGAGE_KEYWORDS.any { keyword -> combined.contains(keyword) }
    }

    /**
     * 判斷此筆明細是否屬於應排除的「上期帳單繳款／自動轉帳扣繳」或結算彙總列：
     * - 例如 `台新銀行帳戶自動轉帳扣繳台新信用卡款 -545`、`上期應繳總額`、`前期結欠` 等一律排除；
     * - 若明確含「折抵／回饋／刷退」字樣，則視為真實消費折抵或現金回饋而保留；
     * - 正數房貸扣款通知單（如 `房貸自動扣繳`）因不含信用卡繳款／彙總關鍵字亦不受影響。
     */
    fun isPreviousStatementPaymentLine(line: ParsedStatementLine): Boolean {
        val compact = Normalizer.normalize("${line.merchantName} ${line.rawLineNote}", Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), "")
        if (compact.isEmpty()) return false
        if (STATEMENT_SUMMARY_KEYWORDS.any { compact.contains(it) }) return true

        val hasExplicitRebateWord = REBATE_OR_REFUND_KEYWORDS.any { compact.contains(it) }
        if (hasExplicitRebateWord) return false

        if (PREVIOUS_PAYMENT_KEYWORDS.any { compact.contains(it) }) {
            // 僅排除負數繳款或明確指向信用卡款／已繳款的列，不誤傷正數房貸扣款通知
            if (line.amount < 0L || !looksLikeMortgageLine(line)) {
                return true
            }
        }
        // 負數列若出現「銀行／帳戶／信用卡／卡款」搭配「扣繳」或「繳款」，屬於上期帳單扣款
        if (line.amount < 0L) {
            val isBankBillDeduction = (compact.contains("扣繳") &&
                (compact.contains("銀行") || compact.contains("帳戶") || compact.contains("信用") || compact.contains("卡款"))) ||
                compact.contains("繳款")
            if (isBankBillDeduction) return true
        }
        return false
    }

    /**
     * 雙層防禦備援：當雲端既有 Prompt Template 尚未更新而遺漏負數折抵／現金回饋列時，
     * 直接從 Android 原生 `PdfRenderer.Page.textContents` 擷取的 [rawTextHint] 中以確定性規則補撈負數列，
     * 同時排除上期繳款並以 `(正規化日期, 金額)` 多重集合去重，避免與 AI 已回傳的負數列重複。
     */
    fun extractNegativeCreditsFromRawTextHint(
        rawTextHint: String,
        statementMonth: String?,
        fallbackIso: String
    ): List<ParsedStatementLine> {
        if (rawTextHint.isBlank()) return emptyList()
        val rawLines = rawTextHint
            .replace("\r\n", "\n")
            .split('\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (rawLines.isEmpty()) return emptyList()

        // 依交易日期開頭組裝邏輯列，容錯處理商戶名稱折行或直欄分行
        val logicalRecords = mutableListOf<String>()
        var current = StringBuilder()
        var continuationCount = 0
        for (line in rawLines) {
            val startsWithDate = RAW_LINE_LEADING_DATE_REGEX.containsMatchIn(line)
            val currentIsDateOnly = current.isNotEmpty() && RAW_DATE_ONLY_LINE_REGEX.matches(current.toString())
            val lineIsDateOnly = RAW_DATE_ONLY_LINE_REGEX.matches(line)
            when {
                startsWithDate && !(currentIsDateOnly && lineIsDateOnly) -> {
                    if (current.isNotEmpty()) logicalRecords.add(current.toString())
                    current = StringBuilder(line)
                    continuationCount = 0
                }
                current.isNotEmpty() && continuationCount < 4 -> {
                    current.append(' ').append(line)
                    continuationCount++
                }
            }
        }
        if (current.isNotEmpty()) logicalRecords.add(current.toString())

        val recovered = mutableListOf<ParsedStatementLine>()
        for (record in logicalRecords) {
            val firstDateMatch = RAW_LINE_LEADING_DATE_REGEX.find(record) ?: continue
            val rawTxDate = firstDateMatch.groupValues[1]
            var remainder = record.substring(firstDateMatch.range.last + 1).trimStart()
            // 跳過可選的第二欄「入帳起息日」
            val secondDateMatch = RAW_LINE_LEADING_DATE_REGEX.find(remainder)
            if (secondDateMatch != null) {
                remainder = remainder.substring(secondDateMatch.range.last + 1).trimStart()
            }
            val amountMatch = RAW_NEGATIVE_AMOUNT_REGEX.findAll(remainder).lastOrNull() ?: continue
            val absAmount = amountMatch.groupValues[1].replace(",", "").toLongOrNull() ?: continue
            if (absAmount <= 0L || absAmount > DailyExpenseEngine.MAX_AMOUNT) continue

            val rawDescBefore = remainder.substring(0, amountMatch.range.first).trim()
            val rawDescAfter = remainder.substring(amountMatch.range.last + 1).trim()
            val merchant = rawDescBefore
                .ifBlank { rawDescAfter }
                .replace(TRAILING_REGION_CURRENCY_REGEX, "")
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(120)
            if (merchant.isEmpty()) continue

            val normalizedDate = normalizeTransactionDate(rawTxDate, statementMonth, fallbackIso)
            val candidate = ParsedStatementLine(
                merchantName = merchant,
                transactionDate = normalizedDate,
                amount = -absAmount,
                kind = StatementLineKind.SINGLE
            )
            if (!isPreviousStatementPaymentLine(candidate)) {
                recovered.add(candidate)
            }
        }
        return recovered
    }

    /**
     * 將原生 PDF 文字補撈出的負數折抵／現金回饋列，安全併入 AI 解析結果：
     * - 若 AI 已回傳相同 `(交易日, 負數金額)`，依多重集合數量不重複補入；
     * - 若 AI 項目已自帶折抵備註且與原生文字無剩餘缺口，則不重複干擾；
     * - 自動繼承同商戶既有正數明細的推薦日常分類（如捷運現金折抵自動歸類為交通）。
     */
    fun supplementMissingNegativeCredits(
        lines: List<ParsedStatementLine>,
        rawTextHint: String,
        statementMonth: String?,
        fallbackIso: String
    ): List<ParsedStatementLine> {
        val recovered = extractNegativeCreditsFromRawTextHint(rawTextHint, statementMonth, fallbackIso)
        if (recovered.isEmpty()) return lines

        val existingNegCounts = mutableMapOf<Pair<String, Long>, Int>()
        lines.forEach { line ->
            if (line.amount < 0L) {
                val key = normalizeTransactionDate(line.transactionDate, statementMonth, fallbackIso) to line.amount
                existingNegCounts[key] = (existingNegCounts[key] ?: 0) + 1
            }
        }

        val toAppend = mutableListOf<ParsedStatementLine>()
        recovered.forEach { neg ->
            val key = neg.transactionDate to neg.amount
            val remainingExisting = existingNegCounts[key] ?: 0
            if (remainingExisting > 0) {
                existingNegCounts[key] = remainingExisting - 1
            } else {
                val inheritedCategory = findBestCategoryForRebate(neg, lines)
                toAppend.add(neg.copy(suggestedDailyCategory = inheritedCategory))
            }
        }
        return if (toAppend.isEmpty()) lines else lines + toAppend
    }

    /**
     * 自動合併同日「單筆正數刷卡＋對應消費折抵」為淨額明細，並保留原額與折抵明細於備註：
     * - 1 對 1 依序配對同 `transactionDate`、商戶相容（剝除 `信用卡消費折抵_` 等前綴＋NFKC 正規化）
     *   且 `|折抵| <= 原消費額` 的未配對正數 `SINGLE` 明細；
     * - 合併後淨額為 0（全額折抵／同日全額刷退）自動略過，不產生 $0 幽靈紀錄；
     * - 無同日可配對正數消費的獨立負數（如 `115/12/05 ＴＳ＊臺北大眾捷運TAIPEI -96`）完整保留為負數 `SINGLE` 項目。
     */
    fun mergePairedStatementRebates(
        lines: List<ParsedStatementLine>,
        statementMonth: String?,
        fallbackIso: String,
        isEnglish: Boolean = false
    ): List<ParsedStatementLine> {
        if (lines.none { it.amount < 0L }) return lines

        val normalizedDates = lines.map { normalizeTransactionDate(it.transactionDate, statementMonth, fallbackIso) }
        val mutableLines = lines.toMutableList()
        val pairedPositiveIndices = mutableSetOf<Int>()
        val omittedIndices = mutableSetOf<Int>()

        for (i in mutableLines.indices) {
            val rebate = mutableLines[i]
            if (rebate.amount >= 0L) continue

            val rebateDate = normalizedDates[i]
            val absRebate = abs(rebate.amount)
            val strippedCore = stripRebatePrefixAndNormalize(rebate.merchantName)
            val isGenericRebateLabel = strippedCore.isEmpty() &&
                REBATE_OR_REFUND_KEYWORDS.any {
                    Normalizer.normalize(rebate.merchantName, Normalizer.Form.NFKC)
                        .lowercase(Locale.ROOT)
                        .contains(it)
                }

            val candidateIndices = mutableLines.indices.filter { idx ->
                if (idx == i || idx in pairedPositiveIndices || idx in omittedIndices) return@filter false
                val charge = mutableLines[idx]
                if (charge.amount <= 0L || charge.kind != StatementLineKind.SINGLE) return@filter false
                if (normalizedDates[idx] != rebateDate) return@filter false
                if (absRebate > charge.amount) return@filter false
                if (isGenericRebateLabel) {
                    // 無附帶商戶名的通用「消費折抵／紅利折抵」，僅配對緊鄰前方同日正數消費
                    idx == i - 1
                } else {
                    areRebateAndChargeMerchantsCompatible(strippedCore, charge.merchantName)
                }
            }

            // 優先配對距離最近的「前方」同日未配對正數消費（符合台新等帳單「消費列緊接折抵列」排版）；
            // 若銀行先列折抵再列消費，才退而配對最近的後方同日消費。
            val bestChargeIdx = candidateIndices
                .filter { it < i }
                .maxOrNull()
                ?: candidateIndices.filter { it > i }.minOrNull()

            if (bestChargeIdx != null) {
                val charge = mutableLines[bestChargeIdx]
                val netAmount = charge.amount + rebate.amount
                pairedPositiveIndices.add(bestChargeIdx)
                omittedIndices.add(i)
                if (netAmount <= 0L) {
                    // 同日全額折抵／全額刷退使淨額歸零，兩筆一併抵銷省略
                    omittedIndices.add(bestChargeIdx)
                } else {
                    val rebateSummary = formatRebateMergeNote(
                        originalAmount = charge.amount,
                        rebateAbsAmount = absRebate,
                        isEnglish = isEnglish
                    )
                    val mergedNote = if (charge.rawLineNote.isBlank()) {
                        rebateSummary
                    } else {
                        "${charge.rawLineNote.trim()} · $rebateSummary"
                    }.take(240)
                    mutableLines[bestChargeIdx] = charge.copy(
                        amount = netAmount,
                        rawLineNote = mergedNote
                    )
                }
            }
        }

        return mutableLines.filterIndexed { index, _ -> index !in omittedIndices }
    }

    /** 剝除「信用卡消費折抵_」等前綴並經 NFKC 正規化，供折抵列與原消費商戶配對。 */
    private fun stripRebatePrefixAndNormalize(rawMerchant: String): String {
        val nfkc = Normalizer.normalize(rawMerchant.trim(), Normalizer.Form.NFKC)
        val withoutPrefix = REBATE_PREFIX_REGEX.replace(nfkc, "").trim()
        return normalizeMerchantKey(withoutPrefix)
    }

    private fun areRebateAndChargeMerchantsCompatible(
        strippedRebateKey: String,
        chargeMerchantName: String
    ): Boolean {
        val chargeKey = normalizeMerchantKey(chargeMerchantName)
        if (strippedRebateKey.isEmpty() || chargeKey.isEmpty()) return false
        if (strippedRebateKey == chargeKey) return true
        if (strippedRebateKey.length >= 2 && chargeKey.length >= 2 &&
            (chargeKey.contains(strippedRebateKey) || strippedRebateKey.contains(chargeKey))
        ) {
            return true
        }
        return merchantSimilarity(strippedRebateKey, chargeKey) >= 0.50
    }

    private fun findBestCategoryForRebate(
        rebate: ParsedStatementLine,
        existingLines: List<ParsedStatementLine>
    ): String {
        val strippedKey = stripRebatePrefixAndNormalize(rebate.merchantName)
        if (strippedKey.isEmpty()) return DailyExpenseCategory.OTHER.name
        val matchedPositive = existingLines.firstOrNull { pos ->
            pos.amount > 0L && areRebateAndChargeMerchantsCompatible(strippedKey, pos.merchantName)
        }
        return matchedPositive?.suggestedDailyCategory ?: DailyExpenseCategory.OTHER.name
    }

    private fun formatRebateMergeNote(
        originalAmount: Long,
        rebateAbsAmount: Long,
        isEnglish: Boolean
    ): String = DailyExpenseEngine.formatItemRebateNote(
        originalAmount = originalAmount,
        rebateAmount = rebateAbsAmount,
        isEnglish = isEnglish
    )

    /**
     * 從明細備註與 PDF 原生提取文字中以正則嘗試拆解房貸本金、利息、期末餘額與年利率，
     * 確保即使雲端仍執行 v1 模板，解析銀行房貸通知單 PDF 依然能預填關鍵數值。
     */
    fun extractMortgageBreakdownFallback(
        line: ParsedStatementLine,
        rawDocumentTextHint: String,
        allowDocumentWideScan: Boolean = true
    ): MortgageBreakdownFallback {
        val sources = buildList {
            if (line.rawLineNote.isNotBlank()) add(line.rawLineNote)
            if (allowDocumentWideScan && rawDocumentTextHint.isNotBlank()) add(rawDocumentTextHint)
        }
        var principal: Long? = null
        var interest: Long? = null
        var ending: Long? = null
        var rate: Double? = null

        for (source in sources) {
            if (principal == null) {
                principal = MORTGAGE_PRINCIPAL_REGEX.find(source)
                    ?.groupValues?.getOrNull(1)
                    ?.replace(",", "")
                    ?.toLongOrNull()
                    ?.takeIf { it in 0L..line.amount }
            }
            if (interest == null) {
                interest = MORTGAGE_INTEREST_REGEX.find(source)
                    ?.groupValues?.getOrNull(1)
                    ?.replace(",", "")
                    ?.toLongOrNull()
                    ?.takeIf { it in 0L..line.amount }
            }
            if (ending == null) {
                ending = MORTGAGE_ENDING_REGEX.find(source)
                    ?.groupValues?.getOrNull(1)
                    ?.replace(",", "")
                    ?.toLongOrNull()
                    ?.takeIf { it in 0L..MortgageAmortizationEngine.MAX_PRINCIPAL }
            }
            if (rate == null) {
                rate = MORTGAGE_RATE_REGEX.find(source)
                    ?.groupValues?.getOrNull(1)
                    ?.toDoubleOrNull()
                    ?.takeIf { it in 0.05..30.0 }
            }
        }

        // 若同時抓到本金與利息，檢查加總是否與本期實繳合理一致，避免誤抓無關數字
        if (principal != null && interest != null) {
            val sum = principal + interest
            val tolerance = maxOf(50L, line.amount / 10L)
            if (abs(sum - line.amount) > tolerance) {
                principal = null
                interest = null
            }
        }
        return MortgageBreakdownFallback(
            principal = principal,
            interest = interest,
            endingPrincipal = ending,
            annualRate = rate
        )
    }

    /**
     * 正規化銀行名稱並移除「商業銀行／信用卡」等官銜尾綴，供模糊比對使用。
     */
    fun normalizeBankKey(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        var text = raw.trim().lowercase()
        // 先去除空白與括號符號
        text = text.replace("（", "(").replace("）", ")")
            .replace(Regex("\\(.*?\\)"), "")
            .trim()
        for (suffix in BANK_SUFFIXES) {
            if (text.endsWith(suffix)) {
                text = text.removeSuffix(suffix).trim()
            }
        }
        return text.replace(Regex("\\s+"), "")
    }

    /**
     * 解析銀行名稱所屬的標準別名群組索引。
     * 短英文代碼別名（<= 4 字元，如 `sc`、`bot`、`tbb`）一律採精確相等，
     * 避免 `UBOT` 誤命中 `bot`（台灣銀行）或 `SCSB` 誤命中 `sc`（渣打銀行）。
     */
    private fun resolveBankAliasGroupIndex(key: String): Int {
        if (key.isEmpty()) return -1
        // 1. 優先精確匹配所有別名
        BANK_ALIAS_GROUPS.forEachIndexed { idx, group ->
            if (group.any { key == it }) return idx
        }
        // 2. 僅允許較長或中文別名進行包含匹配（依長度由長至短，確保「台灣企銀」優先於「台灣」）
        val sortedCandidates = BANK_ALIAS_GROUPS
            .flatMapIndexed { idx, group ->
                group.filter { alias -> alias.length > 4 || alias.any { it.code > 127 } }
                    .map { alias -> idx to alias }
            }
            .sortedByDescending { it.second.length }
        return sortedCandidates.firstOrNull { (_, alias) ->
            key.contains(alias) && !((alias == "台灣" || alias == "臺灣") && (key.contains("企銀") || key.contains("中小企")))
        }?.first ?: -1
    }

    /**
     * 判斷兩組銀行名稱是否指涉同一家發卡銀行（支援全名、簡稱與英文縮寫）。
     */
    fun isSameBank(bankA: String?, bankB: String?): Boolean {
        val keyA = normalizeBankKey(bankA)
        val keyB = normalizeBankKey(bankB)
        if (keyA.isEmpty() || keyB.isEmpty()) return false
        if (keyA == keyB) return true

        val groupA = resolveBankAliasGroupIndex(keyA)
        val groupB = resolveBankAliasGroupIndex(keyB)
        if (groupA >= 0 && groupB >= 0) {
            return groupA == groupB
        }
        if (groupA >= 0 || groupB >= 0) {
            return false
        }
        return keyA.length >= 2 && keyB.length >= 2 && (keyA.contains(keyB) || keyB.contains(keyA))
    }

    /**
     * 依台灣銀行別名群組回傳穩定標準名稱（例如「esun」／「玉山銀行」皆回傳「玉山」）；
     * 若未命中已知別名群組則回傳 null，交由呼叫端保留原始名稱。
     */
    fun canonicalAliasGroupName(raw: String?): String? {
        val key = normalizeBankKey(raw)
        if (key.isEmpty()) return null
        val idx = resolveBankAliasGroupIndex(key)
        return if (idx >= 0) BANK_ALIAS_GROUPS[idx].first() else null
    }

    /**
     * 判斷帳戶名稱（如「台新信用卡」、「玉山活存」）是否明確指涉與 [targetBankName] 不同的另一家已知發卡銀行。
     * 供 [ScheduledBillProjectionEngine] 篩選通用未綁定帳戶時使用，避免把已改名為他行的預設帳戶誤配給無專屬卡片的銀行。
     */
    fun mentionsDifferentKnownBank(accountName: String?, targetBankName: String?): Boolean {
        val nameKey = normalizeBankKey(accountName)
        if (nameKey.isEmpty()) return false
        val nameGroup = resolveBankAliasGroupIndex(nameKey)
        if (nameGroup < 0) return false
        val targetKey = normalizeBankKey(targetBankName)
        if (targetKey.isEmpty()) return true
        val targetGroup = resolveBankAliasGroupIndex(targetKey)
        return nameGroup != targetGroup
    }

    /**
     * 嘗試將帳單偵測到的銀行名稱與使用者既有銀行設定比對。
     */
    fun matchExistingBank(
        detectedBankName: String?,
        existingBanks: List<BankSetting>
    ): BankSetting? {
        if (detectedBankName.isNullOrBlank()) return null
        return existingBanks.firstOrNull { bank ->
            bank.bankName.trim().equals(detectedBankName.trim(), ignoreCase = true)
        } ?: existingBanks.firstOrNull { bank ->
            isSameBank(detectedBankName, bank.bankName)
        }
    }

    /** 依發卡銀行名稱產生建議的信用卡記帳帳戶顯示名稱（如「玉山信用卡」／「E.SUN Card」）。 */
    fun suggestCardAccountName(bankName: String, isEnglish: Boolean = false): String {
        val trimmed = bankName.trim()
        if (trimmed.isEmpty()) return if (isEnglish) "Credit Card" else "信用卡"
        if (trimmed.contains("信用卡") || trimmed.contains("card", ignoreCase = true)) {
            return trimmed.take(40)
        }
        val cleanBase = trimmed.removeSuffix("銀行").removeSuffix("商業銀行").trim().ifEmpty { trimmed }
        return if (isEnglish) {
            "$cleanBase Card".take(40)
        } else {
            "${cleanBase}信用卡".take(40)
        }
    }

    /**
     * 依據指定銀行名稱自動配對該銀行底下對應的信用卡記帳帳戶（支援 1 家銀行對多張信用卡），
     * 並僅從 `CREDIT_CARD` 類型帳戶挑選，絕不混入現金或一般活存帳戶。
     * 若目前選擇的卡片本身已屬於此銀行，優先保留使用者所選卡片（支援同銀行多卡切換）。
     */
    fun applyAccountBindingForBank(
        resolution: StatementBankResolution,
        existingAccounts: List<BookkeepingAccount>,
        isEnglish: Boolean = false
    ): StatementBankResolution {
        val effectiveBank = resolution.effectiveBankName.trim()
        val activeCreditCards = existingAccounts
            .filter { it.active && it.type == BookkeepingAccountType.CREDIT_CARD }
            .ifEmpty { existingAccounts.filter { it.type == BookkeepingAccountType.CREDIT_CARD } }
        val matchedCards = AccountBalanceEngine.findMatchingCreditCardAccounts(effectiveBank, activeCreditCards)
        val preservedSameBankCard = matchedCards.firstOrNull { it.id == resolution.selectedAccountId }
        val matchedCard = preservedSameBankCard ?: matchedCards.firstOrNull()
        val fallbackExistingId = activeCreditCards.firstOrNull { it.linkedBankName.isBlank() }?.id.orEmpty()
        val suggestedName = suggestCardAccountName(effectiveBank, isEnglish)

        return if (matchedCard != null) {
            resolution.copy(
                matchedAccountId = matchedCard.id,
                accountBindingMode = StatementAccountBindingMode.USE_EXISTING,
                selectedAccountId = matchedCard.id,
                newCardAccountName = suggestedName
            )
        } else if (effectiveBank.isNotEmpty()) {
            resolution.copy(
                matchedAccountId = null,
                accountBindingMode = StatementAccountBindingMode.CREATE_NEW_CARD,
                selectedAccountId = fallbackExistingId,
                newCardAccountName = suggestedName
            )
        } else {
            resolution.copy(
                matchedAccountId = null,
                accountBindingMode = StatementAccountBindingMode.USE_EXISTING,
                selectedAccountId = fallbackExistingId,
                newCardAccountName = ""
            )
        }
    }

    /**
     * 雙向連動（信用卡 → 發卡銀行與帳單週期）：
     * 當使用者在審核頁點選某張既有信用卡時：
     * 1. 若該卡已綁定所屬銀行（或非預設卡名稱可識別銀行），自動比對並連動該銀行設定與結帳／繳款日；
     * 2. 若該卡屬於與目前相同的銀行，則保持既有銀行與帳單日不變，僅切換預設入帳卡片（支援同銀行多卡）；
     * 3. 若該卡尚未設定所屬銀行，則保留目前發卡銀行，待確認匯入時自動回寫其 `linkedBankName`。
     */
    fun applyCreditCardSelection(
        resolution: StatementBankResolution,
        selectedCard: BookkeepingAccount,
        existingBanks: List<BankSetting>,
        isEnglish: Boolean = false
    ): StatementBankResolution {
        val isGenericDefault = selectedCard.id == AccountBalanceEngine.DEFAULT_CREDIT_ID &&
            selectedCard.linkedBankName.isBlank()
        val cardBankHint = selectedCard.linkedBankName.trim().ifBlank {
            if (isGenericDefault) "" else matchExistingBank(selectedCard.name, existingBanks)?.bankName.orEmpty()
        }
        val baseSelected = resolution.copy(
            accountBindingMode = StatementAccountBindingMode.USE_EXISTING,
            selectedAccountId = selectedCard.id,
            matchedAccountId = selectedCard.id
        )
        if (cardBankHint.isEmpty()) {
            return baseSelected
        }
        if (resolution.effectiveBankName.isNotBlank() && isSameBank(cardBankHint, resolution.effectiveBankName)) {
            return baseSelected
        }
        val matchedBank = matchExistingBank(cardBankHint, existingBanks)
        return if (matchedBank != null) {
            baseSelected.copy(
                matchedExistingBank = matchedBank,
                mode = StatementBankMode.USE_EXISTING,
                selectedExistingBankName = matchedBank.bankName,
                statementClosingDay = matchedBank.statementClosingDay.coerceIn(1, 31),
                paymentDueDay = matchedBank.paymentDueDay.coerceIn(1, 31),
                newCardAccountName = suggestCardAccountName(matchedBank.bankName, isEnglish)
            )
        } else {
            baseSelected.copy(
                matchedExistingBank = null,
                mode = StatementBankMode.CREATE_NEW,
                newBankName = cardBankHint.take(60),
                newCardAccountName = suggestCardAccountName(cardBankHint, isEnglish)
            )
        }
    }

    /**
     * 正規化商戶／品項名稱：先以 NFKC 轉半形（相容全形 `ＴＳ＊`），再去除期數標記、空白與標點。
     */
    fun normalizeMerchantKey(raw: String): String {
        val nfkc = Normalizer.normalize(raw.trim(), Normalizer.Form.NFKC)
        val stripped = INSTALLMENT_NOISE_REGEX.replace(nfkc.lowercase(Locale.ROOT), "")
        return NON_ALNUM_CJK_REGEX.replace(stripped, "")
    }

    /**
     * 計算兩組正規化名稱的字元雙元組（Dice coefficient）相似度（0.0..1.0）。
     * 對中英混排商店名（如 `PCHOME網路家庭` vs `PChome 購物`）特別穩定。
     */
    fun merchantSimilarity(nameA: String, nameB: String): Double {
        val a = normalizeMerchantKey(nameA)
        val b = normalizeMerchantKey(nameB)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        if (a.length >= 2 && b.length >= 2 && (a.contains(b) || b.contains(a))) {
            val shorter = minOf(a.length, b.length).toDouble()
            val longer = maxOf(a.length, b.length).toDouble()
            return (0.72 + 0.28 * (shorter / longer)).coerceAtMost(1.0)
        }
        if (a.length < 2 || b.length < 2) return 0.0
        val bigramsA = a.windowed(2).groupingBy { it }.eachCount()
        val bigramsB = b.windowed(2).groupingBy { it }.eachCount()
        var overlap = 0
        for ((gram, countA) in bigramsA) {
            val countB = bigramsB[gram] ?: 0
            overlap += minOf(countA, countB)
        }
        val totalBigrams = (a.length - 1) + (b.length - 1)
        return if (totalBigrams <= 0) 0.0 else (2.0 * overlap) / totalBigrams.toDouble()
    }

    /**
     * 容錯解析帳單年月字串為 [YearMonth]（支援 `YYYY-MM`、`YYYY/MM`、`YYYY年MM月`、民國年 `115/11` 或緊湊格式 `202612` / `11511`）。
     */
    fun parseStatementYearMonth(raw: String?): YearMonth? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null

        val matched = YEAR_MONTH_SEP_REGEX.matchEntire(text)
            ?: YEAR_MONTH_COMPACT_REGEX.matchEntire(text)
            ?: return null
        val rawYear = matched.groupValues[1].toIntOrNull() ?: return null
        val month = matched.groupValues[2].toIntOrNull() ?: return null
        val year = if (rawYear in 100..250) rawYear + 1911 else rawYear
        if (year !in 1900..2200 || month !in 1..12) return null
        return runCatching { YearMonth.of(year, month) }.getOrNull()
    }

    /**
     * 推算整份信用卡帳單所有明細應統一寫入的「歸屬帳單結帳年月（`yyyy-MM`）」。
     *
     * 為什麼這樣設計（Why）：
     * 同一期信用卡帳單常同時包含「前一期店家晚請款（早於上期結帳日）」與「本期結帳日當天／假日順延」
     * 等跨結帳日明細；若各自依交易日或誤用分期自動結算基準（`alignedCycle`）分期，同一期消費會被拆散到前後期。
     * 本函式統一收斂為單一 `closingYearMonth`，並針對跨月扣款銀行（`paymentDueDay < closingDay`）
     * 若 AI 將表頭印的「繳款月」誤填為 `statementMonth`，於多數明細明顯落在前一期時自動校正回真實結帳月。
     */
    fun resolveStatementBillingCycle(
        statementMonth: String?,
        closingDay: Int,
        paymentDueDay: Int,
        transactionDates: List<String> = emptyList(),
        today: LocalDate = LocalDate.now()
    ): String {
        val safeClosing = closingDay.coerceIn(1, 31)
        val safeDue = paymentDueDay.coerceIn(1, 31)
        val validDates = transactionDates.mapNotNull { DailyExpenseEngine.parseLocalDate(it) }
        val counts = LinkedHashMap<YearMonth, Int>()
        validDates.forEach { date ->
            val ym = FinancialSummaryCalculator
                .resolveBillingCycleForExpenseDate(safeClosing, safeDue, date)
                .closingYearMonth
            counts[ym] = (counts[ym] ?: 0) + 1
        }
        // 多數決（同票時取較晚的 YearMonth，貼近最新結帳週期）
        val majorityYm = counts.entries
            .maxWithOrNull(compareBy<Map.Entry<YearMonth, Int>> { it.value }.thenBy { it.key })
            ?.key

        val parsedYm = parseStatementYearMonth(statementMonth)
        if (parsedYm != null) {
            // 跨月扣款表頭校正：防止將繳款月（如 2027-01）誤認作結帳月（實際為 2026-12）
            if (safeDue < safeClosing && validDates.isNotEmpty() && counts[parsedYm] == null) {
                val prevYm = parsedYm.minusMonths(1)
                val prevCount = counts[prevYm] ?: 0
                if (prevCount * 2 > validDates.size) {
                    val prevClose = prevYm.atDay(safeClosing.coerceIn(1, prevYm.lengthOfMonth()))
                    val hasClearEarlierTx = validDates.any { !it.isAfter(prevClose.minusDays(5)) }
                    // 僅有 1 筆接近結帳日前 5 天內的晚請款時不降期，避免單筆延遲請款誤改整份帳單期別
                    if (prevCount >= 2 || hasClearEarlierTx) {
                        return prevYm.format(CYCLE_FMT)
                    }
                }
            }
            return parsedYm.format(CYCLE_FMT)
        }
        if (majorityYm != null) {
            return majorityYm.format(CYCLE_FMT)
        }
        return FinancialSummaryCalculator
            .resolveActiveBillingCycle(safeClosing, safeDue, today)
            .closingYearMonth
            .format(CYCLE_FMT)
    }

    /**
     * 依帳單年月與銀行結帳／繳款日推算該期帳單的實際銀行繳款日（與 [AutoSettlementEngine.firstDueYearMonth] 同源）：
     * - 若 `paymentDueDay < closingDay` 代表跨月繳款（例如 20 日結帳、次月 5 日繳款），繳款月份為帳單月 + 1；
     * - 否則為同月繳款，並自動收斂月底日期（如 2 月 28 日、4 月 30 日）。
     */
    fun resolveStatementDueDate(
        statementMonth: String?,
        closingDay: Int,
        paymentDueDay: Int
    ): LocalDate? {
        val closingYm = parseStatementYearMonth(statementMonth) ?: return null
        val safeClosing = closingDay.coerceIn(1, 31)
        val safeDue = paymentDueDay.coerceIn(1, 31)
        val dueYm = if (safeDue < safeClosing) closingYm.plusMonths(1) else closingYm
        return AutoSettlementEngine.dueDateInMonth(dueYm, safeDue)
    }

    /**
     * 依推算出的帳單繳款日與 [today] 自動判定本期扣款狀態：
     * - 若無帳單年月（保守貼近剛出帳匯入情境）或今天早於繳款日 → [StatementSettlementStatus.PENDING_PAYMENT]；
     * - 若今天已達或超過繳款日 → [StatementSettlementStatus.PAID]。
     */
    fun inferSettlementStatus(
        dueDate: LocalDate?,
        today: LocalDate = LocalDate.now()
    ): StatementSettlementStatus {
        return if (dueDate == null || today.isBefore(dueDate)) {
            StatementSettlementStatus.PENDING_PAYMENT
        } else {
            StatementSettlementStatus.PAID
        }
    }

    /**
     * 依「帳單顯示的第 [currentPeriod] / [totalPeriods] 期」與扣款狀態計算剩餘期數：
     * - [StatementSettlementStatus.PENDING_PAYMENT]（本期尚未扣款）：剩餘期數含本期，例如 `12/12 -> 1`、`5/12 -> 8`。
     * - [StatementSettlementStatus.PAID]（本期已扣款）：扣除本期，例如 `12/12 -> 0`、`5/12 -> 7`。
     */
    fun calculateRemainingPeriods(
        currentPeriod: Int,
        totalPeriods: Int,
        settlementStatus: StatementSettlementStatus
    ): Int {
        val safeTotal = totalPeriods.coerceIn(1, 360)
        val safeCurrent = currentPeriod.coerceIn(1, safeTotal)
        return when (settlementStatus) {
            StatementSettlementStatus.PENDING_PAYMENT ->
                (safeTotal - safeCurrent + 1).coerceIn(1, safeTotal)
            StatementSettlementStatus.PAID ->
                (safeTotal - safeCurrent).coerceIn(0, safeTotal)
        }
    }

    /**
     * 當使用者在核對頁切換「本期未扣／本期已扣」或更改銀行繳款日觸發重算時，
     * 一鍵更新所有分期草稿的 `remainingPeriods` 與既有分期比對建議期數。
     */
    fun recalculateForSettlementStatus(
        currentItems: List<ReviewableStatementItem>,
        settlementStatus: StatementSettlementStatus
    ): List<ReviewableStatementItem> {
        return currentItems.map { item ->
            val isInstallmentLike = item.originalKind == StatementLineKind.INSTALLMENT ||
                item.targetDestination == StatementTargetDestination.INSTALLMENT
            if (!isInstallmentLike) {
                item
            } else {
                val recalculated = calculateRemainingPeriods(
                    currentPeriod = item.currentPeriod,
                    totalPeriods = item.totalPeriods,
                    settlementStatus = settlementStatus
                )
                val updatedMatch = when (val match = item.matchInfo) {
                    is StatementMatchInfo.ExistingInstallment -> match.copy(
                        suggestedRemainingPeriods = recalculated.coerceIn(
                            0,
                            match.existing.totalPeriods.coerceAtLeast(item.totalPeriods)
                        )
                    )
                    else -> match
                }
                item.copy(
                    remainingPeriods = recalculated,
                    matchInfo = updatedMatch
                )
            }
        }
    }

    /**
     * 計算寫入分期時的 `lastAutoSettledCycle (yyyy-MM)` 基準週期，確保與 [AutoSettlementEngine.evaluate] 零誤差銜接：
     * - [StatementSettlementStatus.PENDING_PAYMENT]：對齊 `max(本期繳款月 - 1, 今日最近已過繳款月)`，
     *   讓當期匯入當天不會被提早扣期，待銀行繳款日一到準時自動扣減這 1 期。
     * - [StatementSettlementStatus.PAID]：對齊 `max(本期繳款月, 今日最近已過繳款月)`，
     *   確保提前繳款在繳款日當天不重複扣第 2 次，且補匯舊帳單時不會瞬間誤扣多期。
     */
    fun resolveAutoSettledCycle(
        statementMonth: String?,
        bankSetting: BankSetting?,
        fallbackClosingDay: Int,
        effectiveDueDay: Int,
        settlementStatus: StatementSettlementStatus,
        today: LocalDate = LocalDate.now()
    ): String {
        val safeClosingDay = (bankSetting?.statementClosingDay ?: fallbackClosingDay).coerceIn(1, 31)
        val safeDueDay = effectiveDueDay.coerceIn(1, 31)
        val dueDate = resolveStatementDueDate(
            statementMonth = statementMonth,
            closingDay = safeClosingDay,
            paymentDueDay = safeDueDay
        )
        val latestElapsedYm = AutoSettlementEngine.latestElapsedDueYearMonth(today, safeDueDay)
        val dueYm = dueDate?.let { YearMonth.from(it) } ?: when (settlementStatus) {
            StatementSettlementStatus.PENDING_PAYMENT -> latestElapsedYm.plusMonths(1)
            StatementSettlementStatus.PAID -> latestElapsedYm
        }
        val baselineYm = when (settlementStatus) {
            StatementSettlementStatus.PENDING_PAYMENT -> maxOf(dueYm.minusMonths(1), latestElapsedYm)
            StatementSettlementStatus.PAID -> maxOf(dueYm, latestElapsedYm)
        }
        return baselineYm.format(CYCLE_FMT)
    }

    /**
     * 將 AI 解析結果與現有帳本（銀行設定、圓夢分期、日常小帳、愛心公益、築巢房貸）完整比對，
     * 產出審核頁所需的銀行、四合一明細草稿與自動判定扣款狀態。
     */
    fun reconcileWithDetails(
        parsed: ParsedStatementDocument,
        existingBanks: List<BankSetting>,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        today: LocalDate = LocalDate.now(),
        settlementStatusOverride: StatementSettlementStatus? = null,
        existingAccounts: List<BookkeepingAccount> = emptyList(),
        isEnglish: Boolean = false,
        existingCharities: List<CharityDonation> = emptyList(),
        existingMortgages: List<MortgageLoan> = emptyList(),
        existingRules: List<StatementImportRule> = emptyList()
    ): StatementReconciliationResult {
        val detectedBank = parsed.bankName?.trim().orEmpty()
        val matchedBank = matchExistingBank(detectedBank, existingBanks)

        val baseBankResolution = if (matchedBank != null) {
            StatementBankResolution(
                detectedBankName = detectedBank.ifEmpty { matchedBank.bankName },
                matchedExistingBank = matchedBank,
                mode = StatementBankMode.USE_EXISTING,
                selectedExistingBankName = matchedBank.bankName,
                newBankName = detectedBank.ifEmpty { matchedBank.bankName },
                statementClosingDay = parsed.statementClosingDay ?: matchedBank.statementClosingDay,
                paymentDueDay = parsed.paymentDueDay ?: matchedBank.paymentDueDay
            )
        } else {
            val hasDetectedNewBank = detectedBank.isNotEmpty()
            val fallbackExisting = existingBanks.firstOrNull()
            StatementBankResolution(
                detectedBankName = detectedBank,
                matchedExistingBank = null,
                mode = if (hasDetectedNewBank || fallbackExisting == null) {
                    StatementBankMode.CREATE_NEW
                } else {
                    StatementBankMode.USE_EXISTING
                },
                selectedExistingBankName = fallbackExisting?.bankName.orEmpty(),
                newBankName = detectedBank,
                statementClosingDay = parsed.statementClosingDay ?: DEFAULT_CLOSING_DAY,
                paymentDueDay = parsed.paymentDueDay ?: DEFAULT_DUE_DAY
            )
        }
        val bankResolution = applyAccountBindingForBank(
            resolution = baseBankResolution,
            existingAccounts = existingAccounts,
            isEnglish = isEnglish
        )
        val todayIso = today.toString()

        // 1. 排除上期帳單自動扣繳／繳款與彙總列（如台新帳戶自動轉帳扣繳 -545）
        val filteredAiLines = parsed.items.filterNot { isPreviousStatementPaymentLine(it) }
        // 2. 雙層防禦：若雲端舊版模板未擷取負數折抵／回饋列，自原生 PDF 文字補撈並去重
        val supplementedLines = supplementMissingNegativeCredits(
            lines = filteredAiLines,
            rawTextHint = parsed.rawExtractedTextHint,
            statementMonth = parsed.statementMonth,
            fallbackIso = todayIso
        )
        // 3. 自動將同日「正數消費＋對應折抵」合併為淨額（備註保留原額與折抵），獨立現金回饋保留負數
        val effectiveLines = mergePairedStatementRebates(
            lines = supplementedLines,
            statementMonth = parsed.statementMonth,
            fallbackIso = todayIso,
            isEnglish = isEnglish
        )

        val normalizedCardDatesForCycle = effectiveLines
            .filter { it.kind != StatementLineKind.MORTGAGE && !looksLikeMortgageLine(it) }
            .map { normalizeTransactionDate(it.transactionDate, parsed.statementMonth, todayIso) }
        val resolvedBillingCycle = resolveStatementBillingCycle(
            statementMonth = parsed.statementMonth,
            closingDay = bankResolution.statementClosingDay,
            paymentDueDay = bankResolution.paymentDueDay,
            transactionDates = normalizedCardDatesForCycle,
            today = today
        )
        // 若原始帳單表頭未附年月，維持既有「inferredDueDate = null -> 預設 PENDING_PAYMENT」語意
        val inferredDueDate = if (parsed.statementMonth.isNullOrBlank()) {
            null
        } else {
            resolveStatementDueDate(
                statementMonth = resolvedBillingCycle,
                closingDay = bankResolution.statementClosingDay,
                paymentDueDay = bankResolution.paymentDueDay
            )
        }
        val settlementStatus = settlementStatusOverride ?: inferSettlementStatus(inferredDueDate, today)

        val targetBankName = bankResolution.effectiveBankName
        // 避免同一張帳單兩筆相同小額消費重複配對到同一筆既有日常紀錄
        val consumedExistingDailyIds = mutableSetOf<String>()
        val mortgageCandidateCount = effectiveLines.count { looksLikeMortgageLine(it) }

        val reviewItems = effectiveLines.mapIndexed { index, line ->
            val safeDate = normalizeTransactionDate(line.transactionDate, parsed.statementMonth, todayIso)
            val txDay = DailyExpenseEngine.parseLocalDate(safeDate)?.dayOfMonth
                ?: bankResolution.effectivePaymentDueDay

            // 混合 AI 結構化分類與本機確定性關鍵字＋既有帳本比對，支援四種帳本歸屬
            val effectiveKind = resolveEffectiveLineKind(
                line = line,
                normalizedDate = safeDate,
                targetBankName = targetBankName,
                existingCharities = existingCharities
            )
            val normalizedLine = if (effectiveKind == line.kind) line else line.copy(kind = effectiveKind)
            val isInstallment = effectiveKind == StatementLineKind.INSTALLMENT
            val totalPeriods = if (isInstallment) {
                (line.totalPeriods ?: 3).coerceIn(2, 360)
            } else {
                1
            }
            val currentPeriod = if (isInstallment) {
                (line.currentPeriod ?: 1).coerceIn(1, totalPeriods)
            } else {
                1
            }
            // 依本期繳款日與今天自動判定（或手動覆寫）計算剩餘期數：未到扣款日時含本期（12/12 -> 1），已過則扣本期（12/12 -> 0）
            val remainingPeriods = if (isInstallment) {
                calculateRemainingPeriods(
                    currentPeriod = currentPeriod,
                    totalPeriods = totalPeriods,
                    settlementStatus = settlementStatus
                )
            } else {
                1
            }
            val estimatedTotalAmount = if (isInstallment) {
                line.totalInstallmentAmount?.takeIf { it >= line.amount }
                    ?: (line.amount * totalPeriods.toLong())
            } else {
                line.amount
            }

            val matchInfo = findExistingMatch(
                line = normalizedLine,
                normalizedDate = safeDate,
                targetBankName = targetBankName,
                totalPeriods = totalPeriods,
                remainingPeriods = remainingPeriods,
                settlementStatus = settlementStatus,
                existingInstallments = existingInstallments,
                existingDailyExpenses = existingDailyExpenses,
                consumedExistingDailyIds = consumedExistingDailyIds,
                existingCharities = existingCharities,
                existingMortgages = existingMortgages,
                today = today
            )
            if (matchInfo is StatementMatchInfo.ExistingDailyExpense) {
                consumedExistingDailyIds.add(matchInfo.existing.id)
            }

            val destination = when (matchInfo) {
                is StatementMatchInfo.ExistingInstallment -> StatementTargetDestination.INSTALLMENT
                is StatementMatchInfo.ExistingDailyExpense -> StatementTargetDestination.DAILY_EXPENSE
                is StatementMatchInfo.ExistingCharity -> StatementTargetDestination.CHARITY
                is StatementMatchInfo.ExistingMortgage -> StatementTargetDestination.MORTGAGE
                StatementMatchInfo.NewItem -> when (effectiveKind) {
                    StatementLineKind.INSTALLMENT -> StatementTargetDestination.INSTALLMENT
                    StatementLineKind.CHARITY -> StatementTargetDestination.CHARITY
                    StatementLineKind.MORTGAGE -> StatementTargetDestination.MORTGAGE
                    StatementLineKind.SINGLE -> StatementTargetDestination.DAILY_EXPENSE
                }
            }

            // 預設處置決策：
            // - 新項目 → 新增；
            // - 既有分期／日常小帳 → 略過；
            // - 既有愛心：同金額略過避免重複，常態金額異動預設更新（自動保留調額歷程）；
            // - 既有房貸：尚未寫入本期實繳預設更新核對，已寫入相同實繳則略過。
            val defaultDecision = when (matchInfo) {
                StatementMatchInfo.NewItem -> StatementItemDecision.ADD_NEW
                is StatementMatchInfo.ExistingCharity -> if (matchInfo.amountChanged) {
                    StatementItemDecision.UPDATE_EXISTING
                } else {
                    StatementItemDecision.SKIP
                }
                is StatementMatchInfo.ExistingMortgage -> if (matchInfo.alreadyRecordedSamePayment) {
                    StatementItemDecision.SKIP
                } else {
                    StatementItemDecision.UPDATE_EXISTING
                }
                is StatementMatchInfo.ExistingInstallment,
                is StatementMatchInfo.ExistingDailyExpense -> StatementItemDecision.SKIP
            }

            // 預填愛心公益欄位
            val matchedCharity = (matchInfo as? StatementMatchInfo.ExistingCharity)?.existing
            val charityKind = matchedCharity?.kind
                ?: line.suggestedCharityKind
                ?: CharityDonationKind.RECURRING
            val charityFrequency = matchedCharity?.frequency ?: if (charityKind == CharityDonationKind.ONE_TIME) {
                CharityDonationFrequency.ONE_TIME
            } else {
                CharityDonationFrequency.MONTHLY
            }
            val charityPaymentMethod = matchedCharity?.paymentMethod ?: CharityPaymentMethod.CREDIT_CARD
            val charityDeductionDay = (matchedCharity?.deductionDay ?: bankResolution.effectivePaymentDueDay)
                .coerceIn(1, 31)

            // 預填築巢房貸欄位（結合 AI 拆解結果與本機 PDF 原生文字備援）
            val matchedMortgage = matchInfo as? StatementMatchInfo.ExistingMortgage
            val mortgageFallback = if (effectiveKind == StatementLineKind.MORTGAGE) {
                extractMortgageBreakdownFallback(
                    line = normalizedLine,
                    rawDocumentTextHint = parsed.rawExtractedTextHint,
                    allowDocumentWideScan = mortgageCandidateCount <= 1
                )
            } else {
                MortgageBreakdownFallback()
            }
            val mortgagePeriod = matchedMortgage?.matchedPeriod
                ?: (line.currentPeriod ?: 1).coerceIn(1, MortgageAmortizationEngine.MAX_MONTHS)
            val mortgageActualPrincipal = line.mortgagePrincipal ?: mortgageFallback.principal
            val mortgageActualInterest = line.mortgageInterest ?: mortgageFallback.interest
            val mortgageEndingPrincipal = line.mortgageEndingPrincipal ?: mortgageFallback.endingPrincipal
            val mortgageNewAnnualRate = line.mortgageAnnualRate ?: mortgageFallback.annualRate ?: 2.185
            val mortgageNewPaymentDay = (matchedMortgage?.existing?.paymentDay ?: txDay).coerceIn(1, 31)

            val rawMerchant = line.merchantName.trim().take(120)
            val sanitizedDraftAmount = if (destination == StatementTargetDestination.DAILY_EXPENSE) {
                line.amount.coerceIn(-DailyExpenseEngine.MAX_AMOUNT, DailyExpenseEngine.MAX_AMOUNT)
            } else {
                line.amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT)
            }
            val baseItem = ReviewableStatementItem(
                id = "stmt_${index}_${UUID.randomUUID().toString().replace("-", "").take(6)}",
                title = rawMerchant,
                amount = sanitizedDraftAmount,
                transactionDate = safeDate,
                originalKind = effectiveKind,
                targetDestination = destination,
                currentPeriod = currentPeriod,
                totalPeriods = totalPeriods,
                remainingPeriods = remainingPeriods,
                totalInstallmentAmount = estimatedTotalAmount,
                dailyCategory = DailyExpenseCategory.normalizeForStorage(line.suggestedDailyCategory),
                installmentCategory = InstallmentCategory.normalizeForStorage(line.suggestedInstallmentCategory),
                notes = line.rawLineNote.trim().take(240),
                matchInfo = matchInfo,
                decision = defaultDecision,
                charityKind = charityKind,
                charityFrequency = charityFrequency,
                charityPaymentMethod = charityPaymentMethod,
                charityDeductionDay = charityDeductionDay,
                mortgageTargetLoanId = matchedMortgage?.existing?.id,
                mortgagePeriod = mortgagePeriod,
                mortgageActualPrincipal = mortgageActualPrincipal,
                mortgageActualInterest = mortgageActualInterest,
                mortgageEndingPrincipal = mortgageEndingPrincipal,
                mortgageNewLoanPrincipal = line.mortgageLoanPrincipal ?: 0L,
                mortgageNewTotalMonths = (line.mortgageTotalMonths ?: 360).coerceIn(
                    MortgageAmortizationEngine.MIN_MONTHS,
                    MortgageAmortizationEngine.MAX_MONTHS
                ),
                mortgageNewAnnualRate = mortgageNewAnnualRate,
                mortgageNewPaymentDay = mortgageNewPaymentDay,
                rawMerchantName = rawMerchant
            )

            // 疊加過往學習記憶規則（自動對位不同期同筆分期、愛心／房貸關聯、改名、分類標籤與略過偏好）
            val ruleMatch = if (existingRules.isNotEmpty()) {
                StatementLearningEngine.findBestRule(
                    rawMerchantName = rawMerchant,
                    bankName = targetBankName,
                    sourceLineKind = effectiveKind,
                    totalPeriods = if (isInstallment) totalPeriods else null,
                    amount = baseItem.amount,
                    existingRules = existingRules
                )
            } else {
                null
            }
            if (ruleMatch != null) {
                StatementLearningEngine.applyRuleToItem(
                    item = baseItem,
                    match = ruleMatch,
                    existingInstallments = existingInstallments,
                    existingCharities = existingCharities,
                    existingMortgages = existingMortgages,
                    existingAccounts = existingAccounts,
                    settlementStatus = settlementStatus,
                    today = today
                )
            } else {
                baseItem
            }
        }

        return StatementReconciliationResult(
            bankResolution = bankResolution,
            items = reviewItems,
            settlementStatus = settlementStatus,
            inferredDueDate = inferredDueDate,
            billingCycle = resolvedBillingCycle
        )
    }

    /**
     * 將 AI 解析結果與現有帳本（銀行設定、圓夢分期、日常小帳、愛心公益、築巢房貸）完整比對，產出審核頁所需的銀行與明細草稿。
     */
    fun reconcile(
        parsed: ParsedStatementDocument,
        existingBanks: List<BankSetting>,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        today: LocalDate = LocalDate.now(),
        settlementStatusOverride: StatementSettlementStatus? = null,
        existingAccounts: List<BookkeepingAccount> = emptyList(),
        isEnglish: Boolean = false,
        existingCharities: List<CharityDonation> = emptyList(),
        existingMortgages: List<MortgageLoan> = emptyList(),
        existingRules: List<StatementImportRule> = emptyList()
    ): Pair<StatementBankResolution, List<ReviewableStatementItem>> {
        val result = reconcileWithDetails(
            parsed = parsed,
            existingBanks = existingBanks,
            existingInstallments = existingInstallments,
            existingDailyExpenses = existingDailyExpenses,
            today = today,
            settlementStatusOverride = settlementStatusOverride,
            existingAccounts = existingAccounts,
            isEnglish = isEnglish,
            existingCharities = existingCharities,
            existingMortgages = existingMortgages,
            existingRules = existingRules
        )
        return result.bankResolution to result.items
    }

    /**
     * 當使用者於單筆審核卡按下「忘記此記憶」時，立即將該筆草稿還原成未套用記憶規則前的 AI 原始比對結果，
     * 並標記 `suppressLearning = true`，避免尚未再次手動編輯前提交又立刻重建同一條記憶。
     */
    fun reconcileSingleItemWithoutRules(
        item: ReviewableStatementItem,
        originalLine: ParsedStatementLine?,
        bankResolution: StatementBankResolution,
        statementMonth: String?,
        rawDocumentTextHint: String = "",
        existingBanks: List<BankSetting>,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        existingAccounts: List<BookkeepingAccount> = emptyList(),
        existingCharities: List<CharityDonation> = emptyList(),
        existingMortgages: List<MortgageLoan> = emptyList(),
        settlementStatus: StatementSettlementStatus = StatementSettlementStatus.PENDING_PAYMENT,
        today: LocalDate = LocalDate.now()
    ): ReviewableStatementItem {
        val line = originalLine ?: ParsedStatementLine(
            merchantName = item.rawMerchantName.ifBlank { item.title },
            transactionDate = item.transactionDate,
            amount = item.amount,
            kind = item.originalKind,
            currentPeriod = item.currentPeriod.takeIf { item.originalKind == StatementLineKind.INSTALLMENT },
            totalPeriods = item.totalPeriods.takeIf { item.originalKind == StatementLineKind.INSTALLMENT },
            totalInstallmentAmount = item.totalInstallmentAmount.takeIf { item.originalKind == StatementLineKind.INSTALLMENT },
            suggestedDailyCategory = item.dailyCategory,
            suggestedInstallmentCategory = item.installmentCategory,
            rawLineNote = item.notes
        )
        val singleDoc = ParsedStatementDocument(
            bankName = bankResolution.effectiveBankName.ifBlank { bankResolution.detectedBankName },
            statementMonth = statementMonth,
            statementClosingDay = bankResolution.statementClosingDay,
            paymentDueDay = bankResolution.paymentDueDay,
            items = listOf(line),
            rawExtractedTextHint = rawDocumentTextHint
        )
        val restored = reconcileWithDetails(
            parsed = singleDoc,
            existingBanks = existingBanks,
            existingInstallments = existingInstallments,
            existingDailyExpenses = existingDailyExpenses,
            today = today,
            settlementStatusOverride = settlementStatus,
            existingAccounts = existingAccounts,
            existingCharities = existingCharities,
            existingMortgages = existingMortgages,
            existingRules = emptyList()
        ).items.firstOrNull()
        return (restored ?: item).copy(
            id = item.id,
            rawMerchantName = item.rawMerchantName.ifBlank { line.merchantName.trim().take(120) },
            appliedRuleId = null,
            appliedRuleReason = null,
            suppressLearning = true
        )
    }

    /**
     * 當使用者在審核頁變更發卡銀行時，依新選銀行重新執行一次帳本重複比對與記憶規則匹配，
     * 同時保留使用者先前手動調整過名稱／金額／分類的草稿內容。
     */
    fun reReconcileForBankChange(
        currentItems: List<ReviewableStatementItem>,
        newBankName: String,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        settlementStatus: StatementSettlementStatus = StatementSettlementStatus.PENDING_PAYMENT,
        existingCharities: List<CharityDonation> = emptyList(),
        existingMortgages: List<MortgageLoan> = emptyList(),
        today: LocalDate = LocalDate.now(),
        existingRules: List<StatementImportRule> = emptyList(),
        existingAccounts: List<BookkeepingAccount> = emptyList()
    ): List<ReviewableStatementItem> {
        val consumedDailyIds = mutableSetOf<String>()
        return currentItems.map { item ->
            val effectiveKind = when (item.targetDestination) {
                StatementTargetDestination.DAILY_EXPENSE -> StatementLineKind.SINGLE
                StatementTargetDestination.INSTALLMENT -> StatementLineKind.INSTALLMENT
                StatementTargetDestination.CHARITY -> StatementLineKind.CHARITY
                StatementTargetDestination.MORTGAGE -> StatementLineKind.MORTGAGE
            }
            val pseudoLine = ParsedStatementLine(
                merchantName = item.title,
                transactionDate = item.transactionDate,
                amount = item.amount,
                kind = effectiveKind,
                currentPeriod = when (effectiveKind) {
                    StatementLineKind.INSTALLMENT -> item.currentPeriod
                    StatementLineKind.MORTGAGE -> item.mortgagePeriod
                    else -> null
                },
                totalPeriods = item.totalPeriods.takeIf { effectiveKind == StatementLineKind.INSTALLMENT },
                totalInstallmentAmount = item.totalInstallmentAmount,
                rawLineNote = item.notes
            )
            val updatedMatch = findExistingMatch(
                line = pseudoLine,
                normalizedDate = item.transactionDate,
                targetBankName = newBankName,
                totalPeriods = item.totalPeriods,
                remainingPeriods = item.remainingPeriods,
                settlementStatus = settlementStatus,
                existingInstallments = existingInstallments,
                existingDailyExpenses = existingDailyExpenses,
                consumedExistingDailyIds = consumedDailyIds,
                existingCharities = existingCharities,
                existingMortgages = existingMortgages,
                today = today
            )
            if (updatedMatch is StatementMatchInfo.ExistingDailyExpense) {
                consumedDailyIds.add(updatedMatch.existing.id)
            }
            val updatedDecision = when {
                updatedMatch is StatementMatchInfo.NewItem && item.decision == StatementItemDecision.UPDATE_EXISTING ->
                    StatementItemDecision.ADD_NEW
                updatedMatch is StatementMatchInfo.ExistingCharity ->
                    if (updatedMatch.amountChanged) StatementItemDecision.UPDATE_EXISTING else StatementItemDecision.SKIP
                updatedMatch is StatementMatchInfo.ExistingMortgage ->
                    if (updatedMatch.alreadyRecordedSamePayment) StatementItemDecision.SKIP else StatementItemDecision.UPDATE_EXISTING
                updatedMatch !is StatementMatchInfo.NewItem && item.matchInfo is StatementMatchInfo.NewItem ->
                    StatementItemDecision.SKIP
                else -> item.decision
            }
            val matchedMortgage = updatedMatch as? StatementMatchInfo.ExistingMortgage
            val reMatchedItem = item.copy(
                matchInfo = updatedMatch,
                decision = updatedDecision,
                mortgageTargetLoanId = if (item.targetDestination == StatementTargetDestination.MORTGAGE) {
                    matchedMortgage?.existing?.id ?: item.mortgageTargetLoanId
                } else {
                    item.mortgageTargetLoanId
                },
                mortgagePeriod = matchedMortgage?.matchedPeriod ?: item.mortgagePeriod
            )
            if (existingRules.isNotEmpty() && !reMatchedItem.suppressLearning) {
                val ruleMatch = StatementLearningEngine.findBestRule(
                    rawMerchantName = reMatchedItem.rawMerchantName,
                    bankName = newBankName,
                    sourceLineKind = reMatchedItem.originalKind,
                    totalPeriods = reMatchedItem.totalPeriods.takeIf { reMatchedItem.originalKind == StatementLineKind.INSTALLMENT },
                    amount = reMatchedItem.amount,
                    existingRules = existingRules
                )
                if (ruleMatch != null) {
                    StatementLearningEngine.applyRuleToItem(
                        item = reMatchedItem,
                        match = ruleMatch,
                        existingInstallments = existingInstallments,
                        existingCharities = existingCharities,
                        existingMortgages = existingMortgages,
                        existingAccounts = existingAccounts,
                        settlementStatus = settlementStatus,
                        today = today
                    )
                } else {
                    reMatchedItem.copy(appliedRuleId = null, appliedRuleReason = null)
                }
            } else {
                reMatchedItem
            }
        }
    }

    /**
     * 綜合 AI 結構化分類、本機關鍵字規則與既有愛心捐款紀錄，決定每筆帳單明細最合理的原始類型。
     */
    private fun resolveEffectiveLineKind(
        line: ParsedStatementLine,
        normalizedDate: String,
        targetBankName: String,
        existingCharities: List<CharityDonation>
    ): StatementLineKind {
        if (line.amount < 0L) return StatementLineKind.SINGLE
        if (looksLikeMortgageLine(line)) return StatementLineKind.MORTGAGE
        if (looksLikeCharityLine(line)) return StatementLineKind.CHARITY
        if (line.kind == StatementLineKind.INSTALLMENT) return StatementLineKind.INSTALLMENT
        // 即使商戶名稱未含標準「基金會／捐款」關鍵字，若高相似度命中既有愛心公益常態受贈機構，也自動歸類為愛心公益
        val matchedCharity = matchExistingCharity(
            merchantName = line.merchantName,
            amount = line.amount,
            normalizedDate = normalizedDate,
            targetBankName = targetBankName,
            existingCharities = existingCharities,
            minNameSimilarity = 0.55
        )
        if (matchedCharity != null) return StatementLineKind.CHARITY
        return StatementLineKind.SINGLE
    }

    /**
     * 比對帳本中既有的愛心公益受贈機構，避免常態定期定額重複入帳，並偵測常態捐款金額是否異動。
     */
    fun matchExistingCharity(
        merchantName: String,
        amount: Long,
        normalizedDate: String,
        targetBankName: String,
        existingCharities: List<CharityDonation>,
        minNameSimilarity: Double = 0.45
    ): StatementMatchInfo.ExistingCharity? {
        if (existingCharities.isEmpty()) return null
        val parsedDate = DailyExpenseEngine.parseLocalDate(normalizedDate)
        val best = existingCharities
            .mapNotNull { existing ->
                val nameScore = merchantSimilarity(merchantName, existing.organizationName)
                if (nameScore < minNameSimilarity) return@mapNotNull null

                if (!existing.isRecurring) {
                    // 單筆捐款僅於 ±3 天內且同金額時視為同一筆，避免不同年度對同機構的單筆捐款誤判重複
                    if (existing.amount != amount) return@mapNotNull null
                    val existingDate = DailyExpenseEngine.parseLocalDate(existing.startDate)
                    val dayDiff = if (parsedDate != null && existingDate != null) {
                        abs(ChronoUnit.DAYS.between(parsedDate, existingDate))
                    } else {
                        if (existing.startDate == normalizedDate) 0L else 99L
                    }
                    if (dayDiff > 3L) return@mapNotNull null
                }

                val bankMatches = existing.bankName.isNotBlank() &&
                    targetBankName.isNotBlank() &&
                    isSameBank(existing.bankName, targetBankName)
                val score = nameScore +
                    (if (bankMatches) 0.30 else 0.0) +
                    (if (existing.isActiveRecurring) 0.15 else 0.0) +
                    (if (existing.amount == amount) 0.20 else 0.0)
                existing to score
            }
            .maxByOrNull { it.second }
            ?.first ?: return null

        val amountChanged = best.isRecurring && best.amount != amount
        return StatementMatchInfo.ExistingCharity(
            existing = best,
            amountChanged = amountChanged
        )
    }

    /**
     * 比對帳本中既有的築巢房貸，推算帳單扣款對應的攤還期數與公式月付金，並偵測該期是否已寫入相同實繳紀錄。
     */
    fun matchExistingMortgage(
        merchantName: String,
        amount: Long,
        normalizedDate: String,
        targetBankName: String,
        explicitPeriod: Int?,
        existingMortgages: List<MortgageLoan>,
        today: LocalDate = LocalDate.now()
    ): StatementMatchInfo.ExistingMortgage? {
        if (existingMortgages.isEmpty()) return null
        val parsedDate = DailyExpenseEngine.parseLocalDate(normalizedDate)
        val targetYm = parsedDate?.let { YearMonth.from(it).format(CYCLE_FMT) }

        val bestTriple = existingMortgages
            .mapNotNull { loan ->
                val bankMatches = targetBankName.isNotBlank() &&
                    loan.bankName.isNotBlank() &&
                    isSameBank(targetBankName, loan.bankName)
                val nameScore = merchantSimilarity(merchantName, loan.loanName)
                val summary = MortgageAmortizationEngine.calculateSchedule(loan, today)
                val matchedPeriod = resolveMortgagePeriod(
                    loan = loan,
                    summary = summary,
                    explicitPeriod = explicitPeriod,
                    targetYearMonth = targetYm
                )
                val formulaPayment = summary.schedule.firstOrNull { it.period == matchedPeriod }?.scheduledPayment
                    ?: summary.upcomingPeriodPayment
                val tolerance = maxOf(3_000L, (formulaPayment * 0.15).toLong())
                val amountClose = formulaPayment > 0L && abs(formulaPayment - amount) <= tolerance

                val matched = bankMatches ||
                    nameScore >= 0.35 ||
                    (existingMortgages.size == 1 && amountClose)
                if (!matched) return@mapNotNull null

                val score = (if (bankMatches) 1.0 else 0.0) +
                    nameScore +
                    (if (amountClose) 0.5 else 0.0)
                Triple(loan, matchedPeriod to formulaPayment, score)
            }
            .maxByOrNull { it.third } ?: return null

        val loan = bestTriple.first
        val (matchedPeriod, formulaPayment) = bestTriple.second
        val existingOverride = loan.paymentOverrides.firstOrNull { it.period == matchedPeriod }
        val alreadyRecordedSame = existingOverride != null && existingOverride.actualTotalPayment == amount
        return StatementMatchInfo.ExistingMortgage(
            existing = loan,
            matchedPeriod = matchedPeriod,
            formulaPayment = formulaPayment,
            alreadyRecordedSamePayment = alreadyRecordedSame
        )
    }

    /** 依交易日期年月或帳單明示期數推算對應的房貸攤還期數（1-based）。 */
    fun resolveMortgagePeriod(
        loan: MortgageLoan,
        summary: io.github.bojiunwang.dreambar.domain.model.MortgageScheduleSummary,
        explicitPeriod: Int?,
        targetYearMonth: String?
    ): Int {
        val maxPeriod = summary.schedule.size.coerceAtLeast(loan.totalMonths).coerceAtLeast(1)
        if (explicitPeriod != null && explicitPeriod in 1..maxPeriod) {
            return explicitPeriod
        }
        if (!targetYearMonth.isNullOrBlank()) {
            summary.schedule.firstOrNull { it.yearMonth == targetYearMonth }?.let { row ->
                return row.period
            }
        }
        return summary.currentPeriodIndex.coerceIn(1, maxPeriod)
    }

    private fun findExistingMatch(
        line: ParsedStatementLine,
        normalizedDate: String,
        targetBankName: String,
        totalPeriods: Int,
        remainingPeriods: Int,
        settlementStatus: StatementSettlementStatus,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        consumedExistingDailyIds: Set<String>,
        existingCharities: List<CharityDonation> = emptyList(),
        existingMortgages: List<MortgageLoan> = emptyList(),
        today: LocalDate = LocalDate.now()
    ): StatementMatchInfo {
        if (line.kind == StatementLineKind.MORTGAGE) {
            return matchExistingMortgage(
                merchantName = line.merchantName,
                amount = line.amount,
                normalizedDate = normalizedDate,
                targetBankName = targetBankName,
                explicitPeriod = line.currentPeriod,
                existingMortgages = existingMortgages,
                today = today
            ) ?: StatementMatchInfo.NewItem
        }

        if (line.kind == StatementLineKind.CHARITY) {
            return matchExistingCharity(
                merchantName = line.merchantName,
                amount = line.amount,
                normalizedDate = normalizedDate,
                targetBankName = targetBankName,
                existingCharities = existingCharities
            ) ?: StatementMatchInfo.NewItem
        }

        if (line.kind == StatementLineKind.INSTALLMENT) {
            val bestInstallment = existingInstallments
                .mapNotNull { existing ->
                    val bankMatches = targetBankName.isBlank() ||
                        existing.bankName.isBlank() ||
                        isSameBank(targetBankName, existing.bankName)
                    if (!bankMatches) return@mapNotNull null

                    val nameScore = merchantSimilarity(line.merchantName, existing.itemName)
                    val samePeriods = existing.totalPeriods == totalPeriods
                    val amountDiff = abs(existing.amountPerPeriod - line.amount)
                    val amountClose = amountDiff <= 5L ||
                        (existing.firstPeriodAmount > 0L && abs(existing.firstPeriodAmount - line.amount) <= 5L)

                    val matched = when {
                        nameScore >= 0.45 && (samePeriods || amountClose) -> true
                        samePeriods && amountDiff == 0L && nameScore >= 0.25 -> true
                        else -> false
                    }
                    if (!matched) return@mapNotNull null
                    val score = nameScore + (if (samePeriods) 0.5 else 0.0) + (if (amountClose) 0.4 else 0.0)
                    existing to score
                }
                .maxByOrNull { it.second }
                ?.first

            if (bestInstallment != null) {
                return StatementMatchInfo.ExistingInstallment(
                    existing = bestInstallment,
                    suggestedRemainingPeriods = remainingPeriods.coerceIn(0, bestInstallment.totalPeriods.coerceAtLeast(totalPeriods)),
                    suggestedAmountPerPeriod = line.amount
                )
            }
            return StatementMatchInfo.NewItem
        }

        // 單筆刷卡：優先比對現有日常小帳（±2 天內＋金額完全相同＋同銀行或名稱相似）
        val parsedDate = DailyExpenseEngine.parseLocalDate(normalizedDate)
        val bestDaily = existingDailyExpenses
            .asSequence()
            .filter { it.id !in consumedExistingDailyIds }
            .mapNotNull { existing ->
                if (existing.amount != line.amount) return@mapNotNull null
                val existingDate = DailyExpenseEngine.parseLocalDate(existing.expenseDate)
                val dayDiff = if (parsedDate != null && existingDate != null) {
                    abs(ChronoUnit.DAYS.between(parsedDate, existingDate))
                } else {
                    if (existing.expenseDate == normalizedDate) 0L else 99L
                }
                if (dayDiff > 2L) return@mapNotNull null

                val nameScore = merchantSimilarity(line.merchantName, existing.title)
                val bankMatches = existing.bankName.isNotBlank() &&
                    targetBankName.isNotBlank() &&
                    isSameBank(existing.bankName, targetBankName)

                val matched = nameScore >= 0.40 || (dayDiff == 0L && bankMatches && nameScore >= 0.15)
                if (!matched) return@mapNotNull null
                val score = nameScore + (if (bankMatches) 0.3 else 0.0) + (if (dayDiff == 0L) 0.2 else 0.0)
                existing to score
            }
            .maxByOrNull { it.second }
            ?.first

        if (bestDaily != null) {
            return StatementMatchInfo.ExistingDailyExpense(bestDaily)
        }

        // 若使用者先前是把單筆刷卡當作 1 期分期存入，也能偵測避免重複
        val bestSingleInstallment = existingInstallments
            .asSequence()
            .filter { it.totalPeriods == 1 && it.totalAmount == line.amount }
            .mapNotNull { existing ->
                val existingDate = DailyExpenseEngine.parseLocalDate(existing.purchaseDate)
                val dayDiff = if (parsedDate != null && existingDate != null) {
                    abs(ChronoUnit.DAYS.between(parsedDate, existingDate))
                } else {
                    99L
                }
                if (dayDiff > 2L) return@mapNotNull null
                val nameScore = merchantSimilarity(line.merchantName, existing.itemName)
                if (nameScore < 0.40) return@mapNotNull null
                existing to nameScore
            }
            .maxByOrNull { it.second }
            ?.first

        if (bestSingleInstallment != null) {
            return StatementMatchInfo.ExistingInstallment(
                existing = bestSingleInstallment,
                suggestedRemainingPeriods = calculateRemainingPeriods(
                    currentPeriod = 1,
                    totalPeriods = 1,
                    settlementStatus = settlementStatus
                ),
                suggestedAmountPerPeriod = line.amount
            )
        }

        return StatementMatchInfo.NewItem
    }

    /**
     * 將使用者審核完成的銀行與四合一明細清單轉為最終批次寫入請求，
     * 同時精準對齊分期自動結算週期、保留愛心調額歷程與合併房貸實繳覆寫。
     */
    fun buildCommitRequest(
        bankResolution: StatementBankResolution,
        items: List<ReviewableStatementItem>,
        existingBanks: List<BankSetting>,
        nowMillis: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now(),
        statementMonth: String? = null,
        settlementStatus: StatementSettlementStatus = StatementSettlementStatus.PENDING_PAYMENT,
        existingAccounts: List<BookkeepingAccount> = emptyList(),
        isEnglish: Boolean = false,
        existingCharities: List<CharityDonation> = emptyList(),
        existingMortgages: List<MortgageLoan> = emptyList(),
        existingRules: List<StatementImportRule> = emptyList(),
        billingCycleOverride: String? = null
    ): StatementImportCommitRequest {
        val effectiveBankName = bankResolution.effectiveBankName.trim()
        val matchedExisting = existingBanks.firstOrNull {
            it.bankName.trim().equals(effectiveBankName, ignoreCase = true)
        }
        val hasCreditCardLedgerItems = items.any {
            it.decision != StatementItemDecision.SKIP &&
                (it.targetDestination == StatementTargetDestination.DAILY_EXPENSE ||
                    it.targetDestination == StatementTargetDestination.INSTALLMENT ||
                    (it.targetDestination == StatementTargetDestination.CHARITY &&
                        it.charityPaymentMethod == CharityPaymentMethod.CREDIT_CARD)) &&
                it.title.trim().isNotEmpty() &&
                if (it.targetDestination == StatementTargetDestination.DAILY_EXPENSE) {
                    it.amount != 0L
                } else {
                    it.amount > 0L
                }
        }
        val newBankSetting = if (
            bankResolution.mode == StatementBankMode.CREATE_NEW &&
            effectiveBankName.isNotEmpty() &&
            matchedExisting == null &&
            (hasCreditCardLedgerItems || items.any { it.decision != StatementItemDecision.SKIP })
        ) {
            BankSetting(
                id = "bank_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                bankName = effectiveBankName.take(60),
                statementClosingDay = bankResolution.statementClosingDay.coerceIn(1, 31),
                paymentDueDay = bankResolution.paymentDueDay.coerceIn(1, 31),
                createdAt = nowMillis,
                updatedAt = nowMillis
            )
        } else {
            null
        }

        val hasDailyItemsToWrite = items.any {
            it.decision != StatementItemDecision.SKIP &&
                it.targetDestination == StatementTargetDestination.DAILY_EXPENSE &&
                it.title.trim().isNotEmpty() &&
                it.amount != 0L
        }
        val matchedCardAccount = AccountBalanceEngine.findMatchingCreditCardAccount(
            bankName = effectiveBankName,
            accounts = existingAccounts
        )
        val desiredCardName = bankResolution.effectiveNewCardAccountName(isEnglish)
        val duplicateNamedCardAccount = existingAccounts.firstOrNull {
            it.type == BookkeepingAccountType.CREDIT_CARD &&
                it.name.trim().equals(desiredCardName.trim(), ignoreCase = true)
        }
        // 純房貸通知單不自動建立「信用卡記帳帳戶」；只要含日常刷卡或信用卡分期，皆允許為同銀行建立專屬新卡
        val newBookkeepingAccount = if (
            bankResolution.accountBindingMode == StatementAccountBindingMode.CREATE_NEW_CARD &&
            effectiveBankName.isNotEmpty() &&
            duplicateNamedCardAccount == null &&
            (hasDailyItemsToWrite || hasCreditCardLedgerItems)
        ) {
            BookkeepingAccount(
                id = "acc_card_${UUID.randomUUID().toString().replace("-", "").take(10)}",
                name = desiredCardName,
                type = BookkeepingAccountType.CREDIT_CARD,
                initialBalance = 0L,
                linkedBankName = effectiveBankName.take(60),
                includeInNetWorth = true,
                active = true,
                sortOrder = existingAccounts.size,
                createdAt = nowMillis,
                updatedAt = nowMillis
            )
        } else {
            null
        }

        val selectedExistingAccount = existingAccounts.firstOrNull { it.id == bankResolution.selectedAccountId }
        // 若使用者將信用卡帳單綁定到既有但尚未設定所屬銀行的自訂信用卡（排除通用預設卡），自動補齊關聯銀行
        val accountToUpdateLink = if (
            newBookkeepingAccount == null &&
            bankResolution.accountBindingMode == StatementAccountBindingMode.USE_EXISTING &&
            effectiveBankName.isNotEmpty() &&
            selectedExistingAccount != null &&
            selectedExistingAccount.type == BookkeepingAccountType.CREDIT_CARD &&
            selectedExistingAccount.id != AccountBalanceEngine.DEFAULT_CREDIT_ID &&
            selectedExistingAccount.linkedBankName.isBlank()
        ) {
            selectedExistingAccount.copy(
                linkedBankName = effectiveBankName.take(60),
                updatedAt = nowMillis
            )
        } else {
            null
        }

        val allAccountsForResolution = existingAccounts.map { acc ->
            if (accountToUpdateLink != null && acc.id == accountToUpdateLink.id) accountToUpdateLink else acc
        } + listOfNotNull(newBookkeepingAccount)
        val selectedAcctForResolution = allAccountsForResolution.firstOrNull { it.id == bankResolution.selectedAccountId }
        val isSelectedAcctMismatched = AccountBalanceEngine.isBankMismatchedCreditCard(
            expenseBankName = effectiveBankName,
            account = selectedAcctForResolution
        )
        val defaultTargetAccountId = when {
            newBookkeepingAccount != null -> newBookkeepingAccount.id
            bankResolution.accountBindingMode == StatementAccountBindingMode.CREATE_NEW_CARD &&
                duplicateNamedCardAccount != null -> duplicateNamedCardAccount.id
            bankResolution.selectedAccountId.isNotBlank() &&
                selectedAcctForResolution != null &&
                !isSelectedAcctMismatched ->
                bankResolution.selectedAccountId
            matchedCardAccount != null -> matchedCardAccount.id
            else -> allAccountsForResolution.firstOrNull {
                it.type == BookkeepingAccountType.CREDIT_CARD && it.linkedBankName.isBlank()
            }?.id.orEmpty()
        }

        val effectiveBankSetting = matchedExisting ?: newBankSetting
        val effectiveClosingDay = effectiveBankSetting?.statementClosingDay
            ?: bankResolution.statementClosingDay
        val effectiveDueDay = effectiveBankSetting?.paymentDueDay
            ?: bankResolution.effectivePaymentDueDay
        val alignedCycle = resolveAutoSettledCycle(
            statementMonth = statementMonth,
            bankSetting = effectiveBankSetting,
            fallbackClosingDay = bankResolution.statementClosingDay,
            effectiveDueDay = effectiveDueDay,
            settlementStatus = settlementStatus,
            today = today
        )
        val nonSkippedCardDates = items
            .filter {
                it.decision != StatementItemDecision.SKIP &&
                    it.targetDestination != StatementTargetDestination.MORTGAGE &&
                    it.title.trim().isNotEmpty() &&
                    if (it.targetDestination == StatementTargetDestination.DAILY_EXPENSE) {
                        it.amount != 0L
                    } else {
                        it.amount > 0L
                    }
            }
            .map { it.transactionDate }
        // 日常刷卡歸屬期別一律統一為整份帳單的結帳年月，與分期自動結算基準 alignedCycle 徹底分離
        val statementBillingCycle = FinancialSummaryCalculator.normalizeBillingCycle(billingCycleOverride)
            ?: resolveStatementBillingCycle(
                statementMonth = statementMonth,
                closingDay = effectiveClosingDay,
                paymentDueDay = effectiveDueDay,
                transactionDates = nonSkippedCardDates,
                today = today
            )
        val todayIso = today.toString()

        val installmentUpserts = mutableListOf<StatementInstallmentUpsert>()
        val dailyUpserts = mutableListOf<StatementDailyExpenseUpsert>()
        val charityUpserts = mutableListOf<StatementCharityUpsert>()
        val newMortgageUpserts = mutableListOf<StatementMortgageUpsert>()
        // 若同一份 PDF 含多期同筆房貸扣款，先依 loan.id 累進合併 paymentOverrides 避免覆蓋前筆
        val updatedMortgagesById = linkedMapOf<String, MortgageLoan>()
        val existingCharityById = existingCharities.associateBy { it.id }
        val existingMortgageById = existingMortgages.associateBy { it.id }
        // 追蹤本次新建立的分期／愛心／房貸 ID，供記憶規則於第 1 期匯入後即自動綁定，讓第 2 期精準對位
        val createdInstallmentIdsByDraftId = mutableMapOf<String, String>()
        val createdCharityIdsByDraftId = mutableMapOf<String, String>()
        val createdMortgageIdsByDraftId = mutableMapOf<String, String>()

        items.forEach { draft ->
            if (draft.decision == StatementItemDecision.SKIP) return@forEach
            val safeTitle = draft.title.trim().take(120)
            val isAmountValid = if (draft.targetDestination == StatementTargetDestination.DAILY_EXPENSE) {
                draft.amount != 0L && abs(draft.amount) <= DailyExpenseEngine.MAX_AMOUNT
            } else {
                draft.amount > 0L
            }
            if (safeTitle.isEmpty() || !isAmountValid) return@forEach
            val safeDate = draft.transactionDate.takeIf { DailyExpenseEngine.parseLocalDate(it) != null }
                ?: todayIso

            val resolvedAccountId = draft.accountIdOverride
                ?.takeIf { id -> allAccountsForResolution.any { it.id == id } }
                ?: defaultTargetAccountId
            val resolvedAccount = allAccountsForResolution.firstOrNull { it.id == resolvedAccountId }
            val resolvedPaymentMethod = resolvedAccount?.type?.toDefaultPaymentMethod()
                ?: DailyPaymentMethod.CREDIT_CARD
            val resolvedBankName = if (resolvedPaymentMethod == DailyPaymentMethod.CREDIT_CARD) {
                (resolvedAccount?.linkedBankName?.ifBlank { effectiveBankName } ?: effectiveBankName).take(60)
            } else {
                ""
            }
            val resolvedCardBillSettled = resolvedPaymentMethod == DailyPaymentMethod.CREDIT_CARD &&
                settlementStatus == StatementSettlementStatus.PAID
            val resolvedSubcategory = DailySubcategoryPresets.normalizeSubcategory(draft.subcategory)
            val resolvedTags = DailyTagNormalizer.normalizeTags(draft.tags)

            // 築巢房貸優先依使用者選定的「核對既有房貸 vs 建立新房貸」模式寫入
            if (draft.targetDestination == StatementTargetDestination.MORTGAGE) {
                val targetLoan = if (!draft.isNewMortgageMode) {
                    val targetId = draft.mortgageTargetLoanId
                        ?: (draft.matchInfo as? StatementMatchInfo.ExistingMortgage)?.existing?.id
                    targetId?.let { id ->
                        updatedMortgagesById[id]
                            ?: existingMortgageById[id]
                            ?: (draft.matchInfo as? StatementMatchInfo.ExistingMortgage)
                                ?.existing?.takeIf { it.id == id }
                    }
                } else {
                    null
                }
                if (targetLoan != null) {
                    updatedMortgagesById[targetLoan.id] = applyMortgageOverrideToLoan(
                        loan = targetLoan,
                        draft = draft,
                        today = today,
                        nowMillis = nowMillis
                    )
                } else if (draft.isDraftValidForCommit) {
                    val newMortgage = buildNewMortgageUpsert(
                        draft = draft,
                        safeTitle = safeTitle,
                        safeDate = safeDate,
                        effectiveBankName = effectiveBankName,
                        nowMillis = nowMillis
                    )
                    newMortgageUpserts.add(newMortgage)
                    createdMortgageIdsByDraftId[draft.id] = newMortgage.loan.id
                }
                return@forEach
            }

            when (draft.decision) {
                StatementItemDecision.UPDATE_EXISTING -> {
                    when (val match = draft.matchInfo) {
                        is StatementMatchInfo.ExistingInstallment -> {
                            val totalP = draft.totalPeriods.coerceIn(1, 360)
                            val remP = draft.remainingPeriods.coerceIn(0, totalP)
                            val baseUpdated = match.existing.copy(
                                itemName = safeTitle,
                                bankName = effectiveBankName.ifEmpty { match.existing.bankName },
                                totalPeriods = totalP,
                                remainingPeriods = remP,
                                amountPerPeriod = draft.amount,
                                totalAmount = draft.totalInstallmentAmount.coerceAtLeast(draft.amount),
                                billingDay = effectiveDueDay,
                                category = InstallmentCategory.normalizeForStorage(draft.installmentCategory),
                                notes = draft.notes.ifBlank { match.existing.notes },
                                updatedAt = nowMillis
                            )
                            installmentUpserts.add(
                                StatementInstallmentUpsert(
                                    item = baseUpdated.copy(lastAutoSettledCycle = alignedCycle),
                                    isNew = false
                                )
                            )
                        }

                        is StatementMatchInfo.ExistingDailyExpense -> {
                            val updatedExpense = match.existing.copy(
                                title = safeTitle,
                                amount = draft.amount.coerceIn(-DailyExpenseEngine.MAX_AMOUNT, DailyExpenseEngine.MAX_AMOUNT),
                                category = DailyExpenseCategory.normalizeForStorage(draft.dailyCategory),
                                paymentMethod = resolvedPaymentMethod,
                                bankName = resolvedBankName,
                                accountId = resolvedAccountId.ifBlank { match.existing.accountId },
                                subcategory = resolvedSubcategory.ifBlank { match.existing.subcategory },
                                tags = if (resolvedTags.isNotEmpty()) resolvedTags else match.existing.tags,
                                cardBillSettled = if (resolvedPaymentMethod == DailyPaymentMethod.CREDIT_CARD) {
                                    resolvedCardBillSettled
                                } else {
                                    false
                                },
                                billingCycle = if (resolvedPaymentMethod == DailyPaymentMethod.CREDIT_CARD) {
                                    statementBillingCycle
                                } else {
                                    null
                                },
                                expenseDate = safeDate,
                                notes = draft.notes.ifBlank { match.existing.notes },
                                updatedAt = nowMillis
                            )
                            dailyUpserts.add(
                                StatementDailyExpenseUpsert(
                                    expense = updatedExpense,
                                    isNew = false
                                )
                            )
                        }

                        is StatementMatchInfo.ExistingCharity -> {
                            val latestBase = existingCharityById[match.existing.id] ?: match.existing
                            charityUpserts.add(
                                StatementCharityUpsert(
                                    donation = buildUpdatedCharityDonation(
                                        existing = latestBase,
                                        draft = draft,
                                        safeTitle = safeTitle,
                                        safeDate = safeDate,
                                        effectiveBankName = effectiveBankName,
                                        statementMonth = statementMonth,
                                        nowMillis = nowMillis
                                    ),
                                    isNew = false
                                )
                            )
                        }

                        is StatementMatchInfo.ExistingMortgage -> {
                            // 若使用者從房貸改切為其他目標又維持 UPDATE_EXISTING，退回新增該目標避免誤覆寫
                            appendNewDraft(
                                draft = draft,
                                safeTitle = safeTitle,
                                safeDate = safeDate,
                                effectiveBankName = effectiveBankName,
                                effectiveDueDay = effectiveDueDay,
                                alignedCycle = alignedCycle,
                                statementBillingCycle = statementBillingCycle,
                                resolvedAccountId = resolvedAccountId,
                                resolvedPaymentMethod = resolvedPaymentMethod,
                                resolvedBankName = resolvedBankName,
                                resolvedSubcategory = resolvedSubcategory,
                                resolvedTags = resolvedTags,
                                resolvedCardBillSettled = resolvedCardBillSettled,
                                nowMillis = nowMillis,
                                installmentUpserts = installmentUpserts,
                                dailyUpserts = dailyUpserts,
                                charityUpserts = charityUpserts,
                                createdInstallmentIdsByDraftId = createdInstallmentIdsByDraftId,
                                createdCharityIdsByDraftId = createdCharityIdsByDraftId
                            )
                        }

                        StatementMatchInfo.NewItem -> {
                            // 理論上不會進入此分支，安全退回新增
                            appendNewDraft(
                                draft = draft,
                                safeTitle = safeTitle,
                                safeDate = safeDate,
                                effectiveBankName = effectiveBankName,
                                effectiveDueDay = effectiveDueDay,
                                alignedCycle = alignedCycle,
                                statementBillingCycle = statementBillingCycle,
                                resolvedAccountId = resolvedAccountId,
                                resolvedPaymentMethod = resolvedPaymentMethod,
                                resolvedBankName = resolvedBankName,
                                resolvedSubcategory = resolvedSubcategory,
                                resolvedTags = resolvedTags,
                                resolvedCardBillSettled = resolvedCardBillSettled,
                                nowMillis = nowMillis,
                                installmentUpserts = installmentUpserts,
                                dailyUpserts = dailyUpserts,
                                charityUpserts = charityUpserts,
                                createdInstallmentIdsByDraftId = createdInstallmentIdsByDraftId,
                                createdCharityIdsByDraftId = createdCharityIdsByDraftId
                            )
                        }
                    }
                }

                StatementItemDecision.ADD_NEW -> {
                    appendNewDraft(
                        draft = draft,
                        safeTitle = safeTitle,
                        safeDate = safeDate,
                        effectiveBankName = effectiveBankName,
                        effectiveDueDay = effectiveDueDay,
                        alignedCycle = alignedCycle,
                        statementBillingCycle = statementBillingCycle,
                        resolvedAccountId = resolvedAccountId,
                        resolvedPaymentMethod = resolvedPaymentMethod,
                        resolvedBankName = resolvedBankName,
                        resolvedSubcategory = resolvedSubcategory,
                        resolvedTags = resolvedTags,
                        resolvedCardBillSettled = resolvedCardBillSettled,
                        nowMillis = nowMillis,
                        installmentUpserts = installmentUpserts,
                        dailyUpserts = dailyUpserts,
                        charityUpserts = charityUpserts,
                        createdInstallmentIdsByDraftId = createdInstallmentIdsByDraftId,
                        createdCharityIdsByDraftId = createdCharityIdsByDraftId
                    )
                }

                StatementItemDecision.SKIP -> Unit
            }
        }

        val allMortgageUpserts = buildList {
            updatedMortgagesById.values.forEach { loan ->
                add(StatementMortgageUpsert(loan = loan, isNew = false))
            }
            addAll(newMortgageUpserts)
        }

        val learnedRules = StatementLearningEngine.extractLearnedRules(
            items = items,
            effectiveBankName = effectiveBankName,
            existingRules = existingRules,
            createdInstallmentIdsByDraftId = createdInstallmentIdsByDraftId,
            createdCharityIdsByDraftId = createdCharityIdsByDraftId,
            createdMortgageIdsByDraftId = createdMortgageIdsByDraftId,
            nowMillis = nowMillis
        )

        return StatementImportCommitRequest(
            newBankSetting = newBankSetting,
            installmentUpserts = installmentUpserts,
            dailyExpenseUpserts = dailyUpserts,
            newBookkeepingAccount = newBookkeepingAccount,
            accountToUpdateLink = accountToUpdateLink,
            charityUpserts = charityUpserts,
            mortgageUpserts = allMortgageUpserts,
            learnedRulesToUpsert = learnedRules
        )
    }

    /**
     * 更新既有愛心公益捐款：若常態捐款金額異動，自動補齊起捐月基準並追加 [CharityAmountChange]，
     * 完整保留既有暫停區間與歷史可抵稅金額不回溯失真。
     */
    private fun buildUpdatedCharityDonation(
        existing: CharityDonation,
        draft: ReviewableStatementItem,
        safeTitle: String,
        safeDate: String,
        effectiveBankName: String,
        statementMonth: String?,
        nowMillis: Long
    ): CharityDonation {
        val nextAmount = draft.amount.coerceIn(1L, CharityDonationEngine.MAX_AMOUNT)
        val effectiveYm = parseStatementYearMonth(statementMonth)?.format(CYCLE_FMT)
            ?: safeDate.take(7)
        val nextHistory = if (existing.isRecurring && existing.amount != nextAmount) {
            val baseHistory = existing.amountHistory.toMutableList()
            val startYm = existing.startDate.take(7)
            if (baseHistory.isEmpty() && startYm.length == 7 && effectiveYm > startYm) {
                baseHistory.add(
                    CharityAmountChange(
                        effectiveYearMonth = startYm,
                        amount = existing.amount
                    )
                )
            }
            baseHistory.removeAll { it.effectiveYearMonth == effectiveYm }
            baseHistory.add(
                CharityAmountChange(
                    effectiveYearMonth = effectiveYm,
                    amount = nextAmount,
                    note = draft.notes.take(120)
                )
            )
            baseHistory.sortedBy { it.effectiveYearMonth }
        } else {
            existing.amountHistory
        }
        val nextBank = when (draft.charityPaymentMethod) {
            CharityPaymentMethod.CREDIT_CARD,
            CharityPaymentMethod.BANK_TRANSFER -> effectiveBankName.ifBlank { existing.bankName }.take(60)
            CharityPaymentMethod.OTHER -> existing.bankName
        }
        return existing.copy(
            organizationName = safeTitle.ifBlank { existing.organizationName },
            amount = nextAmount,
            deductionDay = draft.charityDeductionDay.coerceIn(1, 31),
            paymentMethod = draft.charityPaymentMethod,
            bankName = nextBank,
            amountHistory = nextHistory,
            notes = draft.notes.ifBlank { existing.notes }.take(500),
            updatedAt = nowMillis
        )
    }

    /**
     * 將帳單／房貸通知單的本期實繳金額、本金、利息與期末餘額合併寫入既有房貸之 `paymentOverrides`，
     * 並於屬當期或最新期數時同步刷新 `bankActualMonthlyPayment`。
     */
    private fun applyMortgageOverrideToLoan(
        loan: MortgageLoan,
        draft: ReviewableStatementItem,
        today: LocalDate,
        nowMillis: Long
    ): MortgageLoan {
        val summary = MortgageAmortizationEngine.calculateSchedule(loan, today)
        val maxPeriod = summary.schedule.size.coerceAtLeast(loan.totalMonths).coerceAtLeast(1)
        val targetPeriod = draft.mortgagePeriod.coerceIn(1, maxPeriod)
        val overrideEntry = MortgagePaymentOverride(
            period = targetPeriod,
            actualTotalPayment = draft.amount.coerceIn(1L, MortgageAmortizationEngine.MAX_PRINCIPAL),
            actualPrincipal = draft.mortgageActualPrincipal?.coerceAtLeast(0L),
            actualInterest = draft.mortgageActualInterest?.coerceAtLeast(0L),
            overrideEndingPrincipal = draft.mortgageEndingPrincipal?.coerceAtLeast(0L),
            note = draft.notes.take(240)
        )
        val mergedOverrides = (loan.paymentOverrides.filterNot { it.period == targetPeriod } + overrideEntry)
            .sortedBy { it.period }
        val latestOverriddenPeriod = mergedOverrides.maxOfOrNull { it.period } ?: targetPeriod
        val shouldSyncBankActual = targetPeriod >= summary.currentPeriodIndex ||
            targetPeriod >= latestOverriddenPeriod ||
            loan.bankActualMonthlyPayment == null
        return loan.copy(
            paymentOverrides = mergedOverrides,
            bankActualMonthlyPayment = if (shouldSyncBankActual) draft.amount else loan.bankActualMonthlyPayment,
            updatedAt = nowMillis
        )
    }

    private fun buildNewMortgageUpsert(
        draft: ReviewableStatementItem,
        safeTitle: String,
        safeDate: String,
        effectiveBankName: String,
        nowMillis: Long
    ): StatementMortgageUpsert {
        val totalMonths = draft.mortgageNewTotalMonths.coerceIn(
            MortgageAmortizationEngine.MIN_MONTHS,
            MortgageAmortizationEngine.MAX_MONTHS
        )
        val graceMonths = draft.mortgageNewGraceMonths.coerceIn(0, (totalMonths - 1).coerceAtLeast(0))
        val hasBreakdown = draft.mortgageActualPrincipal != null ||
            draft.mortgageActualInterest != null ||
            draft.mortgageEndingPrincipal != null
        val initialOverrides = if (hasBreakdown) {
            listOf(
                MortgagePaymentOverride(
                    period = draft.mortgagePeriod.coerceIn(1, totalMonths),
                    actualTotalPayment = draft.amount,
                    actualPrincipal = draft.mortgageActualPrincipal?.coerceAtLeast(0L),
                    actualInterest = draft.mortgageActualInterest?.coerceAtLeast(0L),
                    overrideEndingPrincipal = draft.mortgageEndingPrincipal?.coerceAtLeast(0L),
                    note = draft.notes.take(240)
                )
            )
        } else {
            emptyList()
        }
        return StatementMortgageUpsert(
            loan = MortgageLoan(
                id = "mtg_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                loanName = safeTitle,
                bankName = effectiveBankName.take(60),
                principalAmount = draft.mortgageNewLoanPrincipal.coerceIn(1L, MortgageAmortizationEngine.MAX_PRINCIPAL),
                totalMonths = totalMonths,
                gracePeriodMonths = graceMonths,
                repaymentMethod = draft.mortgageNewRepaymentMethod,
                startDate = safeDate,
                paymentDay = draft.mortgageNewPaymentDay.coerceIn(1, 31),
                initialAnnualRate = draft.mortgageNewAnnualRate.coerceIn(0.05, 30.0),
                paymentOverrides = initialOverrides,
                bankActualMonthlyPayment = draft.amount,
                notes = draft.notes.take(500),
                reminderEnabled = true,
                createdAt = nowMillis,
                updatedAt = nowMillis
            ),
            isNew = true
        )
    }

    private fun appendNewDraft(
        draft: ReviewableStatementItem,
        safeTitle: String,
        safeDate: String,
        effectiveBankName: String,
        effectiveDueDay: Int,
        alignedCycle: String,
        statementBillingCycle: String,
        resolvedAccountId: String,
        resolvedPaymentMethod: DailyPaymentMethod,
        resolvedBankName: String,
        resolvedSubcategory: String,
        resolvedTags: List<String>,
        resolvedCardBillSettled: Boolean,
        nowMillis: Long,
        installmentUpserts: MutableList<StatementInstallmentUpsert>,
        dailyUpserts: MutableList<StatementDailyExpenseUpsert>,
        charityUpserts: MutableList<StatementCharityUpsert>,
        createdInstallmentIdsByDraftId: MutableMap<String, String> = mutableMapOf(),
        createdCharityIdsByDraftId: MutableMap<String, String> = mutableMapOf()
    ) {
        when (draft.targetDestination) {
            StatementTargetDestination.DAILY_EXPENSE -> {
                dailyUpserts.add(
                    StatementDailyExpenseUpsert(
                        expense = DailyExpense(
                            id = "dexp_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                            title = safeTitle,
                            amount = draft.amount.coerceIn(-DailyExpenseEngine.MAX_AMOUNT, DailyExpenseEngine.MAX_AMOUNT),
                            category = DailyExpenseCategory.normalizeForStorage(draft.dailyCategory),
                            paymentMethod = resolvedPaymentMethod,
                            bankName = resolvedBankName,
                            accountId = resolvedAccountId,
                            subcategory = resolvedSubcategory,
                            tags = resolvedTags,
                            cardBillSettled = resolvedCardBillSettled,
                            billingCycle = if (resolvedPaymentMethod == DailyPaymentMethod.CREDIT_CARD) {
                                statementBillingCycle
                            } else {
                                null
                            },
                            expenseDate = safeDate,
                            notes = draft.notes.take(500),
                            createdAt = nowMillis,
                            updatedAt = nowMillis
                        ),
                        isNew = true
                    )
                )
            }

            StatementTargetDestination.INSTALLMENT -> {
                val totalP = draft.totalPeriods.coerceIn(1, 360)
                val remP = draft.remainingPeriods.coerceIn(0, totalP)
                val totalAmt = if (totalP == 1) {
                    draft.amount
                } else {
                    draft.totalInstallmentAmount.coerceAtLeast(draft.amount)
                }
                val baseItem = InstallmentItem(
                    id = "inst_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    itemName = safeTitle,
                    bankName = effectiveBankName.take(60),
                    totalAmount = totalAmt,
                    totalPeriods = totalP,
                    remainingPeriods = remP,
                    amountPerPeriod = draft.amount,
                    firstPeriodAmount = draft.amount,
                    interestRate = 0.0,
                    billingDay = effectiveDueDay,
                    purchaseDate = safeDate,
                    category = InstallmentCategory.normalizeForStorage(draft.installmentCategory),
                    notes = draft.notes.take(500),
                    reminderEnabled = true,
                    createdAt = nowMillis,
                    updatedAt = nowMillis
                )
                installmentUpserts.add(
                    StatementInstallmentUpsert(
                        item = baseItem.copy(lastAutoSettledCycle = alignedCycle),
                        isNew = true
                    )
                )
                createdInstallmentIdsByDraftId[draft.id] = baseItem.id
            }

            StatementTargetDestination.CHARITY -> {
                val frequency = if (draft.charityKind == CharityDonationKind.ONE_TIME) {
                    CharityDonationFrequency.ONE_TIME
                } else {
                    draft.charityFrequency.takeIf { it != CharityDonationFrequency.ONE_TIME }
                        ?: CharityDonationFrequency.MONTHLY
                }
                val charityBank = when (draft.charityPaymentMethod) {
                    CharityPaymentMethod.CREDIT_CARD,
                    CharityPaymentMethod.BANK_TRANSFER -> effectiveBankName.take(60)
                    CharityPaymentMethod.OTHER -> ""
                }
                val createdDonation = CharityDonation(
                    id = "charity_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    organizationName = safeTitle,
                    kind = draft.charityKind,
                    frequency = frequency,
                    amount = draft.amount.coerceIn(1L, CharityDonationEngine.MAX_AMOUNT),
                    startDate = safeDate,
                    deductionDay = draft.charityDeductionDay.coerceIn(1, 31),
                    paymentMethod = draft.charityPaymentMethod,
                    bankName = charityBank,
                    status = if (draft.charityKind == CharityDonationKind.ONE_TIME) {
                        CharityDonationStatus.COMPLETED
                    } else {
                        CharityDonationStatus.ACTIVE
                    },
                    notes = draft.notes.take(500),
                    createdAt = nowMillis,
                    updatedAt = nowMillis
                )
                charityUpserts.add(
                    StatementCharityUpsert(
                        donation = createdDonation,
                        isNew = true
                    )
                )
                createdCharityIdsByDraftId[draft.id] = createdDonation.id
            }

            StatementTargetDestination.MORTGAGE -> Unit
        }
    }

    /**
     * 容錯正規化 AI 回傳的交易日期（支援 `YYYY-MM-DD`、`YYYY/MM/DD`、`MM/DD` 或民國年 `115/12/05`）。
     */
    fun normalizeTransactionDate(
        rawDate: String?,
        statementMonth: String?,
        fallbackIso: String
    ): String {
        val raw = rawDate?.trim().orEmpty()
        if (raw.isEmpty()) return fallbackIso
        DailyExpenseEngine.parseLocalDate(raw)?.let { return it.toString() }

        val normalizedSep = raw.replace("/", "-").replace(".", "-")
        val parts = normalizedSep.split("-").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            3 -> {
                val year = if (parts[0] in 100..200) parts[0] + 1911 else parts[0]
                runCatching {
                    LocalDate.of(year, parts[1], parts[2]).toString()
                }.getOrDefault(fallbackIso)
            }

            2 -> {
                val stmtYm = parseStatementYearMonth(statementMonth)
                val fallbackYear = stmtYm?.year
                    ?: DailyExpenseEngine.parseLocalDate(fallbackIso)?.year
                    ?: LocalDate.now().year
                // 跨年帳單防護：例如 1 月帳單（2026-01）出現 12/28 消費，年份應自動回推為前一年（2025-12-28）。
                val resolvedYear = if (stmtYm != null && parts[0] > stmtYm.monthValue) {
                    stmtYm.year - 1
                } else {
                    fallbackYear
                }
                runCatching {
                    LocalDate.of(resolvedYear, parts[0], parts[1]).toString()
                }.getOrDefault(fallbackIso)
            }

            else -> fallbackIso
        }
    }
}
