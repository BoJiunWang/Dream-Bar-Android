package io.github.bojiunwang.dreambar.domain.engine

import io.github.bojiunwang.dreambar.domain.model.AccountBalanceSummary
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.ProjectedScheduledBill
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import java.time.YearMonth

/**
 * 檔案層級：Domain / 多帳戶即時餘額與轉帳連動計算引擎（純 Kotlin，零 Android 依賴）
 * 套用模式：Pure Domain Service + Deterministic Derived State Pattern
 *
 * 為什麼這樣設計（Why）：
 * 1. 所有帳戶即時餘額皆由「期初餘額 + 收入 + 轉入 - 支出 - 轉出 - 手續費」即時彙算，
 *    避免直接覆寫餘額造成的編輯漂移或跨裝置同步誤差。
 * 2. 向下相容所有舊版未帶 `accountId` 的日常支出紀錄，自動透過 `paymentMethod` 與 `bankName`
 *    映射至對應帳戶（現金／活存銀行／行動支付／信用卡）。
 * 3. 信用卡帳戶採主流帳單待繳視角：刷卡增加待繳金額、從活存轉帳至信用卡自動沖減待繳金額，
 *    淨資產公式為「資產類總餘額 − 信用卡待繳總額」，轉帳本金永遠不灌水至收支統計。
 */
object AccountBalanceEngine {

    const val DEFAULT_CASH_ID = "acc_default_cash"
    const val DEFAULT_BANK_ID = "acc_default_bank"
    const val DEFAULT_EWALLET_ID = "acc_default_ewallet"
    const val DEFAULT_CREDIT_ID = "acc_default_credit"
    const val MAX_BALANCE_ABS = 1_000_000_000L

    /** 建立 4 個開箱即用的預設起始帳戶（現金、活存銀行、行動支付、信用卡）。 */
    fun defaultStarterAccounts(
        isEnglish: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): List<BookkeepingAccount> = listOf(
        BookkeepingAccount(
            id = DEFAULT_CASH_ID,
            name = if (isEnglish) "Cash Wallet" else "現金錢包",
            type = BookkeepingAccountType.CASH,
            initialBalance = 0L,
            sortOrder = 0,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        BookkeepingAccount(
            id = DEFAULT_BANK_ID,
            name = if (isEnglish) "Main Bank" else "活存銀行",
            type = BookkeepingAccountType.BANK,
            initialBalance = 0L,
            sortOrder = 1,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        BookkeepingAccount(
            id = DEFAULT_EWALLET_ID,
            name = if (isEnglish) "Mobile Pay" else "行動支付",
            type = BookkeepingAccountType.E_WALLET,
            initialBalance = 0L,
            sortOrder = 2,
            createdAt = nowMillis,
            updatedAt = nowMillis
        ),
        BookkeepingAccount(
            id = DEFAULT_CREDIT_ID,
            name = if (isEnglish) "Credit Card" else "信用卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            initialBalance = 0L,
            sortOrder = 3,
            createdAt = nowMillis,
            updatedAt = nowMillis
        )
    )

    /**
     * 依發卡銀行名稱尋找該銀行底下**所有**專屬信用卡記帳帳戶（支援 1 家銀行對多張信用卡與別名比對）。
     * 刻意排除未綁定銀行名稱的通用預設「信用卡」帳戶（[DEFAULT_CREDIT_ID]），
     * 並將精準命中 `linkedBankName` 的卡片排在前面、卡名命中者次之。
     */
    fun findMatchingCreditCardAccounts(
        bankName: String?,
        accounts: List<BookkeepingAccount>
    ): List<BookkeepingAccount> {
        val trimmed = bankName?.trim().orEmpty()
        if (trimmed.isEmpty() || accounts.isEmpty()) return emptyList()
        val creditCards = accounts.filter { it.active && it.type == BookkeepingAccountType.CREDIT_CARD }
            .ifEmpty { accounts.filter { it.type == BookkeepingAccountType.CREDIT_CARD } }
        if (creditCards.isEmpty()) return emptyList()

        val byLinkedBank = creditCards.filter { acc ->
            acc.linkedBankName.isNotBlank() && (
                acc.linkedBankName.trim().equals(trimmed, ignoreCase = true) ||
                    StatementReconciliationEngine.isSameBank(acc.linkedBankName, trimmed)
                )
        }
        val byLinkedIds = byLinkedBank.mapTo(HashSet()) { it.id }
        val byCardName = creditCards.filter { acc ->
            acc.id !in byLinkedIds &&
                !(acc.id == DEFAULT_CREDIT_ID && acc.linkedBankName.isBlank()) &&
                (
                    acc.name.contains(trimmed, ignoreCase = true) ||
                        StatementReconciliationEngine.isSameBank(acc.name, trimmed)
                    )
        }
        return (byLinkedBank + byCardName).sortedBy { it.sortOrder }
    }

    /**
     * 依發卡銀行名稱尋找最佳匹配的單張專屬信用卡記帳帳戶（向下相容既有多數呼叫點）。
     */
    fun findMatchingCreditCardAccount(
        bankName: String?,
        accounts: List<BookkeepingAccount>
    ): BookkeepingAccount? = findMatchingCreditCardAccounts(bankName, accounts).firstOrNull()

    /**
     * 依銀行名稱尋找所有關聯帳戶（支援 1 銀行對多張信用卡、銀行活存與行動支付帳戶）。
     * 排序優先序：信用卡 → 銀行活存 → 行動支付，再依 `sortOrder` 排序。
     */
    fun findLinkedAccountsForBank(
        bankName: String?,
        accounts: List<BookkeepingAccount>
    ): List<BookkeepingAccount> {
        val trimmed = bankName?.trim().orEmpty()
        if (trimmed.isEmpty() || accounts.isEmpty()) return emptyList()
        val activeAccounts = accounts.filter { it.active }.ifEmpty { accounts }
        val eligibleTypes = setOf(
            BookkeepingAccountType.CREDIT_CARD,
            BookkeepingAccountType.BANK,
            BookkeepingAccountType.E_WALLET
        )
        return activeAccounts
            .filter { acc ->
                if (acc.type !in eligibleTypes) return@filter false
                val isGenericDefault = (acc.id == DEFAULT_CREDIT_ID || acc.id == DEFAULT_BANK_ID) &&
                    acc.linkedBankName.isBlank()
                if (isGenericDefault) return@filter false
                val linkedMatch = acc.linkedBankName.isNotBlank() && (
                    acc.linkedBankName.trim().equals(trimmed, ignoreCase = true) ||
                        StatementReconciliationEngine.isSameBank(acc.linkedBankName, trimmed)
                    )
                val nameMatch = acc.linkedBankName.isBlank() && (
                    acc.name.contains(trimmed, ignoreCase = true) ||
                        StatementReconciliationEngine.isSameBank(acc.name, trimmed)
                    )
                linkedMatch || nameMatch
            }
            .sortedWith(
                compareBy<BookkeepingAccount>(
                    {
                        when (it.type) {
                            BookkeepingAccountType.CREDIT_CARD -> 0
                            BookkeepingAccountType.BANK -> 1
                            BookkeepingAccountType.E_WALLET -> 2
                            else -> 3
                        }
                    },
                    { it.sortOrder }
                )
            )
    }

    /** 常見台灣發卡／往來銀行快選預設清單（供分期表單、帳戶表單與快速記一筆共用）。 */
    val DEFAULT_TW_BANKS: List<String> = listOf(
        "玉山銀行",
        "中國信託",
        "台新銀行",
        "台北富邦",
        "國泰世華",
        "永豐銀行"
    )

    /**
     * 依語系格式化銀行關聯帳戶摘要名稱：
     * - 繁中使用全形頓號 `"、"`、英文使用 `", "`，避免英文畫面混用中文標點；
     * - 超過 [maxVisible] 個帳戶時於尾端加上 `" +N"`，避免「已關聯 3 個帳戶：A、B」造成資訊不完整。
     */
    fun formatLinkedAccountsSummaryNames(
        accounts: List<BookkeepingAccount>,
        isEnglish: Boolean,
        maxVisible: Int = 2
    ): String {
        if (accounts.isEmpty()) return ""
        val separator = if (isEnglish) ", " else "、"
        val visibleLimit = maxVisible.coerceAtLeast(1)
        val shown = accounts.take(visibleLimit).joinToString(separator) { it.name }
        val hiddenCount = (accounts.size - visibleLimit).coerceAtLeast(0)
        return if (hiddenCount > 0) "$shown +$hiddenCount" else shown
    }

    /**
     * 判斷單筆支出所填發卡銀行是否與所關聯信用卡帳戶的綁定銀行發生跨行錯配。
     * 僅針對已綁定 `linkedBankName` 的信用卡帳戶做嚴格檢查；行動支付與未綁銀行之通用卡不視為錯配。
     */
    fun isBankMismatchedCreditCard(
        expenseBankName: String,
        account: BookkeepingAccount?
    ): Boolean {
        if (account == null || account.type != BookkeepingAccountType.CREDIT_CARD) return false
        val linkedBank = account.linkedBankName.trim()
        val expBank = expenseBankName.trim()
        if (linkedBank.isEmpty() || expBank.isEmpty()) return false
        return !StatementReconciliationEngine.isSameBank(expBank, linkedBank)
    }

    /**
     * 解析一筆日常支出對應的帳戶 ID（優先採用顯式 `accountId`，空值時自動依付款方式與銀行名稱相容歸戶）。
     * 若舊資料的 `accountId` 跨行錯配至他行信用卡（如台新消費指到中信信用卡），
     * 會優先改配同銀行信用卡，次之改配通用未綁銀行卡；皆無則回傳空字串，絕不誤歸入他行信用卡。
     */
    fun resolveAccountIdForExpense(
        expense: DailyExpense,
        accounts: List<BookkeepingAccount>
    ): String {
        if (accounts.isEmpty()) return ""
        val activeAccounts = accounts.filter { it.active }.ifEmpty { accounts }
        val byId = accounts.firstOrNull { it.id == expense.accountId }
        if (byId != null && !isBankMismatchedCreditCard(expense.bankName, byId)) {
            return byId.id
        }

        if (byId != null || expense.paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
            val bank = expense.bankName.trim()
            if (bank.isNotEmpty()) {
                findMatchingCreditCardAccount(bank, activeAccounts)?.let { return it.id }
                return activeAccounts.firstOrNull {
                    it.type == BookkeepingAccountType.CREDIT_CARD && it.linkedBankName.isBlank()
                }?.id.orEmpty()
            }
            if (byId == null) {
                return activeAccounts.firstOrNull { it.type == BookkeepingAccountType.CREDIT_CARD }?.id
                    ?: activeAccounts.first().id
            }
        }

        val targetType = when (expense.paymentMethod) {
            DailyPaymentMethod.CASH -> BookkeepingAccountType.CASH
            DailyPaymentMethod.MOBILE_PAY -> BookkeepingAccountType.E_WALLET
            DailyPaymentMethod.BANK_TRANSFER -> BookkeepingAccountType.BANK
            DailyPaymentMethod.CREDIT_CARD -> BookkeepingAccountType.CREDIT_CARD
        }
        return activeAccounts.firstOrNull { it.type == targetType }?.id
            ?: activeAccounts.first().id
    }

    /**
     * 解析一筆收入對應的帳戶 ID：僅當收入顯式綁定有效 `accountId`（例如透過記帳計算機記錄單筆收入）
     * 才會即時入帳至該帳戶餘額，避免既有未綁帳戶的固定月薪設定意外灌水期初餘額為 0 的帳戶。
     */
    fun resolveExplicitAccountIdForIncome(
        income: IncomeRecord,
        accounts: List<BookkeepingAccount>
    ): String? {
        if (income.accountId.isBlank()) return null
        return accounts.firstOrNull { it.id == income.accountId }?.id
    }

    data class AccountsPortfolioSnapshot(
        val summaries: List<AccountBalanceSummary>,
        val totalAssetBalance: Long,
        val totalCreditCardDebt: Long,
        val totalNetAssets: Long
    )

    /**
     * 計算所有帳戶的即時餘額、選定月份收支彙總與整體淨資產。
     */
    fun calculateSummaries(
        accounts: List<BookkeepingAccount>,
        allExpenses: List<DailyExpense>,
        allIncomes: List<IncomeRecord>,
        allTransfers: List<AccountTransfer>,
        selectedMonth: YearMonth,
        dueScheduledBills: List<ProjectedScheduledBill> = emptyList(),
        autoBillBaselineMonth: YearMonth = selectedMonth
    ): AccountsPortfolioSnapshot {
        val sortedAccounts = accounts.sortedWith(
            compareByDescending<BookkeepingAccount> { it.active }
                .thenBy { it.sortOrder }
                .thenBy { it.createdAt }
        )
        if (sortedAccounts.isEmpty()) {
            return AccountsPortfolioSnapshot(emptyList(), 0L, 0L, 0L)
        }

        val allExpenseByAcc = mutableMapOf<String, Long>()
        val allUnsettledExpenseByAcc = mutableMapOf<String, Long>()
        val monthExpenseByAcc = mutableMapOf<String, Long>()
        val monthSettledExpenseByAcc = mutableMapOf<String, Long>()
        val monthUnsettledExpenseByAcc = mutableMapOf<String, Long>()
        val txCountByAcc = mutableMapOf<String, Int>()
        val allTransferInByAcc = mutableMapOf<String, Long>()
        val allTransferOutByAcc = mutableMapOf<String, Long>()
        val allFeeByAcc = mutableMapOf<String, Long>()
        val monthTransferInByAcc = mutableMapOf<String, Long>()
        val monthTransferOutByAcc = mutableMapOf<String, Long>()
        val monthFeeByAcc = mutableMapOf<String, Long>()

        allExpenses.forEach { exp ->
            val accId = resolveAccountIdForExpense(exp, sortedAccounts)
            if (accId.isBlank()) return@forEach
            // 保留負數折抵／刷退：信用卡待繳餘額自動扣減、資產類帳戶自動回沖餘額
            val amt = exp.amount
            val expFee = exp.safeTransferFee
            allExpenseByAcc[accId] = (allExpenseByAcc[accId] ?: 0L) + amt
            if (expFee > 0L) {
                allFeeByAcc[accId] = (allFeeByAcc[accId] ?: 0L) + expFee
            }
            if (!exp.cardBillSettled) {
                allUnsettledExpenseByAcc[accId] = (allUnsettledExpenseByAcc[accId] ?: 0L) + amt
            }
            txCountByAcc[accId] = (txCountByAcc[accId] ?: 0) + 1
            val parsed = DailyExpenseEngine.parseLocalDate(exp.expenseDate)
            if (parsed != null && YearMonth.from(parsed) == selectedMonth) {
                monthExpenseByAcc[accId] = (monthExpenseByAcc[accId] ?: 0L) + amt
                if (expFee > 0L) {
                    monthFeeByAcc[accId] = (monthFeeByAcc[accId] ?: 0L) + expFee
                }
                if (exp.cardBillSettled) {
                    monthSettledExpenseByAcc[accId] = (monthSettledExpenseByAcc[accId] ?: 0L) + amt
                } else {
                    monthUnsettledExpenseByAcc[accId] = (monthUnsettledExpenseByAcc[accId] ?: 0L) + amt
                }
            }
        }

        val allIncomeByAcc = mutableMapOf<String, Long>()
        val monthIncomeByAcc = mutableMapOf<String, Long>()

        allIncomes.forEach { inc ->
            // 僅將「單筆入帳」且顯式綁定帳戶的收入計入帳戶即時餘額，避免每月固定薪資範本在跨月時誤計為單次入帳。
            if (inc.kind != IncomeKind.ONE_TIME_BONUS) return@forEach
            val accId = resolveExplicitAccountIdForIncome(inc, sortedAccounts) ?: return@forEach
            val amt = inc.amount.coerceAtLeast(0L)
            allIncomeByAcc[accId] = (allIncomeByAcc[accId] ?: 0L) + amt
            txCountByAcc[accId] = (txCountByAcc[accId] ?: 0) + 1
            val parsed = DailyExpenseEngine.parseLocalDate(inc.receivedDate)
            if (parsed != null && YearMonth.from(parsed) == selectedMonth) {
                monthIncomeByAcc[accId] = (monthIncomeByAcc[accId] ?: 0L) + amt
            }
        }

        allTransfers.forEach { tr ->
            if (tr.fromAccountId.isNotBlank() && tr.fromAccountId == tr.toAccountId) return@forEach
            val amt = tr.amount.coerceAtLeast(0L)
            val fee = tr.fee.coerceAtLeast(0L)
            val parsed = DailyExpenseEngine.parseLocalDate(tr.transferDate)
            val inMonth = parsed != null && YearMonth.from(parsed) == selectedMonth

            if (tr.fromAccountId.isNotBlank()) {
                allTransferOutByAcc[tr.fromAccountId] = (allTransferOutByAcc[tr.fromAccountId] ?: 0L) + amt
                allFeeByAcc[tr.fromAccountId] = (allFeeByAcc[tr.fromAccountId] ?: 0L) + fee
                txCountByAcc[tr.fromAccountId] = (txCountByAcc[tr.fromAccountId] ?: 0) + 1
                if (inMonth) {
                    monthTransferOutByAcc[tr.fromAccountId] = (monthTransferOutByAcc[tr.fromAccountId] ?: 0L) + amt
                    monthFeeByAcc[tr.fromAccountId] = (monthFeeByAcc[tr.fromAccountId] ?: 0L) + fee
                }
            }
            if (tr.toAccountId.isNotBlank()) {
                allTransferInByAcc[tr.toAccountId] = (allTransferInByAcc[tr.toAccountId] ?: 0L) + amt
                txCountByAcc[tr.toAccountId] = (txCountByAcc[tr.toAccountId] ?: 0) + 1
                if (inMonth) {
                    monthTransferInByAcc[tr.toAccountId] = (monthTransferInByAcc[tr.toAccountId] ?: 0L) + amt
                }
            }
        }

        // 自動帶入之已到期週期帳單（房貸、分期、愛心定期、銀行信用卡帳單扣款）連動帳戶即時餘額：
        // 僅套用於「不早於各帳戶建立基準月且已到期（<= referenceDate）」之未略過帳單，避免回溯多年舊帳單壓垮期初餘額。
        if (dueScheduledBills.isNotEmpty()) {
            val accountById = sortedAccounts.associateBy { it.id }
            val baselineByAccId = sortedAccounts.associate { acc ->
                acc.id to ScheduledBillProjectionEngine.resolveAccountBaselineDate(acc, autoBillBaselineMonth)
            }
            dueScheduledBills.forEach { bill ->
                if (bill.isSkipped || bill.amount <= 0L) return@forEach
                val resolvedDate = DailyExpenseEngine.parseLocalDate(bill.dateIso) ?: return@forEach
                val inMonth = YearMonth.from(resolvedDate) == selectedMonth
                val amt = bill.amount

                when {
                    // 1. 房貸與非信用卡愛心定期扣款：直接計為扣款活存／資產帳戶支出
                    bill.kind == ScheduledBillKind.MORTGAGE ||
                        (bill.kind == ScheduledBillKind.CHARITY && !bill.isViaCreditCard) -> {
                        val accId = bill.paymentAccountId
                        val acc = accountById[accId] ?: return@forEach
                        val baseline = baselineByAccId[acc.id] ?: autoBillBaselineMonth.atDay(1)
                        if (resolvedDate.isBefore(baseline)) return@forEach
                        allExpenseByAcc[acc.id] = (allExpenseByAcc[acc.id] ?: 0L) + amt
                        txCountByAcc[acc.id] = (txCountByAcc[acc.id] ?: 0) + 1
                        if (inMonth) {
                            monthExpenseByAcc[acc.id] = (monthExpenseByAcc[acc.id] ?: 0L) + amt
                        }
                    }

                    // 2. 信用卡分期與刷卡愛心：計入信用卡待繳餘額（隨後由銀行卡費扣款轉帳沖銷歸零）
                    bill.chargesCreditCardLiability -> {
                        val cardId = bill.targetCreditCardAccountId
                        val card = accountById[cardId]?.takeIf { it.type.isLiability } ?: return@forEach
                        val baseline = baselineByAccId[card.id] ?: autoBillBaselineMonth.atDay(1)
                        if (resolvedDate.isBefore(baseline)) return@forEach
                        allExpenseByAcc[card.id] = (allExpenseByAcc[card.id] ?: 0L) + amt
                        allUnsettledExpenseByAcc[card.id] = (allUnsettledExpenseByAcc[card.id] ?: 0L) + amt
                        txCountByAcc[card.id] = (txCountByAcc[card.id] ?: 0) + 1
                        if (inMonth) {
                            monthExpenseByAcc[card.id] = (monthExpenseByAcc[card.id] ?: 0L) + amt
                            monthUnsettledExpenseByAcc[card.id] = (monthUnsettledExpenseByAcc[card.id] ?: 0L) + amt
                        }
                    }

                    // 3. 銀行信用卡帳單扣款：活存轉出、信用卡轉入沖減待繳（本金絕不灌水為雙重支出）
                    bill.kind == ScheduledBillKind.CREDIT_CARD_BILL -> {
                        val fromAcc = accountById[bill.paymentAccountId]
                        if (fromAcc != null) {
                            val fromBaseline = baselineByAccId[fromAcc.id] ?: autoBillBaselineMonth.atDay(1)
                            if (!resolvedDate.isBefore(fromBaseline)) {
                                allTransferOutByAcc[fromAcc.id] = (allTransferOutByAcc[fromAcc.id] ?: 0L) + amt
                                txCountByAcc[fromAcc.id] = (txCountByAcc[fromAcc.id] ?: 0) + 1
                                if (inMonth) {
                                    monthTransferOutByAcc[fromAcc.id] = (monthTransferOutByAcc[fromAcc.id] ?: 0L) + amt
                                }
                            }
                        }
                        val toCard = accountById[bill.targetCreditCardAccountId]
                        if (toCard != null && toCard.id != fromAcc?.id) {
                            val toBaseline = baselineByAccId[toCard.id] ?: autoBillBaselineMonth.atDay(1)
                            if (!resolvedDate.isBefore(toBaseline)) {
                                allTransferInByAcc[toCard.id] = (allTransferInByAcc[toCard.id] ?: 0L) + amt
                                txCountByAcc[toCard.id] = (txCountByAcc[toCard.id] ?: 0) + 1
                                if (inMonth) {
                                    monthTransferInByAcc[toCard.id] = (monthTransferInByAcc[toCard.id] ?: 0L) + amt
                                }
                            }
                        }
                    }
                }
            }
        }

        val summaries = sortedAccounts.map { acc ->
            val expAll = allExpenseByAcc[acc.id] ?: 0L
            val expUnsettledAll = allUnsettledExpenseByAcc[acc.id] ?: 0L
            val incAll = allIncomeByAcc[acc.id] ?: 0L
            val trInAll = allTransferInByAcc[acc.id] ?: 0L
            val trOutAll = allTransferOutByAcc[acc.id] ?: 0L
            val feeAll = allFeeByAcc[acc.id] ?: 0L

            val balance = if (acc.type.isLiability) {
                // 信用卡待繳餘額：期初未繳 + 未結清刷卡(!cardBillSettled) + 轉出 + 手續費 - 繳卡費轉入 - 退刷／回饋收入
                // 已標記 cardBillSettled=true 的歷史／已繳清帳單消費保留在支出統計，不重複計入未繳待繳負債。
                acc.initialBalance + expUnsettledAll + trOutAll + feeAll - trInAll - incAll
            } else {
                // 資產類帳戶餘額：期初餘額 + 收入 + 轉入 - 消費 - 轉出 - 手續費
                acc.initialBalance + incAll + trInAll - expAll - trOutAll - feeAll
            }

            AccountBalanceSummary(
                account = acc,
                currentBalance = balance,
                monthExpenseTotal = monthExpenseByAcc[acc.id] ?: 0L,
                monthIncomeTotal = monthIncomeByAcc[acc.id] ?: 0L,
                monthTransferInTotal = monthTransferInByAcc[acc.id] ?: 0L,
                monthTransferOutTotal = monthTransferOutByAcc[acc.id] ?: 0L,
                monthFeeTotal = monthFeeByAcc[acc.id] ?: 0L,
                monthSettledExpenseTotal = monthSettledExpenseByAcc[acc.id] ?: 0L,
                monthUnsettledExpenseTotal = monthUnsettledExpenseByAcc[acc.id] ?: 0L,
                transactionCount = txCountByAcc[acc.id] ?: 0
            )
        }

        val netWorthSummaries = summaries.filter { it.account.active && it.account.includeInNetWorth }
        val totalAssetBalance = netWorthSummaries
            .filter { !it.account.type.isLiability }
            .sumOf { it.currentBalance }
        val totalCreditCardDebt = netWorthSummaries
            .filter { it.account.type.isLiability }
            .sumOf { it.currentBalance.coerceAtLeast(0L) }
        // 淨資產保留信用卡負餘額（溢繳／退刷回饋），確保帳戶間轉帳與退刷後淨值守恆。
        val totalLiabilityBalanceSigned = netWorthSummaries
            .filter { it.account.type.isLiability }
            .sumOf { it.currentBalance }
        val totalNetAssets = totalAssetBalance - totalLiabilityBalanceSigned

        return AccountsPortfolioSnapshot(
            summaries = summaries,
            totalAssetBalance = totalAssetBalance,
            totalCreditCardDebt = totalCreditCardDebt,
            totalNetAssets = totalNetAssets
        )
    }

    /**
     * 依單筆支出（或週期消費）與對應記帳帳戶，統一組裝顯示標籤：
     * - 信用卡（已關聯具名卡片）：`"$effectiveBank-$cardName"`；若卡名已含銀行名稱則不重複，直接輸出卡名。
     * - 信用卡（未關聯、跨行錯配或通用佔位卡）：`"$effectiveBank-${unlinkedCreditCardLabel.ifBlank { paymentMethodLabel }}"`。
     * - 行動支付／銀行轉帳：具銀行名稱時輸出 `"$effectiveBank-$paymentMethodLabel"`；否則輸出 `paymentMethodLabel`。
     * - 現金：乾淨輸出 `paymentMethodLabel`。
     */
    fun formatPaymentSourceLabel(
        paymentMethod: DailyPaymentMethod,
        expenseBankName: String,
        account: BookkeepingAccount?,
        paymentMethodLabel: String,
        unlinkedCreditCardLabel: String = ""
    ): String {
        if (paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
            val isMismatched = isBankMismatchedCreditCard(expenseBankName, account)
            val validCard = account?.takeIf { it.type == BookkeepingAccountType.CREDIT_CARD && !isMismatched }
            val effectiveBank = if (isMismatched) {
                expenseBankName.trim()
            } else {
                expenseBankName.trim().ifBlank { validCard?.linkedBankName.orEmpty().trim() }
            }
            val isGenericCard = validCard != null &&
                validCard.linkedBankName.isBlank() && (
                    validCard.id == DEFAULT_CREDIT_ID ||
                        validCard.name.trim().equals("信用卡", ignoreCase = true) ||
                        validCard.name.trim().equals("Credit Card", ignoreCase = true)
                    )
            return if (validCard != null && !isGenericCard) {
                val cardName = validCard.name.trim()
                when {
                    effectiveBank.isEmpty() -> cardName.ifEmpty { paymentMethodLabel }
                    cardName.contains(effectiveBank, ignoreCase = true) -> cardName
                    else -> "$effectiveBank-$cardName"
                }
            } else if (effectiveBank.isNotEmpty()) {
                "$effectiveBank-${unlinkedCreditCardLabel.ifBlank { paymentMethodLabel }}"
            } else {
                paymentMethodLabel
            }
        }
        val supportsBank = paymentMethod == DailyPaymentMethod.MOBILE_PAY ||
            paymentMethod == DailyPaymentMethod.BANK_TRANSFER
        val effectiveBank = if (supportsBank) {
            expenseBankName.trim().ifBlank { account?.linkedBankName.orEmpty().trim() }
        } else {
            ""
        }
        return if (effectiveBank.isNotEmpty()) {
            "$effectiveBank-$paymentMethodLabel"
        } else {
            paymentMethodLabel
        }
    }
}
