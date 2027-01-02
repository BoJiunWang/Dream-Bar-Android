package io.github.bojiunwang.dreambar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.BankSummaryRow
import io.github.bojiunwang.dreambar.domain.model.BankSummarySortOption
import io.github.bojiunwang.dreambar.domain.model.FinancialSummary
import io.github.bojiunwang.dreambar.ui.screens.DashboardScreen
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerFilterState
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 檔案層級：Test / 總覽頁「各銀行本期帳單」排序演算與 Compose UI 互動驗證
 * 套用模式：純函式單元測試 + Robolectric Compose UI 測試（免模擬器快速回歸）
 *
 * 為什麼這樣設計（Why）：
 * 同時驗證領域層 `FinancialSummaryCalculator.sortBankSummaryRows` 的五種排序規則（含未設定日期排至尾端），
 * 以及 `DashboardScreen` 透過共用 `ExpressiveSortIconButton` 切換排序後，畫面上的銀行卡片實際垂直順序、
 * 排序狀態標籤與「離圓夢還差」正向文案皆正確呈現。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW")
class BankSummarySortTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val sampleRows = listOf(
        BankSummaryRow(
            bankName = "兆豐銀行",
            activeCount = 2,
            monthlyDue = 8_000L,
            remainingTotal = 72_000L,
            statementClosingDay = 3,
            paymentDueDay = 18
        ),
        BankSummaryRow(
            bankName = "玉山銀行",
            activeCount = 4,
            monthlyDue = 22_000L,
            remainingTotal = 40_000L,
            statementClosingDay = 21,
            paymentDueDay = 7
        ),
        BankSummaryRow(
            bankName = "中國信託",
            activeCount = 3,
            monthlyDue = 12_000L,
            remainingTotal = 10_000L,
            statementClosingDay = 12,
            paymentDueDay = 2
        ),
        BankSummaryRow(
            bankName = "台新銀行",
            activeCount = 1,
            monthlyDue = 3_000L,
            remainingTotal = 90_000L,
            statementClosingDay = null,
            paymentDueDay = null
        )
    )

    @Test
    fun sortBankSummaryRows_supportsAmountDueDayClosingDayAndRemaining() {
        val byMonthlyDesc = FinancialSummaryCalculator.sortBankSummaryRows(
            sampleRows,
            BankSummarySortOption.MONTHLY_DUE_DESC
        ).map { it.bankName }
        assertEquals(listOf("玉山銀行", "中國信託", "兆豐銀行", "台新銀行"), byMonthlyDesc)

        val byMonthlyAsc = FinancialSummaryCalculator.sortBankSummaryRows(
            sampleRows,
            BankSummarySortOption.MONTHLY_DUE_ASC
        ).map { it.bankName }
        assertEquals(listOf("台新銀行", "兆豐銀行", "中國信託", "玉山銀行"), byMonthlyAsc)

        // 扣款日：中國信託(2) < 玉山(7) < 兆豐(18)，未設定的台新排最末
        val byPaymentDueAsc = FinancialSummaryCalculator.sortBankSummaryRows(
            sampleRows,
            BankSummarySortOption.PAYMENT_DUE_DAY_ASC
        ).map { it.bankName }
        assertEquals(listOf("中國信託", "玉山銀行", "兆豐銀行", "台新銀行"), byPaymentDueAsc)

        // 結帳日：兆豐(3) < 中國信託(12) < 玉山(21)，未設定的台新排最末
        val byClosingAsc = FinancialSummaryCalculator.sortBankSummaryRows(
            sampleRows,
            BankSummarySortOption.CLOSING_DAY_ASC
        ).map { it.bankName }
        assertEquals(listOf("兆豐銀行", "中國信託", "玉山銀行", "台新銀行"), byClosingAsc)

        val byRemainingDesc = FinancialSummaryCalculator.sortBankSummaryRows(
            sampleRows,
            BankSummarySortOption.REMAINING_DESC
        ).map { it.bankName }
        assertEquals(listOf("台新銀行", "兆豐銀行", "玉山銀行", "中國信託"), byRemainingDesc)
    }

    @Test
    fun dashboardBankSummary_sortMenuSwitchesOrderAndDisplaysPositiveDreamCopy() {
        var activeSort by mutableStateOf(BankSummarySortOption.MONTHLY_DUE_DESC)

        val sampleRowsWithZero = sampleRows + BankSummaryRow(
            bankName = "聯邦銀行",
            activeCount = 1,
            monthlyDue = 2_500L,
            remainingTotal = 0L,
            statementClosingDay = 25,
            paymentDueDay = 10
        )

        val summary = FinancialSummary(
            monthlyDueTotal = 47_500L,
            remainingDebtTotal = 212_000L,
            totalOriginalAmount = 300_000L,
            totalPaidAmount = 88_000L,
            overallProgress = 0.29f,
            estimatedPayoffMonth = "2028-06",
            nextMonthFreedAmount = 0L,
            activeCount = 11,
            paidOffCount = 1,
            bankSummaryRows = sampleRowsWithZero
        )

        composeRule.setContent {
            InstallmentLedgerTheme(language = AppLanguage.ZH_TW, dynamicColor = false) {
                DashboardScreen(
                    uiState = LedgerUiState(
                        summary = summary,
                        filters = LedgerFilterState(bankSummarySortOption = activeSort)
                    ),
                    isEnglish = false,
                    onManageBanksClick = {},
                    onDeleteBankSetting = { _, _ -> },
                    onDonutDimensionChange = {},
                    onTimelineRangeChange = {},
                    onBankSummarySortChange = { activeSort = it }
                )
            }
        }

        // 先捲動總覽 LazyColumn 至各銀行本期帳單區段，再驗證正向「離圓夢還差」文案與排序互動
        composeRule.onNodeWithTag("dashboard_lazy_list").performScrollToKey("bank_summary")
        composeRule.waitForIdle()

        composeRule.onNode(hasTestTag("dashboard_bank_sort_button")).assertExists()
        composeRule.onNodeWithTag("dashboard_bank_active_sort_label")
            .assertTextContains("本期金額由高到低", substring = true)
        composeRule.onNodeWithText("離圓夢還差 NT$40,000", substring = false).assertExists()
        composeRule.onNodeWithText("離圓夢還差 NT$0", substring = false).assertDoesNotExist()

        // 預設排序（本期金額由高到低）：玉山(22,000) 排在 中國信託(12,000) 上方
        val esunTopBefore = composeRule.onNodeWithTag("dashboard_bank_row_玉山銀行")
            .getUnclippedBoundsInRoot().top
        val ctbcTopBefore = composeRule.onNodeWithTag("dashboard_bank_row_中國信託")
            .getUnclippedBoundsInRoot().top
        assertTrue("預設應依本期金額高至低排序，玉山應在中國信託上方", esunTopBefore < ctbcTopBefore)

        // 開啟 M3 Expressive 排序選單並切換為「繳款日由早到晚」
        composeRule.onNodeWithTag("dashboard_bank_sort_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("dashboard_bank_sort_opt_payment_due_day_asc")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(BankSummarySortOption.PAYMENT_DUE_DAY_ASC, activeSort)
        composeRule.onNodeWithTag("dashboard_bank_active_sort_label")
            .assertTextContains("繳款日由早到晚", substring = true)

        // 切換為扣款日後：中國信託(2日) 應排在 玉山(7日) 上方
        val ctbcTopAfterDue = composeRule.onNodeWithTag("dashboard_bank_row_中國信託")
            .getUnclippedBoundsInRoot().top
        val esunTopAfterDue = composeRule.onNodeWithTag("dashboard_bank_row_玉山銀行")
            .getUnclippedBoundsInRoot().top
        assertTrue("依扣款日排序後，中國信託(2日)應在玉山(7日)上方", ctbcTopAfterDue < esunTopAfterDue)

        // 再切換為「結帳日由早到晚」：兆豐(3日) 應排在 中國信託(12日) 上方
        composeRule.onNodeWithTag("dashboard_bank_sort_button").performClick()
        composeRule.onNodeWithTag("dashboard_bank_sort_opt_closing_day_asc")
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        assertEquals(BankSummarySortOption.CLOSING_DAY_ASC, activeSort)
        val megaTopAfterClosing = composeRule.onNodeWithTag("dashboard_bank_row_兆豐銀行")
            .getUnclippedBoundsInRoot().top
        val ctbcTopAfterClosing = composeRule.onNodeWithTag("dashboard_bank_row_中國信託")
            .getUnclippedBoundsInRoot().top
        assertTrue("依結帳日排序後，兆豐(3日)應在中國信託(12日)上方", megaTopAfterClosing < ctbcTopAfterClosing)
    }
}
