package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets
import io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementDocument
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementLine
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementAccountBindingMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankResolution
import io.github.bojiunwang.dreambar.domain.model.StatementDailyExpenseUpsert
import io.github.bojiunwang.dreambar.domain.model.StatementImportCommitRequest
import io.github.bojiunwang.dreambar.domain.model.StatementInstallmentUpsert
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementMatchInfo
import io.github.bojiunwang.dreambar.domain.model.StatementSettlementStatus
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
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

/** 帳單比對完成後的完整結果（含銀行設定、明細草稿、自動判定扣款狀態與推算繳款日）。 */
data class StatementReconciliationResult(
    val bankResolution: StatementBankResolution,
    val items: List<ReviewableStatementItem>,
    val settlementStatus: StatementSettlementStatus,
    val inferredDueDate: LocalDate?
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
     * 依據指定銀行名稱自動配對對應的信用卡記帳帳戶，並回傳套用完畢的 [StatementBankResolution]。
     * 若尚未有專屬該銀行的信用卡帳戶且銀行名稱非空，預設建議 [StatementAccountBindingMode.CREATE_NEW_CARD]，
     * 同時預填備援既有信用卡帳戶 ID，方便使用者一鍵切換為既有帳戶。
     */
    fun applyAccountBindingForBank(
        resolution: StatementBankResolution,
        existingAccounts: List<BookkeepingAccount>,
        isEnglish: Boolean = false
    ): StatementBankResolution {
        val effectiveBank = resolution.effectiveBankName.trim()
        val activeAccounts = existingAccounts.filter { it.active }.ifEmpty { existingAccounts }
        val matchedCard = AccountBalanceEngine.findMatchingCreditCardAccount(effectiveBank, activeAccounts)
        val fallbackExistingId = activeAccounts.firstOrNull { it.type == BookkeepingAccountType.CREDIT_CARD }?.id
            ?: activeAccounts.firstOrNull()?.id.orEmpty()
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
     * 正規化商戶／品項名稱：去除期數標記、空白與標點，方便比對帳單縮寫與使用者手打品名。
     */
    fun normalizeMerchantKey(raw: String): String {
        val stripped = INSTALLMENT_NOISE_REGEX.replace(raw.trim().lowercase(), "")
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
     * 將 AI 解析結果與現有帳本（銀行設定、圓夢分期、日常小帳）完整比對，產出審核頁所需的銀行、明細草稿與自動判定扣款狀態。
     */
    fun reconcileWithDetails(
        parsed: ParsedStatementDocument,
        existingBanks: List<BankSetting>,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        today: LocalDate = LocalDate.now(),
        settlementStatusOverride: StatementSettlementStatus? = null,
        existingAccounts: List<BookkeepingAccount> = emptyList(),
        isEnglish: Boolean = false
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

        val inferredDueDate = resolveStatementDueDate(
            statementMonth = parsed.statementMonth,
            closingDay = bankResolution.statementClosingDay,
            paymentDueDay = bankResolution.paymentDueDay
        )
        val settlementStatus = settlementStatusOverride ?: inferSettlementStatus(inferredDueDate, today)

        val targetBankName = bankResolution.effectiveBankName
        val todayIso = today.toString()
        // 避免同一張帳單兩筆相同小額消費重複配對到同一筆既有日常紀錄
        val consumedExistingDailyIds = mutableSetOf<String>()

        val reviewItems = parsed.items.mapIndexed { index, line ->
            val safeDate = normalizeTransactionDate(line.transactionDate, parsed.statementMonth, todayIso)
            val isInstallment = line.kind == StatementLineKind.INSTALLMENT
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
                line = line,
                normalizedDate = safeDate,
                targetBankName = targetBankName,
                totalPeriods = totalPeriods,
                remainingPeriods = remainingPeriods,
                settlementStatus = settlementStatus,
                existingInstallments = existingInstallments,
                existingDailyExpenses = existingDailyExpenses,
                consumedExistingDailyIds = consumedExistingDailyIds
            )
            if (matchInfo is StatementMatchInfo.ExistingDailyExpense) {
                consumedExistingDailyIds.add(matchInfo.existing.id)
            }

            val destination = when (matchInfo) {
                is StatementMatchInfo.ExistingInstallment -> StatementTargetDestination.INSTALLMENT
                is StatementMatchInfo.ExistingDailyExpense -> StatementTargetDestination.DAILY_EXPENSE
                StatementMatchInfo.NewItem -> if (isInstallment) {
                    StatementTargetDestination.INSTALLMENT
                } else {
                    StatementTargetDestination.DAILY_EXPENSE
                }
            }

            // 確認規則：已存在項目預設略過（使用者可手動切換更新或仍要新增）；新項目預設匯入
            val defaultDecision = if (matchInfo is StatementMatchInfo.NewItem) {
                StatementItemDecision.ADD_NEW
            } else {
                StatementItemDecision.SKIP
            }

            ReviewableStatementItem(
                id = "stmt_${index}_${UUID.randomUUID().toString().replace("-", "").take(6)}",
                title = line.merchantName.trim().take(120),
                amount = line.amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
                transactionDate = safeDate,
                originalKind = line.kind,
                targetDestination = destination,
                currentPeriod = currentPeriod,
                totalPeriods = totalPeriods,
                remainingPeriods = remainingPeriods,
                totalInstallmentAmount = estimatedTotalAmount,
                dailyCategory = DailyExpenseCategory.normalizeForStorage(line.suggestedDailyCategory),
                installmentCategory = InstallmentCategory.normalizeForStorage(line.suggestedInstallmentCategory),
                notes = line.rawLineNote.trim().take(240),
                matchInfo = matchInfo,
                decision = defaultDecision
            )
        }

        return StatementReconciliationResult(
            bankResolution = bankResolution,
            items = reviewItems,
            settlementStatus = settlementStatus,
            inferredDueDate = inferredDueDate
        )
    }

    /**
     * 將 AI 解析結果與現有帳本（銀行設定、圓夢分期、日常小帳）完整比對，產出審核頁所需的銀行與明細草稿。
     */
    fun reconcile(
        parsed: ParsedStatementDocument,
        existingBanks: List<BankSetting>,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        today: LocalDate = LocalDate.now(),
        settlementStatusOverride: StatementSettlementStatus? = null,
        existingAccounts: List<BookkeepingAccount> = emptyList(),
        isEnglish: Boolean = false
    ): Pair<StatementBankResolution, List<ReviewableStatementItem>> {
        val result = reconcileWithDetails(
            parsed = parsed,
            existingBanks = existingBanks,
            existingInstallments = existingInstallments,
            existingDailyExpenses = existingDailyExpenses,
            today = today,
            settlementStatusOverride = settlementStatusOverride,
            existingAccounts = existingAccounts,
            isEnglish = isEnglish
        )
        return result.bankResolution to result.items
    }

    /**
     * 當使用者在審核頁變更發卡銀行時，依新選銀行重新執行一次帳本重複比對，
     * 同時保留使用者先前手動調整過名稱／金額／分類的草稿內容。
     */
    fun reReconcileForBankChange(
        currentItems: List<ReviewableStatementItem>,
        newBankName: String,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        settlementStatus: StatementSettlementStatus = StatementSettlementStatus.PENDING_PAYMENT
    ): List<ReviewableStatementItem> {
        val consumedDailyIds = mutableSetOf<String>()
        return currentItems.map { item ->
            val pseudoLine = ParsedStatementLine(
                merchantName = item.title,
                transactionDate = item.transactionDate,
                amount = item.amount,
                kind = item.originalKind,
                currentPeriod = item.currentPeriod.takeIf { item.originalKind == StatementLineKind.INSTALLMENT },
                totalPeriods = item.totalPeriods.takeIf { item.originalKind == StatementLineKind.INSTALLMENT },
                totalInstallmentAmount = item.totalInstallmentAmount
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
                consumedExistingDailyIds = consumedDailyIds
            )
            if (updatedMatch is StatementMatchInfo.ExistingDailyExpense) {
                consumedDailyIds.add(updatedMatch.existing.id)
            }
            val updatedDecision = when {
                updatedMatch is StatementMatchInfo.NewItem && item.decision == StatementItemDecision.UPDATE_EXISTING ->
                    StatementItemDecision.ADD_NEW
                updatedMatch !is StatementMatchInfo.NewItem && item.matchInfo is StatementMatchInfo.NewItem ->
                    StatementItemDecision.SKIP
                else -> item.decision
            }
            item.copy(
                matchInfo = updatedMatch,
                decision = updatedDecision
            )
        }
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
        consumedExistingDailyIds: Set<String>
    ): StatementMatchInfo {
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
     * 將使用者審核完成的銀行與明細清單轉為最終批次寫入請求，並依帳單年月與本期扣款狀態精準對齊分期自動結算週期。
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
        isEnglish: Boolean = false
    ): StatementImportCommitRequest {
        val effectiveBankName = bankResolution.effectiveBankName.trim()
        val matchedExisting = existingBanks.firstOrNull {
            it.bankName.trim().equals(effectiveBankName, ignoreCase = true)
        }
        val newBankSetting = if (
            bankResolution.mode == StatementBankMode.CREATE_NEW &&
            effectiveBankName.isNotEmpty() &&
            matchedExisting == null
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
                it.amount > 0L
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
        val newBookkeepingAccount = if (
            bankResolution.accountBindingMode == StatementAccountBindingMode.CREATE_NEW_CARD &&
            effectiveBankName.isNotEmpty() &&
            duplicateNamedCardAccount == null &&
            (hasDailyItemsToWrite || newBankSetting != null)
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

        val allAccountsForResolution = if (newBookkeepingAccount != null) {
            existingAccounts + newBookkeepingAccount
        } else {
            existingAccounts
        }
        val defaultTargetAccountId = when {
            newBookkeepingAccount != null -> newBookkeepingAccount.id
            bankResolution.selectedAccountId.isNotBlank() &&
                allAccountsForResolution.any { it.id == bankResolution.selectedAccountId } ->
                bankResolution.selectedAccountId
            matchedCardAccount != null -> matchedCardAccount.id
            else -> allAccountsForResolution.firstOrNull { it.type == BookkeepingAccountType.CREDIT_CARD }?.id.orEmpty()
        }

        val effectiveBankSetting = matchedExisting ?: newBankSetting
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
        val todayIso = today.toString()

        val installmentUpserts = mutableListOf<StatementInstallmentUpsert>()
        val dailyUpserts = mutableListOf<StatementDailyExpenseUpsert>()

        items.forEach { draft ->
            if (draft.decision == StatementItemDecision.SKIP) return@forEach
            val safeTitle = draft.title.trim().take(120)
            if (safeTitle.isEmpty() || draft.amount <= 0L) return@forEach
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
                                amount = draft.amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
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

                        StatementMatchInfo.NewItem -> {
                            // 理論上不會進入此分支，安全退回新增
                            appendNewDraft(
                                draft = draft,
                                safeTitle = safeTitle,
                                safeDate = safeDate,
                                effectiveBankName = effectiveBankName,
                                effectiveDueDay = effectiveDueDay,
                                alignedCycle = alignedCycle,
                                resolvedAccountId = resolvedAccountId,
                                resolvedPaymentMethod = resolvedPaymentMethod,
                                resolvedBankName = resolvedBankName,
                                resolvedSubcategory = resolvedSubcategory,
                                resolvedTags = resolvedTags,
                                resolvedCardBillSettled = resolvedCardBillSettled,
                                nowMillis = nowMillis,
                                installmentUpserts = installmentUpserts,
                                dailyUpserts = dailyUpserts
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
                        resolvedAccountId = resolvedAccountId,
                        resolvedPaymentMethod = resolvedPaymentMethod,
                        resolvedBankName = resolvedBankName,
                        resolvedSubcategory = resolvedSubcategory,
                        resolvedTags = resolvedTags,
                        resolvedCardBillSettled = resolvedCardBillSettled,
                        nowMillis = nowMillis,
                        installmentUpserts = installmentUpserts,
                        dailyUpserts = dailyUpserts
                    )
                }

                StatementItemDecision.SKIP -> Unit
            }
        }

        return StatementImportCommitRequest(
            newBankSetting = newBankSetting,
            installmentUpserts = installmentUpserts,
            dailyExpenseUpserts = dailyUpserts,
            newBookkeepingAccount = newBookkeepingAccount
        )
    }

    private fun appendNewDraft(
        draft: ReviewableStatementItem,
        safeTitle: String,
        safeDate: String,
        effectiveBankName: String,
        effectiveDueDay: Int,
        alignedCycle: String,
        resolvedAccountId: String,
        resolvedPaymentMethod: DailyPaymentMethod,
        resolvedBankName: String,
        resolvedSubcategory: String,
        resolvedTags: List<String>,
        resolvedCardBillSettled: Boolean,
        nowMillis: Long,
        installmentUpserts: MutableList<StatementInstallmentUpsert>,
        dailyUpserts: MutableList<StatementDailyExpenseUpsert>
    ) {
        when (draft.targetDestination) {
            StatementTargetDestination.DAILY_EXPENSE -> {
                dailyUpserts.add(
                    StatementDailyExpenseUpsert(
                        expense = DailyExpense(
                            id = "dexp_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                            title = safeTitle,
                            amount = draft.amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
                            category = DailyExpenseCategory.normalizeForStorage(draft.dailyCategory),
                            paymentMethod = resolvedPaymentMethod,
                            bankName = resolvedBankName,
                            accountId = resolvedAccountId,
                            subcategory = resolvedSubcategory,
                            tags = resolvedTags,
                            cardBillSettled = resolvedCardBillSettled,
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
            }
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
