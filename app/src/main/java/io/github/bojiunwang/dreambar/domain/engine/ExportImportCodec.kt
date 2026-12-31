package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillMonthlyOverride
import io.github.bojiunwang.dreambar.domain.model.StatementImportRule
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementLinkedRecordType
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * 檔案層級：Domain / 資料匯出與批次匯入轉換引擎（java.time 現代化版本）
 * 套用模式：Adapter / Codec Pattern
 *
 * 為什麼這樣設計（Why）：
 * 1. 全面改用 `java.time`（`LocalDate`、`LocalDateTime`、`Instant`、`DateTimeFormatter`）。
 * 2. 自 1.1.0 基準版本起，匯出與還原統一對齊 v6 完整 JSON 備份結構（含分期、築巢房貸、愛心捐款、多元收入、
 *    一般日常支出、固定開銷範本、自訂分類與月預算），並於 1.1.2 納入多帳戶、帳戶間轉帳、子分類、
 *    專案標籤、發票號碼、已繳清卡費旗標與各分類月預算；不再相容 v1–v5 與純陣列舊備份格式。
 */
data class LedgerBackupPayload(
    val installments: List<InstallmentItem>,
    val bankSettings: List<BankSetting>,
    val mortgages: List<MortgageLoan> = emptyList(),
    val charityDonations: List<CharityDonation> = emptyList(),
    val incomeRecords: List<IncomeRecord> = emptyList(),
    val customIncomeCategories: List<String> = emptyList(),
    val dailyExpenses: List<DailyExpense> = emptyList(),
    val recurringExpenses: List<RecurringExpenseTemplate> = emptyList(),
    val customExpenseCategories: List<String> = emptyList(),
    val monthlyDailyBudget: Long? = null,
    val bookkeepingAccounts: List<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount> = emptyList(),
    val accountTransfers: List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer> = emptyList(),
    val categoryBudgets: Map<String, Long> = emptyMap(),
    val customSubcategories: Map<String, List<String>> = emptyMap(),
    val statementImportRules: List<StatementImportRule> = emptyList(),
    val fixedIncomeDateOverrides: Map<String, String> = emptyMap(),
    val scheduledBillOverrides: Map<String, ScheduledBillMonthlyOverride> = emptyMap()
)

object ExportImportCodec {

    const val BACKUP_SCHEMA_VERSION = 6

    private val ISO_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE
    private val ISO_DATETIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
    private val ICS_STAMP_FMT: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'", Locale.US).withZone(ZoneOffset.UTC)
    private val ICS_DATE_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd", Locale.US)

    /**
     * 產生可一鍵貼入 Google Sheets 的 TSV 文字（支援純數值或動態公式模式）。
     */
    fun toTsv(items: List<InstallmentItem>, includeFormulas: Boolean): String {
        val sb = StringBuilder()
        sb.appendLine("項目名稱\t銀行\t分類\t總金額\t總期數\t剩餘期數\t首期金額\t每期金額\t年利率(%)\t剩餘餘額\t帳單日\t購買日期\t備註")
        items.forEachIndexed { idx, item ->
            val rowNum = idx + 2
            val amountPerPeriodCell = if (includeFormulas && !item.hasInterest) {
                "=IF(E$rowNum>0,INT(D$rowNum/E$rowNum),0)"
            } else {
                item.amountPerPeriod.toString()
            }
            val firstPeriodCell = if (includeFormulas && !item.hasInterest) {
                "=IF(E$rowNum>0,INT(D$rowNum/E$rowNum)+MOD(D$rowNum,E$rowNum),0)"
            } else {
                item.effectiveFirstPeriodAmount.toString()
            }
            val remainingAmountCell = if (includeFormulas && !item.hasInterest) {
                "=IF(F$rowNum=E$rowNum,G$rowNum+H$rowNum*(F$rowNum-1),F$rowNum*H$rowNum)"
            } else {
                item.remainingAmount.toString()
            }
            sb.appendLine(
                listOf(
                    sanitizeCell(item.itemName),
                    sanitizeCell(item.bankName),
                    sanitizeCell(InstallmentCategory.displayLabel(item.category, isEnglish = false)),
                    item.totalAmount.toString(),
                    item.totalPeriods.toString(),
                    item.remainingPeriods.toString(),
                    firstPeriodCell,
                    amountPerPeriodCell,
                    formatRate(item.interestRate),
                    remainingAmountCell,
                    item.billingDay.toString(),
                    item.purchaseDate,
                    sanitizeCell(item.notes)
                ).joinToString("\t")
            )
        }
        return sb.toString()
    }

    /**
     * 產生帶 UTF-8 BOM 的 CSV 內容，確保 Excel 與 Google Sheets 開啟繁體中文不亂碼。
     */
    fun toCsvUtf8(items: List<InstallmentItem>): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("項目名稱,銀行,分類,總金額,總期數,剩餘期數,首期金額,每期金額,年利率(%),剩餘餘額,帳單日,購買日期,備註")
        for (item in items) {
            val cols = listOf(
                escapeCsv(item.itemName),
                escapeCsv(item.bankName),
                escapeCsv(InstallmentCategory.displayLabel(item.category, isEnglish = false)),
                item.totalAmount.toString(),
                item.totalPeriods.toString(),
                item.remainingPeriods.toString(),
                item.effectiveFirstPeriodAmount.toString(),
                item.amountPerPeriod.toString(),
                formatRate(item.interestRate),
                item.remainingAmount.toString(),
                item.billingDay.toString(),
                escapeCsv(item.purchaseDate),
                escapeCsv(item.notes)
            )
            sb.appendLine(cols.joinToString(","))
        }
        return sb.toString()
    }

    /**
     * 產生帶 UTF-8 BOM 的一般日常支出 CSV 內容，確保 Excel 與 Google Sheets 開啟繁體中文不亂碼。
     */
    fun toDailyExpensesCsvUtf8(
        expenses: List<DailyExpense>,
        isEnglish: Boolean = false
    ): String {
        val sb = StringBuilder("\uFEFF")
        if (isEnglish) {
            sb.appendLine("Date,Title,Category,Subcategory,Amount,Payment Method,Bank,Transfer Fee,Counterparty,Counterparty Bank,Tags,Invoice,Source,Notes")
        } else {
            sb.appendLine("消費日期,品項名稱,生活分類,次分類,金額,付款方式,付款銀行,轉帳手續費,收款對象,收款銀行,標籤,發票號碼,來源,備註")
        }
        val sorted = expenses.sortedWith(
            compareByDescending<DailyExpense> { it.expenseDate }
                .thenByDescending { it.updatedAt }
        )
        for (expense in sorted) {
            val methodLabel = when (expense.paymentMethod) {
                DailyPaymentMethod.CASH -> if (isEnglish) "Cash" else "現金"
                DailyPaymentMethod.CREDIT_CARD -> if (isEnglish) "Credit Card" else "信用卡"
                DailyPaymentMethod.MOBILE_PAY -> if (isEnglish) "Mobile Pay" else "行動支付"
                DailyPaymentMethod.BANK_TRANSFER -> if (isEnglish) "Bank Transfer" else "轉帳／金融卡"
            }
            val sourceLabel = if (expense.isFromRecurringTemplate) {
                if (isEnglish) "Auto Recurring" else "固定開銷自動帶入"
            } else {
                if (isEnglish) "Manual" else "手動記帳"
            }
            val cols = listOf(
                escapeCsv(expense.expenseDate),
                escapeCsv(expense.title),
                escapeCsv(DailyExpenseCategory.displayLabel(expense.category, isEnglish = isEnglish)),
                escapeCsv(expense.subcategory),
                expense.amount.toString(),
                escapeCsv(methodLabel),
                escapeCsv(if (expense.paymentMethod.supportsBankAssociation()) expense.bankName else ""),
                expense.safeTransferFee.toString(),
                escapeCsv(expense.counterpartyName),
                escapeCsv(expense.counterpartyBank),
                escapeCsv(expense.tags.joinToString(" ") { "#$it" }),
                escapeCsv(expense.invoiceNumber),
                escapeCsv(sourceLabel),
                escapeCsv(expense.notes)
            )
            sb.appendLine(cols.joinToString(","))
        }
        return sb.toString()
    }

    /**
     * 匯出完整 JSON 備份（v6 相容擴充：含分期、築巢房貸、愛心捐款、多元收入、一般日常支出、固定開銷範本、多帳戶、轉帳與分類預算）。
     */
    fun toJsonBackup(
        items: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        mortgages: List<MortgageLoan> = emptyList(),
        charityDonations: List<CharityDonation> = emptyList(),
        incomeRecords: List<IncomeRecord> = emptyList(),
        customIncomeCategories: List<String> = emptyList(),
        dailyExpenses: List<DailyExpense> = emptyList(),
        recurringExpenses: List<RecurringExpenseTemplate> = emptyList(),
        customExpenseCategories: List<String> = emptyList(),
        monthlyDailyBudget: Long? = null,
        bookkeepingAccounts: List<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount> = emptyList(),
        accountTransfers: List<io.github.bojiunwang.dreambar.domain.model.AccountTransfer> = emptyList(),
        categoryBudgets: Map<String, Long> = emptyMap(),
        customSubcategories: Map<String, List<String>> = emptyMap(),
        statementImportRules: List<StatementImportRule> = emptyList(),
        fixedIncomeDateOverrides: Map<String, String> = emptyMap(),
        scheduledBillOverrides: Map<String, ScheduledBillMonthlyOverride> = emptyMap()
    ): String {
        val root = JSONObject()
        root.put("version", BACKUP_SCHEMA_VERSION)
        root.put("exportedAt", LocalDateTime.now().format(ISO_DATETIME_FMT))

        val instArray = JSONArray()
        items.forEach { item ->
            instArray.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("itemName", item.itemName)
                    put("bankName", item.bankName)
                    put("totalAmount", item.totalAmount)
                    put("totalPeriods", item.totalPeriods)
                    put("remainingPeriods", item.remainingPeriods)
                    put("amountPerPeriod", item.amountPerPeriod)
                    put("firstPeriodAmount", item.effectiveFirstPeriodAmount)
                    put("interestRate", item.interestRate)
                    put("billingDay", item.billingDay)
                    put("purchaseDate", item.purchaseDate)
                    put("category", InstallmentCategory.normalizeForStorage(item.category))
                    put("notes", item.notes)
                    put("reminderEnabled", item.reminderEnabled)
                    if (item.lastAutoSettledCycle != null) {
                        put("lastAutoSettledCycle", item.lastAutoSettledCycle)
                    }
                }
            )
        }
        root.put("installments", instArray)

        val bankArray = JSONArray()
        bankSettings.forEach { bank ->
            bankArray.put(
                JSONObject().apply {
                    put("id", bank.id)
                    put("bankName", bank.bankName)
                    put("statementClosingDay", bank.statementClosingDay)
                    put("paymentDueDay", bank.paymentDueDay)
                }
            )
        }
        root.put("bankSettings", bankArray)

        val mortgageArray = JSONArray()
        mortgages.forEach { loan ->
            mortgageArray.put(
                JSONObject().apply {
                    put("id", loan.id)
                    put("loanName", loan.loanName)
                    put("bankName", loan.bankName)
                    put("principalAmount", loan.principalAmount)
                    put("totalMonths", loan.totalMonths)
                    put("gracePeriodMonths", loan.gracePeriodMonths)
                    put("repaymentMethod", loan.repaymentMethod.name)
                    put("startDate", loan.startDate)
                    put("paymentDay", loan.paymentDay)
                    put("initialAnnualRate", loan.initialAnnualRate)
                    put("rateSegmentsJson", MortgageJsonCodec.encodeRateSegments(loan.rateSegments))
                    put("prepaymentsJson", MortgageJsonCodec.encodePrepayments(loan.prepayments))
                    put("paymentOverridesJson", MortgageJsonCodec.encodePaymentOverrides(loan.paymentOverrides))
                    if (loan.bankActualMonthlyPayment != null) {
                        put("bankActualMonthlyPayment", loan.bankActualMonthlyPayment)
                    }
                    put("notes", loan.notes)
                    put("reminderEnabled", loan.reminderEnabled)
                }
            )
        }
        root.put("mortgages", mortgageArray)

        val charityArray = JSONArray()
        charityDonations.forEach { donation ->
            charityArray.put(
                JSONObject().apply {
                    put("id", donation.id)
                    put("organizationName", donation.organizationName)
                    put("kind", donation.kind.name)
                    put("frequency", donation.frequency.name)
                    put("amount", donation.amount)
                    put("startDate", donation.startDate)
                    put("deductionDay", donation.deductionDay)
                    put("paymentMethod", donation.paymentMethod.name)
                    put("bankName", donation.bankName)
                    put("status", donation.status.name)
                    if (!donation.pausedSince.isNullOrBlank()) {
                        put("pausedSince", donation.pausedSince)
                    }
                    put("amountHistoryJson", CharityDonationJsonCodec.encodeAmountHistory(donation.amountHistory))
                    put("pauseIntervalsJson", CharityDonationJsonCodec.encodePauseIntervals(donation.pauseIntervals))
                    put(
                        "customMonthsJson",
                        if (donation.isRecurring && donation.frequency == CharityDonationFrequency.CUSTOM_MONTHS) {
                            CharityDonationJsonCodec.encodeCustomMonths(donation.customMonths)
                        } else {
                            "[]"
                        }
                    )
                    put("reminderEnabled", donation.reminderEnabled)
                    put("notes", donation.notes)
                }
            )
        }
        root.put("charityDonations", charityArray)

        val incomeArray = JSONArray()
        incomeRecords.forEach { income ->
            incomeArray.put(
                JSONObject().apply {
                    put("id", income.id)
                    put("title", income.title)
                    put("category", IncomeCategory.normalizeForStorage(income.category))
                    put("kind", income.kind.name)
                    put("amount", income.amount)
                    put("receivedDate", income.receivedDate)
                    put("active", income.active)
                    put("notes", income.notes)
                    if (income.accountId.isNotBlank()) put("accountId", income.accountId)
                    if (income.counterpartyName.isNotBlank()) put("counterpartyName", income.counterpartyName.trim().take(60))
                    if (income.counterpartyBank.isNotBlank()) put("counterpartyBank", income.counterpartyBank.trim().take(60))
                }
            )
        }
        root.put("incomeRecords", incomeArray)

        val customIncomeCatArray = JSONArray()
        customIncomeCategories
            .map { it.trim().take(IncomeCategory.MAX_CATEGORY_LENGTH) }
            .filter { it.isNotEmpty() && IncomeCategory.isCustom(it) }
            .distinctBy { it.lowercase() }
            .forEach { customIncomeCatArray.put(it) }
        root.put("customIncomeCategories", customIncomeCatArray)

        val dailyExpenseArray = JSONArray()
        dailyExpenses.forEach { exp ->
            dailyExpenseArray.put(
                JSONObject().apply {
                    put("id", exp.id)
                    put("title", exp.title)
                    put("amount", exp.amount)
                    put("category", DailyExpenseCategory.normalizeForStorage(exp.category))
                    put("paymentMethod", exp.paymentMethod.name)
                    put("bankName", if (exp.paymentMethod.supportsBankAssociation()) exp.bankName else "")
                    put("expenseDate", exp.expenseDate)
                    put("notes", exp.notes)
                    if (exp.accountId.isNotBlank()) put("accountId", exp.accountId)
                    if (exp.subcategory.isNotBlank()) put("subcategory", exp.subcategory)
                    if (exp.tags.isNotEmpty()) {
                        put("tagsJson", io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.encodeTagsJson(exp.tags))
                    }
                    if (exp.invoiceNumber.isNotBlank()) put("invoiceNumber", exp.invoiceNumber)
                    if (exp.paymentMethod == DailyPaymentMethod.CREDIT_CARD && exp.cardBillSettled) {
                        put("cardBillSettled", true)
                    }
                    if (exp.paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
                        FinancialSummaryCalculator.normalizeBillingCycle(exp.billingCycle)?.let {
                            put("billingCycle", it)
                        }
                    }
                    if (exp.safeTransferFee > 0L) put("transferFee", exp.safeTransferFee)
                    if (exp.counterpartyName.isNotBlank()) put("counterpartyName", exp.counterpartyName.trim().take(60))
                    if (exp.counterpartyBank.isNotBlank()) put("counterpartyBank", exp.counterpartyBank.trim().take(60))
                    if (!exp.recurringTemplateId.isNullOrBlank()) {
                        put("recurringTemplateId", exp.recurringTemplateId)
                    }
                    if (!exp.generatedCycle.isNullOrBlank()) {
                        put("generatedCycle", exp.generatedCycle)
                    }
                }
            )
        }
        root.put("dailyExpenses", dailyExpenseArray)

        val recurringExpenseArray = JSONArray()
        recurringExpenses.forEach { tmpl ->
            recurringExpenseArray.put(
                JSONObject().apply {
                    put("id", tmpl.id)
                    put("title", tmpl.title)
                    put("amount", tmpl.amount)
                    put("category", DailyExpenseCategory.normalizeForStorage(tmpl.category))
                    put("paymentMethod", tmpl.paymentMethod.name)
                    put("bankName", if (tmpl.paymentMethod == DailyPaymentMethod.CREDIT_CARD) tmpl.bankName else "")
                    put("dayOfMonth", tmpl.dayOfMonth)
                    put("startDate", tmpl.startDate)
                    put("active", tmpl.active)
                    put("notes", tmpl.notes)
                    if (!tmpl.lastGeneratedCycle.isNullOrBlank()) {
                        put("lastGeneratedCycle", tmpl.lastGeneratedCycle)
                    }
                }
            )
        }
        root.put("recurringExpenses", recurringExpenseArray)

        val customExpenseCatArray = JSONArray()
        customExpenseCategories
            .map { it.trim().take(DailyExpenseCategory.MAX_CATEGORY_LENGTH) }
            .filter { it.isNotEmpty() && DailyExpenseCategory.isCustom(it) }
            .distinctBy { it.lowercase() }
            .forEach { customExpenseCatArray.put(it) }
        root.put("customExpenseCategories", customExpenseCatArray)

        monthlyDailyBudget?.takeIf { it > 0L }?.let { root.put("monthlyDailyBudget", it) }

        if (bookkeepingAccounts.isNotEmpty()) {
            val accArray = JSONArray()
            bookkeepingAccounts.forEach { acc ->
                accArray.put(
                    JSONObject().apply {
                        put("id", acc.id)
                        put("name", acc.name)
                        put("type", acc.type.name)
                        put("initialBalance", acc.initialBalance)
                        put("linkedBankName", acc.linkedBankName)
                        put("includeInNetWorth", acc.includeInNetWorth)
                        put("active", acc.active)
                        put("sortOrder", acc.sortOrder)
                    }
                )
            }
            root.put("bookkeepingAccounts", accArray)
        }

        if (accountTransfers.isNotEmpty()) {
            val trArray = JSONArray()
            accountTransfers.forEach { tr ->
                trArray.put(
                    JSONObject().apply {
                        put("id", tr.id)
                        put("fromAccountId", tr.fromAccountId)
                        put("toAccountId", tr.toAccountId)
                        put("amount", tr.amount)
                        put("fee", tr.fee)
                        put("transferDate", tr.transferDate)
                        put("tagsJson", io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.encodeTagsJson(tr.tags))
                        put("notes", tr.notes)
                    }
                )
            }
            root.put("accountTransfers", trArray)
        }

        if (categoryBudgets.isNotEmpty()) {
            val budgetsObj = JSONObject()
            categoryBudgets.forEach { (k, v) ->
                if (v > 0L) budgetsObj.put(DailyExpenseCategory.normalizeForStorage(k), v)
            }
            root.put("categoryBudgets", budgetsObj)
        }

        if (customSubcategories.isNotEmpty()) {
            val subObj = JSONObject()
            customSubcategories.forEach { (k, list) ->
                if (list.isNotEmpty()) {
                    subObj.put(DailyExpenseCategory.normalizeForStorage(k), JSONArray().apply { list.forEach { put(it) } })
                }
            }
            root.put("customSubcategories", subObj)
        }

        if (fixedIncomeDateOverrides.isNotEmpty()) {
            val overridesObj = JSONObject()
            fixedIncomeDateOverrides.forEach { (k, v) ->
                if (k.contains("|") && DailyExpenseEngine.parseLocalDate(v) != null) {
                    overridesObj.put(k, v.take(10))
                }
            }
            if (overridesObj.length() > 0) {
                root.put("fixedIncomeDateOverrides", overridesObj)
            }
        }

        if (scheduledBillOverrides.isNotEmpty()) {
            val billOverridesObj = JSONObject()
            scheduledBillOverrides.forEach { (k, ov) ->
                val parts = k.trim().split("|")
                val validKey = parts.size == 3 &&
                    ScheduledBillKind.entries.any { it.name == parts[0] } &&
                    parts[1].isNotBlank() &&
                    DailyExpenseEngine.parseYearMonth(parts[2]) != null
                if (validKey && !ov.isEmpty) {
                    billOverridesObj.put(
                        k.trim(),
                        JSONObject().apply {
                            ov.overrideDateIso?.trim()?.take(10)?.takeIf {
                                DailyExpenseEngine.parseLocalDate(it) != null
                            }?.let { put("overrideDateIso", it) }
                            ov.overrideAmount?.takeIf { it in 1L..DailyExpenseEngine.MAX_AMOUNT }?.let { put("overrideAmount", it) }
                            ov.overrideAccountId?.trim()?.take(64)?.ifEmpty { null }
                                ?.let { put("overrideAccountId", it) }
                            ov.overrideNote?.trim()?.take(200)?.ifEmpty { null }
                                ?.let { put("overrideNote", it) }
                            if (ov.skipped) put("skipped", true)
                        }
                    )
                }
            }
            if (billOverridesObj.length() > 0) {
                root.put("scheduledBillOverrides", billOverridesObj)
            }
        }

        if (statementImportRules.isNotEmpty()) {
            val ruleArray = JSONArray()
            statementImportRules.forEach { rule ->
                ruleArray.put(
                    JSONObject().apply {
                        put("id", rule.id)
                        put("merchantKey", rule.merchantKey)
                        put("sampleMerchantName", rule.sampleMerchantName)
                        put("bankKey", rule.bankKey)
                        put("sourceLineKind", rule.sourceLineKind.name)
                        rule.signatureTotalPeriods?.let { put("signatureTotalPeriods", it) }
                        rule.signatureAmountPerPeriod?.let { put("signatureAmountPerPeriod", it) }
                        put("targetDestination", rule.targetDestination.name)
                        put("preferredDecision", rule.preferredDecision.name)
                        put("hasExplicitExistingDecision", rule.hasExplicitExistingDecision)
                        put("customTitle", rule.customTitle)
                        put("dailyCategory", rule.dailyCategory)
                        put("subcategory", rule.subcategory)
                        put("tagsJson", io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer.encodeTagsJson(rule.tags))
                        rule.preferredAccountId?.let { put("preferredAccountId", it) }
                        put("installmentCategory", rule.installmentCategory)
                        put("charityKind", rule.charityKind.name)
                        put("charityFrequency", rule.charityFrequency.name)
                        put("charityPaymentMethod", rule.charityPaymentMethod.name)
                        put("linkedRecordType", rule.linkedRecordType.name)
                        rule.linkedRecordId?.let { put("linkedRecordId", it) }
                        put("hitCount", rule.hitCount)
                        put("lastUsedAt", rule.lastUsedAt)
                    }
                )
            }
            root.put("statementImportRules", ruleArray)
        }

        return root.toString(2)
    }

    /**
     * 還原完整 JSON 備份（自 1.1.0 基準版本起嚴格限定 v6 物件格式，拒絕舊版 v1–v5 與純陣列格式）。
     */
    fun parseJsonBackup(rawJson: String): Result<LedgerBackupPayload> = runCatching {
        val trimmed = rawJson.trim()
        require(trimmed.startsWith("{")) {
            "Unsupported backup format: only v$BACKUP_SCHEMA_VERSION JSON object backup is supported."
        }
        val root = JSONObject(trimmed)
        val version = root.optInt("version", -1)
        require(version == BACKUP_SCHEMA_VERSION) {
            "Unsupported backup version ($version): only v$BACKUP_SCHEMA_VERSION baseline backup is supported."
        }

        val now = System.currentTimeMillis()
        val todayStr = LocalDate.now().format(ISO_DATE_FMT)

        val installments = mutableListOf<InstallmentItem>()
        val bankSettings = mutableListOf<BankSetting>()
        val mortgages = mutableListOf<MortgageLoan>()
        val charityDonations = mutableListOf<CharityDonation>()
        val incomeRecords = mutableListOf<IncomeRecord>()
        val customIncomeCategories = mutableListOf<String>()
        val dailyExpenses = mutableListOf<DailyExpense>()
        val recurringExpenses = mutableListOf<RecurringExpenseTemplate>()
        val customExpenseCategories = mutableListOf<String>()
        var monthlyDailyBudget: Long? = null

        root.optJSONArray("installments")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("itemName", "").trim()
                val bank = obj.optString("bankName", "").trim()
                if (name.isEmpty() || bank.isEmpty()) continue
                val totalAmount = obj.optLong("totalAmount", 0L).coerceAtLeast(1L)
                val totalPeriods = obj.optInt("totalPeriods", 1).coerceIn(1, 360)
                val remaining = obj.optInt("remainingPeriods", totalPeriods).coerceIn(0, totalPeriods)
                val interestRate = obj.optDouble("interestRate", 0.0)
                    .let { if (it.isNaN() || it.isInfinite()) 0.0 else it.coerceIn(0.0, 100.0) }
                val fallbackSchedule = InstallmentCalculator.calculate(totalAmount, totalPeriods, interestRate)
                val perPeriod = if (obj.has("amountPerPeriod")) {
                    obj.optLong("amountPerPeriod", fallbackSchedule.regularPeriodAmount).coerceAtLeast(0L)
                } else {
                    fallbackSchedule.regularPeriodAmount
                }
                val firstPeriod = if (obj.has("firstPeriodAmount")) {
                    obj.optLong("firstPeriodAmount", perPeriod).coerceAtLeast(0L)
                } else {
                    if (perPeriod == fallbackSchedule.regularPeriodAmount) {
                        fallbackSchedule.firstPeriodAmount
                    } else {
                        perPeriod
                    }
                }
                val billingDay = obj.optInt("billingDay", 15).coerceIn(1, 31)
                val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                    ?: "inst_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                installments.add(
                    InstallmentItem(
                        id = id,
                        itemName = name.take(120),
                        bankName = bank.take(60),
                        totalAmount = totalAmount,
                        totalPeriods = totalPeriods,
                        remainingPeriods = remaining,
                        amountPerPeriod = perPeriod,
                        firstPeriodAmount = firstPeriod,
                        interestRate = interestRate,
                        billingDay = billingDay,
                        purchaseDate = obj.optString("purchaseDate", todayStr).ifBlank { todayStr }.take(20),
                        category = InstallmentCategory.normalizeForStorage(obj.optString("category", "OTHER")),
                        notes = obj.optString("notes", "").take(500),
                        reminderEnabled = obj.optBoolean("reminderEnabled", true),
                        lastAutoSettledCycle = obj.optString("lastAutoSettledCycle", "").ifBlank { null },
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        }
        root.optJSONArray("bankSettings")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val bankName = obj.optString("bankName", "").trim()
                    if (bankName.isEmpty()) continue
                    val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                        ?: "bank_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    bankSettings.add(
                        BankSetting(
                            id = id,
                            bankName = bankName.take(60),
                            statementClosingDay = obj.optInt("statementClosingDay", 15).coerceIn(1, 31),
                            paymentDueDay = obj.optInt("paymentDueDay", 28).coerceIn(1, 31),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
            root.optJSONArray("mortgages")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val loanName = obj.optString("loanName", "").trim()
                    val bankName = obj.optString("bankName", "").trim()
                    if (loanName.isEmpty() || bankName.isEmpty()) continue
                    val totalMonths = obj.optInt("totalMonths", 360)
                        .coerceIn(MortgageAmortizationEngine.MIN_MONTHS, MortgageAmortizationEngine.MAX_MONTHS)
                    val graceMonths = obj.optInt("gracePeriodMonths", 0)
                        .coerceIn(0, (totalMonths - 1).coerceAtLeast(0))
                    val method = MortgageRepaymentMethod.entries.firstOrNull {
                        it.name == obj.optString("repaymentMethod", MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT.name)
                    } ?: MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT
                    val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                        ?: "mort_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    val bankActual = if (obj.has("bankActualMonthlyPayment") && !obj.isNull("bankActualMonthlyPayment")) {
                        obj.optLong("bankActualMonthlyPayment", 0L).takeIf { it > 0L }
                    } else {
                        null
                    }
                    mortgages.add(
                        MortgageLoan(
                            id = id,
                            loanName = loanName.take(120),
                            bankName = bankName.take(60),
                            principalAmount = obj.optLong("principalAmount", 1_000_000L)
                                .coerceIn(1L, MortgageAmortizationEngine.MAX_PRINCIPAL),
                            totalMonths = totalMonths,
                            gracePeriodMonths = graceMonths,
                            repaymentMethod = method,
                            startDate = obj.optString("startDate", todayStr).ifBlank { todayStr }.take(20),
                            paymentDay = obj.optInt("paymentDay", 15).coerceIn(1, 31),
                            initialAnnualRate = obj.optDouble("initialAnnualRate", 2.0)
                                .let { if (it.isNaN() || it.isInfinite()) 2.0 else it.coerceIn(0.0, 30.0) },
                            rateSegments = MortgageJsonCodec.decodeRateSegments(obj.optString("rateSegmentsJson", "[]")),
                            prepayments = MortgageJsonCodec.decodePrepayments(obj.optString("prepaymentsJson", "[]")),
                            paymentOverrides = MortgageJsonCodec.decodePaymentOverrides(obj.optString("paymentOverridesJson", "[]")),
                            bankActualMonthlyPayment = bankActual,
                            notes = obj.optString("notes", "").take(500),
                            reminderEnabled = obj.optBoolean("reminderEnabled", true),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
            root.optJSONArray("charityDonations")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val orgName = obj.optString("organizationName", "").trim()
                    if (orgName.isEmpty()) continue
                    val kind = CharityDonationKind.entries.firstOrNull {
                        it.name == obj.optString("kind", CharityDonationKind.RECURRING.name)
                    } ?: CharityDonationKind.RECURRING
                    val parsedFreq = CharityDonationFrequency.entries.firstOrNull {
                        it.name == obj.optString("frequency", CharityDonationFrequency.MONTHLY.name)
                    } ?: if (kind == CharityDonationKind.ONE_TIME) {
                        CharityDonationFrequency.ONE_TIME
                    } else {
                        CharityDonationFrequency.MONTHLY
                    }
                    val paymentMethod = CharityPaymentMethod.entries.firstOrNull {
                        it.name == obj.optString("paymentMethod", CharityPaymentMethod.CREDIT_CARD.name)
                    } ?: CharityPaymentMethod.CREDIT_CARD
                    val parsedStatus = CharityDonationStatus.entries.firstOrNull {
                        it.name == obj.optString("status", CharityDonationStatus.ACTIVE.name)
                    } ?: if (kind == CharityDonationKind.ONE_TIME) {
                        CharityDonationStatus.COMPLETED
                    } else {
                        CharityDonationStatus.ACTIVE
                    }
                    val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                        ?: "char_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    charityDonations.add(
                        CharityDonation(
                            id = id,
                            organizationName = orgName.take(120),
                            kind = kind,
                            frequency = if (kind == CharityDonationKind.ONE_TIME) {
                                CharityDonationFrequency.ONE_TIME
                            } else if (parsedFreq == CharityDonationFrequency.ONE_TIME) {
                                CharityDonationFrequency.MONTHLY
                            } else {
                                parsedFreq
                            },
                            amount = obj.optLong("amount", 500L).coerceIn(1L, CharityDonationEngine.MAX_AMOUNT),
                            startDate = obj.optString("startDate", todayStr).ifBlank { todayStr }.take(20),
                            deductionDay = obj.optInt("deductionDay", 15).coerceIn(1, 31),
                            paymentMethod = paymentMethod,
                            bankName = obj.optString("bankName", "").trim().take(60),
                            status = if (kind == CharityDonationKind.ONE_TIME) {
                                CharityDonationStatus.COMPLETED
                            } else if (parsedStatus == CharityDonationStatus.COMPLETED) {
                                CharityDonationStatus.ACTIVE
                            } else {
                                parsedStatus
                            },
                            pausedSince = obj.optString("pausedSince", "").trim().take(20).ifEmpty { null },
                            amountHistory = CharityDonationJsonCodec.decodeAmountHistory(obj.optString("amountHistoryJson", "[]")),
                            pauseIntervals = CharityDonationJsonCodec.decodePauseIntervals(obj.optString("pauseIntervalsJson", "[]")),
                            customMonths = if (kind == CharityDonationKind.RECURRING && parsedFreq == CharityDonationFrequency.CUSTOM_MONTHS) {
                                CharityDonationJsonCodec.decodeCustomMonths(obj.optString("customMonthsJson", "[]"))
                            } else {
                                emptyList()
                            },
                            reminderEnabled = obj.optBoolean("reminderEnabled", true),
                            notes = obj.optString("notes", "").take(500),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
            root.optJSONArray("incomeRecords")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val amount = obj.optLong("amount", 0L)
                    if (amount <= 0L) continue
                    val normalizedCategory = IncomeCategory.normalizeForStorage(
                        obj.optString("category", IncomeCategory.OTHER.name)
                    )
                    val title = obj.optString("title", "").trim().take(120)
                        .ifEmpty { IncomeCategory.displayLabel(normalizedCategory, isEnglish = false) }
                    val kind = IncomeKind.entries.firstOrNull {
                        it.name == obj.optString("kind", IncomeKind.FIXED_MONTHLY.name)
                    } ?: IncomeKind.FIXED_MONTHLY
                    val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                        ?: "inc_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    incomeRecords.add(
                        IncomeRecord(
                            id = id,
                            title = title,
                            category = normalizedCategory,
                            kind = kind,
                            amount = amount.coerceIn(1L, IncomeEngine.MAX_AMOUNT),
                            receivedDate = obj.optString("receivedDate", todayStr).ifBlank { todayStr }.take(20),
                            active = obj.optBoolean("active", true),
                            notes = obj.optString("notes", "").take(500),
                            accountId = obj.optString("accountId", "").trim().take(128),
                            counterpartyName = obj.safeOptString("counterpartyName").trim().take(60),
                            counterpartyBank = obj.safeOptString("counterpartyBank").trim().take(60),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
            root.optJSONArray("customIncomeCategories")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val cat = arr.optString(i, "").trim().take(IncomeCategory.MAX_CATEGORY_LENGTH)
                    if (cat.isNotEmpty() && IncomeCategory.isCustom(cat)) {
                        customIncomeCategories.add(cat)
                    }
                }
            }
            root.optJSONArray("dailyExpenses")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val amount = obj.optLong("amount", 0L)
                    if (amount == 0L) continue
                    val normalizedCategory = DailyExpenseCategory.normalizeForStorage(
                        obj.optString("category", DailyExpenseCategory.OTHER.name)
                    )
                    val title = obj.optString("title", "").trim().take(120)
                        .ifEmpty { DailyExpenseCategory.displayLabel(normalizedCategory, isEnglish = false) }
                    val paymentMethod = DailyPaymentMethod.entries.firstOrNull {
                        it.name == obj.optString("paymentMethod", DailyPaymentMethod.CASH.name)
                    } ?: DailyPaymentMethod.CASH
                    val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                        ?: "dexp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    val safeAmount = DailyExpenseEngine.sanitizeSignedAmount(amount)
                    val safeFee = if (safeAmount > 0L && paymentMethod.supportsExternalTransfer()) {
                        obj.optLong("transferFee", 0L).coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT)
                    } else {
                        0L
                    }
                    dailyExpenses.add(
                        DailyExpense(
                            id = id,
                            title = title,
                            amount = safeAmount,
                            category = normalizedCategory,
                            paymentMethod = paymentMethod,
                            bankName = if (paymentMethod.supportsBankAssociation()) {
                                obj.optString("bankName", "").trim().take(60)
                            } else {
                                ""
                            },
                            expenseDate = obj.optString("expenseDate", todayStr).ifBlank { todayStr }.take(20),
                            notes = obj.optString("notes", "").take(500),
                            recurringTemplateId = obj.safeOptString("recurringTemplateId").trim().take(128).ifEmpty { null },
                            generatedCycle = obj.safeOptString("generatedCycle").trim().take(20).ifEmpty { null },
                            accountId = obj.safeOptString("accountId").trim().take(128),
                            subcategory = io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets
                                .normalizeSubcategory(obj.safeOptString("subcategory")),
                            tags = io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer
                                .decodeTagsJson(obj.safeOptString("tagsJson", "[]")),
                            invoiceNumber = obj.safeOptString("invoiceNumber").trim().uppercase().take(16),
                            cardBillSettled = paymentMethod == DailyPaymentMethod.CREDIT_CARD && obj.optBoolean("cardBillSettled", false),
                            billingCycle = if (paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
                                FinancialSummaryCalculator.normalizeBillingCycle(obj.safeOptString("billingCycle"))
                            } else {
                                null
                            },
                            transferFee = safeFee,
                            counterpartyName = obj.safeOptString("counterpartyName").trim().take(60),
                            counterpartyBank = obj.safeOptString("counterpartyBank").trim().take(60),
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
            root.optJSONArray("recurringExpenses")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val amount = obj.optLong("amount", 0L)
                    if (amount <= 0L) continue
                    val normalizedCategory = DailyExpenseCategory.normalizeForStorage(
                        obj.optString("category", DailyExpenseCategory.HOUSING_BILLS.name)
                    )
                    val title = obj.optString("title", "").trim().take(120)
                        .ifEmpty { DailyExpenseCategory.displayLabel(normalizedCategory, isEnglish = false) }
                    val paymentMethod = DailyPaymentMethod.entries.firstOrNull {
                        it.name == obj.optString("paymentMethod", DailyPaymentMethod.BANK_TRANSFER.name)
                    } ?: DailyPaymentMethod.BANK_TRANSFER
                    val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                        ?: "rexp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                    recurringExpenses.add(
                        RecurringExpenseTemplate(
                            id = id,
                            title = title,
                            amount = amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
                            category = normalizedCategory,
                            paymentMethod = paymentMethod,
                            bankName = if (paymentMethod.supportsBankAssociation()) {
                                obj.optString("bankName", "").trim().take(60)
                            } else {
                                ""
                            },
                            dayOfMonth = obj.optInt("dayOfMonth", 1).coerceIn(1, 31),
                            startDate = obj.optString("startDate", todayStr).ifBlank { todayStr }.take(20),
                            active = obj.optBoolean("active", true),
                            notes = obj.optString("notes", "").take(500),
                            lastGeneratedCycle = obj.optString("lastGeneratedCycle", "").trim().take(20).ifEmpty { null },
                            createdAt = now,
                            updatedAt = now
                        )
                    )
                }
            }
            root.optJSONArray("customExpenseCategories")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val cat = arr.optString(i, "").trim().take(DailyExpenseCategory.MAX_CATEGORY_LENGTH)
                    if (cat.isNotEmpty() && DailyExpenseCategory.isCustom(cat)) {
                        customExpenseCategories.add(cat)
                    }
                }
            }
        if (root.has("monthlyDailyBudget") && !root.isNull("monthlyDailyBudget")) {
            monthlyDailyBudget = root.optLong("monthlyDailyBudget", 0L).takeIf { it > 0L }
        }

        val bookkeepingAccounts = mutableListOf<io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount>()
        root.optJSONArray("bookkeepingAccounts")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim().take(60)
                if (name.isEmpty()) continue
                val accType = io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.entries
                    .firstOrNull { it.name == obj.optString("type", "CASH") }
                    ?: io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.CASH
                val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                    ?: "acc_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                bookkeepingAccounts.add(
                    io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount(
                        id = id,
                        name = name,
                        type = accType,
                        initialBalance = obj.optLong("initialBalance", 0L)
                            .coerceIn(-AccountBalanceEngine.MAX_BALANCE_ABS, AccountBalanceEngine.MAX_BALANCE_ABS),
                        linkedBankName = obj.safeOptString("linkedBankName").trim().take(60),
                        includeInNetWorth = obj.optBoolean("includeInNetWorth", true),
                        active = obj.optBoolean("active", true),
                        sortOrder = obj.optInt("sortOrder", i).coerceIn(0, 999),
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        }

        val accountTransfers = mutableListOf<io.github.bojiunwang.dreambar.domain.model.AccountTransfer>()
        root.optJSONArray("accountTransfers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val fromId = obj.optString("fromAccountId", "").trim().take(128)
                val toId = obj.optString("toAccountId", "").trim().take(128)
                val amount = obj.optLong("amount", 0L)
                if (fromId.isEmpty() || toId.isEmpty() || fromId == toId || amount <= 0L) continue
                val id = obj.optString("id", "").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                    ?: "tr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                accountTransfers.add(
                    io.github.bojiunwang.dreambar.domain.model.AccountTransfer(
                        id = id,
                        fromAccountId = fromId,
                        toAccountId = toId,
                        amount = amount.coerceIn(1L, DailyExpenseEngine.MAX_AMOUNT),
                        fee = obj.optLong("fee", 0L).coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT),
                        transferDate = obj.optString("transferDate", todayStr).ifBlank { todayStr }.take(20),
                        tags = io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer
                            .decodeTagsJson(obj.optString("tagsJson", "[]")),
                        notes = obj.optString("notes", "").take(500),
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        }

        val categoryBudgets = LinkedHashMap<String, Long>()
        root.optJSONObject("categoryBudgets")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = obj.optLong(k, 0L)
                if (v > 0L) categoryBudgets[DailyExpenseCategory.normalizeForStorage(k)] = v
            }
        }

        val customSubcategories = LinkedHashMap<String, List<String>>()
        root.optJSONObject("customSubcategories")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val arr = obj.optJSONArray(k) ?: continue
                val subs = buildList {
                    for (i in 0 until arr.length()) {
                        val s = io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets
                            .normalizeSubcategory(arr.optString(i, ""))
                        if (s.isNotEmpty()) add(s)
                    }
                }.distinctBy { it.lowercase() }
                if (subs.isNotEmpty()) customSubcategories[DailyExpenseCategory.normalizeForStorage(k)] = subs
            }
        }

        val fixedIncomeDateOverrides = LinkedHashMap<String, String>()
        root.optJSONObject("fixedIncomeDateOverrides")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next().trim()
                val v = obj.optString(k, "").trim().take(10)
                val parts = k.split("|")
                if (parts.size == 2 &&
                    parts[0].isNotBlank() &&
                    DailyExpenseEngine.parseYearMonth(parts[1]) != null &&
                    DailyExpenseEngine.parseLocalDate(v) != null
                ) {
                    fixedIncomeDateOverrides[k] = v
                }
            }
        }

        val scheduledBillOverrides = LinkedHashMap<String, ScheduledBillMonthlyOverride>()
        root.optJSONObject("scheduledBillOverrides")?.let { obj ->
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next().trim()
                val parts = k.split("|")
                val validKey = parts.size == 3 &&
                    ScheduledBillKind.entries.any { it.name == parts[0] } &&
                    parts[1].isNotBlank() &&
                    DailyExpenseEngine.parseYearMonth(parts[2]) != null
                if (!validKey) continue
                val itemObj = obj.optJSONObject(k) ?: continue
                val parsed = ScheduledBillMonthlyOverride(
                    overrideDateIso = itemObj.safeOptString("overrideDateIso").trim().take(10).takeIf {
                        DailyExpenseEngine.parseLocalDate(it) != null
                    },
                    overrideAmount = if (itemObj.has("overrideAmount") && !itemObj.isNull("overrideAmount")) {
                        itemObj.optLong("overrideAmount", -1L).takeIf { it in 1L..DailyExpenseEngine.MAX_AMOUNT }
                    } else {
                        null
                    },
                    overrideAccountId = itemObj.safeOptString("overrideAccountId").trim().take(64).ifEmpty { null },
                    overrideNote = itemObj.safeOptString("overrideNote").trim().take(200).ifEmpty { null },
                    skipped = itemObj.optBoolean("skipped", false)
                )
                if (!parsed.isEmpty) {
                    scheduledBillOverrides[k] = parsed
                }
            }
        }

        val statementImportRules = mutableListOf<StatementImportRule>()
        root.optJSONArray("statementImportRules")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val merchantKey = obj.safeOptString("merchantKey").trim().take(80)
                val sampleName = obj.safeOptString("sampleMerchantName").trim().take(120)
                if (merchantKey.isEmpty() && sampleName.isEmpty()) continue
                val id = obj.safeOptString("id").takeIf { it.matches(Regex("^[a-zA-Z0-9_\\-]+$")) }
                    ?: "rule_${UUID.randomUUID().toString().replace("-", "").take(12)}"
                val sourceKind = StatementLineKind.entries.firstOrNull {
                    it.name == obj.safeOptString("sourceLineKind", StatementLineKind.SINGLE.name)
                } ?: StatementLineKind.SINGLE
                val targetDest = StatementTargetDestination.entries.firstOrNull {
                    it.name == obj.safeOptString("targetDestination", StatementTargetDestination.DAILY_EXPENSE.name)
                } ?: StatementTargetDestination.DAILY_EXPENSE
                val prefDecision = StatementItemDecision.entries.firstOrNull {
                    it.name == obj.safeOptString("preferredDecision", StatementItemDecision.ADD_NEW.name)
                } ?: StatementItemDecision.ADD_NEW
                val cKind = CharityDonationKind.entries.firstOrNull {
                    it.name == obj.safeOptString("charityKind", CharityDonationKind.RECURRING.name)
                } ?: CharityDonationKind.RECURRING
                val cFreq = CharityDonationFrequency.entries.firstOrNull {
                    it.name == obj.safeOptString("charityFrequency", CharityDonationFrequency.MONTHLY.name)
                } ?: CharityDonationFrequency.MONTHLY
                val cMethod = CharityPaymentMethod.entries.firstOrNull {
                    it.name == obj.safeOptString("charityPaymentMethod", CharityPaymentMethod.CREDIT_CARD.name)
                } ?: CharityPaymentMethod.CREDIT_CARD
                val linkedType = StatementLinkedRecordType.entries.firstOrNull {
                    it.name == obj.safeOptString("linkedRecordType", StatementLinkedRecordType.NONE.name)
                } ?: StatementLinkedRecordType.NONE
                statementImportRules.add(
                    StatementImportRule(
                        id = id,
                        merchantKey = merchantKey.ifEmpty { StatementLearningEngine.buildMerchantKey(sampleName) },
                        sampleMerchantName = sampleName.ifEmpty { merchantKey },
                        bankKey = obj.safeOptString("bankKey").trim().take(60),
                        sourceLineKind = sourceKind,
                        signatureTotalPeriods = if (obj.has("signatureTotalPeriods") && !obj.isNull("signatureTotalPeriods")) {
                            obj.optInt("signatureTotalPeriods", 0).takeIf { it in 2..360 }
                        } else null,
                        signatureAmountPerPeriod = if (obj.has("signatureAmountPerPeriod") && !obj.isNull("signatureAmountPerPeriod")) {
                            obj.optLong("signatureAmountPerPeriod", 0L).takeIf { it > 0L }
                        } else null,
                        targetDestination = targetDest,
                        preferredDecision = prefDecision,
                        hasExplicitExistingDecision = obj.optBoolean("hasExplicitExistingDecision", false),
                        customTitle = obj.safeOptString("customTitle").trim().take(120),
                        dailyCategory = DailyExpenseCategory.normalizeForStorage(obj.safeOptString("dailyCategory")),
                        subcategory = io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets
                            .normalizeSubcategory(obj.safeOptString("subcategory")),
                        tags = io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer
                            .decodeTagsJson(obj.safeOptString("tagsJson", "[]")),
                        preferredAccountId = obj.safeOptString("preferredAccountId").trim().take(64).ifEmpty { null },
                        installmentCategory = InstallmentCategory.normalizeForStorage(obj.safeOptString("installmentCategory")),
                        charityKind = cKind,
                        charityFrequency = cFreq,
                        charityPaymentMethod = cMethod,
                        linkedRecordType = linkedType,
                        linkedRecordId = obj.safeOptString("linkedRecordId").trim().take(64).ifEmpty { null },
                        hitCount = obj.optInt("hitCount", 1).coerceIn(1, 100_000),
                        lastUsedAt = obj.optLong("lastUsedAt", now).coerceAtLeast(0L),
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
        }

        LedgerBackupPayload(
            installments = installments,
            bankSettings = bankSettings,
            mortgages = mortgages,
            charityDonations = charityDonations,
            incomeRecords = incomeRecords,
            customIncomeCategories = customIncomeCategories.distinctBy { it.lowercase() },
            dailyExpenses = dailyExpenses,
            recurringExpenses = recurringExpenses,
            customExpenseCategories = customExpenseCategories.distinctBy { it.lowercase() },
            monthlyDailyBudget = monthlyDailyBudget,
            bookkeepingAccounts = bookkeepingAccounts,
            accountTransfers = accountTransfers,
            categoryBudgets = categoryBudgets,
            customSubcategories = customSubcategories,
            statementImportRules = statementImportRules,
            fixedIncomeDateOverrides = fixedIncomeDateOverrides,
            scheduledBillOverrides = scheduledBillOverrides
        )
    }

    /**
     * 解析使用者從試算表多列貼上之 TSV 或 CSV 批次匯入資料，並自動計算首期與其餘各期金額。
     */
    fun parseBatchPaste(rawText: String): List<InstallmentItem> {
        val lines = rawText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        val todayStr = LocalDate.now().format(ISO_DATE_FMT)

        val results = mutableListOf<InstallmentItem>()
        for (line in lines) {
            val cols = if (line.contains("\t")) line.split("\t") else line.split(",")
            if (cols.size < 4) continue
            val first = cols[0].trim().removeSurrounding("\"")
            if (first.equals("項目名稱", true) || first.equals("itemName", true) || first.equals("項目", true)) {
                continue
            }
            val bank = cols[1].trim().removeSurrounding("\"")
            if (first.isBlank() || bank.isBlank()) continue

            val col2Num = cols[2].replace(Regex("[^0-9]"), "").toLongOrNull()
            val parsedRow = if (col2Num == null && cols.size >= 6) {
                val cat = InstallmentCategory.normalizeForStorage(cols[2].removeSurrounding("\""))
                val amt = cols[3].replace(Regex("[^0-9]"), "").toLongOrNull() ?: continue
                val totP = cols[4].replace(Regex("[^0-9]"), "").toIntOrNull()?.coerceIn(1, 360) ?: 1
                val remP = cols[5].replace(Regex("[^0-9]"), "").toIntOrNull()?.coerceIn(0, totP) ?: totP
                val bDay = cols.getOrNull(10)?.replace(Regex("[^0-9]"), "")?.toIntOrNull()?.coerceIn(1, 31)
                    ?: cols.getOrNull(8)?.replace(Regex("[^0-9]"), "")?.toIntOrNull()?.coerceIn(1, 31)
                    ?: 15
                val noteStr = cols.getOrNull(12)?.trim()?.removeSurrounding("\"")
                    ?: cols.getOrNull(10)?.trim()?.removeSurrounding("\"")
                    ?: ""
                ParsedBatchRow(cat, amt, totP, remP, bDay, noteStr)
            } else {
                val amt = col2Num ?: continue
                val totP = cols[3].replace(Regex("[^0-9]"), "").toIntOrNull()?.coerceIn(1, 360) ?: 1
                val remP = cols.getOrNull(4)?.replace(Regex("[^0-9]"), "")?.toIntOrNull()?.coerceIn(0, totP) ?: totP
                val bDay = cols.getOrNull(5)?.replace(Regex("[^0-9]"), "")?.toIntOrNull()?.coerceIn(1, 31) ?: 15
                val cat = InstallmentCategory.normalizeForStorage(cols.getOrNull(6)?.removeSurrounding("\""))
                val noteStr = cols.getOrNull(7)?.trim()?.removeSurrounding("\"") ?: ""
                ParsedBatchRow(cat, amt, totP, remP, bDay, noteStr)
            }

            val safeAmount = parsedRow.totalAmount.coerceAtLeast(1L)
            val schedule = InstallmentCalculator.calculate(safeAmount, parsedRow.totalPeriods, 0.0)

            results.add(
                InstallmentItem(
                    id = "inst_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                    itemName = first.take(120),
                    bankName = bank.take(60),
                    totalAmount = safeAmount,
                    totalPeriods = parsedRow.totalPeriods,
                    remainingPeriods = parsedRow.remainingPeriods,
                    amountPerPeriod = schedule.regularPeriodAmount,
                    firstPeriodAmount = schedule.firstPeriodAmount,
                    interestRate = 0.0,
                    billingDay = parsedRow.billingDay,
                    purchaseDate = todayStr,
                    category = parsedRow.category,
                    notes = parsedRow.notes.take(500),
                    reminderEnabled = true,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
        return results
    }

    /**
     * 產生標準 RFC 5545 `.ics` 行事曆事件檔（依各分期剩餘期數建立每月繳款日指定時間提醒事件）。
     *
     * 同步依工具箱所選的 [reminderLeadDays] 與 [reminderHour]:[reminderMinute] 輸出對應的
     * `DTSTART`／`DTEND`（+30 分鐘，自動處理跨午夜）與 `VALARM`（`-P3D` / `-P1D` / `PT0S`），
     * 確保行事曆提醒與 App 本機通知節奏完全一致。
     */
    fun toIcsCalendar(
        items: List<InstallmentItem>,
        bankSettings: List<BankSetting>,
        today: LocalDate = LocalDate.now(),
        reminderLeadDays: Set<ReminderLeadDay> = ReminderLeadDay.DEFAULT_SET,
        charityDonations: List<CharityDonation> = emptyList(),
        reminderHour: Int = 9,
        reminderMinute: Int = 0
    ): String {
        val bankMap = bankSettings
            .filter { it.bankName.isNotBlank() }
            .associateBy { it.bankName.trim().lowercase() }
        val orderedLeadDays = ReminderLeadDay.ordered(
            reminderLeadDays.ifEmpty { ReminderLeadDay.DEFAULT_SET }
        )
        val reminderTime = LocalTime.of(reminderHour.coerceIn(0, 23), reminderMinute.coerceIn(0, 59))
        val icsDateTimeFmt = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss", Locale.US)
        val dtStamp = ICS_STAMP_FMT.format(Instant.now())
        val sb = StringBuilder()
        sb.appendLine("BEGIN:VCALENDAR")
        sb.appendLine("VERSION:2.0")
        sb.appendLine("PRODID:-//DreamBar//Android//ZH-TW")
        sb.appendLine("CALSCALE:GREGORIAN")

        items.filter { !it.isPaidOff }.forEach { item ->
            val dueDay = bankMap[item.bankName.trim().lowercase()]?.paymentDueDay ?: item.billingDay
            val startDate = ReminderScheduleEngine.nextDueDate(today, dueDay)
            val startDateTime = LocalDateTime.of(startDate, reminderTime)
            val endDateTime = startDateTime.plusMinutes(30)
            sb.appendLine("BEGIN:VEVENT")
            sb.appendLine("UID:${item.id}@dream-bar.app")
            sb.appendLine("DTSTAMP:$dtStamp")
            sb.appendLine("DTSTART:${startDateTime.format(icsDateTimeFmt)}")
            sb.appendLine("DTEND:${endDateTime.format(icsDateTimeFmt)}")
            sb.appendLine("RRULE:FREQ=MONTHLY;COUNT=${item.remainingPeriods.coerceAtLeast(1)}")
            sb.appendLine("SUMMARY:[圓夢進度] ${item.bankName} - ${item.itemName} (NT$${item.currentPeriodAmount})")
            sb.appendLine("DESCRIPTION:銀行：${item.bankName}\\n夢想項目：${item.itemName}\\n本期夢想投入：NT$${item.currentPeriodAmount}\\n尚餘期數：${item.remainingPeriods}/${item.totalPeriods}")
            orderedLeadDays.forEach { leadDay ->
                val alarmDescription = when (leadDay) {
                    ReminderLeadDay.THREE_DAYS_BEFORE -> "3 天後為 ${item.bankName} 圓夢推進日"
                    ReminderLeadDay.ONE_DAY_BEFORE -> "明日為 ${item.bankName} 圓夢推進日"
                    ReminderLeadDay.ON_DUE_DAY -> "今日為 ${item.bankName} 圓夢推進日"
                }
                sb.appendLine("BEGIN:VALARM")
                sb.appendLine("TRIGGER:${leadDay.icsTrigger}")
                sb.appendLine("ACTION:DISPLAY")
                sb.appendLine("DESCRIPTION:$alarmDescription")
                sb.appendLine("END:VALARM")
            }
            sb.appendLine("END:VEVENT")
        }

        // 常態進行中愛心公益捐款同步匯出至行事曆（依每月／每季／每年／自訂月份設定 RRULE 與對應 VALARM，信用卡自動對齊銀行扣款日）
        charityDonations
            .filter { it.isActiveRecurring && it.reminderEnabled }
            .forEach { rawDonation ->
                val donation = CharityDonationEngine.applyBankCreditCardDueDay(rawDonation, bankSettings)
                val nextDate = CharityDonationEngine.nextDeductionDate(donation, today) ?: return@forEach
                val rrule = when (donation.frequency) {
                    CharityDonationFrequency.MONTHLY -> "FREQ=MONTHLY"
                    CharityDonationFrequency.QUARTERLY -> "FREQ=MONTHLY;INTERVAL=3"
                    CharityDonationFrequency.YEARLY -> "FREQ=YEARLY"
                    CharityDonationFrequency.CUSTOM_MONTHS -> {
                        val months = CharityDonationEngine.effectiveCustomMonths(donation, nextDate.monthValue)
                        "FREQ=YEARLY;BYMONTH=${months.joinToString(",")}"
                    }
                    CharityDonationFrequency.ONE_TIME -> return@forEach
                }
                val dueAmount = CharityDonationEngine.amountForMonth(
                    donation,
                    java.time.YearMonth.from(nextDate)
                )
                val bankSuffix = donation.bankName.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
                val scheduleDesc = if (donation.frequency == CharityDonationFrequency.CUSTOM_MONTHS) {
                    val monthsLabel = CharityDonationEngine.formatCustomMonthsSummary(
                        CharityDonationEngine.effectiveCustomMonths(donation, nextDate.monthValue),
                        isEnglish = false
                    )
                    "$monthsLabel ${donation.deductionDay} 日"
                } else {
                    "每月/期 ${donation.deductionDay} 日"
                }
                val startDateTime = LocalDateTime.of(nextDate, reminderTime)
                val endDateTime = startDateTime.plusMinutes(30)
                sb.appendLine("BEGIN:VEVENT")
                sb.appendLine("UID:charity-${donation.id}@dream-bar.app")
                sb.appendLine("DTSTAMP:$dtStamp")
                sb.appendLine("DTSTART:${startDateTime.format(icsDateTimeFmt)}")
                sb.appendLine("DTEND:${endDateTime.format(icsDateTimeFmt)}")
                sb.appendLine("RRULE:$rrule")
                sb.appendLine("SUMMARY:[愛心捐款] ${donation.organizationName}$bankSuffix (NT$$dueAmount)")
                sb.appendLine("DESCRIPTION:受贈機構：${donation.organizationName}\\n定額金額：NT$$dueAmount\\n扣款日：$scheduleDesc")
                orderedLeadDays.forEach { leadDay ->
                    val alarmDescription = when (leadDay) {
                        ReminderLeadDay.THREE_DAYS_BEFORE -> "3 天後為 ${donation.organizationName} 愛心捐款扣款日"
                        ReminderLeadDay.ONE_DAY_BEFORE -> "明日為 ${donation.organizationName} 愛心捐款扣款日"
                        ReminderLeadDay.ON_DUE_DAY -> "今日為 ${donation.organizationName} 愛心捐款扣款日"
                    }
                    sb.appendLine("BEGIN:VALARM")
                    sb.appendLine("TRIGGER:${leadDay.icsTrigger}")
                    sb.appendLine("ACTION:DISPLAY")
                    sb.appendLine("DESCRIPTION:$alarmDescription")
                    sb.appendLine("END:VALARM")
                }
                sb.appendLine("END:VEVENT")
            }

        sb.appendLine("END:VCALENDAR")
        return sb.toString()
    }

    private fun formatRate(rate: Double): String =
        if (rate <= 0.0001) "0" else String.format(Locale.US, "%.2f", rate).trimEnd('0').trimEnd('.')

    private data class ParsedBatchRow(
        val category: String,
        val totalAmount: Long,
        val totalPeriods: Int,
        val remainingPeriods: Int,
        val billingDay: Int,
        val notes: String
    )

    private fun sanitizeCell(value: String): String =
        value.replace("\t", " ").replace("\n", " ").replace("\r", " ")

    private fun JSONObject.safeOptString(key: String, fallback: String = ""): String =
        if (isNull(key)) fallback else optString(key, fallback)

    private fun escapeCsv(value: String): String {
        val isNegativeNumber = value.startsWith("-") && (value.toLongOrNull() != null || value.toDoubleOrNull() != null)
        val sanitized = if (
            value.isNotEmpty() &&
            !isNegativeNumber &&
            (value.startsWith("=") || value.startsWith("+") || value.startsWith("@") || value.startsWith("-"))
        ) {
            "'$value"
        } else {
            value
        }
        val cleaned = sanitized.replace("\"", "\"\"")
        return if (cleaned.contains(",") || cleaned.contains("\n") || cleaned.contains("\"")) {
            "\"$cleaned\""
        } else {
            cleaned
        }
    }
}
