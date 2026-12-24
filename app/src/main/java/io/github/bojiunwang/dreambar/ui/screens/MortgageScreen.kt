package io.github.bojiunwang.dreambar.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgagePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.MortgageScheduleSummary
import io.github.bojiunwang.dreambar.ui.components.CastleBackdropStyle
import io.github.bojiunwang.dreambar.ui.components.ExpressiveBadge
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonSize
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonVariant
import io.github.bojiunwang.dreambar.ui.components.ExpressiveCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButtonStyle
import io.github.bojiunwang.dreambar.ui.components.ExpressiveInlineDeleteAction
import io.github.bojiunwang.dreambar.ui.components.ExpressiveLinearProgressBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSurfacePanel
import io.github.bojiunwang.dreambar.ui.components.ProgressiveCastleCanvas
import io.github.bojiunwang.dreambar.ui.components.castleStageStringRes
import io.github.bojiunwang.dreambar.ui.components.formatMortgageCurrency
import io.github.bojiunwang.dreambar.ui.components.formatRateString
import io.github.bojiunwang.dreambar.ui.components.formatSavedMonthsText
import io.github.bojiunwang.dreambar.ui.components.formatSignedCurrencyDelta
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.util.Locale

/**
 * 檔案層級：UI / 築巢房貸主分頁畫面（MortgageScreen - M3 Expressive 版本）
 * 套用模式：Stateless Composite Screen（State Hoisting + Expressive Tonal Hierarchy）
 *
 * 為什麼這樣設計（Why）：
 * 以「收編夢想城堡、贏回權狀、少送銀行小費、丟大招還本與帳單捉蟲雷達」為核心視覺與文案語言，
 * 讓長達 40 年、多筆不同利率的房貸管理變成充滿成就感與掌控感的圓夢進度條體驗。
 */
@Composable
fun MortgageScreen(
    portfolio: MortgagePortfolioSummary,
    onAddMortgageClick: () -> Unit,
    onOpenDetail: (MortgageScheduleSummary) -> Unit,
    onEditLoan: (MortgageLoan) -> Unit,
    onDeleteLoan: (MortgageLoan) -> Unit,
    onOpenPrepayment: (MortgageScheduleSummary) -> Unit,
    onOpenRateChange: (MortgageScheduleSummary) -> Unit,
    onOpenReconcile: (MortgageScheduleSummary) -> Unit,
    highlightedLoanId: String? = null,
    onHighlightConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var pendingDeleteLoanId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(highlightedLoanId, portfolio.loanSummaries) {
        if (highlightedLoanId.isNullOrBlank()) return@LaunchedEffect
        val targetIdx = portfolio.loanSummaries.indexOfFirst { it.loan.id == highlightedLoanId }
        if (targetIdx >= 0) {
            listState.animateScrollToItem(targetIdx + 1)
        }
        delay(2600L)
        onHighlightConsumed()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 64.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (portfolio.loanSummaries.isEmpty()) {
                item(key = "mortgage_empty") {
                    MortgageEmptyStateCard(onAddMortgageClick = onAddMortgageClick)
                }
            } else {
                // 1. 築巢主視覺 Hero 卡
                item(key = "mortgage_hero") {
                    MortgagePortfolioHeroCard(portfolio = portfolio)
                }

                // 2. 多筆房貸卡片清單
                items(
                    items = portfolio.loanSummaries,
                    key = { it.loan.id }
                ) { summary ->
                    MortgageLoanCard(
                        summary = summary,
                        isPendingDelete = pendingDeleteLoanId == summary.loan.id,
                        isHighlighted = highlightedLoanId == summary.loan.id,
                        onRequestDelete = { pendingDeleteLoanId = summary.loan.id },
                        onCancelDelete = { pendingDeleteLoanId = null },
                        onConfirmDelete = {
                            pendingDeleteLoanId = null
                            onDeleteLoan(summary.loan)
                        },
                        onOpenDetail = { onOpenDetail(summary) },
                        onEditLoan = { onEditLoan(summary.loan) },
                        onOpenPrepayment = { onOpenPrepayment(summary) },
                        onOpenRateChange = { onOpenRateChange(summary) },
                        onOpenReconcile = { onOpenReconcile(summary) }
                    )
                }

            }
        }
    }
}

@Composable
private fun MortgageEmptyStateCard(
    onAddMortgageClick: () -> Unit
) {
    ExpressiveCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    ProgressiveCastleCanvas(
                        progress = 0.08f,
                        style = CastleBackdropStyle.HERO_SCENIC,
                        modifier = Modifier.matchParentSize()
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(14.dp)
                    ) {
                        ExpressiveBadge(
                            text = stringResource(R.string.mortgage_castle_stage_0),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.mortgage_empty_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(R.string.mortgage_empty_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            ExpressiveButton(
                onClick = onAddMortgageClick,
                variant = ExpressiveButtonVariant.FILLED,
                hasStartIcon = true,
                modifier = Modifier.testTag("mortgage_empty_add_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.mortgage_add))
            }
        }
    }
}

@Composable
private fun MortgagePortfolioHeroCard(
    portfolio: MortgagePortfolioSummary
) {
    val pctText = String.format(Locale.US, "%.1f", portfolio.overallOwnershipProgress * 100f)

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mortgage_hero_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 專屬無遮擋城堡舞台：完整呈現城堡從藍圖→地基→城牆→雙塔→主堡→旗幟星光的築巢過程
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
            ) {
                ProgressiveCastleCanvas(
                    progress = portfolio.overallOwnershipProgress,
                    style = CastleBackdropStyle.HERO_SCENIC,
                    modifier = Modifier.matchParentSize()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.mortgage_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    ExpressiveBadge(
                        text = stringResource(
                            R.string.mortgage_kpi_weighted_rate,
                            formatRateString(portfolio.weightedAverageRate)
                        ),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.88f),
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                ) {
                    ExpressiveBadge(
                        text = stringResource(castleStageStringRes(portfolio.overallOwnershipProgress)),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.90f),
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = stringResource(R.string.mortgage_hero_ownership, pctText),
                            style = MaterialTheme.typography.headlineSmall.tabular(),
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = stringResource(R.string.mortgage_kpi_loan_count, portfolio.loanSummaries.size),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                    Text(
                        text = stringResource(R.string.mortgage_hero_ownership_sub, pctText),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    ExpressiveLinearProgressBar(
                        progress = portfolio.overallOwnershipProgress,
                        activeColor = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.16f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.86f),
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(R.string.mortgage_kpi_monthly),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = formatMortgageCurrency(portfolio.totalMonthlyPayment),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(
                                R.string.mortgage_breakdown_line,
                                formatMortgageCurrency(portfolio.totalMonthlyPrincipal),
                                formatMortgageCurrency(portfolio.totalMonthlyInterest)
                            ),
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.86f),
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = stringResource(R.string.mortgage_kpi_left_to_claim),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = formatMortgageCurrency(portfolio.totalRemainingPrincipal),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.mortgage_kpi_bank_slice),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (portfolio.totalInterestSaved > 0L) {
                    ExpressiveBadge(
                        text = if (portfolio.maxMonthsSaved > 0) {
                            stringResource(
                                R.string.mortgage_saved_banner,
                                formatMortgageCurrency(portfolio.totalInterestSaved),
                                formatSavedMonthsText(portfolio.maxMonthsSaved)
                            )
                        } else {
                            stringResource(
                                R.string.mortgage_saved_interest_only,
                                formatMortgageCurrency(portfolio.totalInterestSaved)
                            )
                        },
                        containerColor = MaterialTheme.semanticColors.paidOffContainer,
                        contentColor = MaterialTheme.semanticColors.onPaidOffContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun MortgageLoanCard(
    summary: MortgageScheduleSummary,
    isPendingDelete: Boolean,
    isHighlighted: Boolean = false,
    onRequestDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onOpenDetail: () -> Unit,
    onEditLoan: () -> Unit,
    onOpenPrepayment: () -> Unit,
    onOpenRateChange: () -> Unit,
    onOpenReconcile: () -> Unit
) {
    val loan = summary.loan
    val pctText = String.format(Locale.US, "%.1f", summary.ownershipProgress * 100f)
    val cardContainerColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        label = "mortgage_highlight_bg"
    )
    val highlightModifier = if (isHighlighted) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraLarge)
    } else {
        Modifier
    }

    ExpressiveCard(
        containerColor = cardContainerColor,
        modifier = highlightModifier.testTag("mortgage_card_${loan.id}")
    ) {
        // 卡片標題列與編輯／刪除
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = loan.loanName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalance,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${loan.bankName} · ${stringResource(R.string.mortgage_term_badge, loan.totalYears, loan.totalMonths)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                ExpressiveIconButton(
                    onClick = onEditLoan,
                    icon = Icons.Default.Edit,
                    contentDescription = stringResource(R.string.ledger_edit),
                    style = ExpressiveIconButtonStyle.STANDARD
                )
                ExpressiveInlineDeleteAction(
                    isConfirming = isPendingDelete,
                    onRequestDelete = onRequestDelete,
                    onCancelDelete = onCancelDelete,
                    onConfirmDelete = onConfirmDelete
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 狀態徽章列（利率、還款方式、寬限期、帳單捉蟲雷達）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ExpressiveBadge(
                text = stringResource(R.string.mortgage_rate_badge, formatRateString(summary.currentAnnualRate)),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )
            ExpressiveBadge(
                text = stringResource(
                    when (loan.repaymentMethod) {
                        MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT -> R.string.mortgage_method_equal_total
                        MortgageRepaymentMethod.EQUAL_PRINCIPAL -> R.string.mortgage_method_equal_principal
                    }
                ),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
            if (summary.isNotStarted) {
                ExpressiveBadge(
                    text = stringResource(R.string.mortgage_not_started_badge, loan.startDate),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            if (summary.isInGracePeriod) {
                ExpressiveBadge(
                    text = stringResource(R.string.mortgage_grace_badge),
                    containerColor = MaterialTheme.semanticColors.almostDoneContainer,
                    contentColor = MaterialTheme.semanticColors.onAlmostDoneContainer
                )
            }
            if (summary.isPaidOff) {
                ExpressiveBadge(
                    text = stringResource(R.string.mortgage_paidoff_badge),
                    containerColor = MaterialTheme.semanticColors.paidOffContainer,
                    contentColor = MaterialTheme.semanticColors.onPaidOffContainer
                )
            }
            summary.currentBankDiffDiagnostic?.let { diag ->
                val isExact = diag.delta == 0L
                ExpressiveBadge(
                    text = if (isExact) {
                        stringResource(R.string.mortgage_radar_match)
                    } else {
                        stringResource(R.string.mortgage_radar_diff, formatSignedCurrencyDelta(diag.delta))
                    },
                    containerColor = if (isExact) {
                        MaterialTheme.semanticColors.paidOffContainer
                    } else {
                        MaterialTheme.semanticColors.almostDoneContainer
                    },
                    contentColor = if (isExact) {
                        MaterialTheme.semanticColors.onPaidOffContainer
                    } else {
                        MaterialTheme.semanticColors.onAlmostDoneContainer
                    },
                    onClick = onOpenReconcile
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 城堡收編進度條與單筆施工階段
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.mortgage_hero_ownership, pctText),
                style = MaterialTheme.typography.labelLarge.tabular(),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stringResource(
                    R.string.mortgage_period_progress,
                    summary.paidPeriods,
                    summary.actualPayoffPeriods
                ),
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        ExpressiveLinearProgressBar(progress = summary.ownershipProgress)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(castleStageStringRes(summary.ownershipProgress)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 本月添磚金與離拿回權狀還差（內嵌單筆專屬迷你城堡進度水印）
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                ProgressiveCastleCanvas(
                    progress = summary.ownershipProgress,
                    style = CastleBackdropStyle.CARD_WATERMARK,
                    modifier = Modifier.matchParentSize()
                )
                Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.mortgage_kpi_monthly),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatMortgageCurrency(summary.effectiveCurrentMonthPayment),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.mortgage_kpi_left_to_claim),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = formatMortgageCurrency(summary.remainingPrincipal),
                        style = MaterialTheme.typography.titleMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (summary.isNotStarted) {
                        stringResource(
                            R.string.mortgage_not_started_upcoming,
                            loan.startDate,
                            formatMortgageCurrency(summary.upcomingPeriodPayment)
                        )
                    } else {
                        stringResource(
                            R.string.mortgage_breakdown_line,
                            formatMortgageCurrency(summary.currentMonthPrincipal),
                            formatMortgageCurrency(summary.currentMonthInterest)
                        )
                    },
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            summary.estimatedPayoffYearMonth?.let { payoff ->
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.mortgage_payoff_est, payoff),
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.primary
                )
            }
                }
            }
        }

        if (summary.totalInterestSaved > 0L) {
            Spacer(modifier = Modifier.height(8.dp))
            ExpressiveBadge(
                text = if (summary.monthsSaved > 0) {
                    stringResource(
                        R.string.mortgage_saved_banner,
                        formatMortgageCurrency(summary.totalInterestSaved),
                        formatSavedMonthsText(summary.monthsSaved)
                    )
                } else {
                    stringResource(
                        R.string.mortgage_saved_interest_only,
                        formatMortgageCurrency(summary.totalInterestSaved)
                    )
                },
                containerColor = MaterialTheme.semanticColors.paidOffContainer,
                contentColor = MaterialTheme.semanticColors.onPaidOffContainer
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 卡片快捷操作列（詳情攤還表、丟大招還本、利率風向、帳單捉蟲）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExpressiveButton(
                onClick = onOpenDetail,
                variant = ExpressiveButtonVariant.TONAL,
                size = ExpressiveButtonSize.EXTRA_SMALL,
                hasStartIcon = true,
                modifier = Modifier.testTag("mortgage_detail_btn_${loan.id}")
            ) {
                Icon(Icons.Default.TableRows, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.mortgage_action_detail))
            }
            ExpressiveButton(
                onClick = onOpenPrepayment,
                variant = ExpressiveButtonVariant.FILLED,
                size = ExpressiveButtonSize.EXTRA_SMALL,
                hasStartIcon = true,
                modifier = Modifier.testTag("mortgage_prepay_btn_${loan.id}")
            ) {
                Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.mortgage_action_prepay))
            }
            ExpressiveButton(
                onClick = onOpenRateChange,
                variant = ExpressiveButtonVariant.OUTLINED,
                size = ExpressiveButtonSize.EXTRA_SMALL,
                hasStartIcon = true
            ) {
                Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.mortgage_action_rate))
            }
            ExpressiveButton(
                onClick = onOpenReconcile,
                variant = ExpressiveButtonVariant.OUTLINED,
                size = ExpressiveButtonSize.EXTRA_SMALL,
                hasStartIcon = true
            ) {
                Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(stringResource(R.string.mortgage_action_reconcile))
            }
        }
    }
}
