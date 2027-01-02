package io.github.bojiunwang.dreambar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.ScheduledBillProjectionEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.ProjectedScheduledBill
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillMonthlyOverride
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.components.ScheduledBillOverrideContent
import io.github.bojiunwang.dreambar.ui.screens.DailyExpenseLedgerSection
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerFilterState
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/**
 * 檔案層級：Test / 記帳頁自動帶入帳單顯示與單月覆寫表單 Compose UI 回歸測試
 * 套用模式：Robolectric + Jetpack Compose UI Test
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證記帳頁明細清單正確渲染自動帶入的房貸、分期、愛心捐款與銀行信用卡帳單列，點擊能正確回呼目標帳單。
 * 2. 驗證 `ScheduledBillOverrideContent` 編輯本月實扣金額、開啟「本月略過」並按下儲存後，
 *    正確產出對應的 `ScheduledBillMonthlyOverride` 覆寫物件。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW-w412dp-h915dp")
class ScheduledBillLedgerUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dailyLedgerSection_rendersScheduledBillRowsAndInvokesEditCallback() {
        val month = YearMonth.of(2026, 6)
        val accounts = listOf(
            BookkeepingAccount(
                id = "bank_esun",
                name = "玉山活存",
                type = BookkeepingAccountType.BANK,
                initialBalance = 150_000L,
                linkedBankName = "玉山銀行"
            ),
            BookkeepingAccount(
                id = "card_esun",
                name = "玉山信用卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                initialBalance = 0L,
                linkedBankName = "玉山銀行"
            )
        )
        val mortgage = MortgageLoan(
            id = "loan_1",
            loanName = "小窩房貸",
            bankName = "玉山銀行",
            principalAmount = 5_000_000L,
            totalMonths = 360,
            repaymentMethod = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT,
            startDate = "2026-01-01",
            paymentDay = 15,
            initialAnnualRate = 2.1,
            bankActualMonthlyPayment = 22_000L
        )
        val installment = InstallmentItem(
            id = "inst_1",
            itemName = "筆電分期",
            bankName = "玉山銀行",
            totalAmount = 36_000L,
            totalPeriods = 12,
            remainingPeriods = 8,
            amountPerPeriod = 3_000L,
            firstPeriodAmount = 3_000L,
            billingDay = 10,
            purchaseDate = "2026-02-01",
            category = "TECH"
        )
        val charity = CharityDonation(
            id = "char_1",
            organizationName = "家扶基金會",
            kind = CharityDonationKind.RECURRING,
            frequency = CharityDonationFrequency.MONTHLY,
            amount = 1_000L,
            startDate = "2026-01-05",
            deductionDay = 12,
            status = CharityDonationStatus.ACTIVE,
            paymentMethod = CharityPaymentMethod.CREDIT_CARD,
            bankName = "玉山銀行"
        )
        val bankSetting = BankSetting(
            id = "bs_1",
            bankName = "玉山銀行",
            statementClosingDay = 10,
            paymentDueDay = 25
        )
        val dailyExpense = DailyExpense(
            id = "exp_1",
            title = "咖啡",
            amount = 200L,
            category = DailyExpenseCategory.FOOD.name,
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "玉山銀行",
            accountId = "card_esun",
            expenseDate = "2026-06-08"
        )

        val portfolio = DailyExpenseEngine.summarize(
            allExpenses = listOf(dailyExpense),
            templates = emptyList(),
            selectedMonth = month,
            referenceDate = LocalDate.of(2026, 6, 28),
            accounts = accounts,
            includeScheduledBills = true,
            installments = listOf(installment),
            mortgages = listOf(mortgage),
            charityDonations = listOf(charity),
            bankSettings = listOf(bankSetting),
            autoBillDeductionBaselineMonth = month
        )
        val uiState = LedgerUiState(
            installments = listOf(installment),
            mortgages = listOf(mortgage),
            charityDonations = listOf(charity),
            bankSettings = listOf(bankSetting),
            bookkeepingAccounts = accounts,
            dailyExpenses = listOf(dailyExpense),
            dailyExpensePortfolio = portfolio,
            filters = LedgerFilterState(selectedExpenseMonth = month)
        )

        val mortgageKey = ScheduledBillProjectionEngine.overrideKey(
            ScheduledBillKind.MORTGAGE,
            mortgage.id,
            month
        )
        var clickedBill: ProjectedScheduledBill? = null

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DailyExpenseLedgerSection(
                    uiState = uiState,
                    isEnglish = false,
                    onSelectMonth = {},
                    onViewModeChange = {},
                    onSelectCalendarDate = {},
                    onSearchChange = {},
                    onCategoryFilterChange = {},
                    onAccountFilterChange = {},
                    onTagFilterChange = {},
                    onClearFilters = {},
                    onDrillDownToList = { _, _, _ -> },
                    onToggleIncludeInDashboard = {},
                    onOpenQuickEntryForDate = {},
                    onOpenQuickTransfer = {},
                    onScanInvoiceClick = {},
                    onEditExpense = {},
                    onDeleteExpenseWithUndo = {},
                    onEditTransfer = {},
                    onDeleteTransferWithUndo = {},
                    onEditScheduledBill = { clickedBill = it },
                    onOpenAddAccount = {},
                    onEditAccount = {},
                    onOpenBudgetDialog = {},
                    onOpenCategoryBudgetsDialog = {},
                    onOpenRecurringDialog = {},
                    onOpenCustomCategoriesDialog = {},
                    onOpenSubcategoriesDialog = {},
                    onExportDailyCsv = {}
                )
            }
        }
        composeRule.waitForIdle()

        val mortgageNode = composeRule.onNodeWithTag("scheduled_bill_row_$mortgageKey")
        mortgageNode.assertIsDisplayed()
        // 確認刷卡分期列顯示信用卡帳戶（玉山信用卡），而非誤顯示成活存帳戶（玉山活存）
        val instKey = ScheduledBillProjectionEngine.overrideKey(
            ScheduledBillKind.INSTALLMENT,
            installment.id,
            month
        )
        composeRule.onNodeWithTag("scheduled_bill_row_$instKey", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNode(
            androidx.compose.ui.test.hasAnyAncestor(
                androidx.compose.ui.test.hasTestTag("scheduled_bill_row_$instKey")
            ) and hasText("玉山信用卡", substring = true),
            useUnmergedTree = true
        ).assertExists()

        mortgageNode.performClick()

        val resolvedBill = clickedBill
        assertNotNull(resolvedBill)
        assertEquals(ScheduledBillKind.MORTGAGE, resolvedBill!!.kind)
        assertEquals(22_000L, resolvedBill.amount)
    }

    @Test
    fun overrideSheetContent_editsAmountAndSkipAndSavesOverride() {
        val bill = ProjectedScheduledBill(
            kind = ScheduledBillKind.MORTGAGE,
            sourceId = "loan_1",
            cycleYearMonth = "2026-06",
            overrideKey = "MORTGAGE|loan_1|2026-06",
            title = "小窩房貸",
            bankName = "玉山銀行",
            amount = 22_000L,
            defaultAmount = 22_000L,
            dateIso = "2026-06-15",
            defaultDateIso = "2026-06-15",
            paymentAccountId = "bank_esun",
            defaultPaymentAccountId = "bank_esun"
        )
        val accounts = listOf(
            BookkeepingAccount(
                id = "bank_esun",
                name = "玉山活存",
                type = BookkeepingAccountType.BANK,
                initialBalance = 150_000L,
                linkedBankName = "玉山銀行"
            )
        )
        var savedOverride: ScheduledBillMonthlyOverride? = null

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                var ignored by remember { mutableStateOf(false) }
                ScheduledBillOverrideContent(
                    bill = bill,
                    accounts = accounts,
                    onSaveOverride = { savedOverride = it },
                    onResetOverride = { ignored = true },
                    onOpenSourceEditor = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("scheduled_bill_amount_input")
            .performScrollTo()
            .performTextReplacement("23500")
        composeRule.onNodeWithTag("scheduled_bill_skip_switch")
            .performScrollTo()
            .performClick()
        composeRule.onNodeWithTag("scheduled_bill_save_button")
            .performScrollTo()
            .performClick()

        val resolvedOverride = savedOverride
        assertNotNull(resolvedOverride)
        assertEquals(23_500L, resolvedOverride!!.overrideAmount)
        assertTrue(resolvedOverride.skipped)
    }

    @Test
    fun overrideSheetContent_zeroAmountShowsErrorAndDisablesSaveButton() {
        val bill = ProjectedScheduledBill(
            kind = ScheduledBillKind.MORTGAGE,
            sourceId = "loan_1",
            cycleYearMonth = "2026-06",
            overrideKey = "MORTGAGE|loan_1|2026-06",
            title = "小窩房貸",
            bankName = "玉山銀行",
            amount = 22_000L,
            defaultAmount = 22_000L,
            dateIso = "2026-06-15",
            defaultDateIso = "2026-06-15",
            paymentAccountId = "bank_esun",
            defaultPaymentAccountId = "bank_esun"
        )
        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                ScheduledBillOverrideContent(
                    bill = bill,
                    accounts = emptyList(),
                    onSaveOverride = {},
                    onResetOverride = {},
                    onOpenSourceEditor = {},
                    onDismiss = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("scheduled_bill_amount_input")
            .performScrollTo()
            .performTextReplacement("0")
        composeRule.waitForIdle()

        composeRule.onNode(hasText("填一個大於 0 的金額吧", substring = true))
            .assertIsDisplayed()
        composeRule.onNodeWithTag("scheduled_bill_save_button")
            .performScrollTo()
            .assertIsNotEnabled()
    }
}
