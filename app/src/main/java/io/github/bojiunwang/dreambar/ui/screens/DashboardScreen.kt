package io.github.bojiunwang.dreambar.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.CharityDonationEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
import io.github.bojiunwang.dreambar.domain.engine.IncomeEngine
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BankSummaryRow
import io.github.bojiunwang.dreambar.domain.model.BankSummarySortOption
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DonutDimension
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.TimelineRange
import io.github.bojiunwang.dreambar.ui.components.BankStatementDetailSheet
import io.github.bojiunwang.dreambar.ui.components.CastleBackdropStyle
import io.github.bojiunwang.dreambar.ui.components.CompatCapturedAnimatedVisibility
import io.github.bojiunwang.dreambar.ui.components.ExpressiveAnimatedAmount
import io.github.bojiunwang.dreambar.ui.components.ExpressiveBadge
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonSize
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonVariant
import io.github.bojiunwang.dreambar.ui.components.ExpressiveCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveHeroBadge
import io.github.bojiunwang.dreambar.ui.components.ExpressiveHeroCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButtonStyle
import io.github.bojiunwang.dreambar.ui.components.ExpressiveInlineDeleteAction
import io.github.bojiunwang.dreambar.ui.components.ExpressiveLinearProgressBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveListRow
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSectionHeader
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSortIconButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSwitchRow
import io.github.bojiunwang.dreambar.ui.components.IncomeSheetTab
import io.github.bojiunwang.dreambar.ui.components.InteractiveDonutChartCard
import io.github.bojiunwang.dreambar.ui.components.ProgressiveCastleCanvas
import io.github.bojiunwang.dreambar.ui.components.RemainingBalanceAreaChartCard
import io.github.bojiunwang.dreambar.ui.components.expressiveHeroSubPanelColor
import io.github.bojiunwang.dreambar.ui.components.iconSize
import io.github.bojiunwang.dreambar.ui.components.iconSpacing
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.tabular
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 檔案層級：UI / 財務總覽儀表板畫面（DashboardScreen - M3 Expressive 版本）
 * 套用模式：Stateless Composite Screen（State Hoisting + Expressive Visual Hierarchy）
 *
 * 為什麼這樣設計（Why）：
 * 全面套用 Material Design 3 Expressive 規範：
 * - 有機幾何裝飾的主視覺卡片（MaterialTheme.shapes.extraLarge 圓角 + 柔和放射光暈）；頁面標題改由 MainActivity 的官方 MediumFlexibleTopAppBar 呈現，本頁不再重複繪製。
 * - 銀行彙整列用官方 ListItem（leading / headline / supporting / trailing），不再 Card + Row 手拼。
 * - 五階 Surface Container 色階拉開 KPI 卡片與圖表層次，搭配 Shape-Morphing 按鈕與端點進度條。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    uiState: LedgerUiState,
    isEnglish: Boolean,
    onManageBanksClick: () -> Unit,
    onDeleteBankSetting: (String, String) -> Unit,
    onDonutDimensionChange: (DonutDimension) -> Unit,
    onTimelineRangeChange: (TimelineRange) -> Unit,
    onBankSummarySortChange: (BankSummarySortOption) -> Unit = {},
    onToggleIncludeMortgages: (Boolean) -> Unit = {},
    onToggleIncludeDonations: (Boolean) -> Unit = {},
    onToggleIncludeDailyExpenses: (Boolean) -> Unit = {},
    onOpenCharityTab: () -> Unit = {},
    onOpenDailyExpensesTab: () -> Unit = {},
    onQuickAddDailyExpense: () -> Unit = {},
    onScanInvoiceClick: () -> Unit = {},
    onOpenIncomeSheet: (IncomeSheetTab) -> Unit = {},
    onToggleIncludeBonusInBurden: (Boolean) -> Unit = {},
    onEditInstallment: (InstallmentItem) -> Unit = {},
    onEditDailyExpense: (DailyExpense) -> Unit = {},
    onOpenMortgageTab: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val summary = uiState.summary
    val bankSummarySortOption = uiState.filters.bankSummarySortOption
    val isActiveBankSort = bankSummarySortOption != BankSummarySortOption.MONTHLY_DUE_DESC
    val sortedBankSummaryRows = remember(summary.bankSummaryRows, bankSummarySortOption) {
        FinancialSummaryCalculator.sortBankSummaryRows(
            rows = summary.bankSummaryRows,
            sortOption = bankSummarySortOption
        )
    }
    val paidOffColor = MaterialTheme.semanticColors.paidOff
    var pendingDeleteBankId by remember { mutableStateOf<String?>(null) }
    var selectedBankDetailName by remember { mutableStateOf<String?>(null) }
    val mortgageCategoryLabel = stringResource(R.string.mortgage_category_label)

    val builtinCategoryLabels = InstallmentCategory.entries.associateWith { stringResource(it.labelRes) }

    val donutSlices = remember(
        uiState.installments,
        uiState.filters.donutDimension,
        isEnglish,
        builtinCategoryLabels,
        uiState.mortgagePortfolio.loanSummaries,
        uiState.includeMortgagesInDashboard,
        mortgageCategoryLabel
    ) {
        FinancialSummaryCalculator.calculateDonutSlices(
            items = uiState.installments,
            dimension = uiState.filters.donutDimension,
            categoryLabelProvider = { item ->
                InstallmentCategory.findPresetOrNull(item.category)
                    ?.let { builtinCategoryLabels[it] }
                    ?: InstallmentCategory.displayLabel(item.category, isEnglish)
            },
            mortgageSummaries = uiState.mortgagePortfolio.loanSummaries,
            includeMortgages = uiState.includeMortgagesInDashboard,
            mortgageCategoryLabel = mortgageCategoryLabel
        )
    }

    val balancePoints = remember(
        uiState.installments,
        uiState.filters.timelineRange,
        uiState.mortgagePortfolio.loanSummaries,
        uiState.includeMortgagesInDashboard
    ) {
        FinancialSummaryCalculator.calculateBalanceTimeline(
            items = uiState.installments,
            range = uiState.filters.timelineRange,
            mortgageSummaries = uiState.mortgagePortfolio.loanSummaries,
            includeMortgages = uiState.includeMortgagesInDashboard
        )
    }

    val motion = MaterialTheme.motionScheme
    val animatedMonthlyDue by animateFloatAsState(
        targetValue = summary.monthlyDueTotal.toFloat(),
        animationSpec = motion.slowEffectsSpec(),
        label = "kpi_monthly_due"
    )
    val animatedRemainingDebt by animateFloatAsState(
        targetValue = summary.remainingDebtTotal.toFloat(),
        animationSpec = motion.slowEffectsSpec(),
        label = "kpi_remaining_debt"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = summary.overallProgress,
        animationSpec = motion.defaultSpatialSpec(),
        label = "overall_progress"
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .testTag("dashboard_lazy_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. M3 Expressive 統一主視覺卡（與愛心、築巢進度共用 ExpressiveHeroCard 與霜白徽章／子面板）
            item(key = "hero_header") {
                ExpressiveHeroCard(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    glowPrimaryColor = MaterialTheme.colorScheme.primary,
                    glowSecondaryColor = MaterialTheme.colorScheme.tertiary
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.dashboard_subtitle),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.84f)
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            ExpressiveHeroBadge(
                                text = stringResource(
                                    R.string.kpi_active_count,
                                    summary.activeCount,
                                    summary.paidOffCount
                                ),
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        }

                        // 併入築巢進度時，於主視覺卡右側展示同規格霜白子面板迷你城堡舞台（點擊直達築巢進度）
                        CompatCapturedAnimatedVisibility(
                            visible = uiState.mortgages.isNotEmpty() && uiState.includeMortgagesInDashboard,
                            enter = fadeIn(motion.fastEffectsSpec()) + expandHorizontally(
                                expandFrom = Alignment.End,
                                animationSpec = motion.defaultSpatialSpec()
                            ),
                            exit = fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(
                                shrinkTowards = Alignment.End,
                                animationSpec = motion.defaultSpatialSpec()
                            )
                        ) {
                            val castlePct = String.format(
                                Locale.US,
                                "%.1f%%",
                                uiState.mortgagePortfolio.overallOwnershipProgress * 100f
                            )
                            Surface(
                                onClick = {
                                    val firstLoanId = uiState.mortgages.firstOrNull()?.id.orEmpty()
                                    onOpenMortgageTab(firstLoanId)
                                },
                                shape = MaterialTheme.shapes.large,
                                color = expressiveHeroSubPanelColor(),
                                modifier = Modifier.testTag("dashboard_mini_castle_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    ProgressiveCastleCanvas(
                                        progress = uiState.mortgagePortfolio.overallOwnershipProgress,
                                        style = CastleBackdropStyle.DASHBOARD_MINI,
                                        modifier = Modifier.size(width = 86.dp, height = 64.dp)
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "🏰 $castlePct",
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }

                    if (uiState.mortgages.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        ExpressiveSwitchRow(
                            title = stringResource(R.string.mortgage_dashboard_toggle),
                            subtitle = stringResource(R.string.mortgage_dashboard_toggle_desc),
                            checked = uiState.includeMortgagesInDashboard,
                            onCheckedChange = onToggleIncludeMortgages,
                            containerColor = expressiveHeroSubPanelColor(),
                            shape = MaterialTheme.shapes.large,
                            switchModifier = Modifier.testTag("dashboard_include_mortgages_toggle")
                        )
                    }
                }
            }

            // 3. 四張 M3 Expressive KPI 摘要卡片（高對比色階 + Squircle 圖示徽章 + 粗軌端點進度條）
            item(key = "kpi_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExpressiveKpiCard(
                            title = stringResource(R.string.kpi_monthly_due),
                            value = DailyExpenseEngine.formatSignedTwd(animatedMonthlyDue.roundToLong()),
                            subtitle = null,
                            icon = Icons.Default.Payments,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            iconBgColor = MaterialTheme.colorScheme.primary,
                            iconTint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                        ExpressiveKpiCard(
                            title = stringResource(R.string.kpi_remaining_debt),
                            value = "NT$${numFmt.format(animatedRemainingDebt.roundToLong())}",
                            subtitle = null,
                            icon = Icons.AutoMirrored.Filled.TrendingDown,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            iconBgColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 清償進度條卡片（含 M3 Expressive 末端停駐點進度條）
                        ExpressiveCard(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight(),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(MaterialTheme.shapes.medium)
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
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.kpi_payoff_progress),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            ExpressiveAnimatedAmount(
                                text = "${(animatedProgress * 100f).roundToInt()}%",
                                style = MaterialTheme.typography.headlineSmallEmphasized,
                                color = paidOffColor
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            // 傳入原始 summary.overallProgress 避免與外層 animatedProgress 雙重延遲
                            ExpressiveLinearProgressBar(
                                progress = summary.overallProgress,
                                activeColor = paidOffColor,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            )
                        }

                        // 預估繳清月份與下月釋放金額
                        ExpressiveKpiCard(
                            title = stringResource(R.string.kpi_estimated_payoff),
                            value = summary.estimatedPayoffMonth ?: stringResource(R.string.kpi_all_clear),
                            subtitle = stringResource(
                                R.string.kpi_next_month_freed,
                                "NT$${numFmt.format(summary.nextMonthFreedAmount)}"
                            ),
                            icon = Icons.Default.EventAvailable,
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            iconBgColor = MaterialTheme.colorScheme.tertiary,
                            iconTint = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            }

            // 3.4 多元收入與月負擔比獨立摘要卡（支援每月固定薪資／打工兼職與不定期獎金管理）
            item(key = "income_summary_card") {
                val ip = uiState.incomePortfolio
                val effectiveIncome = ip.effectiveMonthlyIncome
                val burdenPct = IncomeEngine.calculateBurdenPercent(
                    monthlyDueTotal = summary.monthlyDueTotal,
                    effectiveMonthlyIncome = effectiveIncome
                )
                val surplusDelta = effectiveIncome - summary.monthlyDueTotal

                ExpressiveCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.testTag("dashboard_income_card")
                ) {
                    ExpressiveSectionHeader(
                        icon = Icons.Default.AccountBalanceWallet,
                        title = stringResource(R.string.income_dashboard_card_title),
                        subtitle = if (!ip.hasAnyIncome) {
                            stringResource(R.string.income_dashboard_empty_hint)
                        } else {
                            stringResource(
                                R.string.income_dashboard_active_summary,
                                ip.activeFixedCount,
                                "NT$${numFmt.format(effectiveIncome)}"
                            )
                        },
                        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer,
                        trailing = {
                            ExpressiveButton(
                                onClick = { onOpenIncomeSheet(IncomeSheetTab.RECORDS) },
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                modifier = Modifier.testTag("dashboard_manage_income_btn")
                            ) {
                                Text(
                                    text = stringResource(
                                        if (ip.hasAnyIncome) R.string.income_dashboard_manage_btn
                                        else R.string.income_dashboard_add_btn
                                    ),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    )

                    if (ip.hasAnyIncome) {
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExpressiveBadge(
                                text = stringResource(
                                    R.string.income_dashboard_fixed_badge,
                                    "NT$${numFmt.format(ip.fixedMonthlyTotal)}"
                                ),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                textStyle = MaterialTheme.typography.labelMedium.tabular(),
                                horizontalPadding = 10.dp,
                                verticalPadding = 6.dp
                            )
                            if (ip.currentMonthBonusTotal > 0L) {
                                ExpressiveBadge(
                                    text = stringResource(
                                        R.string.income_dashboard_bonus_badge,
                                        "NT$${numFmt.format(ip.currentMonthBonusTotal)}"
                                    ),
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    textStyle = MaterialTheme.typography.labelMedium.tabular(),
                                    horizontalPadding = 10.dp,
                                    verticalPadding = 6.dp
                                )
                            }
                            if (burdenPct != null) {
                                val burdenContainer = when {
                                    burdenPct < 35 -> MaterialTheme.semanticColors.paidOffContainer
                                    burdenPct <= 55 -> MaterialTheme.semanticColors.almostDoneContainer
                                    else -> MaterialTheme.colorScheme.errorContainer
                                }
                                val burdenContent = when {
                                    burdenPct < 35 -> MaterialTheme.semanticColors.onPaidOffContainer
                                    burdenPct <= 55 -> MaterialTheme.semanticColors.onAlmostDoneContainer
                                    else -> MaterialTheme.colorScheme.onErrorContainer
                                }
                                val burdenIcon = when {
                                    burdenPct < 35 -> Icons.Default.CheckCircle
                                    burdenPct <= 55 -> Icons.Default.WarningAmber
                                    else -> Icons.Default.ErrorOutline
                                }
                                ExpressiveBadge(
                                    text = stringResource(
                                        R.string.income_dashboard_burden_badge,
                                        burdenPct
                                    ),
                                    leadingIcon = burdenIcon,
                                    containerColor = burdenContainer,
                                    contentColor = burdenContent,
                                    textStyle = MaterialTheme.typography.labelMedium.tabular(),
                                    horizontalPadding = 10.dp,
                                    verticalPadding = 6.dp,
                                    modifier = Modifier.testTag("dashboard_income_burden_badge")
                                )
                            }
                        }

                        if (effectiveIncome > 0L) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (surplusDelta >= 0L) {
                                    stringResource(
                                        R.string.income_dashboard_surplus_label,
                                        "NT$${numFmt.format(surplusDelta)}"
                                    )
                                } else {
                                    stringResource(
                                        R.string.income_dashboard_deficit_label,
                                        "NT$${numFmt.format(-surplusDelta)}"
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = if (surplusDelta >= 0L) {
                                    paidOffColor
                                } else {
                                    MaterialTheme.colorScheme.error
                                }
                            )
                        }

                        if (ip.hasCurrentMonthBonus) {
                            Spacer(modifier = Modifier.height(10.dp))
                            ExpressiveSwitchRow(
                                title = stringResource(R.string.income_include_bonus_toggle),
                                subtitle = stringResource(R.string.income_include_bonus_toggle_desc),
                                checked = ip.includeBonusInBurdenRatio,
                                onCheckedChange = onToggleIncludeBonusInBurden,
                                switchModifier = Modifier.testTag("dashboard_include_bonus_switch")
                            )
                        }
                    }
                }
            }

            // 3.5 愛心公益獨立摘要卡（不影響剩餘欠款與清償進度，並提供是否併入本月應繳與帳單之獨立開關）
            item(key = "charity_summary_card") {
                val cp = uiState.charityPortfolio
                ExpressiveCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.testTag("dashboard_charity_card")
                ) {
                    ExpressiveSectionHeader(
                        icon = Icons.Default.VolunteerActivism,
                        title = stringResource(R.string.charity_dashboard_card_title),
                        subtitle = if (cp.items.isEmpty()) {
                            stringResource(R.string.charity_dashboard_empty_hint)
                        } else if (cp.currentStreakMonths > 0) {
                            stringResource(
                                R.string.charity_dashboard_active_streak,
                                cp.activeRecurringCount,
                                cp.currentStreakMonths
                            )
                        } else {
                            stringResource(R.string.charity_dashboard_active_only, cp.activeRecurringCount)
                        },
                        iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                        trailing = {
                            ExpressiveButton(
                                onClick = onOpenCharityTab,
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                modifier = Modifier.testTag("dashboard_open_charity_btn")
                            ) {
                                Text(stringResource(R.string.charity_dashboard_open_tab))
                            }
                        }
                    )

                    if (cp.items.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExpressiveBadge(
                                text = stringResource(
                                    R.string.charity_dashboard_this_month,
                                    "NT$${numFmt.format(cp.currentMonthRecurringDueTotal)}"
                                ),
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                textStyle = MaterialTheme.typography.labelMedium.tabular(),
                                horizontalPadding = 10.dp,
                                verticalPadding = 6.dp
                            )
                            ExpressiveBadge(
                                text = stringResource(
                                    R.string.charity_dashboard_lifetime_total,
                                    "NT$${numFmt.format(cp.lifetimeTotalAmount)}"
                                ),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                textStyle = MaterialTheme.typography.labelMedium.tabular(),
                                horizontalPadding = 10.dp,
                                verticalPadding = 6.dp
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        ExpressiveSwitchRow(
                            title = stringResource(R.string.charity_dashboard_toggle),
                            subtitle = stringResource(R.string.charity_dashboard_toggle_desc),
                            checked = uiState.includeDonationsInDashboard,
                            onCheckedChange = onToggleIncludeDonations,
                            switchModifier = Modifier.testTag("dashboard_include_donations_switch")
                        )
                    }
                }
            }

            // 3.6 日常小帳獨立摘要卡（不影響剩餘欠款與清償進度，並提供是否併入總覽本月支出與刷卡銀行帳單之獨立開關）
            item(key = "daily_summary_card") {
                val dpSummary = uiState.currentMonthDailyExpensePortfolio
                val budgetContainer = when (dpSummary.budgetStatus) {
                    DailyBudgetStatus.EXCEEDED -> MaterialTheme.colorScheme.errorContainer
                    DailyBudgetStatus.WARNING -> MaterialTheme.semanticColors.almostDoneContainer
                    DailyBudgetStatus.HEALTHY -> MaterialTheme.semanticColors.paidOffContainer
                    DailyBudgetStatus.UNSET -> MaterialTheme.colorScheme.secondaryContainer
                }
                val budgetContent = when (dpSummary.budgetStatus) {
                    DailyBudgetStatus.EXCEEDED -> MaterialTheme.colorScheme.onErrorContainer
                    DailyBudgetStatus.WARNING -> MaterialTheme.semanticColors.onAlmostDoneContainer
                    DailyBudgetStatus.HEALTHY -> MaterialTheme.semanticColors.onPaidOffContainer
                    DailyBudgetStatus.UNSET -> MaterialTheme.colorScheme.onSecondaryContainer
                }

                ExpressiveCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.testTag("dashboard_daily_card")
                ) {
                    // 將雙操作按鈕移出 trailing，改放標題下方獨立等寬列：
                    // 避免 360dp 窄螢幕標題／副標題遭擠壓截斷，並確保相鄰按鈕間距 ≥8dp
                    ExpressiveSectionHeader(
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        title = stringResource(R.string.daily_dashboard_card_title),
                        subtitle = if (dpSummary.monthDailyExpenseCount == 0) {
                            stringResource(R.string.daily_dashboard_empty_hint)
                        } else {
                            stringResource(
                                R.string.daily_dashboard_active_summary,
                                dpSummary.monthDailyExpenseCount,
                                DailyExpenseEngine.formatSignedTwd(dpSummary.monthDailyExpenseTotal)
                            )
                        },
                        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                    )

                    if (dpSummary.monthDailyExpenseCount > 0 || dpSummary.monthlyBudget != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExpressiveBadge(
                                text = stringResource(
                                    R.string.daily_dashboard_this_month_badge,
                                    DailyExpenseEngine.formatSignedTwd(dpSummary.monthDailyExpenseTotal)
                                ),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                textStyle = MaterialTheme.typography.labelMedium.tabular(),
                                horizontalPadding = 10.dp,
                                verticalPadding = 6.dp
                            )
                            dpSummary.monthlyBudget?.let { limit ->
                                val pct = (dpSummary.budgetUsageRatio * 100f).roundToInt()
                                val budgetIcon = when {
                                    pct <= 80 -> Icons.Default.CheckCircle
                                    pct <= 100 -> Icons.Default.WarningAmber
                                    else -> Icons.Default.ErrorOutline
                                }
                                ExpressiveBadge(
                                    text = stringResource(
                                        R.string.daily_dashboard_budget_badge,
                                        pct,
                                        "NT$${numFmt.format(limit)}"
                                    ),
                                    leadingIcon = budgetIcon,
                                    containerColor = budgetContainer,
                                    contentColor = budgetContent,
                                    textStyle = MaterialTheme.typography.labelMedium.tabular(),
                                    horizontalPadding = 10.dp,
                                    verticalPadding = 6.dp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressiveButton(
                            onClick = onQuickAddDailyExpense,
                            variant = ExpressiveButtonVariant.FILLED,
                            size = ExpressiveButtonSize.SMALL,
                            hasStartIcon = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_quick_add_daily_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(ExpressiveButtonSize.SMALL.iconSize())
                            )
                            Spacer(modifier = Modifier.width(ExpressiveButtonSize.SMALL.iconSpacing()))
                            Text(
                                text = stringResource(R.string.daily_dashboard_quick_log_btn),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ExpressiveButton(
                            onClick = onOpenDailyExpensesTab,
                            variant = ExpressiveButtonVariant.OUTLINED,
                            size = ExpressiveButtonSize.SMALL,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_open_daily_btn")
                        ) {
                            Text(
                                text = stringResource(R.string.daily_dashboard_open_tab),
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ExpressiveIconButton(
                            onClick = onScanInvoiceClick,
                            icon = Icons.Default.QrCodeScanner,
                            contentDescription = stringResource(R.string.dashboard_daily_scan_invoice),
                            style = ExpressiveIconButtonStyle.TONAL,
                            modifier = Modifier.testTag("dashboard_scan_invoice_btn")
                        )
                    }

                    if (dpSummary.monthExpenseCount > 0 || uiState.dailyExpenses.isNotEmpty() || dpSummary.monthlyBudget != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        ExpressiveSwitchRow(
                            title = stringResource(R.string.daily_dashboard_toggle),
                            subtitle = stringResource(R.string.daily_dashboard_toggle_desc),
                            checked = uiState.includeDailyExpensesInDashboard,
                            onCheckedChange = onToggleIncludeDailyExpenses,
                            switchModifier = Modifier.testTag("dashboard_include_daily_switch")
                        )
                    }
                }
            }

            // 4. 互動式甜甜圈圖（M3 Expressive Connected Button Group）
            item(key = "donut_chart") {
                InteractiveDonutChartCard(
                    slices = donutSlices,
                    selectedDimension = uiState.filters.donutDimension,
                    onDimensionChange = onDonutDimensionChange
                )
            }

            // 5. 未來分期金額面積折線圖（M3 Expressive Connected Button Group）
            item(key = "area_chart") {
                RemainingBalanceAreaChartCard(
                    points = balancePoints,
                    range = uiState.filters.timelineRange,
                    onRangeChange = onTimelineRangeChange
                )
            }

            // 6. 銀行帳單彙整表（複用全站一致的 ExpressiveSortIconButton 支援依金額／扣款日／結帳日排序）
            item(key = "bank_summary") {
                ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    ExpressiveSectionHeader(
                        icon = Icons.Default.AccountBalance,
                        title = stringResource(R.string.bank_summary_title),
                        trailing = {
                            ExpressiveButton(
                                onClick = onManageBanksClick,
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                modifier = Modifier.testTag("manage_banks_button")
                            ) {
                                Text(stringResource(R.string.bank_summary_manage))
                            }
                        }
                    )

                    if (sortedBankSummaryRows.isEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.bank_summary_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp)
                        )
                    } else {
                        Spacer(modifier = Modifier.height(10.dp))
                        // 獨立排序列：避免在 360dp 窄螢幕與「結帳日設定」並排擠壓標題，同時直接複用全站 M3 Expressive 排序鈕
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.charity_sort_current_label,
                                    bankSummarySortLabel(bankSummarySortOption)
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isActiveBankSort) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (isActiveBankSort) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("dashboard_bank_active_sort_label")
                            )
                            ExpressiveSortIconButton(
                                options = BankSummarySortOption.entries,
                                selectedOption = bankSummarySortOption,
                                onOptionSelected = onBankSummarySortChange,
                                optionLabelProvider = { option -> bankSummarySortLabel(option) },
                                isActiveSort = isActiveBankSort,
                                buttonTestTag = "dashboard_bank_sort_button",
                                optionTagProvider = { option ->
                                    "dashboard_bank_sort_opt_${option.name.lowercase()}"
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            sortedBankSummaryRows.forEach { row ->
                                val matchedSetting = uiState.bankSettings.firstOrNull {
                                    it.bankName.trim().equals(row.bankName.trim(), ignoreCase = true)
                                }
                                val unset = stringResource(R.string.bank_day_unset)
                                val openRowDesc = stringResource(R.string.bank_detail_open_row_desc, row.bankName)
                                DashboardBankStatementCard(
                                    row = row,
                                    matchedSetting = matchedSetting,
                                    unsetDayLabel = unset,
                                    openRowDesc = openRowDesc,
                                    numFmt = numFmt,
                                    isConfirmingDelete = matchedSetting != null && pendingDeleteBankId == matchedSetting.id,
                                    onClick = {
                                        pendingDeleteBankId = null
                                        selectedBankDetailName = row.bankName
                                    },
                                    onRequestDelete = {
                                        matchedSetting?.let { pendingDeleteBankId = it.id }
                                    },
                                    onCancelDelete = { pendingDeleteBankId = null },
                                    onConfirmDelete = {
                                        matchedSetting?.let {
                                            pendingDeleteBankId = null
                                            onDeleteBankSetting(it.id, it.bankName)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

        }
    }

    // 依標準化銀行名稱即時查找最新 BankSummaryRow，確保在抽屜內編輯完畢後金額與筆數自動同步更新
    val activeBankDetailRow = selectedBankDetailName?.let { targetBank ->
        summary.bankSummaryRows.firstOrNull { it.bankName == targetBank }
    }
    if (activeBankDetailRow != null) {
        BankStatementDetailSheet(
            row = activeBankDetailRow,
            isEnglish = isEnglish,
            includeDailyExpensesInDashboard = uiState.includeDailyExpensesInDashboard,
            onEditInstallment = onEditInstallment,
            onEditDailyExpense = onEditDailyExpense,
            onOpenMortgage = { mortgage ->
                selectedBankDetailName = null
                onOpenMortgageTab(mortgage.loan.id)
            },
            onOpenCharity = {
                selectedBankDetailName = null
                onOpenCharityTab()
            },
            onEnableDailyExpensesInDashboard = {
                onToggleIncludeDailyExpenses(true)
            },
            onManageBanksClick = {
                selectedBankDetailName = null
                onManageBanksClick()
            },
            onDismiss = { selectedBankDetailName = null }
        )
    }
}

@Composable
private fun ExpressiveKpiCard(
    title: String,
    value: String,
    subtitle: String?,
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    iconBgColor: Color,
    iconTint: Color,
    modifier: Modifier = Modifier
) {
    ExpressiveCard(
        modifier = modifier,
        containerColor = containerColor,
        contentColor = contentColor,
        contentPadding = PaddingValues(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(iconBgColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        val titleStyle = MaterialTheme.typography.titleLargeEmphasized.tabular()
        ExpressiveAnimatedAmount(
            text = value,
            style = titleStyle,
            color = contentColor,
            maxLines = 1,
            // 大字體時優先縮小字級；縮到下限仍放不下才以省略號標示被截斷
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = titleStyle.fontSize)
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            val subStyle = MaterialTheme.typography.bodySmall
            Text(
                text = subtitle,
                style = subStyle,
                color = contentColor.copy(alpha = 0.84f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = subStyle.fontSize)
            )
        }
    }
}

private fun sampleDashboardUiState(): LedgerUiState {
    val sampleInstallment = InstallmentItem(
        id = "inst_preview_1",
        itemName = "MacBook Air",
        bankName = "玉山銀行",
        totalAmount = 36_000L,
        totalPeriods = 12,
        remainingPeriods = 6,
        amountPerPeriod = 3_000L,
        billingDay = 15,
        purchaseDate = "2026-06-15",
        category = InstallmentCategory.ELECTRONICS.name
    )
    val sampleMortgage = MortgageLoan(
        id = "mtg_preview_1",
        loanName = "夢想小窩主貸",
        bankName = "土地銀行",
        principalAmount = 10_000_000L,
        totalMonths = 360,
        gracePeriodMonths = 0,
        repaymentMethod = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT,
        startDate = "2023-01-15",
        paymentDay = 15,
        initialAnnualRate = 2.18
    )
    val sampleCharity = CharityDonation(
        id = "chr_preview_1",
        organizationName = "家扶基金會",
        kind = CharityDonationKind.RECURRING,
        amount = 1_000L,
        frequency = CharityDonationFrequency.MONTHLY,
        deductionDay = 18,
        startDate = "2025-07-18",
        status = CharityDonationStatus.ACTIVE,
        paymentMethod = CharityPaymentMethod.CREDIT_CARD,
        bankName = "玉山銀行"
    )
    val mortgagePortfolio = MortgageAmortizationEngine.calculatePortfolio(
        loans = listOf(sampleMortgage),
        referenceDate = LocalDate.of(2026, 12, 30)
    )
    val charityPortfolio = CharityDonationEngine.calculatePortfolio(
        donations = listOf(sampleCharity),
        referenceDate = LocalDate.of(2026, 12, 30),
        selectedYear = 2026
    )
    return LedgerUiState(
        installments = listOf(sampleInstallment),
        mortgages = listOf(sampleMortgage),
        includeMortgagesInDashboard = true,
        mortgagePortfolio = mortgagePortfolio,
        charityDonations = listOf(sampleCharity),
        charityPortfolio = charityPortfolio,
        includeDonationsInDashboard = true,
        summary = FinancialSummaryCalculator.calculateSummary(
            items = listOf(sampleInstallment),
            bankSettings = emptyList(),
            mortgagePortfolio = mortgagePortfolio,
            includeMortgages = true,
            charityPortfolio = charityPortfolio,
            includeDonations = true
        )
    )
}

/**
 * 夢想儀表板「各銀行本期帳單」雙層 M3 Expressive 卡片列。
 *
 * 為什麼由單列 `ExpressiveListRow` 改為雙層 `ExpressiveCard`（Why）：
 * 原本單列同時塞入頭像、銀行名與項數、結帳／扣款／本期區間、金額／剩餘、箭頭與刪除按鈕，
 * 導致 360dp 窄螢幕下中間欄過窄，將 `結帳 3 日 · 扣款 18 日` 折成孤字且刪除鈕展開確認時擠壓文字。
 * 拆成雙層後：
 * 1. 第一層橫跨全寬，清楚呈現銀行主識別、本期應繳與剩餘金額；
 * 2. 第二層獨立顯示「結帳／扣款日」、次行「（本期 mm/dd–mm/dd）」及右側低干擾的內嵌刪除確認操作，
 *    兩層互不擠壓，且內層 12dp 圓角與外層 20dp 主卡片形成同心圓角層級。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DashboardBankStatementCard(
    row: BankSummaryRow,
    matchedSetting: BankSetting?,
    unsetDayLabel: String,
    openRowDesc: String,
    numFmt: NumberFormat,
    isConfirmingDelete: Boolean,
    onClick: () -> Unit,
    onRequestDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    ExpressiveCard(
        shape = MaterialTheme.shapes.medium,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        onClick = onClick,
        modifier = Modifier
            .testTag("dashboard_bank_row_${row.bankName}")
            .semantics {
                onClick(label = openRowDesc, action = null)
            }
    ) {
        // 第一層：銀行主識別、項數徽章與右側應繳／剩餘金額（全寬無刪除鈕干擾）
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = row.bankName.take(1),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = row.bankName,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                ExpressiveBadge(
                    text = stringResource(R.string.bank_col_count, row.activeCount),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    textStyle = MaterialTheme.typography.labelSmall,
                    horizontalPadding = 7.dp,
                    verticalPadding = 2.dp
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = DailyExpenseEngine.formatSignedTwd(row.monthlyDue),
                        style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                        color = if (row.monthlyDue < 0L) {
                            MaterialTheme.semanticColors.paidOff
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                    // 僅於尚有未完成分期夢想金額時顯示副標，避免純刷卡銀行出現「離圓夢還差 NT$0」
                    if (row.remainingTotal > 0L) {
                        Text(
                            text = stringResource(
                                R.string.bank_summary_remaining_dream_amount,
                                numFmt.format(row.remainingTotal)
                            ),
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        Spacer(modifier = Modifier.height(8.dp))

        // 第二層：結帳／扣款日獨立一行、次行「（本期 mm/dd–mm/dd）」與右側內嵌刪除確認操作
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(
                        R.string.bank_col_closing_due,
                        row.statementClosingDay?.toString() ?: unsetDayLabel,
                        row.paymentDueDay?.toString() ?: unsetDayLabel
                    ),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!row.billingCycleLabel.isNullOrBlank()) {
                    Text(
                        text = stringResource(
                            R.string.bank_col_cycle_only,
                            row.billingCycleLabel
                        ),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (matchedSetting != null) {
                ExpressiveInlineDeleteAction(
                    isConfirming = isConfirmingDelete,
                    onRequestDelete = onRequestDelete,
                    onCancelDelete = onCancelDelete,
                    onConfirmDelete = onConfirmDelete,
                    deleteButtonTag = "dash_delete_bank_${matchedSetting.id}"
                )
            }
        }
    }
}

/**
 * 將 [BankSummarySortOption] 映射為對應語系的排序標籤文字。
 */
@Composable
private fun bankSummarySortLabel(option: BankSummarySortOption): String = when (option) {
    BankSummarySortOption.MONTHLY_DUE_DESC -> stringResource(R.string.bank_sort_monthly_due_desc)
    BankSummarySortOption.MONTHLY_DUE_ASC -> stringResource(R.string.bank_sort_monthly_due_asc)
    BankSummarySortOption.PAYMENT_DUE_DAY_ASC -> stringResource(R.string.bank_sort_payment_due_day_asc)
    BankSummarySortOption.CLOSING_DAY_ASC -> stringResource(R.string.bank_sort_closing_day_asc)
    BankSummarySortOption.REMAINING_DESC -> stringResource(R.string.bank_sort_remaining_desc)
}

@Preview(showBackground = true, locale = "zh-rTW")
@Composable
private fun DashboardScreenPreviewZh() {
    InstallmentLedgerTheme(language = AppLanguage.ZH_TW) {
        DashboardScreen(
            uiState = sampleDashboardUiState(),
            isEnglish = false,
            onManageBanksClick = {},
            onDeleteBankSetting = { _, _ -> },
            onDonutDimensionChange = {},
            onTimelineRangeChange = {}
        )
    }
}

@Preview(showBackground = true, locale = "en")
@Composable
private fun DashboardScreenPreviewEn() {
    InstallmentLedgerTheme(language = AppLanguage.EN) {
        DashboardScreen(
            uiState = sampleDashboardUiState(),
            isEnglish = true,
            onManageBanksClick = {},
            onDeleteBankSetting = { _, _ -> },
            onDonutDimensionChange = {},
            onTimelineRangeChange = {}
        )
    }
}

private fun sampleBankStatementRows(): List<Pair<BankSummaryRow, BankSetting>> = listOf(
    BankSummaryRow(
        bankName = "兆豐銀行",
        activeCount = 6,
        monthlyDue = 11_776L,
        remainingTotal = 71_912L,
        statementClosingDay = 3,
        paymentDueDay = 18,
        billingCycleLabel = "12/4–1/3"
    ) to BankSetting(id = "bs_mega", bankName = "兆豐銀行", statementClosingDay = 3, paymentDueDay = 18),
    BankSummaryRow(
        bankName = "玉山銀行",
        activeCount = 26,
        monthlyDue = 22_084L,
        remainingTotal = 54_875L,
        statementClosingDay = 21,
        paymentDueDay = 7,
        billingCycleLabel = "11/22–12/21"
    ) to BankSetting(id = "bs_esun", bankName = "玉山銀行", statementClosingDay = 21, paymentDueDay = 7),
    BankSummaryRow(
        bankName = "中國信託",
        activeCount = 20,
        monthlyDue = 12_942L,
        remainingTotal = 0L,
        statementClosingDay = 12,
        paymentDueDay = 1,
        billingCycleLabel = "11/13–12/12"
    ) to BankSetting(id = "bs_ctbc", bankName = "中國信託", statementClosingDay = 12, paymentDueDay = 1),
    BankSummaryRow(
        bankName = "台新銀行",
        activeCount = 39,
        monthlyDue = 1_497L,
        remainingTotal = 0L,
        statementClosingDay = 17,
        paymentDueDay = 4,
        billingCycleLabel = "11/18–12/17"
    ) to BankSetting(id = "bs_taishin", bankName = "台新銀行", statementClosingDay = 17, paymentDueDay = 4)
)

@Composable
private fun DashboardBankSummaryPreviewCard(language: AppLanguage) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val unset = stringResource(R.string.bank_day_unset)
    val sortOption = BankSummarySortOption.MONTHLY_DUE_DESC
    val isActiveSort = sortOption != BankSummarySortOption.MONTHLY_DUE_DESC
    val sortedRows = remember {
        val pairs = sampleBankStatementRows()
        FinancialSummaryCalculator.sortBankSummaryRows(pairs.map { it.first }, sortOption)
            .map { row -> row to pairs.first { it.first.bankName == row.bankName }.second }
    }
    InstallmentLedgerTheme(language = language, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            ExpressiveCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.padding(16.dp)
            ) {
                ExpressiveSectionHeader(
                    icon = Icons.Default.AccountBalance,
                    title = stringResource(R.string.bank_summary_title),
                    trailing = {
                        ExpressiveButton(
                            onClick = {},
                            variant = ExpressiveButtonVariant.TONAL,
                            size = ExpressiveButtonSize.SMALL
                        ) {
                            Text(stringResource(R.string.bank_summary_manage))
                        }
                    }
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(
                            R.string.charity_sort_current_label,
                            bankSummarySortLabel(sortOption)
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isActiveSort) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isActiveSort) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveSortIconButton(
                        options = BankSummarySortOption.entries,
                        selectedOption = sortOption,
                        onOptionSelected = {},
                        optionLabelProvider = { option -> bankSummarySortLabel(option) },
                        isActiveSort = isActiveSort
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    sortedRows.forEach { (row, setting) ->
                        DashboardBankStatementCard(
                            row = row,
                            matchedSetting = setting,
                            unsetDayLabel = unset,
                            openRowDesc = row.bankName,
                            numFmt = numFmt,
                            isConfirmingDelete = false,
                            onClick = {},
                            onRequestDelete = {},
                            onCancelDelete = {},
                            onConfirmDelete = {}
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, locale = "zh-rTW", widthDp = 360)
@Composable
private fun DashboardBankSummaryRowsPreviewZh() {
    DashboardBankSummaryPreviewCard(language = AppLanguage.ZH_TW)
}

@Preview(showBackground = true, locale = "en", widthDp = 360)
@Composable
private fun DashboardBankSummaryRowsPreviewEn() {
    DashboardBankSummaryPreviewCard(language = AppLanguage.EN)
}
