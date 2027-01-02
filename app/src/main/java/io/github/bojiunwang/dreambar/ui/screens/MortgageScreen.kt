package io.github.bojiunwang.dreambar.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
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
import io.github.bojiunwang.dreambar.ui.components.ExpressiveCardShape
import io.github.bojiunwang.dreambar.ui.components.ExpressiveHeroBadge
import io.github.bojiunwang.dreambar.ui.components.ExpressiveHeroCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveInlineDeleteAction
import io.github.bojiunwang.dreambar.ui.components.ExpressiveLinearProgressBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSurfacePanel
import io.github.bojiunwang.dreambar.ui.components.ProgressiveCastleCanvas
import io.github.bojiunwang.dreambar.ui.components.castleStageStringRes
import io.github.bojiunwang.dreambar.ui.components.expressiveHeroSubPanelColor
import io.github.bojiunwang.dreambar.ui.components.formatMortgageCurrency
import io.github.bojiunwang.dreambar.ui.components.formatRateString
import io.github.bojiunwang.dreambar.ui.components.formatSavedMonthsText
import io.github.bojiunwang.dreambar.ui.components.formatSignedCurrencyDelta
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.time.LocalDate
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
        contentPadding = PaddingValues(20.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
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
                        ExpressiveHeroBadge(
                            text = stringResource(R.string.mortgage_castle_stage_0),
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MortgagePortfolioHeroCard(
    portfolio: MortgagePortfolioSummary
) {
    val pctText = String.format(Locale.US, "%.1f", portfolio.overallOwnershipProgress * 100f)

    ExpressiveHeroCard(
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        showRadialGlow = false,
        contentPadding = PaddingValues(20.dp),
        modifier = Modifier.testTag("mortgage_hero_card")
    ) {
        // 專屬城堡舞台：統一 16.dp 圓角與霜白徽章規格，呈現藍圖→地基→雙塔→主堡過程
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.06f),
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                ProgressiveCastleCanvas(
                    progress = portfolio.overallOwnershipProgress,
                    style = CastleBackdropStyle.HERO_SCENIC,
                    modifier = Modifier.matchParentSize()
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopStart)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.mortgage_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.88f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    ExpressiveHeroBadge(
                        text = stringResource(
                            R.string.mortgage_kpi_weighted_rate,
                            formatRateString(portfolio.weightedAverageRate)
                        ),
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    ExpressiveHeroBadge(
                        text = stringResource(castleStageStringRes(portfolio.overallOwnershipProgress)),
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = stringResource(R.string.mortgage_hero_ownership, pctText),
                    style = MaterialTheme.typography.headlineMediumEmphasized.tabular(),
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = stringResource(R.string.mortgage_kpi_loan_count, portfolio.loanSummaries.size),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f)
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

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExpressiveSurfacePanel(
                containerColor = expressiveHeroSubPanelColor(),
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Text(
                    text = stringResource(R.string.mortgage_kpi_monthly),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatMortgageCurrency(portfolio.totalMonthlyPayment),
                    style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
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
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            ExpressiveSurfacePanel(
                containerColor = expressiveHeroSubPanelColor(),
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
            ) {
                Text(
                    text = stringResource(R.string.mortgage_kpi_left_to_claim),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = formatMortgageCurrency(portfolio.totalRemainingPrincipal),
                    style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = stringResource(R.string.mortgage_kpi_bank_slice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (portfolio.totalInterestSaved > 0L) {
            Spacer(modifier = Modifier.height(12.dp))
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "mortgage_highlight_bg"
    )
    val highlightModifier = if (isHighlighted) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, ExpressiveCardShape)
    } else {
        Modifier
    }

    ExpressiveCard(
        containerColor = cardContainerColor,
        modifier = highlightModifier.testTag("mortgage_card_${loan.id}")
    ) {
        // 卡片標題列（與愛心清單卡統一：Icon Squircle + 標題/副標 + 右側本月金額與對帳狀態徽章）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.AccountBalance,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = loan.loanName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${loan.bankName} · ${stringResource(R.string.mortgage_term_badge, loan.totalYears, loan.totalMonths)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(10.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatMortgageCurrency(summary.effectiveCurrentMonthPayment),
                    style = MaterialTheme.typography.titleLargeEmphasized.tabular(),
                    color = MaterialTheme.colorScheme.primary
                )
                summary.currentBankDiffDiagnostic?.let { diag ->
                    val isExact = diag.delta == 0L
                    Spacer(modifier = Modifier.height(4.dp))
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
                        textStyle = MaterialTheme.typography.labelSmall,
                        horizontalPadding = 8.dp,
                        verticalPadding = 2.dp,
                        onClick = onOpenReconcile
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 狀態徽章列（利率、還款方式、尚未撥款、寬限期、繳清）
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ExpressiveBadge(
                text = stringResource(R.string.mortgage_rate_badge, formatRateString(summary.currentAnnualRate)),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                textStyle = MaterialTheme.typography.labelSmall,
                horizontalPadding = 8.dp,
                verticalPadding = 3.dp
            )
            ExpressiveBadge(
                text = stringResource(
                    when (loan.repaymentMethod) {
                        MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT -> R.string.mortgage_method_equal_total
                        MortgageRepaymentMethod.EQUAL_PRINCIPAL -> R.string.mortgage_method_equal_principal
                    }
                ),
                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                contentColor = MaterialTheme.colorScheme.onSurface,
                textStyle = MaterialTheme.typography.labelSmall,
                horizontalPadding = 8.dp,
                verticalPadding = 3.dp
            )
            if (summary.isNotStarted) {
                ExpressiveBadge(
                    text = stringResource(R.string.mortgage_not_started_badge, loan.startDate),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    textStyle = MaterialTheme.typography.labelSmall,
                    horizontalPadding = 8.dp,
                    verticalPadding = 3.dp
                )
            }
            if (summary.isInGracePeriod) {
                ExpressiveBadge(
                    text = stringResource(R.string.mortgage_grace_badge),
                    containerColor = MaterialTheme.semanticColors.almostDoneContainer,
                    contentColor = MaterialTheme.semanticColors.onAlmostDoneContainer,
                    textStyle = MaterialTheme.typography.labelSmall,
                    horizontalPadding = 8.dp,
                    verticalPadding = 3.dp
                )
            }
            if (summary.isPaidOff) {
                ExpressiveBadge(
                    text = stringResource(R.string.mortgage_paidoff_badge),
                    containerColor = MaterialTheme.semanticColors.paidOffContainer,
                    contentColor = MaterialTheme.semanticColors.onPaidOffContainer,
                    textStyle = MaterialTheme.typography.labelSmall,
                    horizontalPadding = 8.dp,
                    verticalPadding = 3.dp
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 同心 12.dp 資訊面板（整合進度條、施工階段、離拿回權狀還差與單筆城堡水印）
        ExpressiveSurfacePanel(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(0.dp)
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
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(castleStageStringRes(summary.ownershipProgress)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.mortgage_kpi_left_to_claim),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = formatMortgageCurrency(summary.remainingPrincipal),
                                style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        summary.estimatedPayoffYearMonth?.let { payoff ->
                            Column(horizontalAlignment = Alignment.End, modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.mortgage_payoff_est, payoff),
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.End
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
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

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        Spacer(modifier = Modifier.height(8.dp))

        // 統一底部操作列（與愛心清單卡一致：主操作左對齊 + 編輯，右側原地刪除確認）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                ExpressiveButton(
                    onClick = onEditLoan,
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.EXTRA_SMALL,
                    hasStartIcon = true
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.ledger_edit))
                }
            }

            Spacer(modifier = Modifier.width(8.dp))
            ExpressiveInlineDeleteAction(
                isConfirming = isPendingDelete,
                onRequestDelete = onRequestDelete,
                onCancelDelete = onCancelDelete,
                onConfirmDelete = onConfirmDelete
            )
        }
    }
}

private fun sampleMortgagePortfolio(): MortgagePortfolioSummary {
    val loans = listOf(
        MortgageLoan(
            id = "mtg_sample_1",
            loanName = "新青安夢想主貸",
            bankName = "土地銀行",
            principalAmount = 10_000_000L,
            totalMonths = 480,
            gracePeriodMonths = 0,
            repaymentMethod = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT,
            startDate = "2024-06-15",
            paymentDay = 15,
            initialAnnualRate = 2.18
        )
    )
    return MortgageAmortizationEngine.calculatePortfolio(
        loans = loans,
        referenceDate = LocalDate.of(2026, 12, 30)
    )
}

@Preview(showBackground = true, locale = "zh-rTW")
@Composable
private fun MortgageScreenPreviewZh() {
    InstallmentLedgerTheme(language = AppLanguage.ZH_TW) {
        MortgageScreen(
            portfolio = sampleMortgagePortfolio(),
            onAddMortgageClick = {},
            onOpenDetail = {},
            onEditLoan = {},
            onDeleteLoan = {},
            onOpenPrepayment = {},
            onOpenRateChange = {},
            onOpenReconcile = {}
        )
    }
}

@Preview(showBackground = true, locale = "en")
@Composable
private fun MortgageScreenPreviewEn() {
    InstallmentLedgerTheme(language = AppLanguage.EN) {
        MortgageScreen(
            portfolio = sampleMortgagePortfolio(),
            onAddMortgageClick = {},
            onOpenDetail = {},
            onEditLoan = {},
            onDeleteLoan = {},
            onOpenPrepayment = {},
            onOpenRateChange = {},
            onOpenReconcile = {}
        )
    }
}
