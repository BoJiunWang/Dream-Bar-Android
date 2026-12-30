package io.github.bojiunwang.dreambar

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.bojiunwang.dreambar.data.local.LedgerDatabase
import io.github.bojiunwang.dreambar.data.local.toDomain
import io.github.bojiunwang.dreambar.data.local.toEntity
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * 檔案層級：Test / 對外轉帳（轉給他人／他人轉入）領域與序列化單元測試
 * 套用模式：Invariant Testing + Migration Validation
 *
 * 為什麼這樣設計（Why）：
 * 驗證對外轉帳的四項核心不變量：
 * 1. Option A 手續費會計守恆（分類預算與月支出只計本金，手續費僅在淨結餘與帳戶餘額扣一次）；
 * 2. 負數折抵、現金或信用卡強制歸零手續費；
 * 3. `IncomeEntry` 單筆收入／他人轉入完整出現在明細、日群組加總與搜尋結果；
 * 4. `BANK_TRANSFER` 保留 `bankName` 但不污染 `creditCardBankTotals`，且 CSV 防護公式注入。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExternalBankTransferTest {

    @Test
    fun externalOutboundAndInbound_conserveBalancesAndOptionAFeeAccounting() {
        val month = YearMonth.of(2026, 12)
        val bank = BookkeepingAccount(
            id = "acc_bank",
            name = "玉山活存",
            type = BookkeepingAccountType.BANK,
            initialBalance = 50_000L,
            linkedBankName = "玉山銀行"
        )
        val card = BookkeepingAccount(
            id = "acc_card",
            name = "玉山卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            initialBalance = 0L,
            linkedBankName = "玉山銀行"
        )

        val outbound = DailyExpense(
            id = "exp_out",
            title = "轉給房東",
            amount = 15_000L,
            category = DailyExpenseCategory.HOUSING_BILLS.name,
            paymentMethod = DailyPaymentMethod.BANK_TRANSFER,
            bankName = "玉山銀行",
            accountId = bank.id,
            expenseDate = "2026-12-05",
            transferFee = 15L,
            counterpartyName = "房東陳先生",
            counterpartyBank = "台新銀行"
        )
        val inbound = IncomeRecord(
            id = "inc_in",
            title = "小明分帳轉入",
            category = "OTHER",
            kind = IncomeKind.ONE_TIME_BONUS,
            amount = 2_500L,
            receivedDate = "2026-12-05",
            active = true,
            accountId = bank.id,
            counterpartyName = "王小明",
            counterpartyBank = "國泰世華"
        )
        val internal = AccountTransfer(
            id = "tr_int",
            fromAccountId = bank.id,
            toAccountId = card.id,
            amount = 1_000L,
            fee = 5L,
            transferDate = "2026-12-06"
        )

        val summary = DailyExpenseEngine.summarize(
            allExpenses = listOf(outbound),
            templates = emptyList(),
            selectedMonth = month,
            monthlyBudget = 20_000L,
            referenceDate = LocalDate.of(2026, 12, 10),
            allIncomes = listOf(inbound),
            allTransfers = listOf(internal),
            accounts = listOf(bank, card)
        )

        // 月支出只含本金 15,000（不含內部轉帳 1,000，也不把 15 手續費混入分類預算）
        assertEquals(15_000L, summary.monthTotal)
        assertEquals(2_500L, summary.monthIncomeTotal)
        // 手續費總計 = 內部 5 + 對外 15 = 20；月淨結餘 = 2,500 - 15,000 - 20 = -12,520
        assertEquals(20L, summary.monthTransferFeeTotal)
        assertEquals(-12_520L, summary.monthNetBalance)
        // 銀行餘額：50,000 - 15,000 - 15 + 2,500 - 1,000 - 5 = 36,480
        val bankSummary = summary.accountSummaries.first { it.account.id == bank.id }
        assertEquals(36_480L, bankSummary.currentBalance)
        // 對外銀行轉帳不得污染信用卡帳單統計
        assertTrue(summary.creditCardBankTotals.isEmpty())

        // 2026-12-05 日群組同時包含支出與收入，並正確加總 incomeTotal
        val dayGroup = summary.ledgerDayGroups.first { it.dateIso == "2026-12-05" }
        assertEquals(15_000L, dayGroup.expenseTotal)
        assertEquals(2_500L, dayGroup.incomeTotal)
        assertTrue(dayGroup.entries.any { it is DailyLedgerEntry.ExpenseEntry && it.expense.id == outbound.id })
        assertTrue(dayGroup.entries.any { it is DailyLedgerEntry.IncomeEntry && it.income.id == inbound.id })

        // 搜尋對方姓名可命中
        val searchSummary = DailyExpenseEngine.summarize(
            allExpenses = listOf(outbound),
            templates = emptyList(),
            selectedMonth = month,
            monthlyBudget = null,
            referenceDate = LocalDate.of(2026, 12, 10),
            allIncomes = listOf(inbound),
            accounts = listOf(bank, card),
            searchQuery = "陳先生"
        )
        assertEquals(
            1,
            searchSummary.ledgerDayGroups
                .flatMap { it.entries }
                .count { it is DailyLedgerEntry.ExpenseEntry && it.expense.id == outbound.id }
        )
    }

    @Test
    fun safeTransferFee_zerosInvalidMethodsAndRebates() {
        val cashWithFee = DailyExpense(
            id = "e_cash",
            title = "現金",
            amount = 500L,
            category = DailyExpenseCategory.OTHER.name,
            expenseDate = "2026-12-01",
            paymentMethod = DailyPaymentMethod.CASH,
            transferFee = 15L
        )
        val cardWithFee = DailyExpense(
            id = "e_card",
            title = "刷卡",
            amount = 500L,
            category = DailyExpenseCategory.OTHER.name,
            expenseDate = "2026-12-01",
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            transferFee = 15L
        )
        val refundWithFee = DailyExpense(
            id = "e_refund",
            title = "退款",
            amount = -500L,
            category = DailyExpenseCategory.OTHER.name,
            expenseDate = "2026-12-01",
            paymentMethod = DailyPaymentMethod.BANK_TRANSFER,
            transferFee = 15L
        )
        val validBankFee = DailyExpense(
            id = "e_bank",
            title = "轉帳",
            amount = 500L,
            category = DailyExpenseCategory.OTHER.name,
            expenseDate = "2026-12-01",
            paymentMethod = DailyPaymentMethod.BANK_TRANSFER,
            transferFee = 15L
        )
        assertEquals(0L, cashWithFee.safeTransferFee)
        assertEquals(0L, cardWithFee.safeTransferFee)
        assertEquals(0L, refundWithFee.safeTransferFee)
        assertEquals(15L, validBankFee.safeTransferFee)
    }

    @Test
    fun entityAndJsonRoundTrip_preserveBankNameAndExternalFields() {
        val expense = DailyExpense(
            id = "dexp_ext_1",
            title = "房租轉帳",
            amount = 18_000L,
            category = DailyExpenseCategory.HOUSING_BILLS.name,
            paymentMethod = DailyPaymentMethod.BANK_TRANSFER,
            bankName = "玉山銀行",
            accountId = AccountBalanceEngine.DEFAULT_BANK_ID,
            expenseDate = "2026-12-01",
            transferFee = 15L,
            counterpartyName = "林房東",
            counterpartyBank = "國泰世華"
        )
        val entityRoundTrip = expense.toEntity("guest").toDomain()
        assertEquals("玉山銀行", entityRoundTrip.bankName)
        assertEquals(15L, entityRoundTrip.transferFee)
        assertEquals("林房東", entityRoundTrip.counterpartyName)
        assertEquals("國泰世華", entityRoundTrip.counterpartyBank)

        val income = IncomeRecord(
            id = "inc_ext_1",
            title = "分帳轉入",
            category = "OTHER",
            kind = IncomeKind.ONE_TIME_BONUS,
            amount = 1_200L,
            receivedDate = "2026-12-02",
            accountId = AccountBalanceEngine.DEFAULT_BANK_ID,
            counterpartyName = "王小明",
            counterpartyBank = "台新銀行"
        )
        val json = ExportImportCodec.toJsonBackup(
            items = emptyList(),
            bankSettings = emptyList(),
            dailyExpenses = listOf(expense),
            incomeRecords = listOf(income)
        )
        val parsed = ExportImportCodec.parseJsonBackup(json).getOrThrow()
        assertEquals("玉山銀行", parsed.dailyExpenses.single().bankName)
        assertEquals(15L, parsed.dailyExpenses.single().transferFee)
        assertEquals("林房東", parsed.dailyExpenses.single().counterpartyName)
        assertEquals("國泰世華", parsed.dailyExpenses.single().counterpartyBank)
        assertEquals("王小明", parsed.incomeRecords.single().counterpartyName)
        assertEquals("台新銀行", parsed.incomeRecords.single().counterpartyBank)
    }

    @Test
    fun csvExport_escapesFormulaInjectionAndIncludesExternalTransferColumns() {
        val malicious = DailyExpense(
            id = "dexp_csv",
            title = "=CMD|'/C calc'!A0",
            amount = 100L,
            category = DailyExpenseCategory.OTHER.name,
            paymentMethod = DailyPaymentMethod.BANK_TRANSFER,
            bankName = "玉山銀行",
            expenseDate = "2026-12-03",
            transferFee = 15L,
            counterpartyName = "+Alice",
            counterpartyBank = "@Bank"
        )
        val csv = ExportImportCodec.toDailyExpensesCsvUtf8(listOf(malicious), isEnglish = false)
        assertTrue(csv.contains("轉帳手續費,收款對象,收款銀行"))
        assertTrue(csv.contains("付款銀行"))
        assertTrue(csv.contains("'=CMD"))
        assertTrue(csv.contains("'+Alice"))
        assertTrue(csv.contains("'@Bank"))
        assertFalse(csv.contains(",=CMD"))
    }

    @Test
    fun roomMigration13To14_addsExternalTransferColumnsLosslessly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val helperFactory = FrameworkSQLiteOpenHelperFactory()
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(null)
            .callback(object : SupportSQLiteOpenHelper.Callback(13) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE `daily_expenses` (
                            `id` TEXT NOT NULL, `title` TEXT NOT NULL, `amount` INTEGER NOT NULL,
                            `category` TEXT NOT NULL, `paymentMethod` TEXT NOT NULL, `bankName` TEXT NOT NULL,
                            `expenseDate` TEXT NOT NULL, `notes` TEXT NOT NULL, `recurringTemplateId` TEXT,
                            `generatedCycle` TEXT, `accountId` TEXT NOT NULL, `subcategory` TEXT NOT NULL,
                            `tagsJson` TEXT NOT NULL, `invoiceNumber` TEXT NOT NULL, `cardBillSettled` INTEGER NOT NULL,
                            `billingCycle` TEXT, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL,
                            `ownerScope` TEXT NOT NULL, PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        """
                        CREATE TABLE `income_records` (
                            `id` TEXT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL,
                            `kind` TEXT NOT NULL, `amount` INTEGER NOT NULL, `receivedDate` TEXT NOT NULL,
                            `active` INTEGER NOT NULL, `notes` TEXT NOT NULL, `accountId` TEXT NOT NULL,
                            `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `ownerScope` TEXT NOT NULL,
                            PRIMARY KEY(`id`)
                        )
                        """.trimIndent()
                    )
                    db.execSQL(
                        "INSERT INTO daily_expenses VALUES ('e1','Rent',12000,'HOUSING_BILLS','BANK_TRANSFER','玉山銀行','2026-12-01','',NULL,NULL,'acc_bank','','[]','',0,NULL,1000,1000,'guest')"
                    )
                    db.execSQL(
                        "INSERT INTO income_records VALUES ('i1','Bonus','BONUS','ONE_TIME_BONUS',5000,'2026-12-02',1,'','acc_bank',1000,1000,'guest')"
                    )
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        val db = helperFactory.create(config).writableDatabase
        LedgerDatabase.MIGRATION_13_14.migrate(db)
        db.query("SELECT title, transferFee, counterpartyName, counterpartyBank FROM daily_expenses WHERE id='e1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Rent", c.getString(0))
            assertEquals(0L, c.getLong(1))
            assertEquals("", c.getString(2))
            assertEquals("", c.getString(3))
        }
        db.query("SELECT title, counterpartyName, counterpartyBank FROM income_records WHERE id='i1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("Bonus", c.getString(0))
            assertEquals("", c.getString(1))
            assertEquals("", c.getString(2))
        }
        db.close()
    }
}
