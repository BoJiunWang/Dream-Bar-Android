package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.engine.FinancialSummaryCalculator
import com.example.domain.model.DonutDimension
import com.example.domain.model.TimelineRange
import com.example.ui.components.InteractiveDonutChartCard
import com.example.ui.components.RemainingBalanceAreaChartCard
import com.example.ui.theme.SeedMistCyan
import com.example.ui.theme.StatusPaidOffLight
import com.example.ui.theme.monoNumericStyle
import com.example.ui.viewmodel.LedgerUiState
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 檔案層級：UI / 財務總覽儀表板畫面（DashboardScreen）
 * 套用模式：Stateless Composite Screen（State Hoisting）
 *
 * 為什麼這樣設計（Why）：
 * 透過單一不可變 LedgerUiState 驅動 4 張 KPI 卡片、互動式甜甜圈圖、未來剩餘餘額曲線與銀行彙整表，
 * 搭配最大寬度約束（widthIn(max = 840.dp)）確保手機與平板皆呈現舒適閱讀比例。
 */
@Composable
fun DashboardScreen(
    uiState: LedgerUiState,
    isSignedIn: Boolean,
    isEnglish: Boolean,
    onAddClick: () -> Unit,
    onManageBanksClick: () -> Unit,
    onSignInClick: () -> Unit,
    onMigrateGuestClick: () -> Unit,
    onDonutDimensionChange: (DonutDimension) -> Unit,
    onTimelineRangeChange: (TimelineRange) -> Unit,
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val summary = uiState.summary

    val donutSlices = remember(uiState.installments, uiState.filters.donutDimension, isEnglish) {
        FinancialSummaryCalculator.calculateDonutSlices(
            items = uiState.installments,
            dimension = uiState.filters.donutDimension,
            categoryLabelProvider = { if (isEnglish) it.category.enLabel else it.category.zhLabel }
        )
    }

    val balancePoints = remember(uiState.installments, uiState.filters.timelineRange) {
        FinancialSummaryCalculator.calculateBalanceTimeline(
            items = uiState.installments,
            range = uiState.filters.timelineRange
        )
    }

    val animatedProgress by animateFloatAsState(
        targetValue = summary.overallProgress,
        animationSpec = tween(600),
        label = "overall_progress"
    )

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 頂部漸層品牌標題列 + 登入狀態晶片
            item(key = "hero_header") {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(
                        modifier = Modifier
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        SeedMistCyan.copy(alpha = 0.25f),
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f)
                                    )
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.dashboard_title),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.dashboard_subtitle),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isSignedIn) {
                                        StatusPaidOffLight.copy(alpha = 0.16f)
                                    } else {
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                    },
                                    onClick = { if (!isSignedIn) onSignInClick() },
                                    modifier = Modifier.testTag("dashboard_auth_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isSignedIn) Icons.Default.CloudDone else Icons.Default.Smartphone,
                                            contentDescription = null,
                                            tint = if (isSignedIn) StatusPaidOffLight else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = stringResource(
                                                if (isSignedIn) R.string.auth_cloud_synced else R.string.auth_guest_badge
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.kpi_active_count,
                                        summary.activeCount,
                                        summary.paidOffCount
                                    ),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                FilledTonalButton(
                                    onClick = onAddClick,
                                    modifier = Modifier.testTag("dashboard_add_button")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.ledger_add))
                                }
                            }
                        }
                    }
                }
            }

            // 2. 登入後偵測到訪客本地資料：一鍵遷移橫幅
            if (isSignedIn && uiState.guestPendingMigrationCount > 0) {
                item(key = "migration_banner") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer
                        ),
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        R.string.auth_migrate_banner_title,
                                        uiState.guestPendingMigrationCount
                                    ),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = stringResource(R.string.auth_migrate_banner_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = onMigrateGuestClick,
                                enabled = !uiState.isMigrating,
                                modifier = Modifier.testTag("migrate_guest_button")
                            ) {
                                Text(stringResource(R.string.auth_migrate_action))
                            }
                        }
                    }
                }
            }

            // 3. 四張 KPI 摘要卡片（2x2 網格）
            item(key = "kpi_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        KpiCard(
                            title = stringResource(R.string.kpi_monthly_due),
                            value = "NT$${numFmt.format(summary.monthlyDueTotal)}",
                            subtitle = null,
                            icon = Icons.Default.Payments,
                            highlightPrimary = true,
                            modifier = Modifier.weight(1f)
                        )
                        KpiCard(
                            title = stringResource(R.string.kpi_remaining_debt),
                            value = "NT$${numFmt.format(summary.remainingDebtTotal)}",
                            subtitle = null,
                            icon = Icons.Default.TrendingDown,
                            highlightPrimary = false,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 清償進度條卡片
                        Card(
                            modifier = Modifier.weight(1f),
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.Savings,
                                        contentDescription = null,
                                        tint = StatusPaidOffLight,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.kpi_payoff_progress),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "${(animatedProgress * 100f).roundToInt()}%",
                                    style = monoNumericStyle(fontSizeSp = 22f, fontWeight = FontWeight.Bold),
                                    color = StatusPaidOffLight
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = StatusPaidOffLight,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }

                        // 預估繳清月份與下月釋放金額
                        KpiCard(
                            title = stringResource(R.string.kpi_estimated_payoff),
                            value = summary.estimatedPayoffMonth ?: stringResource(R.string.kpi_all_clear),
                            subtitle = stringResource(
                                R.string.kpi_next_month_freed,
                                "NT$${numFmt.format(summary.nextMonthFreedAmount)}"
                            ),
                            icon = Icons.Default.EventAvailable,
                            highlightPrimary = false,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 4. 互動式甜甜圈圖
            item(key = "donut_chart") {
                InteractiveDonutChartCard(
                    slices = donutSlices,
                    selectedDimension = uiState.filters.donutDimension,
                    onDimensionChange = onDonutDimensionChange
                )
            }

            // 5. 未來剩餘餘額面積折線圖
            item(key = "area_chart") {
                RemainingBalanceAreaChartCard(
                    points = balancePoints,
                    range = uiState.filters.timelineRange,
                    onRangeChange = onTimelineRangeChange
                )
            }

            // 6. 銀行帳單彙整表
            item(key = "bank_summary") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.AccountBalance,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.bank_summary_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TextButton(
                                onClick = onManageBanksClick,
                                modifier = Modifier.testTag("manage_banks_button")
                            ) {
                                Text(stringResource(R.string.bank_summary_manage))
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        if (summary.bankSummaryRows.isEmpty()) {
                            Text(
                                text = stringResource(R.string.bank_summary_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        } else {
                            summary.bankSummaryRows.forEachIndexed { idx, row ->
                                if (idx > 0) HorizontalDivider(modifier = Modifier.padding(vertical = 10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = row.bankName.take(1),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = row.bankName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = stringResource(R.string.bank_col_count, row.activeCount),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        val unset = stringResource(R.string.bank_day_unset)
                                        Text(
                                            text = stringResource(
                                                R.string.bank_col_closing_due,
                                                row.statementClosingDay?.toString() ?: unset,
                                                row.paymentDueDay?.toString() ?: unset
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "NT$${numFmt.format(row.monthlyDue)}",
                                            style = monoNumericStyle(fontSizeSp = 14f, fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = stringResource(
                                                R.string.ledger_remaining_amount,
                                                numFmt.format(row.remainingTotal)
                                            ),
                                            style = monoNumericStyle(fontSizeSp = 11f, fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    subtitle: String?,
    icon: ImageVector,
    highlightPrimary: Boolean,
    modifier: Modifier = Modifier
) {
    val container = if (highlightPrimary) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val content = if (highlightPrimary) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (highlightPrimary) content else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = content.copy(alpha = 0.8f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = value,
                style = monoNumericStyle(fontSizeSp = 19f, fontWeight = FontWeight.Bold),
                color = content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = content.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
