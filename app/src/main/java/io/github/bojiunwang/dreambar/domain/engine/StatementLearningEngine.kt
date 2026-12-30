package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets
import io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementImportRule
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementLinkedRecordType
import io.github.bojiunwang.dreambar.domain.model.StatementMatchInfo
import io.github.bojiunwang.dreambar.domain.model.StatementRuleAppliedReason
import io.github.bojiunwang.dreambar.domain.model.StatementSettlementStatus
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import java.security.MessageDigest
import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/**
 * 檔案層級：Domain / AI PDF 帳單記憶規則比對、自動套用與學習提煉引擎
 * 套用模式：Pure Domain Service（零 Android／SDK 依賴，100% 確定性可單元測試）
 *
 * 為什麼這樣設計（Why）：
 * 1. 每期信用卡帳單的分期明細常會把期數（如 `01/12` → `02/12`）或年月寫進商戶名稱裡；
 *    本引擎先將商戶字串去噪成穩定指紋（[buildMerchantKey]），再搭配 4 層評分機制與分期簽章
 *    （總期數＋每期金額 ±5%），即可精準對位不同期的同一筆分期，同時不混淆同一商戶的兩筆不同分期。
 * 2. 嚴格防禦三種常見學習陷阱：
 *    - 第 1 期新建分期後，第 2 期自動關聯至該分期並智慧選「更新既有／略過」，絕不誤判成再次新建；
 *    - 日常小帳因「重複消費」被系統預設略過時，絕不學習成「以後一律略過該商戶」；
 *    - 若過往關聯的分期／愛心／房貸已被刪除，自動降級套用一般分類／改名偏好而不會崩潰或鎖死。
 */
object StatementLearningEngine {

    private val CYCLE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM", Locale.US)

    /** 移除分期期數、年月、日期與銀行常見尾綴，保留純商戶指紋。 */
    private val PERIOD_AND_NOISE_REGEX = Regex(
        "(第?\\s*\\d{1,3}\\s*/\\s*\\d{1,3}\\s*期?|\\(\\s*\\d{1,3}\\s*/\\s*\\d{1,3}\\s*\\)|第?\\s*\\d{1,3}\\s*期|共\\s*\\d{1,3}\\s*期|分期|零利率|0利率|特店|商店)",
        RegexOption.IGNORE_CASE
    )
    private val DATE_NOISE_REGEX = Regex(
        "(20\\d{2}[/-]?\\d{2}(?:[/-]?\\d{2})?|1[01]\\d[/-]\\d{1,2}(?:[/-]\\d{1,2})?|\\b\\d{1,2}/\\d{1,2}\\b)"
    )
    private val NON_ALNUM_CJK_REGEX = Regex("[^\\p{IsHan}a-z0-9]")

    /** 規則命中結果（含評分等級與是否屬跨銀行套用）。 */
    data class RuleMatchResult(
        val rule: StatementImportRule,
        val score: Int,
        val isCrossBank: Boolean
    )

    /**
     * 將原始帳單商戶名稱正規化為穩定指紋（去除期數 `01/12`、`第2期`、年月與標點），
     * 讓不同月份同一商戶或同筆分期皆產生相同的 `merchantKey`。
     */
    fun buildMerchantKey(rawMerchantName: String): String {
        val nfkc = Normalizer.normalize(rawMerchantName.trim(), Normalizer.Form.NFKC)
        val cleaned = nfkc
            .replace("（", "(")
            .replace("）", ")")
            .replace(PERIOD_AND_NOISE_REGEX, " ")
            .replace(DATE_NOISE_REGEX, " ")
            .lowercase(Locale.ROOT)
            .replace(NON_ALNUM_CJK_REGEX, "")
            .take(80)
        if (cleaned.isNotEmpty()) return cleaned
        return nfkc
            .lowercase(Locale.ROOT)
            .replace(NON_ALNUM_CJK_REGEX, "")
            .take(80)
    }

    /**
     * 依商戶指紋、銀行鍵、原始類型與分期簽章產生確定性短 ID，
     * 讓相同特徵的覆寫自動合併而不重複堆疊，同時將同一商戶的不同分期計畫分開保存。
     */
    fun buildDeterministicRuleId(
        merchantKey: String,
        bankKey: String,
        sourceLineKind: StatementLineKind,
        signatureTotalPeriods: Int?,
        signatureAmountPerPeriod: Long?
    ): String {
        val amountBucket = signatureAmountPerPeriod?.let { amount ->
            // 以每 100 元為基準分桶，降低頭尾期 1~5 元尾差造成拆成兩條規則的機率
            ((amount + 50L) / 100L).coerceAtLeast(1L)
        }
        val rawSeed = buildString {
            append(merchantKey)
            append('|')
            append(bankKey)
            append('|')
            append(sourceLineKind.name)
            if (sourceLineKind == StatementLineKind.INSTALLMENT && signatureTotalPeriods != null) {
                append('|')
                append(signatureTotalPeriods)
                if (amountBucket != null) {
                    append('|')
                    append(amountBucket)
                }
            }
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(rawSeed.toByteArray(Charsets.UTF_8))
        val hex = digest.take(8).joinToString("") { "%02x".format(Locale.US, it) }
        return "rule_$hex"
    }

    /** 檢查兩組分期金額是否落於 ±5%（至少 ±NT$50）的頭尾期尾差容許區間內。 */
    fun isInstallmentAmountCompatible(ruleAmount: Long?, candidateAmount: Long): Boolean {
        if (ruleAmount == null || ruleAmount <= 0L || candidateAmount <= 0L) return true
        val tolerance = maxOf(50L, (ruleAmount * 0.05).toLong())
        return abs(ruleAmount - candidateAmount) <= tolerance
    }

    /**
     * 4 層評分尋找最匹配的過往記憶規則：
     * - Tier 1 (100)：同商戶指紋＋同銀行＋分期型態＋相同總期數＋每期金額落於 ±5%（精準區分同商戶多筆分期）
     * - Tier 2 (85)：同商戶指紋＋同銀行＋同原始項目型態（若雙方皆具分期簽章但期數／金額不符則不誤配）
     * - Tier 3 (70)：跨銀行同商戶指紋＋同原始項目型態（僅套用歸屬／改名／分類標籤，不綁定他行分期或房貸）
     * - Tier 4 (60)：同銀行＋同原始項目型態＋商戶模糊相似度 >= 0.72（分期同樣須符合期數與金額簽章）
     */
    fun findBestRule(
        rawMerchantName: String,
        bankName: String,
        sourceLineKind: StatementLineKind,
        totalPeriods: Int?,
        amount: Long,
        existingRules: List<StatementImportRule>
    ): RuleMatchResult? {
        if (existingRules.isEmpty()) return null
        val merchantKey = buildMerchantKey(rawMerchantName)
        if (merchantKey.isEmpty()) return null
        val targetBankKey = StatementReconciliationEngine.normalizeBankKey(bankName)
        val isInstallment = sourceLineKind == StatementLineKind.INSTALLMENT

        val candidates = existingRules.mapNotNull { rule ->
            if (rule.merchantKey.isBlank()) return@mapNotNull null
            if (rule.sourceLineKind != sourceLineKind) return@mapNotNull null

            val sameBank = when {
                targetBankKey.isEmpty() && rule.bankKey.isEmpty() -> true
                targetBankKey.isNotEmpty() && rule.bankKey.isNotEmpty() ->
                    StatementReconciliationEngine.isSameBank(targetBankKey, rule.bankKey)
                else -> false
            }

            // 分期簽章相容性檢查：若規則已記錄特定總期數，候選分期期數或金額落差過大則排除，避免誤把 6 期套到 12 期
            val installmentSignatureExact = isInstallment &&
                rule.signatureTotalPeriods != null &&
                totalPeriods != null &&
                rule.signatureTotalPeriods == totalPeriods &&
                isInstallmentAmountCompatible(rule.signatureAmountPerPeriod, amount)

            val installmentSignatureConflict = isInstallment &&
                rule.signatureTotalPeriods != null &&
                totalPeriods != null &&
                (rule.signatureTotalPeriods != totalPeriods ||
                    !isInstallmentAmountCompatible(rule.signatureAmountPerPeriod, amount))

            if (installmentSignatureConflict) return@mapNotNull null

            val exactKeyMatch = rule.merchantKey == merchantKey
            when {
                exactKeyMatch && sameBank && installmentSignatureExact ->
                    RuleMatchResult(rule = rule, score = 100, isCrossBank = false)

                exactKeyMatch && sameBank ->
                    RuleMatchResult(rule = rule, score = 85, isCrossBank = false)

                exactKeyMatch && !sameBank ->
                    RuleMatchResult(rule = rule, score = 70, isCrossBank = true)

                !exactKeyMatch && sameBank -> {
                    val sim = StatementReconciliationEngine.merchantSimilarity(
                        rawMerchantName,
                        rule.sampleMerchantName.ifBlank { rule.merchantKey }
                    )
                    val fuzzyEligible = sim >= 0.72 && (!isInstallment || installmentSignatureExact || rule.signatureTotalPeriods == null)
                    if (fuzzyEligible) {
                        RuleMatchResult(rule = rule, score = 60, isCrossBank = false)
                    } else {
                        null
                    }
                }

                else -> null
            }
        }

        return candidates.maxWithOrNull(
            compareBy<RuleMatchResult> { it.score }
                .thenBy { it.rule.lastUsedAt }
                .thenBy { it.rule.hitCount }
        )
    }

    /**
     * 將命中的記憶規則安全套用到單筆審核草稿上：
     * - 保留重複日常小帳防護，不讓記憶覆蓋已存在日常紀錄的防重複略過；
     * - 若關聯的既有分期／愛心／房貸仍存在，直接關聯並智慧帶入處置決策；若已刪除則自動降級套用一般偏好。
     */
    fun applyRuleToItem(
        item: ReviewableStatementItem,
        match: RuleMatchResult,
        existingInstallments: List<InstallmentItem>,
        existingCharities: List<CharityDonation>,
        existingMortgages: List<MortgageLoan>,
        existingAccounts: List<BookkeepingAccount>,
        settlementStatus: StatementSettlementStatus,
        today: LocalDate = LocalDate.now()
    ): ReviewableStatementItem {
        val rule = match.rule
        val resolvedTitle = rule.customTitle.trim().takeIf { it.isNotEmpty() } ?: item.title
        val validAccountOverride = if (!match.isCrossBank && !rule.preferredAccountId.isNullOrBlank()) {
            rule.preferredAccountId.takeIf { id -> existingAccounts.any { it.id == id } }
        } else {
            null
        }
        val normalizedSubcategory = DailySubcategoryPresets.normalizeSubcategory(rule.subcategory)
        val normalizedTags = DailyTagNormalizer.normalizeTags(rule.tags)

        // 1. 優先嘗試關聯既有帳本紀錄（僅限同銀行且非負數折抵項目，避免將負數回饋誤綁到分期／公益／房貸）
        if (!item.isRebateOrRefund && !match.isCrossBank && !rule.linkedRecordId.isNullOrBlank()) {
            when (rule.linkedRecordType) {
                StatementLinkedRecordType.INSTALLMENT -> {
                    val existing = existingInstallments.firstOrNull { it.id == rule.linkedRecordId }
                    if (existing != null) {
                        val totalP = existing.totalPeriods.coerceAtLeast(item.totalPeriods).coerceIn(1, 360)
                        val suggestedRemaining = if (item.originalKind == StatementLineKind.INSTALLMENT) {
                            StatementReconciliationEngine.calculateRemainingPeriods(
                                currentPeriod = item.currentPeriod.coerceIn(1, totalP),
                                totalPeriods = totalP,
                                settlementStatus = settlementStatus
                            )
                        } else {
                            item.remainingPeriods.coerceIn(0, totalP)
                        }
                        val nextMatch = StatementMatchInfo.ExistingInstallment(
                            existing = existing,
                            suggestedRemainingPeriods = suggestedRemaining,
                            suggestedAmountPerPeriod = item.amount
                        )
                        // 第 1 期新建分期時 hasExplicitExistingDecision = false：
                        // 第 2 期自動依剩餘期數是否與帳本同步決定「略過」或「更新既有」，絕不誤判成再次新增
                        val nextDecision = when {
                            rule.hasExplicitExistingDecision && rule.preferredDecision != StatementItemDecision.ADD_NEW ->
                                rule.preferredDecision
                            existing.remainingPeriods == suggestedRemaining ->
                                StatementItemDecision.SKIP
                            else ->
                                StatementItemDecision.UPDATE_EXISTING
                        }
                        return item.copy(
                            title = rule.customTitle.trim().ifBlank { existing.itemName },
                            targetDestination = StatementTargetDestination.INSTALLMENT,
                            totalPeriods = totalP,
                            remainingPeriods = suggestedRemaining,
                            totalInstallmentAmount = existing.totalAmount.coerceAtLeast(item.amount),
                            installmentCategory = InstallmentCategory.normalizeForStorage(
                                rule.installmentCategory.ifBlank { existing.category }
                            ),
                            matchInfo = nextMatch,
                            decision = nextDecision,
                            appliedRuleId = rule.id,
                            appliedRuleReason = StatementRuleAppliedReason.LINKED_INSTALLMENT,
                            suppressLearning = false
                        )
                    }
                }

                StatementLinkedRecordType.CHARITY -> {
                    val existing = existingCharities.firstOrNull { it.id == rule.linkedRecordId }
                    if (existing != null) {
                        val amountChanged = existing.isRecurring && existing.amount != item.amount
                        val nextMatch = StatementMatchInfo.ExistingCharity(
                            existing = existing,
                            amountChanged = amountChanged
                        )
                        val nextDecision = when {
                            amountChanged -> StatementItemDecision.UPDATE_EXISTING
                            rule.hasExplicitExistingDecision && rule.preferredDecision != StatementItemDecision.ADD_NEW ->
                                rule.preferredDecision
                            else -> StatementItemDecision.SKIP
                        }
                        return item.copy(
                            title = rule.customTitle.trim().ifBlank { existing.organizationName },
                            targetDestination = StatementTargetDestination.CHARITY,
                            charityKind = existing.kind,
                            charityFrequency = existing.frequency,
                            charityPaymentMethod = rule.charityPaymentMethod,
                            charityDeductionDay = existing.deductionDay.coerceIn(1, 31),
                            matchInfo = nextMatch,
                            decision = nextDecision,
                            appliedRuleId = rule.id,
                            appliedRuleReason = StatementRuleAppliedReason.LINKED_CHARITY,
                            suppressLearning = false
                        )
                    }
                }

                StatementLinkedRecordType.MORTGAGE -> {
                    val existing = existingMortgages.firstOrNull { it.id == rule.linkedRecordId }
                    if (existing != null) {
                        val summary = MortgageAmortizationEngine.calculateSchedule(existing, today)
                        val parsedDate = DailyExpenseEngine.parseLocalDate(item.transactionDate)
                        val targetYm = parsedDate?.let { YearMonth.from(it).format(CYCLE_FMT) }
                        val matchedPeriod = StatementReconciliationEngine.resolveMortgagePeriod(
                            loan = existing,
                            summary = summary,
                            explicitPeriod = item.mortgagePeriod.takeIf { item.originalKind == StatementLineKind.MORTGAGE && it > 1 },
                            targetYearMonth = targetYm
                        )
                        val formulaPayment = summary.schedule.firstOrNull { it.period == matchedPeriod }?.scheduledPayment
                            ?: summary.upcomingPeriodPayment
                        val existingOverride = existing.paymentOverrides.firstOrNull { it.period == matchedPeriod }
                        val alreadyRecordedSame = existingOverride != null &&
                            existingOverride.actualTotalPayment == item.amount
                        val nextMatch = StatementMatchInfo.ExistingMortgage(
                            existing = existing,
                            matchedPeriod = matchedPeriod,
                            formulaPayment = formulaPayment,
                            alreadyRecordedSamePayment = alreadyRecordedSame
                        )
                        val nextDecision = when {
                            alreadyRecordedSame -> StatementItemDecision.SKIP
                            rule.hasExplicitExistingDecision && rule.preferredDecision != StatementItemDecision.ADD_NEW ->
                                rule.preferredDecision
                            else -> StatementItemDecision.UPDATE_EXISTING
                        }
                        return item.copy(
                            title = rule.customTitle.trim().ifBlank { existing.loanName },
                            targetDestination = StatementTargetDestination.MORTGAGE,
                            mortgageTargetLoanId = existing.id,
                            mortgagePeriod = matchedPeriod,
                            mortgageNewPaymentDay = existing.paymentDay.coerceIn(1, 31),
                            matchInfo = nextMatch,
                            decision = nextDecision,
                            appliedRuleId = rule.id,
                            appliedRuleReason = StatementRuleAppliedReason.LINKED_MORTGAGE,
                            suppressLearning = false
                        )
                    }
                }

                StatementLinkedRecordType.NONE -> Unit
            }
        }

        // 2. 無有效關聯紀錄（或原紀錄已刪除的自我修復降級）：套用歸屬、改名、分類／次分類／標籤／帳戶與略過偏好
        // 負數折抵／回饋項目強制維持 DAILY_EXPENSE，僅繼承商戶改名、分類、次分類、標籤與帳戶偏好
        val nextDestination = if (item.isRebateOrRefund) {
            StatementTargetDestination.DAILY_EXPENSE
        } else {
            rule.targetDestination
        }
        val matchCompatibleWithDestination = when (item.matchInfo) {
            StatementMatchInfo.NewItem -> true
            is StatementMatchInfo.ExistingDailyExpense -> nextDestination == StatementTargetDestination.DAILY_EXPENSE
            is StatementMatchInfo.ExistingInstallment -> nextDestination == StatementTargetDestination.INSTALLMENT
            is StatementMatchInfo.ExistingCharity -> nextDestination == StatementTargetDestination.CHARITY
            is StatementMatchInfo.ExistingMortgage -> nextDestination == StatementTargetDestination.MORTGAGE
        }
        val resolvedMatchInfo = if (matchCompatibleWithDestination) item.matchInfo else StatementMatchInfo.NewItem

        val resolvedDecision = when {
            // 若命中既有日常小帳重複紀錄，維持防重複 SKIP 安全預設，不讓規則誤改成重複新增
            resolvedMatchInfo is StatementMatchInfo.ExistingDailyExpense -> StatementItemDecision.SKIP
            rule.preferredDecision == StatementItemDecision.SKIP -> StatementItemDecision.SKIP
            resolvedMatchInfo is StatementMatchInfo.NewItem -> StatementItemDecision.ADD_NEW
            else -> item.decision
        }
        val reason = if (
            rule.preferredDecision == StatementItemDecision.SKIP &&
            resolvedMatchInfo !is StatementMatchInfo.ExistingDailyExpense
        ) {
            StatementRuleAppliedReason.LEARNED_SKIP
        } else {
            StatementRuleAppliedReason.LEARNED_PREFERENCES
        }

        val resolvedCharityFreq = if (rule.charityKind == CharityDonationKind.ONE_TIME) {
            CharityDonationFrequency.ONE_TIME
        } else {
            rule.charityFrequency.takeIf { it != CharityDonationFrequency.ONE_TIME }
                ?: CharityDonationFrequency.MONTHLY
        }

        return item.copy(
            title = resolvedTitle,
            targetDestination = nextDestination,
            dailyCategory = DailyExpenseCategory.normalizeForStorage(rule.dailyCategory),
            subcategory = normalizedSubcategory,
            tags = normalizedTags,
            accountIdOverride = validAccountOverride ?: item.accountIdOverride,
            installmentCategory = InstallmentCategory.normalizeForStorage(rule.installmentCategory),
            charityKind = rule.charityKind,
            charityFrequency = resolvedCharityFreq,
            charityPaymentMethod = rule.charityPaymentMethod,
            matchInfo = resolvedMatchInfo,
            decision = resolvedDecision,
            appliedRuleId = rule.id,
            appliedRuleReason = reason,
            suppressLearning = false
        )
    }

    /**
     * 從本次使用者確認匯入的審核清單提煉記憶規則，供批次入帳時一併寫入本地（與選擇性雲端）。
     */
    fun extractLearnedRules(
        items: List<ReviewableStatementItem>,
        effectiveBankName: String,
        existingRules: List<StatementImportRule>,
        createdInstallmentIdsByDraftId: Map<String, String> = emptyMap(),
        createdCharityIdsByDraftId: Map<String, String> = emptyMap(),
        createdMortgageIdsByDraftId: Map<String, String> = emptyMap(),
        nowMillis: Long = System.currentTimeMillis()
    ): List<StatementImportRule> {
        val bankKey = StatementReconciliationEngine.normalizeBankKey(effectiveBankName)
        val existingById = existingRules.associateBy { it.id }
        val resultById = linkedMapOf<String, StatementImportRule>()

        items.forEach { draft ->
            // 剛按「忘記此記憶」且未再改動過的草稿，本次不重建規則
            if (draft.suppressLearning) return@forEach

            val rawName = draft.rawMerchantName.trim().ifEmpty { draft.title.trim() }.take(120)
            if (rawName.isEmpty()) return@forEach

            // 防呆：日常小帳因命中既有重複消費而被預設略過時，絕不污染成「永遠略過該商戶」
            if (draft.decision == StatementItemDecision.SKIP &&
                draft.matchInfo is StatementMatchInfo.ExistingDailyExpense
            ) {
                return@forEach
            }

            val merchantKey = buildMerchantKey(rawName)
            if (merchantKey.isEmpty()) return@forEach

            val signatureTotalPeriods = if (draft.originalKind == StatementLineKind.INSTALLMENT) {
                draft.totalPeriods.coerceIn(2, 360)
            } else {
                null
            }
            val signatureAmountPerPeriod = if (draft.originalKind == StatementLineKind.INSTALLMENT) {
                draft.amount.coerceAtLeast(1L)
            } else {
                null
            }

            val createdInstId = createdInstallmentIdsByDraftId[draft.id]
            val createdCharityId = createdCharityIdsByDraftId[draft.id]
            val createdMortgageId = createdMortgageIdsByDraftId[draft.id]

            var linkedType = StatementLinkedRecordType.NONE
            var linkedId: String? = null
            var hasExplicitExistingDecision = false
            var preferredDecision = draft.decision

            when (draft.targetDestination) {
                StatementTargetDestination.INSTALLMENT -> {
                    when {
                        createdInstId != null -> {
                            linkedType = StatementLinkedRecordType.INSTALLMENT
                            linkedId = createdInstId
                            hasExplicitExistingDecision = false
                            preferredDecision = StatementItemDecision.ADD_NEW
                        }
                        draft.matchInfo is StatementMatchInfo.ExistingInstallment -> {
                            linkedType = StatementLinkedRecordType.INSTALLMENT
                            linkedId = draft.matchInfo.existing.id
                            hasExplicitExistingDecision = draft.decision == StatementItemDecision.UPDATE_EXISTING ||
                                draft.decision == StatementItemDecision.SKIP
                            preferredDecision = draft.decision
                        }
                        else -> {
                            preferredDecision = if (draft.decision == StatementItemDecision.SKIP) {
                                StatementItemDecision.SKIP
                            } else {
                                StatementItemDecision.ADD_NEW
                            }
                        }
                    }
                }

                StatementTargetDestination.CHARITY -> {
                    when {
                        createdCharityId != null -> {
                            linkedType = StatementLinkedRecordType.CHARITY
                            linkedId = createdCharityId
                            hasExplicitExistingDecision = false
                            preferredDecision = StatementItemDecision.ADD_NEW
                        }
                        draft.matchInfo is StatementMatchInfo.ExistingCharity -> {
                            linkedType = StatementLinkedRecordType.CHARITY
                            linkedId = draft.matchInfo.existing.id
                            hasExplicitExistingDecision = draft.decision == StatementItemDecision.UPDATE_EXISTING ||
                                draft.decision == StatementItemDecision.SKIP
                            preferredDecision = draft.decision
                        }
                        else -> {
                            preferredDecision = if (draft.decision == StatementItemDecision.SKIP) {
                                StatementItemDecision.SKIP
                            } else {
                                StatementItemDecision.ADD_NEW
                            }
                        }
                    }
                }

                StatementTargetDestination.MORTGAGE -> {
                    when {
                        createdMortgageId != null -> {
                            linkedType = StatementLinkedRecordType.MORTGAGE
                            linkedId = createdMortgageId
                            hasExplicitExistingDecision = false
                            preferredDecision = StatementItemDecision.ADD_NEW
                        }
                        !draft.isNewMortgageMode && !draft.mortgageTargetLoanId.isNullOrBlank() -> {
                            linkedType = StatementLinkedRecordType.MORTGAGE
                            linkedId = draft.mortgageTargetLoanId
                            hasExplicitExistingDecision = draft.decision == StatementItemDecision.UPDATE_EXISTING ||
                                draft.decision == StatementItemDecision.SKIP
                            preferredDecision = draft.decision
                        }
                        draft.matchInfo is StatementMatchInfo.ExistingMortgage -> {
                            linkedType = StatementLinkedRecordType.MORTGAGE
                            linkedId = draft.matchInfo.existing.id
                            hasExplicitExistingDecision = draft.decision == StatementItemDecision.UPDATE_EXISTING ||
                                draft.decision == StatementItemDecision.SKIP
                            preferredDecision = draft.decision
                        }
                        else -> {
                            preferredDecision = if (draft.decision == StatementItemDecision.SKIP) {
                                StatementItemDecision.SKIP
                            } else {
                                StatementItemDecision.ADD_NEW
                            }
                        }
                    }
                }

                StatementTargetDestination.DAILY_EXPENSE -> {
                    preferredDecision = if (draft.decision == StatementItemDecision.SKIP) {
                        StatementItemDecision.SKIP
                    } else {
                        StatementItemDecision.ADD_NEW
                    }
                }
            }

            val deterministicId = buildDeterministicRuleId(
                merchantKey = merchantKey,
                bankKey = bankKey,
                sourceLineKind = draft.originalKind,
                signatureTotalPeriods = signatureTotalPeriods,
                signatureAmountPerPeriod = signatureAmountPerPeriod
            )

            // 優先沿用同銀行且相容的既有規則 ID（累進 hitCount，不產生重複規則）
            val appliedExisting = draft.appliedRuleId
                ?.let { existingById[it] }
                ?.takeIf { existing ->
                    existing.merchantKey == merchantKey &&
                        existing.sourceLineKind == draft.originalKind &&
                        (existing.bankKey == bankKey || (existing.bankKey.isNotEmpty() && bankKey.isNotEmpty() &&
                            StatementReconciliationEngine.isSameBank(existing.bankKey, bankKey))) &&
                        (draft.originalKind != StatementLineKind.INSTALLMENT ||
                            existing.signatureTotalPeriods == signatureTotalPeriods)
                }
            val matchedExisting = appliedExisting
                ?: resultById[deterministicId]
                ?: existingById[deterministicId]
                ?: findBestRule(
                    rawMerchantName = rawName,
                    bankName = effectiveBankName,
                    sourceLineKind = draft.originalKind,
                    totalPeriods = signatureTotalPeriods,
                    amount = draft.amount,
                    existingRules = existingRules
                )?.takeIf { !it.isCrossBank && it.score >= 85 }?.rule

            val ruleId = matchedExisting?.id ?: deterministicId
            val trimmedTitle = draft.title.trim().take(120)
            val customTitle = if (trimmedTitle.isNotEmpty() && !trimmedTitle.equals(rawName, ignoreCase = true)) {
                trimmedTitle
            } else {
                ""
            }
            val normalizedCharityFreq = if (draft.charityKind == CharityDonationKind.ONE_TIME) {
                CharityDonationFrequency.ONE_TIME
            } else {
                draft.charityFrequency.takeIf { it != CharityDonationFrequency.ONE_TIME }
                    ?: CharityDonationFrequency.MONTHLY
            }

            resultById[ruleId] = StatementImportRule(
                id = ruleId,
                merchantKey = merchantKey,
                sampleMerchantName = rawName,
                bankKey = bankKey.take(60),
                sourceLineKind = draft.originalKind,
                signatureTotalPeriods = signatureTotalPeriods,
                signatureAmountPerPeriod = signatureAmountPerPeriod,
                targetDestination = draft.targetDestination,
                preferredDecision = preferredDecision,
                hasExplicitExistingDecision = hasExplicitExistingDecision,
                customTitle = customTitle,
                dailyCategory = DailyExpenseCategory.normalizeForStorage(draft.dailyCategory),
                subcategory = DailySubcategoryPresets.normalizeSubcategory(draft.subcategory),
                tags = DailyTagNormalizer.normalizeTags(draft.tags),
                preferredAccountId = draft.accountIdOverride?.takeIf { it.isNotBlank() }?.take(64),
                installmentCategory = InstallmentCategory.normalizeForStorage(draft.installmentCategory),
                charityKind = draft.charityKind,
                charityFrequency = normalizedCharityFreq,
                charityPaymentMethod = draft.charityPaymentMethod,
                linkedRecordType = linkedType,
                linkedRecordId = linkedId?.take(64),
                hitCount = (matchedExisting?.hitCount ?: 0) + 1,
                lastUsedAt = nowMillis,
                createdAt = matchedExisting?.createdAt ?: nowMillis,
                updatedAt = nowMillis
            )
        }

        return resultById.values.toList()
    }
}
