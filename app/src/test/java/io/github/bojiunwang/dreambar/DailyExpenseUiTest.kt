package io.github.bojiunwang.dreambar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.model.DailyLedgerViewMode
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.components.DailyExpenseFormDialog
import io.github.bojiunwang.dreambar.ui.screens.DailyExpenseLedgerSection
import io.github.bojiunwang.dreambar.ui.screens.DashboardScreen
import io.github.bojiunwang.dreambar.ui.screens.LedgerScreen
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerFilterState
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import io.github.bojiunwang.dreambar.widget.DreamWidgetConfigScreen
import io.github.bojiunwang.dreambar.widget.DreamWidgetDisplayConfig
import io.github.bojiunwang.dreambar.widget.DreamWidgetLivePreviewCard
import io.github.bojiunwang.dreambar.widget.DreamWidgetSnapshot
import io.github.bojiunwang.dreambar.widget.WidgetPreviewSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/**
 * 檔案層級：Test / 一般日常記帳（日常小帳）與桌面小工具整合 Compose UI 測試
 * 套用模式：Robolectric + Jetpack Compose UI Test（無須模擬器即可驗證完整互動流程）
 *
 * 為什麼這樣設計（Why）：
 * 1. 驗證帳本頁頂部雙模式切換（`ledger_subtab_installments` ↔ `ledger_subtab_daily_expenses`）順暢顯示日常預算卡片與明細。
 * 2. 驗證記帳表單在選擇「現金」時不顯示刷卡銀行欄、切換「信用卡」後立即展開銀行歸戶輸入欄，並支援行內新增自訂分類。
 * 3. 驗證小工具設定頁新增的「日常小帳」開關（`widget_toggle_daily_expenses`）與即時預覽條（`widget_preview_daily_strip`）正確渲染。
 * 4. 驗證總覽頁「日常小帳 · 生活節奏」摘要卡在 360dp 窄螢幕下將雙操作按鈕獨立置於標題下方，維持等寬且間距達 8dp。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rTW")
class DailyExpenseUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun standaloneBookkeepingScreen_rendersSummaryCardFourViewsAndEntries() {
        val month = YearMonth.of(2026, 5)
        val accounts = AccountBalanceEngine.defaultStarterAccounts(isEnglish = false)
        val expenses = listOf(
            DailyExpense(
                id = "d1",
                title = "早午餐鬆餅",
                amount = 320L,
                category = DailyExpenseCategory.FOOD.name,
                paymentMethod = DailyPaymentMethod.CASH,
                accountId = AccountBalanceEngine.DEFAULT_CASH_ID,
                expenseDate = "2026-05-12"
            )
        )
        val dailySummary = DailyExpenseEngine.summarize(
            allExpenses = expenses,
            templates = emptyList(),
            selectedMonth = month,
            monthlyBudget = 12_000L,
            referenceDate = LocalDate.of(2026, 5, 15),
            accounts = accounts
        )

        composeRule.setContent {
            var currentViewMode by remember { mutableStateOf(DailyLedgerViewMode.LIST) }
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DailyExpenseLedgerSection(
                    uiState = LedgerUiState(
                        dailyExpenses = expenses,
                        bookkeepingAccounts = accounts,
                        dailyExpensePortfolio = dailySummary,
                        currentMonthDailyExpensePortfolio = dailySummary,
                        monthlyDailyBudget = 12_000L,
                        filters = LedgerFilterState(
                            selectedExpenseMonth = month,
                            dailyLedgerViewMode = currentViewMode
                        )
                    ),
                    isEnglish = false,
                    onSelectMonth = {},
                    onViewModeChange = { currentViewMode = it },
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

        composeRule.onNodeWithTag("bookkeeping_compact_header").assertIsDisplayed()
        composeRule.onNodeWithTag("bookkeeping_tab_list").assertIsDisplayed()
        composeRule.onNodeWithTag("bookkeeping_tab_calendar").assertIsDisplayed()
        composeRule.onNodeWithTag("bookkeeping_tab_accounts").assertIsDisplayed()
        composeRule.onNodeWithTag("bookkeeping_tab_stats").assertIsDisplayed()
        composeRule.onNodeWithTag("daily_expense_list")
            .performScrollToNode(hasText("早午餐鬆餅"))
        composeRule.onNodeWithText("早午餐鬆餅").assertIsDisplayed()
    }

    @Test
    fun dailyExpenseForm_showsBankInputOnlyForCreditCardAndSupportsInlineCustomCategory() {
        val addedCategories = mutableListOf<String>()
        var savedExpense: DailyExpense? = null

        composeRule.setContent {
            var customCategories by remember { mutableStateOf(emptyList<String>()) }
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DailyExpenseFormDialog(
                    initialExpense = null,
                    existingBanks = listOf("國泰世華"),
                    bankSettings = listOf(
                        BankSetting(
                            id = "b1",
                            bankName = "玉山銀行",
                            statementClosingDay = 15,
                            paymentDueDay = 28
                        )
                    ),
                    customCategories = customCategories,
                    isEnglish = false,
                    onDismiss = {},
                    onAddCustomCategory = { cat ->
                        addedCategories += cat
                        customCategories = customCategories + cat
                    },
                    onSave = { expense, _ -> savedExpense = expense }
                )
            }
        }

        // 驗證「品項名稱」排序於「金額」之前，與夢想清單新增表單順序一致
        val titleTop = composeRule.onNodeWithTag("daily_form_title_input").getUnclippedBoundsInRoot().top
        val amountTop = composeRule.onNodeWithTag("daily_form_amount_input").getUnclippedBoundsInRoot().top
        assertTrue(
            "日常小帳表單品項名稱應位於金額上方（titleTop=$titleTop, amountTop=$amountTop）",
            titleTop < amountTop
        )

        // 預設為現金，刷卡銀行欄位不應存在
        composeRule.onNodeWithTag("daily_form_bank_input").assertDoesNotExist()

        // 輸入金額並新增行內自訂分類
        composeRule.onNodeWithTag("daily_form_amount_input").performScrollTo().performTextInput("480")
        composeRule.onNodeWithTag("daily_cat_inline_add_btn").performScrollTo().performClick()
        composeRule.onNodeWithTag("daily_cat_inline_input").performScrollTo().performTextInput("毛孩點心")
        composeRule.onNodeWithTag("daily_cat_inline_confirm_btn").performScrollTo().performClick()
        assertEquals(listOf("毛孩點心"), addedCategories)

        // 切換為信用卡，立即顯示刷卡銀行輸入欄與快速銀行晶片
        composeRule.onNodeWithTag("daily_payment_credit_card").performScrollTo().performClick()
        composeRule.onNodeWithTag("daily_bank_chip_玉山銀行").performScrollTo().performClick()
        composeRule.onNodeWithTag("daily_form_bank_input").performScrollTo().assertIsDisplayed()

        // 儲存並驗證帶出的模型欄位
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("daily_form_save_btn").performClick()
        composeRule.waitForIdle()
        assertTrue(savedExpense != null)
        assertEquals(480L, savedExpense?.amount)
        assertEquals("毛孩點心", savedExpense?.category)
        assertEquals(DailyPaymentMethod.CREDIT_CARD, savedExpense?.paymentMethod)
        assertEquals("玉山銀行", savedExpense?.bankName)
    }

    @Test
    fun ledgerAndDailySearchBars_focusAndAcceptInputImmediatelyOnTap() {
        var installmentQuery = ""
        var dailyQuery = ""
        val month = YearMonth.of(2026, 5)
        val dailySummary = DailyExpenseEngine.summarize(
            allExpenses = emptyList(),
            templates = emptyList(),
            selectedMonth = month,
            monthlyBudget = 12_000L,
            referenceDate = LocalDate.of(2026, 5, 15)
        )

        composeRule.setContent {
            var showBookkeeping by remember { mutableStateOf(false) }
            var instSearch by remember { mutableStateOf("") }
            var dailySearch by remember { mutableStateOf("") }
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                if (!showBookkeeping) {
                    LedgerScreen(
                        uiState = LedgerUiState(
                            filters = LedgerFilterState(searchQuery = instSearch)
                        ),
                        isEnglish = false,
                        onSearchChange = {
                            instSearch = it
                            installmentQuery = it
                        },
                        onBankFilterChange = {},
                        onStatusFilterChange = {},
                        onSortChange = {},
                        onAdjustPeriod = { _, _ -> },
                        onEditItem = {},
                        onShareItemCard = {},
                        onDeleteItem = {},
                        onImportPdfStatement = { showBookkeeping = true }
                    )
                } else {
                    DailyExpenseLedgerSection(
                        uiState = LedgerUiState(
                            dailyExpensePortfolio = dailySummary,
                            currentMonthDailyExpensePortfolio = dailySummary,
                            filters = LedgerFilterState(
                                selectedExpenseMonth = month,
                                dailyExpenseSearchQuery = dailySearch
                            )
                        ),
                        isEnglish = false,
                        onSelectMonth = {},
                        onViewModeChange = {},
                        onSelectCalendarDate = {},
                        onSearchChange = {
                            dailySearch = it
                            dailyQuery = it
                        },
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
        }

        // 1. 分期清單搜尋列點擊後立即取得焦點並可輸入
        val ledgerSearch = composeRule.onNodeWithTag("ledger_search_input")
        ledgerSearch.performClick()
        composeRule.waitForIdle()
        ledgerSearch.assertIsFocused()
        ledgerSearch.performTextInput("MacBook")
        composeRule.waitForIdle()
        assertEquals("MacBook", installmentQuery)

        // 2. 切至獨立記帳頁並展開收合式搜尋篩選列，點擊搜尋列立即取得焦點並可輸入
        composeRule.onNodeWithTag("ledger_ai_import_pdf_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("bookkeeping_toggle_filter_btn").performClick()
        composeRule.waitForIdle()
        val dailySearchNode = composeRule.onNodeWithTag("daily_search_input")
        dailySearchNode.performClick()
        composeRule.waitForIdle()
        dailySearchNode.assertIsFocused()
        dailySearchNode.performTextInput("拿鐵")
        composeRule.waitForIdle()
        assertEquals("拿鐵", dailyQuery)
    }

    @Test
    fun widgetConfigAndLivePreview_togglesAndDisplaysDailyExpensesStrip() {
        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                DreamWidgetConfigScreen(
                    appWidgetId = -1,
                    isTemplateMode = true,
                    appPreferences = AppPreferences(
                        themeMode = ThemeMode.LIGHT,
                        dynamicColorEnabled = false
                    ),
                    onBack = {},
                    onSavedWidget = {}
                )
            }
        }

        composeRule.onNode(hasScrollAction()).performScrollToKey("content_toggles")
        val dailyToggle = composeRule.onNodeWithTag("widget_toggle_daily_expenses")
        dailyToggle.performScrollTo().assertIsDisplayed()
        dailyToggle.assertIsOff()
        dailyToggle.performClick()
        dailyToggle.assertIsOn()
    }

    @Test
    fun widgetLivePreview4x4_rendersDailyExpenseStripWhenEnabled() {
        val snapshot = DreamWidgetSnapshot(
            monthlyDueTotal = 12_000L,
            remainingDebtTotal = 60_000L,
            overallProgress = 0.5f,
            dailyMonthTotal = 4_200L,
            dailyMonthlyBudget = 12_000L,
            dailyBudgetUsageRatio = 0.35f,
            dailyExpenseCount = 6,
            hasAnyRecord = true,
            updatedTimeText = "12:30"
        )
        val config = DreamWidgetDisplayConfig(
            showMonthlyDue = true,
            showRemainingDebt = true,
            showProgressBar = true,
            showDailyExpenses = true
        )

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
                Box(modifier = Modifier.width(300.dp)) {
                    DreamWidgetLivePreviewCard(
                        snapshot = snapshot,
                        config = config,
                        previewSize = WidgetPreviewSize.EXPANDED_4X4,
                        dreamSpriteEnabled = false
                    )
                }
            }
        }

        composeRule.onNodeWithTag("widget_preview_daily_strip").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "zh-rTW-w360dp-h900dp")
    fun dashboardScreen_dailySummaryCard_emptyState_placesActionButtonsBelowHeaderWithoutCrowding() {
        var quickAddClicks = 0
        var scanInvoiceClicks = 0
        var openTabClicks = 0

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                Box(modifier = Modifier.size(width = 360.dp, height = 900.dp)) {
                    DashboardScreen(
                        uiState = LedgerUiState(),
                        isEnglish = false,
                        onManageBanksClick = {},
                        onDeleteBankSetting = { _, _ -> },
                        onDonutDimensionChange = {},
                        onTimelineRangeChange = {},
                        onOpenDailyExpensesTab = { openTabClicks += 1 },
                        onQuickAddDailyExpense = { quickAddClicks += 1 },
                        onScanInvoiceClick = { scanInvoiceClicks += 1 }
                    )
                }
            }
        }

        composeRule.onNode(hasScrollAction()).performScrollToKey("daily_summary_card")
        composeRule.waitForIdle()

        val titleNode = composeRule.onNodeWithText("日常小帳 · 生活節奏").assertIsDisplayed()
        val quickAddNode = composeRule.onNodeWithTag("dashboard_quick_add_daily_btn").assertIsDisplayed()
        val scanInvoiceNode = composeRule.onNodeWithTag("dashboard_scan_invoice_btn").assertIsDisplayed()
        val openTabNode = composeRule.onNodeWithTag("dashboard_open_daily_btn").assertIsDisplayed()

        val titleBounds = titleNode.getUnclippedBoundsInRoot()
        val quickAddBounds = quickAddNode.getUnclippedBoundsInRoot()
        val scanBounds = scanInvoiceNode.getUnclippedBoundsInRoot()
        val openTabBounds = openTabNode.getUnclippedBoundsInRoot()

        assertTrue("Quick log button should sit below header title", quickAddBounds.top >= titleBounds.bottom)
        assertTrue("Scan invoice button should sit below header title", scanBounds.top >= titleBounds.bottom)
        assertTrue("Open pocket button should sit below header title", openTabBounds.top >= titleBounds.bottom)
        val quickCenterY = (quickAddBounds.top.value + quickAddBounds.bottom.value) / 2f
        val openCenterY = (openTabBounds.top.value + openTabBounds.bottom.value) / 2f
        val scanCenterY = (scanBounds.top.value + scanBounds.bottom.value) / 2f
        assertTrue("Action buttons should share the same vertical row", abs(quickCenterY - openCenterY) <= 1.5f)
        assertTrue("Action buttons should share the same vertical row", abs(quickCenterY - scanCenterY) <= 1.5f)
        assertTrue("Primary action buttons should have equal width", abs(quickAddBounds.width.value - openTabBounds.width.value) <= 2f)
        assertTrue("Gap between adjacent buttons should be at least 8dp", openTabBounds.left.value - quickAddBounds.right.value >= 7.5f)
        assertTrue("Gap between adjacent buttons should be at least 8dp", scanBounds.left.value - openTabBounds.right.value >= 7.5f)

        quickAddNode.performClick()
        scanInvoiceNode.performClick()
        openTabNode.performClick()
        assertEquals(1, quickAddClicks)
        assertEquals(1, scanInvoiceClicks)
        assertEquals(1, openTabClicks)
    }

    @Test
    @Config(sdk = [36], qualifiers = "zh-rTW-w360dp-h900dp")
    fun dashboardScreen_dailySummaryCard_populatedState_rendersBadgesActionsAndToggleInOrder() {
        val month = YearMonth.of(2026, 12)
        val dailySummary = DailyExpenseEngine.summarize(
            allExpenses = listOf(
                DailyExpense(
                    id = "d1",
                    title = "手沖拿鐵",
                    amount = 150L,
                    category = DailyExpenseCategory.FOOD.name,
                    paymentMethod = DailyPaymentMethod.CASH,
                    expenseDate = "2026-12-10"
                )
            ),
            templates = emptyList(),
            selectedMonth = month,
            monthlyBudget = 10_000L,
            referenceDate = LocalDate.of(2026, 12, 15)
        )

        composeRule.setContent {
            InstallmentLedgerTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
                Box(modifier = Modifier.size(width = 360.dp, height = 900.dp)) {
                    DashboardScreen(
                        uiState = LedgerUiState(
                            currentMonthDailyExpensePortfolio = dailySummary,
                            monthlyDailyBudget = 10_000L
                        ),
                        isEnglish = false,
                        onManageBanksClick = {},
                        onDeleteBankSetting = { _, _ -> },
                        onDonutDimensionChange = {},
                        onTimelineRangeChange = {}
                    )
                }
            }
        }

        composeRule.onNode(hasScrollAction()).performScrollToKey("daily_summary_card")
        composeRule.waitForIdle()

        val titleBounds = composeRule.onNodeWithText("日常小帳 · 生活節奏")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val quickAddBounds = composeRule.onNodeWithTag("dashboard_quick_add_daily_btn")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        composeRule.onNodeWithTag("dashboard_open_daily_btn").assertIsDisplayed()
        // ExpressiveSwitchRow 外層 toggleable 會合併子節點語意，因此改以 useUnmergedTree 查詢內層 Switch
        val switchBounds = composeRule
            .onNodeWithTag("dashboard_include_daily_switch", useUnmergedTree = true)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()

        assertTrue(
            "Dual buttons should sit below header title",
            titleBounds.bottom <= quickAddBounds.top
        )
        assertTrue(
            "Include switch should sit below dual buttons",
            quickAddBounds.bottom <= switchBounds.top
        )
    }
}
