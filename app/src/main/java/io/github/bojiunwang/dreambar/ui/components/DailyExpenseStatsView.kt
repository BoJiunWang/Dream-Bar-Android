package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpensePortfolioSummary
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.time.YearMonth
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 檔案層級：UI / 獨立記帳「統計」分頁（圓餅與趨勢圖 + 分類排行 + 各分類月預算追蹤 + 專案標籤彙總）
 * 套用模式：Stateless Composite View + Reuse Existing M3 Expressive Charts
 *
 * 為什麼這樣設計（Why）：
 * 直接複用 Dream Bar 官方 [DailyExpenseChartsCard]（內含甜甜圈圖與 6 個月長條趨勢圖），
 * 並補齊主流記帳最實用的三大決策視圖：分類排行條（點即下鑽明細）、各分類獨立月預算超支追蹤、
 * 以及 `#旅遊` / `#公司報帳` 專案標籤跨分類統計。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DailyExpenseStatsView(
    portfolio: DailyExpensePortfolioSummary,
    monthlyBudget: Long?,
    isEnglish: Boolean,
    onSelectTrendMonth: (YearMonth) -> Unit,
    onSelectCategoryDrillDown: (String) -> Unit,
    onSelectTagDrillDown: (String) -> Unit,
    onOpenCategoryBudgetsDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val semanticColors = MaterialTheme.semanticColors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_stats_view"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 複用既有官方 M3 Expressive 甜甜圈與 6 個月趨勢圖表卡
        DailyExpenseChartsCard(
            breakdown = portfolio.categoryBreakdown,
            monthlyTrend = portfolio.monthlyTrend,
            monthlyBudget = monthlyBudget,
            isEnglish = isEnglish,
            onSelectTrendMonth = onSelectTrendMonth
        )

        // 2. 分類花費排行卡（點任一列直接下鑽至明細頁並篩選該分類）
        if (portfolio.categoryBreakdown.isNotEmpty()) {
            ExpressiveCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentPadding = PaddingValues(16.dp),
                modifier = Modifier.testTag("stats_category_ranking_card")
            ) {
                ExpressiveSectionHeader(
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    title = stringResource(R.string.stats_category_ranking_title),
                    subtitle = stringResource(R.string.stats_category_ranking_subtitle)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    portfolio.categoryBreakdown.forEach { row ->
                        val catColor = dailyCategoryAccentColor(row.category)
                        val pct = (row.ratio * 100f).roundToInt()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onSelectCategoryDrillDown(row.category) }
                                .padding(vertical = 4.dp, horizontal = 4.dp)
                                .testTag("stats_rank_${row.category}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(catColor.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = dailyCategoryIcon(row.category),
                                            contentDescription = null,
                                            tint = catColor,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = dailyCategoryDisplayLabel(row.category, isEnglish),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.labelSmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = DailyExpenseEngine.formatSignedTwd(row.totalAmount),
                                    style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                                    color = if (row.totalAmount < 0L) {
                                        semanticColors.paidOff
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            ExpressiveLinearProgressBar(
                                progress = row.ratio.coerceIn(0f, 1f),
                                activeColor = catColor
                            )
                        }
                    }
                }
            }
        }

        // 3. 各分類獨立月預算追蹤卡
        ExpressiveCard(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.testTag("stats_category_budgets_card")
        ) {
            ExpressiveSectionHeader(
                icon = Icons.Default.Savings,
                title = stringResource(R.string.stats_category_budgets_title),
                subtitle = stringResource(R.string.stats_category_budgets_subtitle),
                trailing = {
                    ExpressiveButton(
                        onClick = onOpenCategoryBudgetsDialog,
                        variant = ExpressiveButtonVariant.TONAL,
                        size = ExpressiveButtonSize.EXTRA_SMALL,
                        modifier = Modifier.testTag("stats_manage_cat_budgets_btn")
                    ) { Text(stringResource(R.string.stats_category_budgets_manage)) }
                }
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (portfolio.categoryBudgetSummaries.isEmpty()) {
                Text(
                    text = stringResource(R.string.stats_category_budgets_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    portfolio.categoryBudgetSummaries.forEach { cb ->
                        val barColor = when (cb.status) {
                            DailyBudgetStatus.EXCEEDED -> MaterialTheme.colorScheme.error
                            DailyBudgetStatus.WARNING -> semanticColors.almostDone
                            DailyBudgetStatus.HEALTHY -> semanticColors.paidOff
                            DailyBudgetStatus.UNSET -> MaterialTheme.colorScheme.primary
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onSelectCategoryDrillDown(cb.category) }
                                .padding(4.dp)
                                .testTag("stats_cat_budget_${cb.category}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = dailyCategoryDisplayLabel(cb.category, isEnglish),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (cb.overAmount > 0L) {
                                        stringResource(R.string.stats_cat_budget_over_fmt, numFmt.format(cb.overAmount))
                                    } else {
                                        stringResource(R.string.stats_cat_budget_left_fmt, numFmt.format(cb.remainingAmount))
                                    },
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = barColor
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            ExpressiveLinearProgressBar(
                                progress = cb.usageRatio.coerceIn(0f, 1f),
                                activeColor = barColor
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "${DailyExpenseEngine.formatSignedTwd(cb.spentAmount)} / NT$${numFmt.format(cb.budgetAmount)}",
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // 4. 專案與事件標籤（#旅遊、#公司報帳）統計卡
        ExpressiveCard(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier.testTag("stats_tags_card")
        ) {
            ExpressiveSectionHeader(
                icon = Icons.Default.Tag,
                title = stringResource(R.string.stats_tags_title),
                subtitle = stringResource(R.string.stats_tags_subtitle),
                iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                iconTint = MaterialTheme.colorScheme.onTertiaryContainer
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (portfolio.tagBreakdown.isEmpty()) {
                Text(
                    text = stringResource(R.string.stats_tags_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    portfolio.tagBreakdown.forEach { tb ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) { onSelectTagDrillDown(tb.tag) }
                                .padding(horizontal = 6.dp, vertical = 8.dp)
                                .testTag("stats_tag_${tb.tag}"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                ExpressiveBadge(
                                    text = "#${tb.tag}",
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = stringResource(R.string.daily_expense_count_fmt, tb.count),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = DailyExpenseEngine.formatSignedTwd(tb.totalAmount),
                                style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                                color = if (tb.totalAmount < 0L) {
                                    semanticColors.paidOff
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Stats EN", locale = "en", showBackground = true)
@Preview(name = "Stats ZH-TW", locale = "zh-rTW", showBackground = true)
@Composable
private fun DailyExpenseStatsPreview() {
    InstallmentLedgerTheme {
        DailyExpenseStatsView(
            portfolio = DailyExpensePortfolioSummary(),
            monthlyBudget = 15_000L,
            isEnglish = false,
            onSelectTrendMonth = {},
            onSelectCategoryDrillDown = {},
            onSelectTagDrillDown = {},
            onOpenCategoryBudgetsDialog = {}
        )
    }
}
