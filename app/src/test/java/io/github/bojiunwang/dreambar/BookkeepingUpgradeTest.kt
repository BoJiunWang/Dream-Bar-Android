package io.github.bojiunwang.dreambar

import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementDocument
import io.github.bojiunwang.dreambar.domain.model.ParsedStatementLine
import io.github.bojiunwang.dreambar.domain.model.StatementAccountBindingMode
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementSettlementStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * 檔案層級：Test / 主流記帳六大功能整合單元測試（純 JVM）
 * 套用模式：Domain Invariant & End-to-End Calculation Testing
 *
 * 為什麼這樣設計（Why）：
 * 完整驗證 CWMoney 等級六大記帳核心邏輯：
 * 1. 多帳戶即時餘額計算（期初 + 入帳收入 + 轉入 - 支出 - 轉出 - 手續費）與信用卡待繳沖減；
 * 2. 舊版無 `accountId` 支出向下相容自動歸戶；
 * 3. 帳戶轉帳本金不膨脹月支出，僅手續費合理反映於轉出帳戶；
 * 4. 各分類獨立月預算剩餘／80% 預警／超支追蹤與專案 `#標籤` 統計；
 * 5. 7 欄標準月曆格網、常用消費模板與 JSON v6 備份還原無損往返。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BookkeepingUpgradeTest {

    @Test
    fun multiAccountBalancesAndCreditCardPaymentTransfer_computeNetWorthAccurately() {
        val month = YearMonth.of(2026, 6)
        val cash = BookkeepingAccount(
            id = "acc_cash",
            name = "現金錢包",
            type = BookkeepingAccountType.CASH,
            initialBalance = 3_000L
        )
        val bank = BookkeepingAccount(
            id = "acc_bank",
            name = "薪轉活存",
            type = BookkeepingAccountType.BANK,
            initialBalance = 50_000L
        )
        val card = BookkeepingAccount(
            id = "acc_card",
            name = "玉山卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            initialBalance = 2_000L, // 期初待繳卡費 2,000
            linkedBankName = "玉山銀行"
        )
        val accounts = listOf(cash, bank, card)

        val expenses = listOf(
            // 現金花費 500
            DailyExpense(
                id = "e1",
                title = "午餐拉麵",
                amount = 500L,
                category = DailyExpenseCategory.FOOD.name,
                subcategory = "午餐",
                paymentMethod = DailyPaymentMethod.CASH,
                accountId = "acc_cash",
                expenseDate = "2026-06-05",
                tags = listOf("台北美食")
            ),
            // 舊版無 accountId，但 paymentMethod=CREDIT_CARD + bankName=玉山銀行，應自動歸戶至 acc_card
            DailyExpense(
                id = "e2",
                title = "日航機票",
                amount = 10_000L,
                category = DailyExpenseCategory.ENTERTAINMENT.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                accountId = "",
                expenseDate = "2026-06-06",
                tags = listOf("東京旅遊")
            )
        )

        val incomes = listOf(
            // 單筆入帳至活存帳戶 +8,000
            IncomeRecord(
                id = "inc_1",
                title = "專案獎金",
                category = "BONUS",
                amount = 8_000L,
                kind = IncomeKind.ONE_TIME_BONUS,
                receivedDate = "2026-06-10",
                accountId = "acc_bank"
            )
        )

        val transfers = listOf(
            // 從活存繳卡費 6,000，跨行手續費 15
            AccountTransfer(
                id = "tr_1",
                fromAccountId = "acc_bank",
                toAccountId = "acc_card",
                amount = 6_000L,
                fee = 15L,
                transferDate = "2026-06-15"
            )
        )

        val summary = DailyExpenseEngine.summarize(
            allExpenses = expenses,
            templates = emptyList(),
            selectedMonth = month,
            monthlyBudget = 20_000L,
            referenceDate = LocalDate.of(2026, 6, 16),
            allIncomes = incomes,
            allTransfers = transfers,
            accounts = accounts,
            categoryBudgets = mapOf(
                DailyExpenseCategory.FOOD.name to 1_000L,
                DailyExpenseCategory.ENTERTAINMENT.name to 8_000L
            )
        )

        // 1. 月支出只計實際消費 500 + 10,000 = 10,500（轉帳本金 6,000 不灌水）；本月結餘計入 15 元轉帳手續費
        assertEquals(10_500L, summary.monthTotal)
        assertEquals(8_000L, summary.monthIncomeTotal)
        assertEquals(-2_515L, summary.monthNetBalance)
        assertEquals(1, summary.monthTransferCount)
        assertEquals(15L, summary.monthTransferFeeTotal)

        // 2. 各帳戶即時餘額檢查
        val byId = summary.accountSummaries.associateBy { it.account.id }
        // 現金：3,000 - 500 = 2,500
        assertEquals(2_500L, byId.getValue("acc_cash").currentBalance)
        // 活存：50,000 + 8,000 - 6,000 - 15 = 51,985
        assertEquals(51_985L, byId.getValue("acc_bank").currentBalance)
        // 信用卡待繳：期初 2,000 + 刷卡 10,000 - 繳卡費 6,000 = 6,000（以正數呈現待繳卡費，並於淨值中扣除）
        assertEquals(6_000L, byId.getValue("acc_card").currentBalance)
        // 總淨資產：(2,500 + 51,985) - 6,000 = 48,485
        assertEquals(54_485L, summary.totalAssetBalance)
        assertEquals(6_000L, summary.totalCreditCardDebt)
        assertEquals(48_485L, summary.totalNetAssets)

        // 3. 各分類月預算追蹤（娛樂 10,000 / 8,000 -> EXCEEDED 超支 2,000）
        val entertainmentBudget = summary.categoryBudgetSummaries.first {
            it.category == DailyExpenseCategory.ENTERTAINMENT.name
        }
        assertEquals(DailyBudgetStatus.EXCEEDED, entertainmentBudget.status)
        assertEquals(2_000L, entertainmentBudget.overAmount)

        // 4. 標籤統計與 7 欄標準月曆（2026-06 應對齊 7 的倍數）
        assertTrue(summary.tagBreakdown.any { it.tag == "東京旅遊" && it.totalAmount == 10_000L })
        assertTrue(summary.calendarCells.size % 7 == 0)
        assertEquals(30, summary.calendarCells.count { it.inSelectedMonth })
    }

    @Test
    fun jsonBackupV6_roundTripsAccountsTransfersCategoryBudgetsAndSubcategories() {
        val accounts = AccountBalanceEngine.defaultStarterAccounts(isEnglish = false, nowMillis = 1000L)
        val transfer = AccountTransfer(
            id = "tr_roundtrip",
            fromAccountId = AccountBalanceEngine.DEFAULT_BANK_ID,
            toAccountId = AccountBalanceEngine.DEFAULT_CASH_ID,
            amount = 2_000L,
            fee = 5L,
            transferDate = "2026-06-12",
            tags = listOf("提領零用金")
        )
        val catBudgets = mapOf("FOOD" to 8_000L, "SHOPPING" to 5_000L)
        val customSubs = mapOf("FOOD" to listOf("宵夜鹽酥雞", "手搖飲"))

        val settledExpense = DailyExpense(
            id = "dexp_settled",
            title = "已繳清信用卡消費",
            amount = 1_500L,
            category = DailyExpenseCategory.SHOPPING.name,
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "玉山銀行",
            accountId = AccountBalanceEngine.DEFAULT_CREDIT_ID,
            expenseDate = "2026-06-10",
            cardBillSettled = true
        )

        val json = ExportImportCodec.toJsonBackup(
            items = emptyList(),
            bankSettings = emptyList(),
            dailyExpenses = listOf(settledExpense),
            bookkeepingAccounts = accounts,
            accountTransfers = listOf(transfer),
            categoryBudgets = catBudgets,
            customSubcategories = customSubs
        )

        val parsed = ExportImportCodec.parseJsonBackup(json).getOrThrow()
        assertEquals(4, parsed.bookkeepingAccounts.size)
        assertEquals(1, parsed.accountTransfers.size)
        assertEquals(2_000L, parsed.accountTransfers.first().amount)
        assertEquals(5L, parsed.accountTransfers.first().fee)
        assertEquals(catBudgets, parsed.categoryBudgets)
        assertEquals(customSubs, parsed.customSubcategories)
        assertEquals(1, parsed.dailyExpenses.size)
        assertTrue(parsed.dailyExpenses.first().cardBillSettled)
    }

    @Test
    fun statementImport_autoMatchesOrCreatesBankCardAccount_andAppliesSubcategoryTagsAndOverride() {
        val starterAccounts = AccountBalanceEngine.defaultStarterAccounts(isEnglish = false, nowMillis = 1000L)
        val parsedNewBank = ParsedStatementDocument(
            bankName = "星展銀行",
            statementMonth = "2026-06",
            statementClosingDay = 12,
            paymentDueDay = 27,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "誠品生活",
                    transactionDate = "2026-06-08",
                    amount = 1_200L,
                    kind = StatementLineKind.SINGLE,
                    suggestedDailyCategory = DailyExpenseCategory.SHOPPING.name
                ),
                ParsedStatementLine(
                    merchantName = "星巴克",
                    transactionDate = "2026-06-09",
                    amount = 180L,
                    kind = StatementLineKind.SINGLE,
                    suggestedDailyCategory = DailyExpenseCategory.FOOD.name
                )
            )
        )

        // 僅有通用信用卡（linkedBankName 空白）時，應自動建議建立專屬「星展銀行信用卡」
        val outcomeNew = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsedNewBank,
            existingBanks = emptyList(),
            existingAccounts = starterAccounts,
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 6, 15),
            isEnglish = false
        )
        assertNull(outcomeNew.bankResolution.matchedAccountId)
        assertEquals(StatementAccountBindingMode.CREATE_NEW_CARD, outcomeNew.bankResolution.accountBindingMode)
        assertEquals("星展信用卡", outcomeNew.bankResolution.newCardAccountName)

        // 審核階段補填第一筆子分類與 #標籤，並將第二筆覆寫到現金帳戶
        val customizedItems = listOf(
            outcomeNew.items[0].copy(
                subcategory = "日用品",
                tags = listOf("五月採購", "生活")
            ),
            outcomeNew.items[1].copy(
                accountIdOverride = AccountBalanceEngine.DEFAULT_CASH_ID
            )
        )
        val commitReq = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = outcomeNew.bankResolution,
            items = customizedItems,
            existingBanks = emptyList(),
            existingAccounts = starterAccounts,
            settlementStatus = StatementSettlementStatus.PENDING_PAYMENT,
            isEnglish = false
        )

        assertNotNull(commitReq.newBookkeepingAccount)
        val createdCard = commitReq.newBookkeepingAccount!!
        assertEquals("星展信用卡", createdCard.name)
        assertEquals(BookkeepingAccountType.CREDIT_CARD, createdCard.type)
        assertEquals("星展銀行", createdCard.linkedBankName)

        assertEquals(2, commitReq.dailyExpenseUpserts.size)
        val firstExp = commitReq.dailyExpenseUpserts[0].expense
        assertEquals(createdCard.id, firstExp.accountId)
        assertEquals(DailyPaymentMethod.CREDIT_CARD, firstExp.paymentMethod)
        assertEquals("星展銀行", firstExp.bankName)
        assertEquals("日用品", firstExp.subcategory)
        assertEquals(listOf("五月採購", "生活"), firstExp.tags)
        assertFalse(firstExp.cardBillSettled)

        val secondExp = commitReq.dailyExpenseUpserts[1].expense
        assertEquals(AccountBalanceEngine.DEFAULT_CASH_ID, secondExp.accountId)
        assertEquals(DailyPaymentMethod.CASH, secondExp.paymentMethod)

        // 下一次再匯入同銀行（即使使用銀行別名「星展（台灣）」）應自動配對已建立的專屬信用卡
        val accountsWithDbs = starterAccounts + createdCard
        val parsedAlias = parsedNewBank.copy(bankName = "星展（台灣）")
        val outcomeExisting = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsedAlias,
            existingBanks = listOf(BankSetting(id = "b_dbs", bankName = "星展銀行", statementClosingDay = 12, paymentDueDay = 27)),
            existingAccounts = accountsWithDbs,
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 6, 15),
            isEnglish = false
        )
        assertEquals(createdCard.id, outcomeExisting.bankResolution.matchedAccountId)
        assertEquals(StatementAccountBindingMode.USE_EXISTING, outcomeExisting.bankResolution.accountBindingMode)
        assertEquals(createdCard.id, outcomeExisting.bankResolution.selectedAccountId)
    }

    @Test
    fun paidStatement_marksCardBillSettled_andExcludesFromUnpaidDebtWhileKeepingMonthlySpend() {
        val month = YearMonth.of(2026, 5)
        val cash = BookkeepingAccount(
            id = "acc_cash",
            name = "現金",
            type = BookkeepingAccountType.CASH,
            initialBalance = 20_000L
        )
        val cathayCard = BookkeepingAccount(
            id = "acc_card_cathay",
            name = "國泰世華信用卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "國泰世華"
        )
        val accounts = listOf(cash, cathayCard)

        val parsed = ParsedStatementDocument(
            bankName = "國泰世華銀行",
            statementMonth = "2026-05",
            statementClosingDay = 15,
            paymentDueDay = 5,
            items = listOf(
                ParsedStatementLine(
                    merchantName = "高鐵票",
                    transactionDate = "2026-05-03",
                    amount = 1_490L,
                    kind = StatementLineKind.SINGLE,
                    suggestedDailyCategory = DailyExpenseCategory.TRANSPORT.name
                )
            )
        )
        val outcome = StatementReconciliationEngine.reconcileWithDetails(
            parsed = parsed,
            existingBanks = listOf(BankSetting(id = "b_cathay", bankName = "國泰世華", statementClosingDay = 15, paymentDueDay = 5)),
            existingAccounts = accounts,
            existingInstallments = emptyList(),
            existingDailyExpenses = emptyList(),
            today = LocalDate.of(2026, 6, 10)
        )
        // 已過繳款日，預設應判定為 PAID
        assertEquals(StatementSettlementStatus.PAID, outcome.settlementStatus)

        val commitReq = StatementReconciliationEngine.buildCommitRequest(
            bankResolution = outcome.bankResolution,
            items = outcome.items,
            existingBanks = listOf(BankSetting(id = "b_cathay", bankName = "國泰世華", statementClosingDay = 15, paymentDueDay = 5)),
            existingAccounts = accounts,
            settlementStatus = outcome.settlementStatus
        )
        assertEquals(1, commitReq.dailyExpenseUpserts.size)
        val paidImportedExp = commitReq.dailyExpenseUpserts.first().expense
        assertTrue(paidImportedExp.cardBillSettled)
        assertEquals(cathayCard.id, paidImportedExp.accountId)

        // 再加入一筆未繳的 600 元同卡刷卡，驗證總花費與待繳卡費拆算完全正確
        val unpaidExp = DailyExpense(
            id = "e_unpaid",
            title = "全聯採買",
            amount = 600L,
            category = DailyExpenseCategory.FOOD.name,
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "國泰世華",
            accountId = cathayCard.id,
            expenseDate = "2026-05-20",
            cardBillSettled = false
        )

        val portfolio = DailyExpenseEngine.summarize(
            allExpenses = listOf(paidImportedExp, unpaidExp),
            templates = emptyList(),
            selectedMonth = month,
            monthlyBudget = 10_000L,
            referenceDate = LocalDate.of(2026, 5, 25),
            accounts = accounts
        )

        // 當月總花費必須完整保留兩筆：1,490 + 600 = 2,090
        assertEquals(2_090L, portfolio.monthTotal)
        val cardSummary = portfolio.accountSummaries.first { it.account.id == cathayCard.id }
        assertEquals(2_090L, cardSummary.monthExpenseTotal)
        assertEquals(1_490L, cardSummary.monthSettledExpenseTotal)
        assertEquals(600L, cardSummary.monthUnsettledExpenseTotal)
        // 待繳卡費與總卡債僅計未繳清的 600 元，不重複計入已繳清的 1,490 元
        assertEquals(600L, cardSummary.currentBalance)
        assertEquals(600L, portfolio.totalCreditCardDebt)
        assertEquals(19_400L, portfolio.totalNetAssets)
    }

    @Test
    fun isSameBank_preventsShortCodeAndTaiwanBankFalseMatches() {
        assertEquals(false, StatementReconciliationEngine.isSameBank("UBOT", "台灣銀行"))
        assertEquals(false, StatementReconciliationEngine.isSameBank("SCSB", "渣打銀行"))
        assertEquals(false, StatementReconciliationEngine.isSameBank("台灣企銀", "台灣銀行"))
        assertEquals(true, StatementReconciliationEngine.isSameBank("UBOT", "聯邦銀行"))
        assertEquals(true, StatementReconciliationEngine.isSameBank("SCSB", "上海商業儲蓄銀行"))
        assertEquals(true, StatementReconciliationEngine.isSameBank("BOT", "臺灣銀行"))
        assertEquals(true, StatementReconciliationEngine.isSameBank("SC", "渣打銀行"))
    }

    @Test
    fun normalizeTransactionDate_handlesCrossYearDecemberOnJanuaryStatement() {
        assertEquals(
            "2025-12-28",
            StatementReconciliationEngine.normalizeTransactionDate("12/28", "2026-01", "2026-01-15")
        )
        assertEquals(
            "2026-01-05",
            StatementReconciliationEngine.normalizeTransactionDate("01/05", "2026-01", "2026-01-15")
        )
    }

    @Test
    fun creditCardOverpayment_preservesTotalNetAssets() {
        val bank = BookkeepingAccount("acc_b", "Bank", BookkeepingAccountType.BANK, initialBalance = 10_000L)
        val card = BookkeepingAccount("acc_c", "Card", BookkeepingAccountType.CREDIT_CARD, initialBalance = 5_000L)
        val overpayTransfer = AccountTransfer(
            id = "tr_over",
            fromAccountId = bank.id,
            toAccountId = card.id,
            amount = 6_000L,
            fee = 0L,
            transferDate = "2026-05-10"
        )
        val snapshot = AccountBalanceEngine.calculateSummaries(
            accounts = listOf(bank, card),
            allExpenses = emptyList(),
            allIncomes = emptyList(),
            allTransfers = listOf(overpayTransfer),
            selectedMonth = YearMonth.of(2026, 5)
        )
        // 期初淨資產 = 10,000 - 5,000 = 5,000；溢繳 6,000 後淨資產必須維持 5,000（待繳 KPI 仍顯示 0）
        assertEquals(4_000L, snapshot.totalAssetBalance)
        assertEquals(0L, snapshot.totalCreditCardDebt)
        assertEquals(5_000L, snapshot.totalNetAssets)
    }

    @Test
    fun encodeTagsJson_staysValidAndWithinFirestore512CharLimit() {
        val longTags = (1..8).map { idx -> "標\"簽\\$idx" + "a".repeat(18) }
        val encoded = DailyTagNormalizer.encodeTagsJson(longTags)
        assertTrue(encoded.length <= DailyTagNormalizer.MAX_TAGS_JSON_LENGTH)
        val decoded = DailyTagNormalizer.decodeTagsJson(encoded)
        assertTrue(decoded.isNotEmpty())
    }

    @Test
    fun roomMigration8To10_preservesExistingRowsAndEnforcesCompositeAccountPk() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val helperFactory = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
        val config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(null)
            .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(8) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE `daily_expenses` (
                            `id` TEXT NOT NULL,
                            `title` TEXT NOT NULL,
                            `amount` INTEGER NOT NULL,
                            `category` TEXT NOT NULL,
                            `paymentMethod` TEXT NOT NULL,
                            `bankName` TEXT NOT NULL,
                            `expenseDate` TEXT NOT NULL,
                            `notes` TEXT NOT NULL,
                            `recurringTemplateId` TEXT,
                            `generatedCycle` TEXT,
                            `createdAt` INTEGER NOT NULL,
                            `updatedAt` INTEGER NOT NULL,
                            `ownerScope` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE `income_records` (
                            `id` TEXT NOT NULL,
                            `title` TEXT NOT NULL,
                            `category` TEXT NOT NULL,
                            `kind` TEXT NOT NULL,
                            `amount` INTEGER NOT NULL,
                            `receivedDate` TEXT NOT NULL,
                            `active` INTEGER NOT NULL,
                            `notes` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL,
                            `updatedAt` INTEGER NOT NULL,
                            `ownerScope` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "INSERT INTO daily_expenses VALUES ('e1','Coffee',120,'FOOD','CASH','','2026-12-01','',NULL,NULL,1000,1000,'guest')"
                    )
                    db.execSQL(
                        "INSERT INTO income_records VALUES ('i1','Salary','SALARY','FIXED_MONTHLY',50000,'2026-12-01',1,'',1000,1000,'guest')"
                    )
                }
                override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val db = helperFactory.create(config).writableDatabase
        io.github.bojiunwang.dreambar.data.local.LedgerDatabase.MIGRATION_8_9.migrate(db)
        io.github.bojiunwang.dreambar.data.local.LedgerDatabase.MIGRATION_9_10.migrate(db)

        db.query("SELECT title, accountId, subcategory, tagsJson, invoiceNumber, cardBillSettled FROM daily_expenses WHERE id='e1'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals("Coffee", cursor.getString(0))
            assertEquals("", cursor.getString(1))
            assertEquals("", cursor.getString(2))
            assertEquals("[]", cursor.getString(3))
            assertEquals("", cursor.getString(4))
            assertEquals(0, cursor.getInt(5))
        }

        // 驗證複合主鍵 (id, ownerScope)：相同預設 ID 可在 guest 與 alice 並存不互蓋
        db.execSQL("INSERT INTO bookkeeping_accounts VALUES ('acc_default_cash','Guest Cash','CASH',500,'',1,1,0,1000,1000,'guest')")
        db.execSQL("INSERT INTO bookkeeping_accounts VALUES ('acc_default_cash','Alice Cash','CASH',9000,'',1,1,0,1000,1000,'alice')")
        db.query("SELECT COUNT(*) FROM bookkeeping_accounts WHERE id='acc_default_cash'").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(2, cursor.getInt(0))
        }
        db.close()
    }

    @Test
    fun roomV10SinglePkToV11_migratesLosslesslyAndPassesRoomValidation() {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbName = "test_room_v10_to_v11_${System.nanoTime()}.db"
        try {
            val helperFactory = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
            val v10Config = androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(10) {
                    override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        // 建立完整 AI Studio v10 schema（bookkeeping_accounts 單欄主鍵 id + 舊 identity hash）
                        db.execSQL("CREATE TABLE IF NOT EXISTS `installments` (`id` TEXT NOT NULL, `itemName` TEXT NOT NULL, `bankName` TEXT NOT NULL, `totalAmount` INTEGER NOT NULL, `totalPeriods` INTEGER NOT NULL, `remainingPeriods` INTEGER NOT NULL, `amountPerPeriod` INTEGER NOT NULL, `firstPeriodAmount` INTEGER NOT NULL, `interestRate` REAL NOT NULL, `trueZeroAprConfirmed` INTEGER, `handlingFeeAmount` INTEGER NOT NULL, `billingDay` INTEGER NOT NULL, `purchaseDate` TEXT NOT NULL, `category` TEXT NOT NULL, `notes` TEXT NOT NULL, `reminderEnabled` INTEGER NOT NULL, `lastAutoSettledCycle` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `ownerScope` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `bank_settings` (`id` TEXT NOT NULL, `bankName` TEXT NOT NULL, `statementClosingDay` INTEGER NOT NULL, `paymentDueDay` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `ownerScope` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `mortgages` (`id` TEXT NOT NULL, `loanName` TEXT NOT NULL, `bankName` TEXT NOT NULL, `principalAmount` INTEGER NOT NULL, `totalMonths` INTEGER NOT NULL, `gracePeriodMonths` INTEGER NOT NULL, `repaymentMethod` TEXT NOT NULL, `startDate` TEXT NOT NULL, `paymentDay` INTEGER NOT NULL, `initialAnnualRate` REAL NOT NULL, `rateSegmentsJson` TEXT NOT NULL, `prepaymentsJson` TEXT NOT NULL, `paymentOverridesJson` TEXT NOT NULL, `bankActualMonthlyPayment` INTEGER, `lockInPeriodMonths` INTEGER, `earlyPrepaymentPenaltyRate` REAL NOT NULL, `lockInConfirmed` INTEGER NOT NULL, `notes` TEXT NOT NULL, `reminderEnabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `ownerScope` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `ai_interaction_logs` (`id` TEXT NOT NULL, `type` TEXT NOT NULL, `triggerType` TEXT, `targetRecordType` TEXT NOT NULL, `targetRecordId` TEXT, `questionKey` TEXT NOT NULL, `selectedOptionKey` TEXT NOT NULL, `selectedOptionLabel` TEXT NOT NULL, `contextMetricsJson` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `ownerScope` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `ai_coach_profiles` (`ownerScope` TEXT NOT NULL, `totalInteractions` INTEGER NOT NULL, `preferEmergencyFundCount` INTEGER NOT NULL, `preferPrepayMortgageCount` INTEGER NOT NULL, `preferClearInstallmentCount` INTEGER NOT NULL, `preferTreatSelfCount` INTEGER NOT NULL, `preferShortenTermCount` INTEGER NOT NULL, `preferReducePaymentCount` INTEGER NOT NULL, `preferredVoiceStyle` TEXT NOT NULL, `recentDecisionBulletsJson` TEXT NOT NULL, `learningVersion` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`ownerScope`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `charity_donations` (`id` TEXT NOT NULL, `organizationName` TEXT NOT NULL, `kind` TEXT NOT NULL, `frequency` TEXT NOT NULL, `amount` INTEGER NOT NULL, `startDate` TEXT NOT NULL, `deductionDay` INTEGER NOT NULL, `paymentMethod` TEXT NOT NULL, `bankName` TEXT NOT NULL, `status` TEXT NOT NULL, `pausedSince` TEXT, `amountHistoryJson` TEXT NOT NULL, `pauseIntervalsJson` TEXT NOT NULL, `customMonthsJson` TEXT NOT NULL, `reminderEnabled` INTEGER NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `ownerScope` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `income_records` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `kind` TEXT NOT NULL, `amount` INTEGER NOT NULL, `receivedDate` TEXT NOT NULL, `active` INTEGER NOT NULL, `notes` TEXT NOT NULL, `accountId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `ownerScope` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `daily_expenses` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `amount` INTEGER NOT NULL, `category` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `bankName` TEXT NOT NULL, `expenseDate` TEXT NOT NULL, `notes` TEXT NOT NULL, `recurringTemplateId` TEXT, `generatedCycle` TEXT, `accountId` TEXT NOT NULL, `subcategory` TEXT NOT NULL, `tagsJson` TEXT NOT NULL, `invoiceNumber` TEXT NOT NULL, `cardBillSettled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `ownerScope` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `bookkeeping_accounts` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `initialBalance` INTEGER NOT NULL, `linkedBankName` TEXT NOT NULL, `includeInNetWorth` INTEGER NOT NULL, `active` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `ownerScope` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `account_transfers` (`id` TEXT NOT NULL, `fromAccountId` TEXT NOT NULL, `toAccountId` TEXT NOT NULL, `amount` INTEGER NOT NULL, `fee` INTEGER NOT NULL, `transferDate` TEXT NOT NULL, `tagsJson` TEXT NOT NULL, `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `ownerScope` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS `recurring_expenses` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `amount` INTEGER NOT NULL, `category` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `bankName` TEXT NOT NULL, `dayOfMonth` INTEGER NOT NULL, `startDate` TEXT NOT NULL, `active` INTEGER NOT NULL, `notes` TEXT NOT NULL, `lastGeneratedCycle` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `ownerScope` TEXT NOT NULL, PRIMARY KEY(`id`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
                        db.execSQL("INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES(42, '52a2f62a4d6d4b2bb509af310ad1f245')")
                        db.execSQL("INSERT INTO bookkeeping_accounts VALUES ('acc_default_cash','My Cash','CASH',3500,'',1,1,0,1000,1000,'guest')")
                        db.execSQL("INSERT INTO account_transfers VALUES ('tr_1','acc_default_cash','acc_bank',500,15,'2026-12-20','[]','note',1000,1000,'guest')")
                    }
                    override fun onUpgrade(db: androidx.sqlite.db.SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
            helperFactory.create(v10Config).writableDatabase.close()

            // 不掛 fallbackToDestructiveMigration，強制驗證 MIGRATION_10_11 + MIGRATION_11_12 + MIGRATION_12_13 + MIGRATION_13_14 100% 通過 Room onValidateSchema
            val roomDb = androidx.room.Room.databaseBuilder(
                context,
                io.github.bojiunwang.dreambar.data.local.LedgerDatabase::class.java,
                dbName
            )
                .addMigrations(
                    io.github.bojiunwang.dreambar.data.local.LedgerDatabase.MIGRATION_8_9,
                    io.github.bojiunwang.dreambar.data.local.LedgerDatabase.MIGRATION_9_10,
                    io.github.bojiunwang.dreambar.data.local.LedgerDatabase.MIGRATION_10_11,
                    io.github.bojiunwang.dreambar.data.local.LedgerDatabase.MIGRATION_11_12,
                    io.github.bojiunwang.dreambar.data.local.LedgerDatabase.MIGRATION_12_13,
                    io.github.bojiunwang.dreambar.data.local.LedgerDatabase.MIGRATION_13_14,
                    io.github.bojiunwang.dreambar.data.local.LedgerDatabase.MIGRATION_14_15
                )
                .allowMainThreadQueries()
                .build()
            val writable = roomDb.openHelper.writableDatabase
            writable.query("SELECT name, initialBalance FROM bookkeeping_accounts WHERE id='acc_default_cash' AND ownerScope='guest'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals("My Cash", c.getString(0))
                assertEquals(3500L, c.getLong(1))
            }
            writable.query("SELECT amount, fee FROM account_transfers WHERE id='tr_1'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(500L, c.getLong(0))
                assertEquals(15L, c.getLong(1))
            }
            writable.execSQL("INSERT INTO bookkeeping_accounts VALUES ('acc_default_cash','Alice Cash','CASH',8000,'',1,1,0,1000,1000,'alice')")
            writable.query("SELECT COUNT(*) FROM bookkeeping_accounts WHERE id='acc_default_cash'").use { c ->
                assertTrue(c.moveToFirst())
                assertEquals(2, c.getInt(0))
            }
            roomDb.close()
        } finally {
            context.deleteDatabase(dbName)
        }
    }
}
