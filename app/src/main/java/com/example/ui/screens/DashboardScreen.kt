package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.TrendingDown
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.ui.components.ExpressiveButton
import com.example.ui.components.ExpressiveButtonSize
import com.example.ui.components.ExpressiveButtonVariant
import com.example.ui.components.ExpressiveCard
import com.example.ui.components.ExpressiveIconButton
import com.example.ui.components.ExpressiveIconButtonStyle
import com.example.ui.components.ExpressiveLinearProgressBar
import com.example.ui.components.ExpressiveSectionHeader
import com.example.ui.components.InteractiveDonutChartCard
import com.example.ui.components.RemainingBalanceAreaChartCard
import com.example.ui.theme.SeedMistCyan
import com.example.ui.theme.StatusPaidOffLight
import com.example.ui.theme.monoNumericStyle
import com.example.ui.viewmodel.LedgerUiState
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 檔案層級：UI / 財務總覽儀表板畫面（DashboardScreen - M3 Expressive 版本）
 * 套用模式：Stateless Composite Screen（State Hoisting + Expressive Visual Hierarchy）
 *
 * 為什麼這樣設計（Why）：
 * 全面套用 Material Design 3 Expressive 規範：
 * - 有機幾何裝飾的主視覺卡片（32.dp 圓角 + 柔和放射光暈）與強調字體階級（Emphasized Typography）。
 * - 五階 Surface Container 色階拉開 KPI 卡片與圖表層次，搭配 Shape-Morphing 按鈕與端點進度條。
 */
@Composable
fun DashboardScreen(
    uiState: LedgerUiState,
    isSignedIn: Boolean,
    isEnglish: Boolean,
    onAddClick: () -> Unit,
    onManageBanksClick: () -> Unit,
    onDeleteBankSetting: (String, String) -> Unit,
    onSignInClick: () -> Unit,
    onMigrateGuestClick: () -> Unit,
    onDonutDimensionChange: (DonutDimension) -> Unit,
    onTimelineRangeChange: (TimelineRange) -> Unit,
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val summary = uiState.summary
    var pendingDeleteBankId by remember { mutableStateOf<String?>(null) }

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

    val animatedMonthlyDue by animateFloatAsState(
        targetValue = summary.monthlyDueTotal.toFloat(),
        animationSpec = tween(520, easing = FastOutSlowInEasing),
        label = "kpi_monthly_due"
    )
    val animatedRemainingDebt by animateFloatAsState(
        targetValue = summary.remainingDebtTotal.toFloat(),
        animationSpec = tween(580, easing = FastOutSlowInEasing),
        label = "kpi_remaining_debt"
    )
    val animatedProgress by animateFloatAsState(
        targetValue = summary.overallProgress,
        animationSpec = tween(600, easing = FastOutSlowInEasing),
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
            // 1. M3 Expressive 主視覺標題卡（有機光暈背景 + Emphasized Typography + 形變按鈕）
            item(key = "hero_header") {
                val primaryColor = MaterialTheme.colorScheme.primary
                val tertiaryColor = MaterialTheme.colorScheme.tertiary
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        // Expressive 有機幾何柔光背景
                        Canvas(modifier = Modifier.matchParentSize()) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        SeedMistCyan.copy(alpha = 0.45f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.88f, size.height * 0.15f),
                                    radius = size.width * 0.55f
                                ),
                                radius = size.width * 0.55f,
                                center = Offset(size.width * 0.88f, size.height * 0.15f)
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        tertiaryColor.copy(alpha = 0.14f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.10f, size.height * 0.95f),
                                    radius = size.width * 0.42f
                                ),
                                radius = size.width * 0.42f,
                                center = Offset(size.width * 0.10f, size.height * 0.95f)
                            )
                        }

                        Column(modifier = Modifier.padding(22.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.dashboard_title),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = stringResource(R.string.dashboard_subtitle),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (isSignedIn) {
                                        MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.86f)
                                    },
                                    onClick = { if (!isSignedIn) onSignInClick() },
                                    modifier = Modifier.testTag("dashboard_auth_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isSignedIn) Icons.Default.CloudDone else Icons.Default.Smartphone,
                                            contentDescription = null,
                                            tint = if (isSignedIn) StatusPaidOffLight else primaryColor,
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

                            Spacer(modifier = Modifier.height(16.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.08f)
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.kpi_active_count,
                                            summary.activeCount,
                                            summary.paidOffCount
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                                ExpressiveButton(
                                    onClick = onAddClick,
                                    variant = ExpressiveButtonVariant.FILLED,
                                    size = ExpressiveButtonSize.SMALL,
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
                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudUpload,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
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
                            ExpressiveButton(
                                onClick = onMigrateGuestClick,
                                enabled = !uiState.isMigrating,
                                variant = ExpressiveButtonVariant.FILLED,
                                size = ExpressiveButtonSize.SMALL,
                                modifier = Modifier.testTag("migrate_guest_button")
                            ) {
                                Text(stringResource(R.string.auth_migrate_action))
                            }
                        }
                    }
                }
            }

            // 3. 四張 M3 Expressive KPI 摘要卡片（高對比色階 + Squircle 圖示徽章 + 粗軌端點進度條）
            item(key = "kpi_grid") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ExpressiveKpiCard(
                            title = stringResource(R.string.kpi_monthly_due),
                            value = "NT$${numFmt.format(animatedMonthlyDue.roundToLong())}",
                            subtitle = null,
                            icon = Icons.Default.Payments,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            iconBgColor = MaterialTheme.colorScheme.primary,
                            iconTint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        ExpressiveKpiCard(
                            title = stringResource(R.string.kpi_remaining_debt),
                            value = "NT$${numFmt.format(animatedRemainingDebt.roundToLong())}",
                            subtitle = null,
                            icon = Icons.Default.TrendingDown,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            iconBgColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 清償進度條卡片（含 M3 Expressive 末端停駐點進度條）
                        ExpressiveCard(
                            modifier = Modifier.weight(1f),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentPadding = PaddingValues(16.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(StatusPaidOffLight.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Savings,
                                        contentDescription = null,
                                        tint = StatusPaidOffLight,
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
                            Text(
                                text = "${(animatedProgress * 100f).roundToInt()}%",
                                style = monoNumericStyle(fontSizeSp = 24f, fontWeight = FontWeight.ExtraBold),
                                color = StatusPaidOffLight
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            ExpressiveLinearProgressBar(
                                progress = animatedProgress,
                                activeColor = StatusPaidOffLight,
                                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                height = 10.dp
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
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f),
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                            iconBgColor = MaterialTheme.colorScheme.tertiary,
                            iconTint = MaterialTheme.colorScheme.onTertiary,
                            modifier = Modifier.weight(1f)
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

            // 5. 未來剩餘餘額面積折線圖（M3 Expressive Connected Button Group）
            item(key = "area_chart") {
                RemainingBalanceAreaChartCard(
                    points = balancePoints,
                    range = uiState.filters.timelineRange,
                    onRangeChange = onTimelineRangeChange
                )
            }

            // 6. 銀行帳單彙整表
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

                    Spacer(modifier = Modifier.height(14.dp))

                    if (summary.bankSummaryRows.isEmpty()) {
                        Text(
                            text = stringResource(R.string.bank_summary_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            summary.bankSummaryRows.forEach { row ->
                                val matchedSetting = uiState.bankSettings.firstOrNull {
                                    it.bankName.trim().equals(row.bankName.trim(), ignoreCase = true)
                                }
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(42.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = row.bankName.take(1),
                                                style = MaterialTheme.typography.titleMedium,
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
                                                Surface(
                                                    shape = RoundedCornerShape(50),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                ) {
                                                    Text(
                                                        text = stringResource(R.string.bank_col_count, row.activeCount),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(2.dp))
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
                                                style = monoNumericStyle(fontSizeSp = 15f, fontWeight = FontWeight.ExtraBold),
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
                                        if (matchedSetting != null) {
                                            Spacer(modifier = Modifier.width(4.dp))
                                            AnimatedContent(
                                                targetState = pendingDeleteBankId == matchedSetting.id,
                                                transitionSpec = { fadeIn() togetherWith fadeOut() },
                                                label = "dash_bank_del_${matchedSetting.id}"
                                            ) { confirming ->
                                                if (confirming) {
                                                    Row(
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        ExpressiveButton(
                                                            onClick = { pendingDeleteBankId = null },
                                                            variant = ExpressiveButtonVariant.TEXT,
                                                            size = ExpressiveButtonSize.SMALL,
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                        ) {
                                                            Text(stringResource(R.string.ledger_cancel))
                                                        }
                                                        ExpressiveButton(
                                                            onClick = {
                                                                pendingDeleteBankId = null
                                                                onDeleteBankSetting(matchedSetting.id, matchedSetting.bankName)
                                                            },
                                                            variant = ExpressiveButtonVariant.DANGER,
                                                            size = ExpressiveButtonSize.SMALL,
                                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                                        ) {
                                                            Text(stringResource(R.string.ledger_delete_confirm))
                                                        }
                                                    }
                                                } else {
                                                    ExpressiveIconButton(
                                                        onClick = { pendingDeleteBankId = matchedSetting.id },
                                                        icon = Icons.Default.Delete,
                                                        contentDescription = stringResource(R.string.ledger_delete),
                                                        style = ExpressiveIconButtonStyle.DANGER_TONAL,
                                                        visualSize = 38.dp,
                                                        iconSize = 18.dp,
                                                        modifier = Modifier.testTag("dash_delete_bank_${matchedSetting.id}")
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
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
                    .clip(RoundedCornerShape(11.dp))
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
        Text(
            text = value,
            style = monoNumericStyle(fontSizeSp = 20f, fontWeight = FontWeight.ExtraBold),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
