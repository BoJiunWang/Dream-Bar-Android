package io.github.bojiunwang.dreambar.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.ui.components.DailyExpenseChartsCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveBadge
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonSize
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonVariant
import io.github.bojiunwang.dreambar.ui.components.ExpressiveCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButtonStyle
import io.github.bojiunwang.dreambar.ui.components.ExpressiveInlineDeleteAction
import io.github.bojiunwang.dreambar.ui.components.ExpressiveLinearProgressBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSearchBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSelectChip
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSurfacePanel
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSwitchRow
import io.github.bojiunwang.dreambar.ui.components.dailyCategoryDisplayLabel
import io.github.bojiunwang.dreambar.ui.components.dailyCategoryIcon
import io.github.bojiunwang.dreambar.ui.components.dailyPaymentMethodIcon
import io.github.bojiunwang.dreambar.ui.components.dailyPaymentMethodLabel
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 檔案層級：UI / 一般日常記帳專屬視圖（嵌套於帳本頁「日常小帳」分頁中）
 * 套用模式：Stateless Composite Screen + State Hoisting
 * 原生 API：Jetpack Compose LazyColumn、M3 Expressive Surfaces & Progress Bar
 *
 * 為什麼這樣設計（Why）：
 * 1. 將日常記帳完整互動體驗（月份切換、正向有趣預算進度卡、固定開銷／統計圖表／自訂分類／CSV 快鍵、
 *    多維篩選與按日分組明細）拆分為獨立檔案，避免 `LedgerScreen.kt` 過度膨脹。
 * 2. 所有文案採用正向鼓勵語氣，預算超支時以溫柔提醒取代責備，維持 Dream Bar 一貫的療癒圓夢風格。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun DailyExpenseLedgerSection(
    uiState: LedgerUiState,
    isEnglish: Boolean,
    onSelectMonth: (YearMonth) -> Unit,
    onSearchChange: (String) -> Unit,
    onCategoryFilterChange: (String?) -> Unit,
    onPaymentFilterChange: (DailyPaymentMethod?) -> Unit,
    onToggleIncludeInDashboard: (Boolean) -> Unit,
    onOpenAddExpense: () -> Unit,
    onEditExpense: (DailyExpense) -> Unit,
    onDeleteExpense: (String) -> Unit,
    onOpenBudgetDialog: () -> Unit,
    onOpenRecurringDialog: () -> Unit,
    onOpenCustomCategoriesDialog: () -> Unit,
    onExportDailyCsv: () -> Unit,
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val portfolio = uiState.dailyExpensePortfolio
    val selectedMonth = uiState.filters.selectedExpenseMonth
    val currentMonth = remember { YearMonth.now() }
    var showCharts by rememberSaveable { mutableStateOf(false) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    val semanticColors = MaterialTheme.semanticColors
    val budgetAccentColor = when (portfolio.budgetStatus) {
        DailyBudgetStatus.EXCEEDED -> MaterialTheme.colorScheme.error
        DailyBudgetStatus.WARNING -> semanticColors.almostDone
        DailyBudgetStatus.HEALTHY -> semanticColors.paidOff
        DailyBudgetStatus.UNSET -> MaterialTheme.colorScheme.primary
    }
    val budgetBadgeBg = when (portfolio.budgetStatus) {
        DailyBudgetStatus.EXCEEDED -> MaterialTheme.colorScheme.errorContainer
        DailyBudgetStatus.WARNING -> semanticColors.almostDoneContainer
        DailyBudgetStatus.HEALTHY -> semanticColors.paidOffContainer
        DailyBudgetStatus.UNSET -> MaterialTheme.colorScheme.secondaryContainer
    }
    val budgetBadgeFg = when (portfolio.budgetStatus) {
        DailyBudgetStatus.EXCEEDED -> MaterialTheme.colorScheme.onErrorContainer
        DailyBudgetStatus.WARNING -> semanticColors.onAlmostDoneContainer
        DailyBudgetStatus.HEALTHY -> semanticColors.onPaidOffContainer
        DailyBudgetStatus.UNSET -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .widthIn(max = 840.dp)
            .testTag("daily_expense_list"),
        contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 76.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 月份切換列（< 2026-12 > + 回本月）
        item(key = "daily_month_switcher") {
            ExpressiveSurfacePanel(
                shape = MaterialTheme.shapes.large,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressiveIconButton(
                        onClick = { onSelectMonth(selectedMonth.minusMonths(1)) },
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(R.string.daily_prev_month_cd),
                        style = ExpressiveIconButtonStyle.STANDARD,
                        modifier = Modifier.testTag("daily_prev_month_btn")
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = DailyExpenseEngine.formatYearMonth(selectedMonth),
                            style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("daily_selected_month_label")
                        )
                        if (selectedMonth != currentMonth) {
                            ExpressiveSelectChip(
                                label = stringResource(R.string.daily_back_to_this_month),
                                selected = false,
                                onClick = { onSelectMonth(currentMonth) },
                                modifier = Modifier.testTag("daily_back_this_month_btn")
                            )
                        }
                    }
                    ExpressiveIconButton(
                        onClick = { onSelectMonth(selectedMonth.plusMonths(1)) },
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.daily_next_month_cd),
                        style = ExpressiveIconButtonStyle.STANDARD,
                        modifier = Modifier.testTag("daily_next_month_btn")
                    )
                }
            }
        }

        // 2. 正向有趣月度花費與預算進度主卡片
        item(key = "daily_hero_budget_card") {
            ExpressiveCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentPadding = PaddingValues(18.dp),
                modifier = Modifier.testTag("daily_hero_budget_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.daily_hero_month_spend_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "NT$${numFmt.format(portfolio.monthTotal)}",
                            style = MaterialTheme.typography.headlineMediumEmphasized.tabular(),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("daily_hero_month_total")
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        val statusMoodText = when (portfolio.budgetStatus) {
                            DailyBudgetStatus.UNSET -> stringResource(R.string.daily_mood_unset)
                            DailyBudgetStatus.HEALTHY -> stringResource(R.string.daily_mood_healthy)
                            DailyBudgetStatus.WARNING -> stringResource(R.string.daily_mood_warning)
                            DailyBudgetStatus.EXCEEDED -> stringResource(R.string.daily_mood_exceeded)
                        }
                        ExpressiveBadge(
                            text = statusMoodText,
                            containerColor = budgetBadgeBg,
                            contentColor = budgetBadgeFg,
                            horizontalPadding = 10.dp,
                            verticalPadding = 4.dp
                        )
                    }
                    ExpressiveButton(
                        onClick = onOpenBudgetDialog,
                        variant = ExpressiveButtonVariant.TONAL,
                        size = ExpressiveButtonSize.SMALL,
                        hasStartIcon = true,
                        modifier = Modifier.testTag("daily_set_budget_btn")
                    ) {
                        Icon(Icons.Default.Savings, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = stringResource(
                                if (portfolio.monthlyBudget != null) R.string.daily_budget_edit_btn
                                else R.string.daily_budget_set_btn
                            ),
                            maxLines = 1
                        )
                    }
                }

                // 預算進度條與日均零用金提示
                if (portfolio.monthlyBudget != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    val pct = (portfolio.budgetUsageRatio * 100f).roundToInt()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(
                                R.string.daily_budget_limit_fmt,
                                "NT$${numFmt.format(portfolio.monthlyBudget)}"
                            ),
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.daily_budget_used_pct_fmt, pct),
                            style = MaterialTheme.typography.labelMediumEmphasized.tabular(),
                            color = budgetAccentColor
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    ExpressiveLinearProgressBar(
                        progress = portfolio.budgetUsageRatio.coerceIn(0f, 1f),
                        activeColor = budgetAccentColor,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val hintText = when {
                        portfolio.budgetStatus == DailyBudgetStatus.EXCEEDED -> stringResource(
                            R.string.daily_budget_over_hint,
                            "NT$${numFmt.format(portfolio.overBudgetAmount)}"
                        )
                        portfolio.suggestedDailyAllowance != null -> stringResource(
                            R.string.daily_budget_remaining_allowance_hint,
                            "NT$${numFmt.format(portfolio.remainingBudget)}",
                            "NT$${numFmt.format(portfolio.suggestedDailyAllowance)}"
                        )
                        else -> stringResource(
                            R.string.daily_budget_remaining_only_hint,
                            "NT$${numFmt.format(portfolio.remainingBudget)}"
                        )
                    }
                    Text(
                        text = hintText,
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = if (portfolio.budgetStatus == DailyBudgetStatus.EXCEEDED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                // 各付款方式快覽小膠囊（僅顯示本月有支出的方式）
                val activePaymentTotals = portfolio.paymentMethodTotals.filterValues { it > 0L }
                if (activePaymentTotals.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activePaymentTotals.forEach { (method, total) ->
                            ExpressiveBadge(
                                text = "${dailyPaymentMethodLabel(method)} NT$${numFmt.format(total)}",
                                leadingIcon = dailyPaymentMethodIcon(method),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                textStyle = MaterialTheme.typography.labelSmall.tabular(),
                                horizontalPadding = 9.dp,
                                verticalPadding = 4.dp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 快捷功能列（固定開銷、統計圖表、自訂分類、匯出 CSV）
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpressiveBadge(
                        text = stringResource(R.string.daily_action_recurring_fmt, portfolio.activeRecurringCount),
                        leadingIcon = Icons.Default.Autorenew,
                        containerColor = if (portfolio.activeRecurringCount > 0) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (portfolio.activeRecurringCount > 0) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        onClick = onOpenRecurringDialog,
                        modifier = Modifier.testTag("daily_open_recurring_btn")
                    )
                    ExpressiveBadge(
                        text = stringResource(
                            if (showCharts) R.string.daily_action_charts_hide else R.string.daily_action_charts_show
                        ),
                        leadingIcon = Icons.Default.Insights,
                        containerColor = if (showCharts) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (showCharts) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        onClick = { showCharts = !showCharts },
                        modifier = Modifier.testTag("daily_toggle_charts_btn")
                    )
                    ExpressiveBadge(
                        text = stringResource(R.string.daily_action_categories),
                        leadingIcon = Icons.Default.Category,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = onOpenCustomCategoriesDialog,
                        modifier = Modifier.testTag("daily_open_categories_btn")
                    )
                    if (uiState.dailyExpenses.isNotEmpty()) {
                        ExpressiveBadge(
                            text = stringResource(R.string.daily_action_export_csv),
                            leadingIcon = Icons.Default.Download,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            onClick = onExportDailyCsv,
                            modifier = Modifier.testTag("daily_export_csv_btn")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 併入夢想總覽開關（比照愛心公益：不影響分期清償進度）
                ExpressiveSwitchRow(
                    title = stringResource(R.string.daily_dashboard_toggle),
                    subtitle = stringResource(R.string.daily_dashboard_toggle_desc),
                    checked = uiState.includeDailyExpensesInDashboard,
                    onCheckedChange = onToggleIncludeInDashboard,
                    switchModifier = Modifier.testTag("daily_ledger_include_dashboard_switch")
                )
            }
        }

        // 3. 可展開收合的分類圓餅圖與 6 個月花費趨勢卡
        item(key = "daily_charts_collapsible") {
            AnimatedVisibility(
                visible = showCharts,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                DailyExpenseChartsCard(
                    breakdown = portfolio.categoryBreakdown,
                    monthlyTrend = portfolio.monthlyTrend,
                    monthlyBudget = portfolio.monthlyBudget,
                    isEnglish = isEnglish,
                    onSelectTrendMonth = onSelectMonth
                )
            }
        }

        // 4. 搜尋列與付款方式／分類篩選
        item(key = "daily_filters") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpressiveSearchBar(
                    query = uiState.filters.dailyExpenseSearchQuery,
                    onQueryChange = onSearchChange,
                    placeholder = stringResource(R.string.daily_search_hint),
                    clearContentDescription = stringResource(R.string.action_close),
                    modifier = Modifier.testTag("daily_search_input")
                )

                // 付款方式快篩
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExpressiveSelectChip(
                        label = stringResource(R.string.daily_filter_all_methods),
                        selected = uiState.filters.dailyExpensePaymentFilter == null,
                        onClick = { onPaymentFilterChange(null) }
                    )
                    DailyPaymentMethod.entries.forEach { method ->
                        ExpressiveSelectChip(
                            label = dailyPaymentMethodLabel(method),
                            selected = uiState.filters.dailyExpensePaymentFilter == method,
                            onClick = {
                                onPaymentFilterChange(
                                    if (uiState.filters.dailyExpensePaymentFilter == method) null else method
                                )
                            }
                        )
                    }
                }

                // 分類快篩
                val usedOrAllCategories = remember(uiState.customExpenseCategories) {
                    DailyExpenseCategory.entries.map { it.name } + uiState.customExpenseCategories
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExpressiveSelectChip(
                        label = stringResource(R.string.daily_filter_all_categories),
                        selected = uiState.filters.dailyExpenseCategoryFilter == null,
                        onClick = { onCategoryFilterChange(null) }
                    )
                    usedOrAllCategories.forEach { catKey ->
                        ExpressiveSelectChip(
                            label = dailyCategoryDisplayLabel(catKey, isEnglish),
                            selected = uiState.filters.dailyExpenseCategoryFilter?.let {
                                DailyExpenseCategory.isSameCategory(it, catKey)
                            } == true,
                            onClick = {
                                val already = uiState.filters.dailyExpenseCategoryFilter?.let {
                                    DailyExpenseCategory.isSameCategory(it, catKey)
                                } == true
                                onCategoryFilterChange(if (already) null else catKey)
                            }
                        )
                    }
                }
            }
        }

        // 5. 空狀態或按日分組支出明細
        if (portfolio.dayGroups.isEmpty()) {
            item(key = "daily_empty_state") {
                ExpressiveCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentPadding = PaddingValues(24.dp),
                    modifier = Modifier.testTag("daily_empty_state_card")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(MaterialTheme.shapes.large)
                                .background(MaterialTheme.colorScheme.tertiaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.daily_empty_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.daily_empty_desc),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressiveButton(
                                onClick = onOpenAddExpense,
                                variant = ExpressiveButtonVariant.FILLED,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true,
                                modifier = Modifier.testTag("daily_empty_add_btn")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.daily_empty_add_cta))
                            }
                            ExpressiveButton(
                                onClick = onOpenRecurringDialog,
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true
                            ) {
                                Icon(Icons.Default.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.daily_empty_recurring_cta))
                            }
                        }
                    }
                }
            }
        } else {
            portfolio.dayGroups.forEach { group ->
                item(key = "day_header_${group.dateIso}") {
                    val dayOfWeekText = remember(group.dateIso, isEnglish) {
                        val date = DailyExpenseEngine.parseLocalDate(group.dateIso)
                        val locale = if (isEnglish) Locale.US else Locale.TRADITIONAL_CHINESE
                        date?.dayOfWeek?.getDisplayName(TextStyle.SHORT, locale).orEmpty()
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (dayOfWeekText.isNotEmpty()) "${group.dateIso} ($dayOfWeekText)" else group.dateIso,
                            style = MaterialTheme.typography.labelLarge.tabular(),
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(
                                R.string.daily_day_subtotal_fmt,
                                "NT$${numFmt.format(group.dayTotal)}"
                            ),
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                items(
                    items = group.expenses,
                    key = { it.id }
                ) { expense ->
                    DailyExpenseItemCard(
                        expense = expense,
                        isEnglish = isEnglish,
                        isConfirmingDelete = pendingDeleteId == expense.id,
                        onEdit = { onEditExpense(expense) },
                        onRequestDelete = { pendingDeleteId = expense.id },
                        onCancelDelete = { pendingDeleteId = null },
                        onConfirmDelete = {
                            pendingDeleteId = null
                            onDeleteExpense(expense.id)
                        },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DailyExpenseItemCard(
    expense: DailyExpense,
    isEnglish: Boolean,
    isConfirmingDelete: Boolean,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }

    ExpressiveCard(
        modifier = modifier.testTag("daily_expense_card_${expense.id}"),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = dailyCategoryIcon(expense.category),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(21.dp)
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = expense.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "NT$${numFmt.format(expense.amount)}",
                        style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ExpressiveBadge(
                        text = dailyCategoryDisplayLabel(expense.category, isEnglish),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        horizontalPadding = 8.dp,
                        verticalPadding = 2.dp
                    )
                    val paymentBadgeText = if (
                        expense.paymentMethod == DailyPaymentMethod.CREDIT_CARD && expense.bankName.isNotBlank()
                    ) {
                        "${dailyPaymentMethodLabel(expense.paymentMethod)} · ${expense.bankName}"
                    } else {
                        dailyPaymentMethodLabel(expense.paymentMethod)
                    }
                    ExpressiveBadge(
                        text = paymentBadgeText,
                        leadingIcon = dailyPaymentMethodIcon(expense.paymentMethod),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        horizontalPadding = 8.dp,
                        verticalPadding = 2.dp
                    )
                    if (expense.isFromRecurringTemplate) {
                        ExpressiveBadge(
                            text = stringResource(R.string.daily_auto_generated_badge),
                            leadingIcon = Icons.Default.Autorenew,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            horizontalPadding = 8.dp,
                            verticalPadding = 2.dp
                        )
                    }
                }

                if (expense.notes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = expense.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    ExpressiveInlineDeleteAction(
                        isConfirming = isConfirmingDelete,
                        onRequestDelete = onRequestDelete,
                        onCancelDelete = onCancelDelete,
                        onConfirmDelete = onConfirmDelete,
                        deleteButtonTag = "delete_daily_expense_${expense.id}",
                        confirmButtonTag = "confirm_delete_daily_expense_${expense.id}",
                        leadingActions = {
                            ExpressiveIconButton(
                                onClick = onEdit,
                                icon = Icons.Default.Edit,
                                contentDescription = stringResource(R.string.ledger_edit),
                                style = ExpressiveIconButtonStyle.STANDARD,
                                iconSize = 18.dp,
                                modifier = Modifier.testTag("edit_daily_expense_${expense.id}")
                            )
                        }
                    )
                }
            }
        }
    }
}
