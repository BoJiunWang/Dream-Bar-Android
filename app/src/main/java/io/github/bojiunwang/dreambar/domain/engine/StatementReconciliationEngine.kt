package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementDocument
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementLine
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementBankMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankResolution
import io.github.bojiunwang.dreambar.domain.model.StatementDailyExpenseUpsert
import io.github.bojiunwang.dreambar.domain.model.StatementImportCommitRequest
import io.github.bojiunwang.dreambar.domain.model.StatementInstallmentUpsert
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementMatchInfo
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.abs

/**
 * 檔案層級：Domain / PDF 帳單銀行配對、重複偵測與批次寫入轉換引擎
 * 套用模式：Pure Domain Service（零 Android／SDK 依賴，100% 可單元測試）
 *
 * 為什麼這樣設計（Why）：
 * 1. 不讓 LLM 猜測帳本內是否已有重複項目（容易產生幻覺且須上傳整份歷史明細），而是把 AI 結構化解析出的
 *    純帳單明細交由本機確定性演算法比對現有銀行設定、分期帳本與日常小帳，既省 Token 又保護隱私。
 * 2. 明確區分四種真實帳單情境：單筆刷卡（預設進日常小帳，可改轉分期）、分期（進圓夢分期）、
 *    已存在項目（標記並預設略過，可改選更新或仍要新增）、以及新銀行（預填結帳與繳款日一併建立）。
 */
object StatementReconciliationEngine {

    const val MAX_SELECTABLE_PAGES = 8
    const val DEFAULT_CLOSING_DAY = 10
    const val DEFAULT_DUE_DAY = 25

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
        setOf("台灣企銀", "台企銀", "tbb"),
        setOf("台灣", "臺銀", "bot"),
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
     * 判斷兩組銀行名稱是否指涉同一家發卡銀行（支援全名、簡稱與英文縮寫）。
     */
    fun isSameBank(bankA: String?, bankB: String?): Boolean {
        val keyA = normalizeBankKey(bankA)
        val keyB = normalizeBankKey(bankB)
        if (keyA.isEmpty() || keyB.isEmpty()) return false
        if (keyA == keyB) return true
        if (keyA.length >= 2 && keyB.length >= 2 && (keyA.contains(keyB) || keyB.contains(keyA))) {
            return true
        }
        return BANK_ALIAS_GROUPS.any { group ->
            val hitA = group.any { alias -> keyA == alias || keyA.contains(alias) }
            val hitB = group.any { alias -> keyB == alias || keyB.contains(alias) }
            hitA && hitB
        }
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
     * 將 AI 解析結果與現有帳本（銀行設定、圓夢分期、日常小帳）完整比對，產出審核頁所需的銀行與明細草稿。
     */
    fun reconcile(
        parsed: ParsedStatementDocument,
        existingBanks: List<BankSetting>,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>,
        today: LocalDate = LocalDate.now()
    ): Pair<StatementBankResolution, List<ReviewableStatementItem>> {
        val detectedBank = parsed.bankName?.trim().orEmpty()
        val matchedBank = matchExistingBank(detectedBank, existingBanks)

        val bankResolution = if (matchedBank != null) {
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
            // 本期帳單已出帳至第 currentPeriod 期，因此扣除當期後剩餘 (totalPeriods - currentPeriod) 期
            val remainingPeriods = if (isInstallment) {
                (totalPeriods - currentPeriod).coerceIn(0, totalPeriods)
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

        return bankResolution to reviewItems
    }

    /**
     * 當使用者在審核頁變更發卡銀行時，依新選銀行重新執行一次帳本重複比對，
     * 同時保留使用者先前手動調整過名稱／金額／分類的草稿內容。
     */
    fun reReconcileForBankChange(
        currentItems: List<ReviewableStatementItem>,
        newBankName: String,
        existingInstallments: List<InstallmentItem>,
        existingDailyExpenses: List<DailyExpense>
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
                suggestedRemainingPeriods = 0,
                suggestedAmountPerPeriod = line.amount
            )
        }

        return StatementMatchInfo.NewItem
    }

    /**
     * 將使用者審核完成的銀行與明細清單轉為最終批次寫入請求。
     */
    fun buildCommitRequest(
        bankResolution: StatementBankResolution,
        items: List<ReviewableStatementItem>,
        existingBanks: List<BankSetting>,
        nowMillis: Long = System.currentTimeMillis(),
        today: LocalDate = LocalDate.now()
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

        val effectiveBankSetting = matchedExisting ?: newBankSetting
        val effectiveDueDay = effectiveBankSetting?.paymentDueDay
            ?: bankResolution.effectivePaymentDueDay
        val todayIso = today.toString()

        val installmentUpserts = mutableListOf<StatementInstallmentUpsert>()
        val dailyUpserts = mutableListOf<StatementDailyExpenseUpsert>()

        items.forEach { draft ->
            if (draft.decision == StatementItemDecision.SKIP) return@forEach
            val safeTitle = draft.title.trim().take(120)
            if (safeTitle.isEmpty() || draft.amount <= 0L) return@forEach
            val safeDate = draft.transactionDate.takeIf { DailyExpenseEngine.parseLocalDate(it) != null }
                ?: todayIso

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
                            val safeCycle = AutoSettlementEngine.safeCycleBaseline(baseUpdated, effectiveBankSetting, today)
                            installmentUpserts.add(
                                StatementInstallmentUpsert(
                                    item = baseUpdated.copy(lastAutoSettledCycle = safeCycle),
                                    isNew = false
                                )
                            )
                        }

                        is StatementMatchInfo.ExistingDailyExpense -> {
                            val updatedExpense = match.existing.copy(
                                title = safeTitle,
                                amount = draft.amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
                                category = DailyExpenseCategory.normalizeForStorage(draft.dailyCategory),
                                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                                bankName = effectiveBankName.take(60),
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
                                effectiveBankSetting = effectiveBankSetting,
                                effectiveDueDay = effectiveDueDay,
                                nowMillis = nowMillis,
                                today = today,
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
                        effectiveBankSetting = effectiveBankSetting,
                        effectiveDueDay = effectiveDueDay,
                        nowMillis = nowMillis,
                        today = today,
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
            dailyExpenseUpserts = dailyUpserts
        )
    }

    private fun appendNewDraft(
        draft: ReviewableStatementItem,
        safeTitle: String,
        safeDate: String,
        effectiveBankName: String,
        effectiveBankSetting: BankSetting?,
        effectiveDueDay: Int,
        nowMillis: Long,
        today: LocalDate,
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
                            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                            bankName = effectiveBankName.take(60),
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
                val safeCycle = AutoSettlementEngine.safeCycleBaseline(baseItem, effectiveBankSetting, today)
                installmentUpserts.add(
                    StatementInstallmentUpsert(
                        item = baseItem.copy(lastAutoSettledCycle = safeCycle),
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
                val fallbackYear = statementMonth?.substringBefore("-")?.toIntOrNull()
                    ?: DailyExpenseEngine.parseLocalDate(fallbackIso)?.year
                    ?: LocalDate.now().year
                runCatching {
                    LocalDate.of(fallbackYear, parts[0], parts[1]).toString()
                }.getOrDefault(fallbackIso)
            }

            else -> fallbackIso
        }
    }
}
