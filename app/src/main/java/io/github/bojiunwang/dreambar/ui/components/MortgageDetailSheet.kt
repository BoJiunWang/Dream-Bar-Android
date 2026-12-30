package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.MortgagePeriodRow
import io.github.bojiunwang.dreambar.domain.model.MortgageScheduleSummary
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.ui.theme.reducedMotion
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import kotlinx.coroutines.launch

/**
 * 檔案層級：UI / 築巢房貸詳情、原路線 vs. 加速曲線與完整 480 期虛擬化攤還表
 * 套用模式：Stateless Detail Dialog + Canvas Data Visualization + Virtualized LazyColumn
 *
 * 為什麼這樣設計（Why）：
 * 40 年房貸多達 480 期，使用 LazyColumn 搭配年份快速跳轉晶片與事件篩選器可維持 60/120fps 零卡頓捲動；
 * 輕觸任一期數列即可直接開啟該期「帳單捉蟲雷達」填入銀行實繳帳單金額。
 */
@Composable
fun MortgageDetailDialog(
    summary: MortgageScheduleSummary,
    onDismiss: () -> Unit,
    onEditLoan: () -> Unit,
    onOpenPrepayment: () -> Unit,
    onOpenRateChange: () -> Unit,
    onOpenReconcile: (Int?) -> Unit,
    onRemovePrepayment: (String) -> Unit,
    onRemoveRateSegment: (String) -> Unit
) {
    val loan = summary.loan
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var eventsOnlyFilter by remember { mutableStateOf(false) }

    val displayedRows = remember(summary.schedule, eventsOnlyFilter) {
        if (!eventsOnlyFilter) {
            summary.schedule
        } else {
            summary.schedule.filter {
                it.extraPrepayment > 0L || it.isRateChangedHere || it.hasOverride
            }
        }
    }

    val totalYearsInSchedule = remember(summary.schedule) {
        ((summary.schedule.size + 11) / 12).coerceAtLeast(1)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer
                    ),
                    title = {
                        Column {
                            Text(
                                text = loan.loanName,
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${loan.bankName} · ${stringResource(R.string.mortgage_rate_badge, formatRateString(summary.currentAnnualRate))} · ${stringResource(R.string.mortgage_term_badge, loan.totalYears, loan.totalMonths)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        ExpressiveIconButton(
                            onClick = onEditLoan,
                            icon = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.ledger_edit),
                            style = ExpressiveIconButtonStyle.STANDARD
                        )
                        ExpressiveIconButton(
                            onClick = onDismiss,
                            icon = Icons.Default.Close,
                            contentDescription = stringResource(R.string.action_close),
                            style = ExpressiveIconButtonStyle.STANDARD
                        )
                    }
                )
            }
        ) { innerPadding ->
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                    // 1. 快捷操作列
                    item(key = "quick_actions") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExpressiveButton(
                                onClick = onOpenPrepayment,
                                variant = ExpressiveButtonVariant.FILLED,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true
                            ) {
                                Icon(Icons.Default.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.mortgage_action_prepay))
                            }
                            ExpressiveButton(
                                onClick = onOpenRateChange,
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true
                            ) {
                                Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.mortgage_action_rate))
                            }
                            ExpressiveButton(
                                onClick = { onOpenReconcile(summary.currentPeriodIndex) },
                                variant = ExpressiveButtonVariant.OUTLINED,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true
                            ) {
                                Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.mortgage_action_reconcile))
                            }
                        }
                    }

                    // 2. 城堡收編曲線圖（原路線虛線 vs. 大招加速實線）
                    item(key = "claim_curve_chart") {
                        ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            ExpressiveSectionHeader(
                                icon = Icons.AutoMirrored.Filled.ShowChart,
                                title = stringResource(R.string.mortgage_detail_chart_title),
                                subtitle = stringResource(R.string.mortgage_detail_chart_subtitle)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            MortgageAmortizationChart(
                                baselineAnnual = summary.baselinePrincipalByYear,
                                actualAnnual = summary.actualPrincipalByYear,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                            )
                            if (summary.totalInterestSaved > 0L) {
                                Spacer(modifier = Modifier.height(10.dp))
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
                        }
                    }

                    // 3. 帳單捉蟲雷達診斷卡（有輸入銀行實際帳單金額時顯示）
                    summary.currentBankDiffDiagnostic?.let { diag ->
                        item(key = "radar_diag_card") {
                            val isExact = diag.delta == 0L
                            ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                                ExpressiveSectionHeader(
                                    icon = Icons.Default.Radar,
                                    title = stringResource(R.string.mortgage_reconcile_title),
                                    subtitle = stringResource(
                                        R.string.mortgage_diag_delta,
                                        formatSignedCurrencyDelta(diag.delta)
                                    ),
                                    iconContainerColor = if (isExact) {
                                        MaterialTheme.semanticColors.paidOffContainer
                                    } else {
                                        MaterialTheme.semanticColors.almostDoneContainer
                                    },
                                    iconTint = if (isExact) {
                                        MaterialTheme.semanticColors.onPaidOffContainer
                                    } else {
                                        MaterialTheme.semanticColors.onAlmostDoneContainer
                                    }
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "${stringResource(R.string.mortgage_diag_formula, formatMortgageCurrency(diag.formulaPayment))}  ·  ${stringResource(R.string.mortgage_diag_bank, formatMortgageCurrency(diag.bankActualPayment))}",
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(
                                        R.string.mortgage_diag_actual365,
                                        diag.daysInMonth,
                                        formatMortgageCurrency(diag.actual365EstimatedPayment)
                                    ),
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = bankDiffReasonDescription(diag),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // 4. 大招還本與利率風向時間軸
                    item(key = "events_timeline") {
                        ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                            ExpressiveSectionHeader(
                                icon = Icons.Default.Bolt,
                                title = stringResource(R.string.mortgage_detail_events_title)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            if (loan.prepayments.isEmpty() && loan.rateSegments.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.mortgage_detail_no_events),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    loan.rateSegments.sortedBy { it.effectiveFromPeriod }.forEach { seg ->
                                        ExpressiveSurfacePanel(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "🌬️ ${stringResource(R.string.mortgage_rate_segment_item, seg.effectiveFromPeriod, formatRateString(seg.annualRatePercent))}",
                                                        style = MaterialTheme.typography.bodyMedium.tabular()
                                                    )
                                                    if (seg.label.isNotBlank()) {
                                                        Text(
                                                            text = seg.label,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                }
                                                ExpressiveIconButton(
                                                    onClick = { onRemoveRateSegment(seg.id) },
                                                    icon = Icons.Default.DeleteOutline,
                                                    contentDescription = stringResource(R.string.ledger_delete),
                                                    style = ExpressiveIconButtonStyle.DANGER_TONAL
                                                )
                                            }
                                        }
                                    }

                                    loan.prepayments.sortedBy { it.targetPeriod }.forEach { pre ->
                                        val stratLabel = stringResource(
                                            when (pre.strategy) {
                                                PrepaymentStrategy.SHORTEN_TERM -> R.string.mortgage_strategy_shorten
                                                PrepaymentStrategy.REDUCE_PAYMENT -> R.string.mortgage_strategy_reduce
                                            }
                                        )
                                        ExpressiveSurfacePanel(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "⚡ #${pre.targetPeriod} · ${formatMortgageCurrency(pre.amount)}",
                                                        style = MaterialTheme.typography.bodyMedium.tabular(),
                                                        color = MaterialTheme.semanticColors.paidOff
                                                    )
                                                    Text(
                                                        text = listOf(stratLabel, pre.note).filter { it.isNotBlank() }.joinToString(" · "),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                                ExpressiveIconButton(
                                                    onClick = { onRemovePrepayment(pre.id) },
                                                    icon = Icons.Default.DeleteOutline,
                                                    contentDescription = stringResource(R.string.ledger_delete),
                                                    style = ExpressiveIconButtonStyle.DANGER_TONAL
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 5. 攤還表標頭與年份快速跳轉
                    item(key = "schedule_header") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            ExpressiveSectionHeader(
                                icon = Icons.Default.TableRows,
                                title = stringResource(R.string.mortgage_detail_schedule_title, summary.schedule.size),
                                subtitle = stringResource(R.string.mortgage_detail_row_tap_hint)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ExpressiveSelectChip(
                                    label = stringResource(R.string.mortgage_detail_filter_all),
                                    selected = !eventsOnlyFilter,
                                    onClick = { eventsOnlyFilter = false }
                                )
                                ExpressiveSelectChip(
                                    label = stringResource(R.string.mortgage_detail_filter_events),
                                    selected = eventsOnlyFilter,
                                    onClick = { eventsOnlyFilter = true }
                                )
                            }
                            if (!eventsOnlyFilter && totalYearsInSchedule > 1) {
                                val yearSteps = remember(totalYearsInSchedule) {
                                    buildList {
                                        add(1)
                                        var y = 5
                                        while (y < totalYearsInSchedule) {
                                            add(y)
                                            y += 5
                                        }
                                        add(totalYearsInSchedule)
                                    }.distinct()
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    yearSteps.forEach { year ->
                                        ExpressiveBadge(
                                            text = stringResource(R.string.mortgage_detail_year_chip, year),
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            onClick = {
                                                val targetRowIdx = ((year - 1) * 12).coerceAtMost((displayedRows.size - 1).coerceAtLeast(0))
                                                val headerOffset = if (summary.currentBankDiffDiagnostic != null) 5 else 4
                                                scope.launch {
                                                    listState.animateScrollToItem(headerOffset + targetRowIdx)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 6. 虛擬化攤還明細列
                    items(
                        items = displayedRows,
                        key = { "row_${it.period}" }
                    ) { row ->
                        MortgagePeriodRowCard(
                            row = row,
                            isCurrent = !summary.isNotStarted && row.period == summary.currentPeriodIndex,
                            onClick = { onOpenReconcile(row.period) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MortgagePeriodRowCard(
    row: MortgagePeriodRow,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    val containerColor = when {
        isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        row.extraPrepayment > 0L -> MaterialTheme.semanticColors.paidOffContainer.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    ExpressiveCard(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        containerColor = containerColor,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.mortgage_detail_col_period, row.period, row.yearMonth),
                    style = MaterialTheme.typography.titleSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${formatRateString(row.annualRatePercent)}%",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = if (row.isRateChangedHere) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (row.isGracePeriod) {
                    Text("🔋", style = MaterialTheme.typography.labelSmall)
                }
            }
            Text(
                text = formatMortgageCurrency(row.actualBankPayment ?: row.scheduledPayment),
                style = MaterialTheme.typography.titleSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${stringResource(R.string.mortgage_detail_col_principal, formatMortgageCurrency(row.scheduledPrincipal))} · ${stringResource(R.string.mortgage_detail_col_interest, formatMortgageCurrency(row.scheduledInterest))}",
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = stringResource(R.string.mortgage_detail_col_remaining, formatMortgageCurrency(row.endingPrincipal)),
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (row.extraPrepayment > 0L || row.bankDiff != null) {
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (row.extraPrepayment > 0L) {
                    Text(
                        text = stringResource(R.string.mortgage_detail_col_extra, formatMortgageCurrency(row.extraPrepayment)),
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.semanticColors.paidOff
                    )
                }
                row.bankDiff?.let { diff ->
                    Text(
                        text = if (diff == 0L) {
                            stringResource(R.string.mortgage_radar_match)
                        } else {
                            stringResource(R.string.mortgage_radar_diff, formatSignedCurrencyDelta(diff))
                        },
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = if (diff == 0L) MaterialTheme.semanticColors.paidOff else MaterialTheme.semanticColors.almostDone
                    )
                }
            }
        }
    }
}

/**
 * 城堡收編曲線 Canvas 圖表：
 * 虛線顯示「無大招加速」原路線，實線顯示「目前實際」剩餘本金軌跡；
 * 透過 `drawWithCache` 預建路徑與 `clipRect` 配合 `motionScheme.slowSpatialSpec()` 絲滑掃繪進場。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun MortgageAmortizationChart(
    baselineAnnual: List<Long>,
    actualAnnual: List<Long>,
    modifier: Modifier = Modifier
) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val baselineColor = MaterialTheme.colorScheme.outline
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val maxVal = (baselineAnnual.maxOrNull() ?: 1L).coerceAtLeast(1L).toFloat()
    val maxSteps = maxOf(baselineAnnual.size, actualAnnual.size, 2)
    val reducedMotion = MaterialTheme.reducedMotion
    val reveal = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val motion = MaterialTheme.motionScheme

    LaunchedEffect(baselineAnnual, actualAnnual, reducedMotion) {
        if (reducedMotion) {
            reveal.snapTo(1f)
        } else {
            reveal.snapTo(0f)
            reveal.animateTo(1f, motion.slowSpatialSpec())
        }
    }

    androidx.compose.foundation.layout.Box(
        modifier = modifier.drawWithCache {
            val padH = 12.dp.toPx()
            val padV = 12.dp.toPx()
            val chartW = (size.width - padH * 2).coerceAtLeast(1f)
            val chartH = (size.height - padV * 2).coerceAtLeast(1f)
            val gridStroke = 1.dp.toPx()
            val baselineStroke = Stroke(
                width = 2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
            )
            val actualStroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)

            fun buildCurvePath(values: List<Long>): Path = Path().apply {
                values.forEachIndexed { idx, v ->
                    val x = padH + chartW * (idx.toFloat() / (maxSteps - 1).toFloat())
                    val y = padV + chartH * (1f - (v.toFloat() / maxVal).coerceIn(0f, 1f))
                    if (idx == 0) moveTo(x, y) else lineTo(x, y)
                }
            }
            val baselinePath = if (baselineAnnual.size >= 2) buildCurvePath(baselineAnnual) else null
            val actualPath = if (actualAnnual.size >= 2) buildCurvePath(actualAnnual) else null

            onDrawBehind {
                for (i in 0..3) {
                    val y = padV + chartH * (i / 3f)
                    drawLine(
                        color = gridColor,
                        start = Offset(padH, y),
                        end = Offset(padH + chartW, y),
                        strokeWidth = gridStroke
                    )
                }
                val clipRight = padH + chartW * reveal.value.coerceIn(0f, 1f) + 4.dp.toPx()
                clipRect(right = clipRight) {
                    if (baselinePath != null) {
                        drawPath(path = baselinePath, color = baselineColor, style = baselineStroke)
                    }
                    if (actualPath != null) {
                        drawPath(path = actualPath, color = primaryColor, style = actualStroke)
                    }
                }
            }
        }
    )
}
