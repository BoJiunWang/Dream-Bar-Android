package io.github.bojiunwang.dreambar.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.AccountBalanceSummary
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry
import io.github.bojiunwang.dreambar.domain.model.DailyLedgerViewMode
import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.ProjectedScheduledBill
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import io.github.bojiunwang.dreambar.ui.components.BookkeepingAccountsView
import io.github.bojiunwang.dreambar.ui.components.CreditCardAccountDetailSheet
import io.github.bojiunwang.dreambar.ui.components.DailyExpenseCalendarView
import io.github.bojiunwang.dreambar.ui.components.DailyExpenseStatsView
import io.github.bojiunwang.dreambar.ui.components.dailyExpensePaymentSourceLabel
import io.github.bojiunwang.dreambar.ui.components.ExpressiveBadge
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonSize
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonVariant
import io.github.bojiunwang.dreambar.ui.components.ExpressiveCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveConnectedButtonGroup
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButtonStyle
import io.github.bojiunwang.dreambar.ui.components.ExpressiveLinearProgressBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSearchBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSelectChip
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSurfacePanel
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSwitch
import io.github.bojiunwang.dreambar.ui.components.dailyCategoryAccentColor
import io.github.bojiunwang.dreambar.ui.components.dailyCategoryDisplayLabel
import io.github.bojiunwang.dreambar.ui.components.dailyCategoryIcon
import io.github.bojiunwang.dreambar.ui.components.formatScheduledBillAccountLabel
import io.github.bojiunwang.dreambar.ui.components.iconSize
import io.github.bojiunwang.dreambar.ui.components.iconSpacing
import io.github.bojiunwang.dreambar.ui.components.scheduledBillBadgeColors
import io.github.bojiunwang.dreambar.ui.components.scheduledBillIcon
import io.github.bojiunwang.dreambar.ui.components.scheduledBillKindLabel
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * 檔案層級：UI / 獨立「記帳」一級主分頁（明細・月曆・帳戶・統計四合一）
 * 套用模式：Stateless Composite Screen + State Hoisting + M3 Expressive Surfaces
 * 原生 API：Jetpack Compose LazyColumn、SwipeToDismissBox、DropdownMenuPopup/DropdownMenuGroup、
 *           M3 Expressive Connected Button Group & LinearWavyProgressIndicator
 *
 * 為什麼這樣設計（Why）：
 * 1. 將日常記帳獨立為一級主分頁，同時絕不降級圓夢四模組（總覽／分期／築巢／公益），
 *    讓使用者 1 鍵直達最常開啟的記帳體驗，頂部以精簡三欄「本月收入／本月支出／本月結餘」取代厚重表頭，
 *    一屏可視 6–8 筆緊湊明細，並把搜尋與多維篩選列收合以節省縱向空間。
 * 2. 點整筆直接開啟計算機編輯，左滑快速刪除並觸發 Snackbar「復原」，
 *    完整串聯「明細／月曆／帳戶／統計」四大主流記帳視圖與 Dream Bar 美術語言。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DailyExpenseLedgerSection(
    uiState: LedgerUiState,
    isEnglish: Boolean,
    onSelectMonth: (YearMonth) -> Unit,
    onViewModeChange: (DailyLedgerViewMode) -> Unit,
    onSelectCalendarDate: (String) -> Unit,
    onSearchChange: (String) -> Unit,
    onCategoryFilterChange: (String?) -> Unit,
    onAccountFilterChange: (String?) -> Unit,
    onTagFilterChange: (String?) -> Unit,
    onClearFilters: () -> Unit,
    onDrillDownToList: (category: String?, accountId: String?, tag: String?) -> Unit,
    onToggleIncludeInDashboard: (Boolean) -> Unit,
    onOpenQuickEntryForDate: (String) -> Unit,
    onOpenQuickTransfer: () -> Unit,
    onPayCardBill: (AccountBalanceSummary) -> Unit = { onOpenQuickTransfer() },
    onScanInvoiceClick: () -> Unit,
    onImportPdfStatement: () -> Unit = {},
    onEditExpense: (DailyExpense) -> Unit,
    onDeleteExpenseWithUndo: (DailyExpense) -> Unit,
    onEditTransfer: (AccountTransfer) -> Unit,
    onDeleteTransferWithUndo: (AccountTransfer) -> Unit,
    onEditIncome: (IncomeRecord) -> Unit = {},
    onEditFixedIncome: ((IncomeRecord, String) -> Unit)? = null,
    onDeleteIncomeWithUndo: (IncomeRecord) -> Unit = {},
    onEditScheduledBill: ((ProjectedScheduledBill) -> Unit)? = null,
    onOpenAddAccount: () -> Unit,
    onEditAccount: (BookkeepingAccount) -> Unit,
    onOpenBudgetDialog: () -> Unit,
    onOpenCategoryBudgetsDialog: () -> Unit,
    onOpenRecurringDialog: () -> Unit,
    onOpenCustomCategoriesDialog: () -> Unit,
    onOpenSubcategoriesDialog: () -> Unit,
    onExportDailyCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val portfolio = uiState.dailyExpensePortfolio
    val filters = uiState.filters
    val selectedMonth = filters.selectedExpenseMonth
    val currentMonth = remember { YearMonth.now() }
    val accountMap = remember(uiState.bookkeepingAccounts) {
        uiState.bookkeepingAccounts.associateBy { it.id }
    }

    var showFilterPanel by rememberSaveable { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var inspectingCardAccountId by rememberSaveable { mutableStateOf<String?>(null) }

    val hasActiveFilters = filters.dailyExpenseSearchQuery.isNotBlank() ||
        filters.dailyExpenseCategoryFilter != null ||
        filters.dailyExpenseAccountFilter != null ||
        filters.dailyExpenseTagFilter != null ||
        filters.dailyExpensePaymentFilter != null

    val semanticColors = MaterialTheme.semanticColors
    val budgetAccentColor = when (portfolio.budgetStatus) {
        DailyBudgetStatus.EXCEEDED -> MaterialTheme.colorScheme.error
        DailyBudgetStatus.WARNING -> semanticColors.almostDone
        DailyBudgetStatus.HEALTHY -> semanticColors.paidOff
        DailyBudgetStatus.UNSET -> MaterialTheme.colorScheme.primary
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .testTag("daily_expense_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 84.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. 精簡頂部總覽卡：月份切換 + 掃發票／搜尋篩選／更多管理 + 三欄收支結餘 + 緊湊預算條
            item(key = "bookkeeping_compact_header") {
                ExpressiveCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    modifier = Modifier.testTag("bookkeeping_compact_header")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ExpressiveIconButton(
                                onClick = { onSelectMonth(selectedMonth.minusMonths(1)) },
                                icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.daily_prev_month_cd),
                                style = ExpressiveIconButtonStyle.STANDARD,
                                modifier = Modifier.testTag("daily_prev_month_btn")
                            )
                            Text(
                                text = DailyExpenseEngine.formatYearMonth(selectedMonth),
                                style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.testTag("daily_selected_month_label")
                            )
                            ExpressiveIconButton(
                                onClick = { onSelectMonth(selectedMonth.plusMonths(1)) },
                                icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.daily_next_month_cd),
                                style = ExpressiveIconButtonStyle.STANDARD,
                                modifier = Modifier.testTag("daily_next_month_btn")
                            )
                            if (selectedMonth != currentMonth) {
                                ExpressiveBadge(
                                    text = stringResource(R.string.daily_back_to_this_month),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    onClick = { onSelectMonth(currentMonth) },
                                    modifier = Modifier.testTag("daily_back_this_month_btn")
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ExpressiveIconButton(
                                onClick = onScanInvoiceClick,
                                icon = Icons.Default.QrCodeScanner,
                                contentDescription = stringResource(R.string.quick_entry_scan_invoice_cd),
                                style = ExpressiveIconButtonStyle.STANDARD,
                                modifier = Modifier.testTag("bookkeeping_scan_invoice_btn")
                            )
                            ExpressiveIconButton(
                                onClick = { showFilterPanel = !showFilterPanel },
                                icon = Icons.Default.FilterList,
                                contentDescription = stringResource(R.string.bookkeeping_search_filter_cd),
                                style = if (showFilterPanel || hasActiveFilters) {
                                    ExpressiveIconButtonStyle.TONAL
                                } else {
                                    ExpressiveIconButtonStyle.STANDARD
                                },
                                modifier = Modifier.testTag("bookkeeping_toggle_filter_btn")
                            )
                            Box {
                                ExpressiveIconButton(
                                    onClick = { showMoreMenu = true },
                                    icon = Icons.Default.MoreVert,
                                    contentDescription = stringResource(R.string.bookkeeping_more_actions_cd),
                                    style = ExpressiveIconButtonStyle.STANDARD,
                                    modifier = Modifier.testTag("bookkeeping_more_menu_btn")
                                )
                                DropdownMenuPopup(
                                    expanded = showMoreMenu,
                                    onDismissRequest = { showMoreMenu = false }
                                ) {
                                    DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                                        val totalItems = 7
                                        DropdownMenuItem(
                                            onClick = {
                                                showMoreMenu = false
                                                onOpenBudgetDialog()
                                            },
                                            text = { Text(stringResource(R.string.bookkeeping_menu_overall_budget)) },
                                            leadingIcon = { Icon(Icons.Default.Savings, contentDescription = null) },
                                            shape = MenuDefaults.itemShape(0, totalItems).shape
                                        )
                                        DropdownMenuItem(
                                            onClick = {
                                                showMoreMenu = false
                                                onOpenCategoryBudgetsDialog()
                                            },
                                            text = { Text(stringResource(R.string.bookkeeping_menu_cat_budgets)) },
                                            leadingIcon = { Icon(Icons.Default.Tune, contentDescription = null) },
                                            shape = MenuDefaults.itemShape(1, totalItems).shape
                                        )
                                        DropdownMenuItem(
                                            onClick = {
                                                showMoreMenu = false
                                                onOpenRecurringDialog()
                                            },
                                            text = { Text(stringResource(R.string.bookkeeping_menu_recurring)) },
                                            leadingIcon = { Icon(Icons.Default.Autorenew, contentDescription = null) },
                                            shape = MenuDefaults.itemShape(2, totalItems).shape
                                        )
                                        DropdownMenuItem(
                                            onClick = {
                                                showMoreMenu = false
                                                onOpenCustomCategoriesDialog()
                                            },
                                            text = { Text(stringResource(R.string.bookkeeping_menu_categories)) },
                                            leadingIcon = { Icon(Icons.Default.Category, contentDescription = null) },
                                            shape = MenuDefaults.itemShape(3, totalItems).shape
                                        )
                                        DropdownMenuItem(
                                            onClick = {
                                                showMoreMenu = false
                                                onOpenSubcategoriesDialog()
                                            },
                                            text = { Text(stringResource(R.string.bookkeeping_menu_subcategories)) },
                                            leadingIcon = { Icon(Icons.Default.AccountTree, contentDescription = null) },
                                            shape = MenuDefaults.itemShape(4, totalItems).shape
                                        )
                                        DropdownMenuItem(
                                            onClick = {
                                                showMoreMenu = false
                                                onExportDailyCsv()
                                            },
                                            text = { Text(stringResource(R.string.bookkeeping_menu_export_csv)) },
                                            leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                            shape = MenuDefaults.itemShape(5, totalItems).shape
                                        )
                                        DropdownMenuItem(
                                            onClick = {
                                                onToggleIncludeInDashboard(!uiState.includeDailyExpensesInDashboard)
                                            },
                                            text = { Text(stringResource(R.string.bookkeeping_menu_include_dashboard)) },
                                            trailingContent = {
                                                ExpressiveSwitch(
                                                    checked = uiState.includeDailyExpensesInDashboard,
                                                    onCheckedChange = null
                                                )
                                            },
                                            shape = MenuDefaults.itemShape(6, totalItems).shape
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // 三欄精簡 KPI：本月收入 / 本月支出 / 本月結餘
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CompactMetricColumn(
                            label = stringResource(R.string.bookkeeping_month_income),
                            value = "+$${numFmt.format(portfolio.monthIncomeTotal)}",
                            valueColor = semanticColors.paidOff,
                            modifier = Modifier.weight(1f)
                        )
                        CompactMetricColumn(
                            label = stringResource(R.string.bookkeeping_month_expense),
                            value = if (portfolio.monthTotal < 0L) {
                                "+$${numFmt.format(-portfolio.monthTotal)}"
                            } else {
                                "-$${numFmt.format(portfolio.monthTotal)}"
                            },
                            valueColor = if (portfolio.monthTotal < 0L) {
                                semanticColors.paidOff
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("daily_hero_month_total")
                        )
                        CompactMetricColumn(
                            label = stringResource(R.string.bookkeeping_month_net),
                            value = if (portfolio.monthNetBalance < 0L) {
                                "-$${numFmt.format(-portfolio.monthNetBalance)}"
                            } else {
                                "$${numFmt.format(portfolio.monthNetBalance)}"
                            },
                            valueColor = if (portfolio.monthNetBalance < 0L) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // 有設定月總預算時顯示緊湊進度條與日均剩餘額度
                    if (portfolio.monthlyBudget != null && portfolio.monthlyBudget > 0L) {
                        Spacer(modifier = Modifier.height(10.dp))
                        ExpressiveLinearProgressBar(
                            progress = portfolio.budgetUsageRatio.coerceIn(0f, 1f),
                            activeColor = budgetAccentColor
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (portfolio.overBudgetAmount > 0L) {
                                    stringResource(
                                        R.string.stats_cat_budget_over_fmt,
                                        numFmt.format(portfolio.overBudgetAmount)
                                    )
                                } else {
                                    stringResource(
                                        R.string.stats_cat_budget_left_fmt,
                                        numFmt.format(portfolio.remainingBudget)
                                    )
                                },
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = budgetAccentColor
                            )
                            portfolio.suggestedDailyAllowance?.let { daily ->
                                Text(
                                    text = stringResource(
                                        R.string.daily_allowance_per_day_fmt,
                                        "NT$${numFmt.format(daily)}"
                                    ),
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            // 2. 四合一視圖切換列（明細 / 月曆 / 帳戶 / 統計）
            item(key = "bookkeeping_view_switcher") {
                ExpressiveConnectedButtonGroup(
                    items = DailyLedgerViewMode.entries,
                    selectedItem = filters.dailyLedgerViewMode,
                    onItemSelected = onViewModeChange,
                    labelProvider = { mode ->
                        when (mode) {
                            DailyLedgerViewMode.LIST -> stringResource(R.string.bookkeeping_view_list)
                            DailyLedgerViewMode.CALENDAR -> stringResource(R.string.bookkeeping_view_calendar)
                            DailyLedgerViewMode.ACCOUNTS -> stringResource(R.string.bookkeeping_view_accounts)
                            DailyLedgerViewMode.STATS -> stringResource(R.string.bookkeeping_view_stats)
                        }
                    },
                    tagProvider = { "bookkeeping_tab_${it.name.lowercase()}" },
                    size = ExpressiveButtonSize.EXTRA_SMALL
                )
            }

            // 3. 可收合搜尋與多維篩選列（關鍵字 + 帳戶 + 分類 + #標籤）
            item(key = "bookkeeping_collapsible_filters") {
                AnimatedVisibility(
                    visible = showFilterPanel || hasActiveFilters,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.testTag("bookkeeping_filter_panel")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressiveSearchBar(
                                query = filters.dailyExpenseSearchQuery,
                                onQueryChange = onSearchChange,
                                placeholder = stringResource(R.string.daily_search_placeholder),
                                clearContentDescription = stringResource(R.string.action_close),
                                modifier = Modifier.testTag("daily_search_input")
                            )
                            // 帳戶篩選列
                            if (uiState.bookkeepingAccounts.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ExpressiveSelectChip(
                                        label = stringResource(R.string.bookkeeping_filter_account_all),
                                        selected = filters.dailyExpenseAccountFilter == null,
                                        onClick = { onAccountFilterChange(null) },
                                        showCheckmark = false
                                    )
                                    uiState.bookkeepingAccounts.filter { it.active }.forEach { acct ->
                                        ExpressiveSelectChip(
                                            label = acct.name,
                                            selected = filters.dailyExpenseAccountFilter == acct.id,
                                            onClick = {
                                                onAccountFilterChange(
                                                    if (filters.dailyExpenseAccountFilter == acct.id) null else acct.id
                                                )
                                            },
                                            showCheckmark = false
                                        )
                                    }
                                }
                            }
                            // 分類篩選列
                            val filterCats = remember(uiState.customExpenseCategories) {
                                DailyExpenseCategory.entries.map { it.name } + uiState.customExpenseCategories
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ExpressiveSelectChip(
                                    label = stringResource(R.string.filter_all),
                                    selected = filters.dailyExpenseCategoryFilter == null,
                                    onClick = { onCategoryFilterChange(null) },
                                    showCheckmark = false
                                )
                                filterCats.forEach { cat ->
                                    ExpressiveSelectChip(
                                        label = dailyCategoryDisplayLabel(cat, isEnglish),
                                        selected = filters.dailyExpenseCategoryFilter != null &&
                                            DailyExpenseCategory.isSameCategory(filters.dailyExpenseCategoryFilter, cat),
                                        onClick = {
                                            val same = filters.dailyExpenseCategoryFilter != null &&
                                                DailyExpenseCategory.isSameCategory(filters.dailyExpenseCategoryFilter, cat)
                                            onCategoryFilterChange(if (same) null else cat)
                                        },
                                        showCheckmark = false
                                    )
                                }
                            }
                            // #標籤篩選列（有標籤時顯示）
                            if (portfolio.allUsedTags.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    ExpressiveSelectChip(
                                        label = stringResource(R.string.bookkeeping_filter_tag_all),
                                        selected = filters.dailyExpenseTagFilter == null,
                                        onClick = { onTagFilterChange(null) },
                                        showCheckmark = false
                                    )
                                    portfolio.allUsedTags.forEach { tag ->
                                        ExpressiveSelectChip(
                                            label = "#$tag",
                                            selected = filters.dailyExpenseTagFilter.equals(tag, ignoreCase = true),
                                            onClick = {
                                                onTagFilterChange(
                                                    if (filters.dailyExpenseTagFilter.equals(tag, ignoreCase = true)) null else tag
                                                )
                                            },
                                            showCheckmark = false
                                        )
                                    }
                                }
                            }
                            if (hasActiveFilters) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    ExpressiveButton(
                                        onClick = onClearFilters,
                                        variant = ExpressiveButtonVariant.TEXT,
                                        size = ExpressiveButtonSize.EXTRA_SMALL,
                                        modifier = Modifier.testTag("bookkeeping_clear_filters_btn")
                                    ) { Text(stringResource(R.string.bookkeeping_clear_filters)) }
                                }
                            }
                        }
                    }
                }
            }

            // 4. 四大檢視內容區
            when (filters.dailyLedgerViewMode) {
                DailyLedgerViewMode.LIST -> {
                    if (portfolio.ledgerDayGroups.isEmpty()) {
                        item(key = "daily_empty_state") {
                            ExpressiveCard(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                contentPadding = PaddingValues(24.dp),
                                modifier = Modifier.testTag("daily_empty_card")
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(MaterialTheme.shapes.large)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(30.dp)
                                        )
                                    }
                                    Text(
                                        text = stringResource(R.string.daily_empty_title),
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Center
                                    )
                                    Text(
                                        text = stringResource(R.string.daily_empty_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    ExpressiveButton(
                                        onClick = { onOpenQuickEntryForDate(DailyExpenseEngine.todayIsoString()) },
                                        size = ExpressiveButtonSize.SMALL,
                                        hasStartIcon = true,
                                        modifier = Modifier.testTag("daily_empty_add_btn")
                                    ) {
                                        Icon(
                                            Icons.Default.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(ExpressiveButtonSize.SMALL.iconSize())
                                        )
                                        Spacer(modifier = Modifier.width(ExpressiveButtonSize.SMALL.iconSpacing()))
                                        Text(stringResource(R.string.daily_add_action))
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = portfolio.ledgerDayGroups,
                            key = { group -> "day_${group.dateIso}" }
                        ) { group ->
                            CompactDayGroupCard(
                                dateIso = group.dateIso,
                                expenseTotal = group.expenseTotal,
                                incomeTotal = group.incomeTotal,
                                entries = group.entries,
                                accounts = uiState.bookkeepingAccounts,
                                accountMap = accountMap,
                                isEnglish = isEnglish,
                                numFmt = numFmt,
                                onEditExpense = onEditExpense,
                                onDeleteExpense = onDeleteExpenseWithUndo,
                                onEditTransfer = onEditTransfer,
                                onDeleteTransfer = onDeleteTransferWithUndo,
                                onEditIncome = onEditIncome,
                                onEditFixedIncome = onEditFixedIncome,
                                onDeleteIncome = onDeleteIncomeWithUndo,
                                onEditScheduledBill = onEditScheduledBill
                            )
                        }
                    }
                }

                DailyLedgerViewMode.CALENDAR -> {
                    item(key = "daily_calendar_content") {
                        DailyExpenseCalendarView(
                            calendarCells = portfolio.calendarCells,
                            selectedDateIso = filters.selectedCalendarDateIso,
                            dayGroups = portfolio.ledgerDayGroups,
                            accounts = uiState.bookkeepingAccounts,
                            suggestedDailyAllowance = portfolio.suggestedDailyAllowance,
                            isEnglish = isEnglish,
                            onSelectDate = onSelectCalendarDate,
                            onAddForDate = onOpenQuickEntryForDate,
                            onEditExpense = onEditExpense,
                            onEditTransfer = onEditTransfer,
                            onEditIncome = onEditIncome,
                            onEditFixedIncome = onEditFixedIncome,
                            onEditScheduledBill = onEditScheduledBill
                        )
                    }
                }

                DailyLedgerViewMode.ACCOUNTS -> {
                    item(key = "daily_accounts_content") {
                        BookkeepingAccountsView(
                            totalNetAssets = portfolio.totalNetAssets,
                            totalAssetBalance = portfolio.totalAssetBalance,
                            totalCreditCardDebt = portfolio.totalCreditCardDebt,
                            accountSummaries = portfolio.accountSummaries,
                            bankSettings = uiState.bankSettings,
                            isEnglish = isEnglish,
                            onOpenTransfer = onOpenQuickTransfer,
                            onOpenAddAccount = onOpenAddAccount,
                            onEditAccount = onEditAccount,
                            onFilterByAccount = { accountId ->
                                onDrillDownToList(null, accountId, null)
                            },
                            onOpenCardDetail = { summary ->
                                inspectingCardAccountId = summary.account.id
                            },
                            onPayCardBill = onPayCardBill,
                            onImportPdfStatement = onImportPdfStatement
                        )
                    }
                }

                DailyLedgerViewMode.STATS -> {
                    item(key = "daily_stats_content") {
                        DailyExpenseStatsView(
                            portfolio = portfolio,
                            monthlyBudget = uiState.monthlyDailyBudget,
                            isEnglish = isEnglish,
                            onSelectTrendMonth = onSelectMonth,
                            onSelectCategoryDrillDown = { cat ->
                                onDrillDownToList(cat, null, null)
                            },
                            onSelectTagDrillDown = { tag ->
                                onDrillDownToList(null, null, tag)
                            },
                            onOpenCategoryBudgetsDialog = onOpenCategoryBudgetsDialog
                        )
                    }
                }
            }
        }
    }

    val inspectingSummary = inspectingCardAccountId?.let { targetId ->
        portfolio.accountSummaries.firstOrNull { it.account.id == targetId }
    }
    if (inspectingSummary != null) {
        val cardMonthExpenses = remember(
            uiState.dailyExpenses,
            uiState.bookkeepingAccounts,
            inspectingSummary.account.id,
            selectedMonth
        ) {
            uiState.dailyExpenses
                .filter { exp ->
                    val parsed = DailyExpenseEngine.parseLocalDate(exp.expenseDate)
                    parsed != null &&
                        YearMonth.from(parsed) == selectedMonth &&
                        AccountBalanceEngine.resolveAccountIdForExpense(exp, uiState.bookkeepingAccounts) == inspectingSummary.account.id
                }
                .sortedWith(compareByDescending<DailyExpense> { it.expenseDate }.thenByDescending { it.createdAt })
        }
        val matchedBank = remember(inspectingSummary.account, uiState.bankSettings) {
            val lookup = inspectingSummary.account.linkedBankName.ifBlank { inspectingSummary.account.name }
            StatementReconciliationEngine.matchExistingBank(lookup, uiState.bankSettings)
        }
        CreditCardAccountDetailSheet(
            summary = inspectingSummary,
            matchedBankSetting = matchedBank,
            selectedMonth = selectedMonth,
            monthExpenses = cardMonthExpenses,
            isEnglish = isEnglish,
            onEditExpense = { exp ->
                inspectingCardAccountId = null
                onEditExpense(exp)
            },
            onPayCardBill = { summary ->
                inspectingCardAccountId = null
                onPayCardBill(summary)
            },
            onImportPdfStatement = {
                inspectingCardAccountId = null
                onImportPdfStatement()
            },
            onViewAllInLedger = { accountId ->
                inspectingCardAccountId = null
                onDrillDownToList(null, accountId, null)
            },
            onDismiss = { inspectingCardAccountId = null }
        )
    }
}

@Composable
private fun CompactMetricColumn(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.tabular(),
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CompactDayGroupCard(
    dateIso: String,
    expenseTotal: Long,
    incomeTotal: Long,
    entries: List<DailyLedgerEntry>,
    accounts: List<BookkeepingAccount>,
    accountMap: Map<String, BookkeepingAccount>,
    isEnglish: Boolean,
    numFmt: NumberFormat,
    onEditExpense: (DailyExpense) -> Unit,
    onDeleteExpense: (DailyExpense) -> Unit,
    onEditTransfer: (AccountTransfer) -> Unit,
    onDeleteTransfer: (AccountTransfer) -> Unit,
    onEditIncome: (IncomeRecord) -> Unit,
    onEditFixedIncome: ((IncomeRecord, String) -> Unit)? = null,
    onDeleteIncome: (IncomeRecord) -> Unit,
    onEditScheduledBill: ((ProjectedScheduledBill) -> Unit)? = null
) {
    val parsedDate = remember(dateIso) { DailyExpenseEngine.parseLocalDate(dateIso) }
    val weekdayText = remember(parsedDate, isEnglish) {
        parsedDate?.dayOfWeek?.getDisplayName(
            TextStyle.SHORT,
            if (isEnglish) Locale.ENGLISH else Locale.TRADITIONAL_CHINESE
        ).orEmpty()
    }

    ExpressiveCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier.testTag("day_group_$dateIso")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (weekdayText.isNotEmpty()) "$dateIso · $weekdayText" else dateIso,
                style = MaterialTheme.typography.labelMedium.tabular(),
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (expenseTotal != 0L || incomeTotal > 0L) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (incomeTotal > 0L) {
                        Text(
                            text = "+$${numFmt.format(incomeTotal)}",
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.semanticColors.paidOff
                        )
                    }
                    if (expenseTotal != 0L) {
                        Text(
                            text = if (expenseTotal < 0L) {
                                "+$${numFmt.format(-expenseTotal)}"
                            } else {
                                "-$${numFmt.format(expenseTotal)}"
                            },
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            color = if (expenseTotal < 0L) {
                                MaterialTheme.semanticColors.paidOff
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))

        val deleteActionLabel = stringResource(R.string.bookkeeping_swipe_delete_cd)
        entries.forEachIndexed { idx, entry ->
            androidx.compose.runtime.key(entry.id) {
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                }
                val dismissState = rememberSwipeToDismissBoxState()
                val canSwipeDelete = !(entry is DailyLedgerEntry.IncomeEntry && entry.income.isFixedMonthly) &&
                    entry !is DailyLedgerEntry.ScheduledBillEntry
                SwipeToDismissBox(
                    state = dismissState,
                    enableDismissFromStartToEnd = false,
                    enableDismissFromEndToStart = canSwipeDelete,
                    onDismiss = { direction ->
                        if (direction == SwipeToDismissBoxValue.EndToStart) {
                            when (entry) {
                                is DailyLedgerEntry.ExpenseEntry -> onDeleteExpense(entry.expense)
                                is DailyLedgerEntry.TransferEntry -> onDeleteTransfer(entry.transfer)
                                is DailyLedgerEntry.IncomeEntry -> onDeleteIncome(entry.income)
                                is DailyLedgerEntry.ScheduledBillEntry -> Unit
                            }
                        }
                    },
                    backgroundContent = {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .padding(horizontal = 16.dp),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = deleteActionLabel,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    modifier = Modifier
                        .testTag("daily_entry_${entry.id}")
                        .semantics {
                            if (canSwipeDelete) {
                                customActions = listOf(
                                    androidx.compose.ui.semantics.CustomAccessibilityAction(
                                        label = deleteActionLabel
                                    ) {
                                        when (entry) {
                                            is DailyLedgerEntry.ExpenseEntry -> onDeleteExpense(entry.expense)
                                            is DailyLedgerEntry.TransferEntry -> onDeleteTransfer(entry.transfer)
                                            is DailyLedgerEntry.IncomeEntry -> onDeleteIncome(entry.income)
                                            is DailyLedgerEntry.ScheduledBillEntry -> Unit
                                        }
                                        true
                                    }
                                )
                            }
                        }
                ) {
                    when (entry) {
                        is DailyLedgerEntry.ExpenseEntry -> {
                            val exp = entry.expense
                            val catColor = dailyCategoryAccentColor(exp.category)
                            val paymentSourceLabel = dailyExpensePaymentSourceLabel(
                                expense = exp,
                                account = accountMap[exp.accountId],
                                allAccounts = accounts
                            )
                            val metaParts = buildList {
                                if (exp.hasExternalTransferInfo) {
                                    val target = listOfNotNull(
                                        exp.counterpartyName.trim().takeIf { it.isNotEmpty() },
                                        exp.counterpartyBank.trim().takeIf { it.isNotEmpty() }
                                    ).joinToString(" · ")
                                    if (target.isNotEmpty()) add("→ $target")
                                }
                                if (exp.safeTransferFee > 0L) {
                                    add(stringResource(R.string.bookkeeping_transfer_fee_fmt, numFmt.format(exp.safeTransferFee)))
                                }
                                if (exp.subcategory.isNotBlank()) add(exp.subcategory)
                                if (paymentSourceLabel.isNotBlank()) add(paymentSourceLabel)
                                exp.tags.take(2).forEach { add("#$it") }
                                if (exp.invoiceNumber.isNotBlank()) add(exp.invoiceNumber)
                                if (exp.notes.isNotBlank()) add(exp.notes)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .clickable(role = androidx.compose.ui.semantics.Role.Button) { onEditExpense(exp) }
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(catColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = dailyCategoryIcon(exp.category),
                                        contentDescription = null,
                                        tint = catColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = exp.title.ifBlank { dailyCategoryDisplayLabel(exp.category, isEnglish) },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (exp.hasExternalTransferInfo) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.bookkeeping_external_out_badge),
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        if (exp.isRebateOrRefund) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.daily_rebate_badge),
                                                containerColor = MaterialTheme.semanticColors.paidOffContainer,
                                                contentColor = MaterialTheme.semanticColors.onPaidOffContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        if (exp.cardBillSettled) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.card_detail_badge_settled),
                                                containerColor = MaterialTheme.semanticColors.paidOffContainer,
                                                contentColor = MaterialTheme.semanticColors.onPaidOffContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    if (metaParts.isNotEmpty()) {
                                        Text(
                                            text = metaParts.joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = if (exp.isRebateOrRefund) {
                                        "+NT$${numFmt.format(-exp.amount)}"
                                    } else {
                                        "-NT$${numFmt.format(exp.amount)}"
                                    },
                                    style = MaterialTheme.typography.titleSmall.tabular(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (exp.isRebateOrRefund) {
                                        MaterialTheme.semanticColors.paidOff
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }

                        is DailyLedgerEntry.TransferEntry -> {
                            val tr = entry.transfer
                            val fromName = accountMap[tr.fromAccountId]?.name ?: tr.fromAccountId
                            val toName = accountMap[tr.toAccountId]?.name ?: tr.toAccountId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .clickable(role = androidx.compose.ui.semantics.Role.Button) { onEditTransfer(tr) }
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.SwapHoriz,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "$fromName → $toName",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val sub = buildList {
                                    add(stringResource(R.string.bookkeeping_transfer_badge))
                                    if (tr.fee > 0L) {
                                        add(stringResource(R.string.bookkeeping_transfer_fee_fmt, numFmt.format(tr.fee)))
                                    }
                                    tr.tags.take(2).forEach { add("#$it") }
                                    if (tr.notes.isNotBlank()) add(tr.notes)
                                }.joinToString(" · ")
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "NT$${numFmt.format(tr.amount)}",
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        }

                        is DailyLedgerEntry.IncomeEntry -> {
                            val inc = entry.income
                            val acctName = accountMap[inc.accountId]?.name.orEmpty()
                            val metaParts = buildList {
                                add(
                                    stringResource(
                                        when {
                                            inc.isFixedMonthly -> R.string.bookkeeping_fixed_income_badge
                                            inc.hasExternalTransferInfo -> R.string.bookkeeping_external_in_badge
                                            else -> R.string.bookkeeping_income_badge
                                        }
                                    )
                                )
                                if (inc.hasExternalTransferInfo) {
                                    val source = listOfNotNull(
                                        inc.counterpartyName.trim().takeIf { it.isNotEmpty() },
                                        inc.counterpartyBank.trim().takeIf { it.isNotEmpty() }
                                    ).joinToString(" · ")
                                    if (source.isNotEmpty()) add("← $source")
                                }
                                add(IncomeCategory.displayLabel(inc.category, isEnglish))
                                if (acctName.isNotBlank()) add(acctName)
                                if (inc.notes.isNotBlank()) add(inc.notes)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                                        val cycle = entry.fixedCycleYearMonth
                                        if (inc.isFixedMonthly && !cycle.isNullOrBlank()) {
                                            onEditFixedIncome?.invoke(inc, cycle) ?: onEditIncome(inc)
                                        } else {
                                            onEditIncome(inc)
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.semanticColors.paidOffContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Savings,
                                        contentDescription = null,
                                        tint = MaterialTheme.semanticColors.onPaidOffContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = inc.title.ifBlank { IncomeCategory.displayLabel(inc.category, isEnglish) },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (inc.isFixedMonthly) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.bookkeeping_fixed_income_badge),
                                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        if (entry.isDateOverridden) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.bookkeeping_fixed_income_date_adjusted_badge),
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        if (inc.hasExternalTransferInfo) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.bookkeeping_external_in_badge),
                                                containerColor = MaterialTheme.semanticColors.paidOffContainer,
                                                contentColor = MaterialTheme.semanticColors.onPaidOffContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    Text(
                                        text = metaParts.joinToString(" · "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "+NT$${numFmt.format(inc.amount)}",
                                    style = MaterialTheme.typography.titleSmall.tabular(),
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.semanticColors.paidOff
                                )
                            }
                        }

                        is DailyLedgerEntry.ScheduledBillEntry -> {
                            val bill = entry.bill
                            val (iconBg, iconTint) = scheduledBillBadgeColors(bill.kind)
                            val fromAccountName = accountMap[bill.paymentAccountId]?.name.orEmpty()
                            val toCardName = accountMap[bill.targetCreditCardAccountId]?.name.orEmpty()
                            val rowAlpha = if (bill.isSkipped) 0.52f else 1f
                            val unlinkedBankLabel = stringResource(R.string.scheduled_bill_card_unlinked_bank)
                            val unlinkedCreditCardLabel = stringResource(R.string.daily_method_unlinked_credit_card)
                            val accountLabel = formatScheduledBillAccountLabel(
                                bill = bill,
                                fromAccountName = fromAccountName,
                                toCardName = toCardName,
                                unlinkedBankLabel = unlinkedBankLabel,
                                unlinkedCreditCardLabel = unlinkedCreditCardLabel
                            )
                            val metaParts = buildList {
                                if (bill.periodIndex != null && bill.totalPeriods != null) {
                                    add(
                                        stringResource(
                                            R.string.scheduled_bill_installment_period_fmt,
                                            bill.periodIndex,
                                            bill.totalPeriods
                                        )
                                    )
                                }
                                if (!accountLabel.isNullOrBlank()) {
                                    add(accountLabel)
                                }
                                if (bill.kind == ScheduledBillKind.CREDIT_CARD_BILL) {
                                    add(stringResource(R.string.scheduled_bill_card_non_expense_hint))
                                }
                                if (bill.notes.isNotBlank()) add(bill.notes)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                    .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                                        onEditScheduledBill?.invoke(bill)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 8.dp)
                                    .testTag("scheduled_bill_row_${bill.overrideKey}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(iconBg.copy(alpha = rowAlpha)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = scheduledBillIcon(bill.kind),
                                        contentDescription = null,
                                        tint = iconTint.copy(alpha = rowAlpha),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = bill.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = rowAlpha),
                                        textDecoration = if (bill.isSkipped) TextDecoration.LineThrough else null,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        ExpressiveBadge(
                                            text = scheduledBillKindLabel(bill.kind),
                                            containerColor = iconBg.copy(alpha = rowAlpha),
                                            contentColor = iconTint.copy(alpha = rowAlpha),
                                            horizontalPadding = 5.dp,
                                            verticalPadding = 1.dp,
                                            textStyle = MaterialTheme.typography.labelSmall
                                        )
                                        if (bill.isSkipped) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.scheduled_bill_badge_skipped),
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        } else if (bill.isDateOverridden) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.scheduled_bill_badge_date_adjusted),
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        } else if (bill.isAmountOverridden || bill.isAccountOverridden) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.scheduled_bill_badge_adjusted),
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    if (metaParts.isNotEmpty()) {
                                        Text(
                                            text = metaParts.joinToString(" · "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = rowAlpha),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                val amountText = if (bill.kind == ScheduledBillKind.CREDIT_CARD_BILL) {
                                    "NT$${numFmt.format(bill.amount)}"
                                } else {
                                    "-NT$${numFmt.format(bill.amount)}"
                                }
                                val amountColor = when {
                                    bill.isSkipped -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    bill.kind == ScheduledBillKind.CREDIT_CARD_BILL -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                Text(
                                    text = amountText,
                                    style = MaterialTheme.typography.titleSmall.tabular(),
                                    fontWeight = FontWeight.SemiBold,
                                    textDecoration = if (bill.isSkipped) TextDecoration.LineThrough else null,
                                    color = amountColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Bookkeeping EN", locale = "en", showBackground = true)
@Preview(name = "Bookkeeping ZH-TW", locale = "zh-rTW", showBackground = true)
@Composable
private fun DailyExpenseLedgerSectionPreview() {
    InstallmentLedgerTheme {
        DailyExpenseLedgerSection(
            uiState = LedgerUiState(),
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

private fun sampleScheduledBillsPreviewEntries(): List<DailyLedgerEntry> = listOf(
    DailyLedgerEntry.ScheduledBillEntry(
        ProjectedScheduledBill(
            kind = ScheduledBillKind.CREDIT_CARD_BILL,
            sourceId = "上海銀行",
            cycleYearMonth = "2026-12",
            overrideKey = "CREDIT_CARD_BILL|上海銀行|2026-12",
            title = "上海銀行",
            bankName = "上海銀行",
            amount = 875L,
            defaultAmount = 875L,
            dateIso = "2026-12-23",
            defaultDateIso = "2026-12-23",
            paymentAccountId = "",
            defaultPaymentAccountId = "",
            targetCreditCardAccountId = ""
        )
    ),
    DailyLedgerEntry.ScheduledBillEntry(
        ProjectedScheduledBill(
            kind = ScheduledBillKind.INSTALLMENT,
            sourceId = "inst_shanghai",
            cycleYearMonth = "2026-12",
            overrideKey = "INSTALLMENT|inst_shanghai|2026-12",
            title = "Vic Wang",
            bankName = "上海銀行",
            amount = 875L,
            defaultAmount = 875L,
            dateIso = "2026-12-23",
            defaultDateIso = "2026-12-23",
            paymentAccountId = "",
            defaultPaymentAccountId = "",
            targetCreditCardAccountId = "",
            isViaCreditCard = true,
            periodIndex = 1,
            totalPeriods = 6
        )
    ),
    DailyLedgerEntry.ScheduledBillEntry(
        ProjectedScheduledBill(
            kind = ScheduledBillKind.CREDIT_CARD_BILL,
            sourceId = "玉山銀行",
            cycleYearMonth = "2026-12",
            overrideKey = "CREDIT_CARD_BILL|玉山銀行|2026-12",
            title = "玉山銀行",
            bankName = "玉山銀行",
            amount = 14850L,
            defaultAmount = 14850L,
            dateIso = "2026-12-22",
            defaultDateIso = "2026-12-22",
            paymentAccountId = "bank_esun",
            defaultPaymentAccountId = "bank_esun",
            targetCreditCardAccountId = "card_esun"
        )
    ),
    DailyLedgerEntry.ScheduledBillEntry(
        ProjectedScheduledBill(
            kind = ScheduledBillKind.MORTGAGE,
            sourceId = "loan_1",
            cycleYearMonth = "2026-12",
            overrideKey = "MORTGAGE|loan_1|2026-12",
            title = "溫馨小窩房貸",
            bankName = "玉山銀行",
            amount = 25000L,
            defaultAmount = 25000L,
            dateIso = "2026-12-22",
            defaultDateIso = "2026-12-22",
            paymentAccountId = "bank_esun",
            defaultPaymentAccountId = "bank_esun",
            periodIndex = 12,
            totalPeriods = 360,
            isDateOverridden = true
        )
    ),
    DailyLedgerEntry.ScheduledBillEntry(
        ProjectedScheduledBill(
            kind = ScheduledBillKind.INSTALLMENT,
            sourceId = "inst_1",
            cycleYearMonth = "2026-12",
            overrideKey = "INSTALLMENT|inst_1|2026-12",
            title = "MacBook Pro 分期",
            bankName = "玉山銀行",
            amount = 5000L,
            defaultAmount = 5000L,
            dateIso = "2026-12-22",
            defaultDateIso = "2026-12-22",
            paymentAccountId = "bank_esun",
            defaultPaymentAccountId = "bank_esun",
            targetCreditCardAccountId = "card_esun",
            isViaCreditCard = true,
            periodIndex = 4,
            totalPeriods = 12
        )
    ),
    DailyLedgerEntry.ScheduledBillEntry(
        ProjectedScheduledBill(
            kind = ScheduledBillKind.CHARITY,
            sourceId = "char_1",
            cycleYearMonth = "2026-12",
            overrideKey = "CHARITY|char_1|2026-12",
            title = "家扶基金會",
            bankName = "玉山銀行",
            amount = 1000L,
            defaultAmount = 1000L,
            dateIso = "2026-12-22",
            defaultDateIso = "2026-12-22",
            paymentAccountId = "bank_esun",
            defaultPaymentAccountId = "bank_esun",
            targetCreditCardAccountId = "card_esun",
            isViaCreditCard = true,
            isSkipped = true
        )
    )
)

private fun sampleScheduledBillPreviewAccounts(): List<BookkeepingAccount> = listOf(
    BookkeepingAccount(
        id = "bank_esun",
        name = "玉山活存",
        type = io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.BANK,
        linkedBankName = "玉山銀行"
    ),
    BookkeepingAccount(
        id = "card_esun",
        name = "U Bear",
        type = io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType.CREDIT_CARD,
        linkedBankName = "玉山銀行"
    )
)

@Preview(name = "Scheduled Bills ZH-TW", locale = "zh-rTW", widthDp = 412, showBackground = true)
@Composable
private fun DailyExpenseScheduledBillsPreviewZh() {
    val accounts = sampleScheduledBillPreviewAccounts()
    InstallmentLedgerTheme(themeMode = io.github.bojiunwang.dreambar.domain.model.ThemeMode.LIGHT, dynamicColor = false) {
        CompactDayGroupCard(
            dateIso = "2026-12-22",
            expenseTotal = 30000L,
            incomeTotal = 0L,
            entries = sampleScheduledBillsPreviewEntries(),
            accounts = accounts,
            accountMap = accounts.associateBy { it.id },
            isEnglish = false,
            numFmt = NumberFormat.getNumberInstance(Locale.US),
            onEditExpense = {},
            onDeleteExpense = {},
            onEditTransfer = {},
            onDeleteTransfer = {},
            onEditIncome = {},
            onDeleteIncome = {}
        )
    }
}

@Preview(name = "Scheduled Bills EN", locale = "en", widthDp = 412, showBackground = true)
@Composable
private fun DailyExpenseScheduledBillsPreviewEn() {
    val accounts = sampleScheduledBillPreviewAccounts()
    InstallmentLedgerTheme(themeMode = io.github.bojiunwang.dreambar.domain.model.ThemeMode.LIGHT, dynamicColor = false) {
        CompactDayGroupCard(
            dateIso = "2026-12-22",
            expenseTotal = 30000L,
            incomeTotal = 0L,
            entries = sampleScheduledBillsPreviewEntries(),
            accounts = accounts,
            accountMap = accounts.associateBy { it.id },
            isEnglish = true,
            numFmt = NumberFormat.getNumberInstance(Locale.US),
            onEditExpense = {},
            onDeleteExpense = {},
            onEditTransfer = {},
            onDeleteTransfer = {},
            onEditIncome = {},
            onDeleteIncome = {}
        )
    }
}
