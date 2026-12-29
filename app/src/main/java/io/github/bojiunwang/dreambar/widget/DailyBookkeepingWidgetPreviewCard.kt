package io.github.bojiunwang.dreambar.widget

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.DailyBudgetStatus
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyQuickTemplate
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt

/**
 * 檔案層級：Widget / 日常記帳快手小工具即時預覽卡片（2×2／4×2／4×4 所見即所得）
 * 套用模式：Stateless Composable + Live Preview State Hoisting
 *
 * 為什麼這樣設計（Why）：
 * 將即時預覽卡片與範例快照生成從 `DailyBookkeepingWidgetConfigActivity` 獨立抽離，
 * 讓設定頁專注於狀態與互動、預覽元件保持職責單一且可獨立掛載多語系 `@Preview`，
 * 並 1:1 對應 `DailyBookkeepingGlanceWidget` 桌面排版、超支警示與色系。
 */
@Composable
internal fun BookkeepingWidgetLivePreviewCard(
    snapshot: BookkeepingWidgetSnapshot,
    config: BookkeepingWidgetDisplayConfig,
    previewSize: WidgetPreviewSize
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val isWide = previewSize != WidgetPreviewSize.COMPACT_2X2
    val isTall = previewSize == WidgetPreviewSize.EXPANDED_4X4

    val cardModifier = when (previewSize) {
        WidgetPreviewSize.COMPACT_2X2 -> Modifier
            .width(196.dp)
            .heightIn(min = 196.dp)
        WidgetPreviewSize.WIDE_4X2 -> Modifier
            .fillMaxWidth()
            .heightIn(min = 196.dp)
        WidgetPreviewSize.EXPANDED_4X4 -> Modifier
            .fillMaxWidth()
            .heightIn(min = 328.dp)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = cardModifier.testTag("bk_widget_preview_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(if (isTall) 14.dp else 11.dp),
            verticalArrangement = Arrangement.spacedBy(if (isTall) 8.dp else 6.dp)
        ) {
            // 標題與頂部快捷按鈕列
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_widget_receipt),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.bookkeeping_widget_title),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = TextUnit.Unspecified
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 10.sp,
                            maxFontSize = if (isTall) 13.sp else 12.sp,
                            stepSize = 0.5.sp
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bk_preview_title")
                    )
                    if (isWide) {
                        Text(
                            text = stringResource(
                                R.string.bookkeeping_widget_header_updated,
                                snapshot.todayCount,
                                snapshot.updatedTimeText.ifBlank { "14:30" }
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (config.showQuickActions) {
                    when {
                        isTall -> {
                            PreviewActionDot(
                                icon = Icons.Default.Refresh,
                                bg = MaterialTheme.colorScheme.surfaceVariant,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            PreviewActionDot(
                                icon = Icons.Default.Add,
                                bg = MaterialTheme.colorScheme.primary,
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                        isWide -> {
                            PreviewActionDot(
                                icon = Icons.Default.QrCodeScanner,
                                bg = MaterialTheme.colorScheme.secondaryContainer,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                dotSize = 24.dp,
                                iconSize = 13.dp
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            PreviewActionDot(
                                icon = Icons.Default.SwapHoriz,
                                bg = MaterialTheme.colorScheme.secondaryContainer,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                dotSize = 24.dp,
                                iconSize = 13.dp
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            PreviewActionDot(
                                icon = Icons.Default.AutoAwesome,
                                bg = MaterialTheme.colorScheme.tertiaryContainer,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                dotSize = 24.dp,
                                iconSize = 13.dp
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            PreviewActionDot(
                                icon = Icons.Default.Refresh,
                                bg = MaterialTheme.colorScheme.surfaceVariant,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                dotSize = 24.dp,
                                iconSize = 13.dp
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            PreviewActionDot(
                                icon = Icons.Default.Add,
                                bg = MaterialTheme.colorScheme.primary,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                dotSize = 24.dp,
                                iconSize = 14.dp
                            )
                        }
                        else -> {
                            PreviewActionDot(
                                icon = Icons.Default.Refresh,
                                bg = MaterialTheme.colorScheme.surfaceVariant,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (!isWide) {
                // 2×2 精巧版預覽
                PreviewCompactContent(snapshot = snapshot, config = config, numFmt = numFmt)
            } else if (!isTall) {
                // 4×2 寬版預覽
                PreviewWideContent(snapshot = snapshot, config = config, numFmt = numFmt)
            } else {
                // 4×4 展開中控台預覽
                PreviewExpandedContent(snapshot = snapshot, config = config, numFmt = numFmt)
            }
        }
    }
}

@Composable
private fun PreviewCompactContent(
    snapshot: BookkeepingWidgetSnapshot,
    config: BookkeepingWidgetDisplayConfig,
    numFmt: NumberFormat
) {
    val isTodayExceeded = config.showTodayAndBudget && snapshot.budgetStatus == DailyBudgetStatus.EXCEEDED
    val compactBg = if (isTodayExceeded) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
    val compactFg = if (isTodayExceeded) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = compactBg,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 96.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.Center
        ) {
            when {
                config.showTodayAndBudget -> {
                    Text(
                        text = stringResource(R.string.bookkeeping_widget_today_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = compactFg,
                        maxLines = 1
                    )
                    Text(
                        text = "NT$${numFmt.format(snapshot.todayTotal)}",
                        style = MaterialTheme.typography.titleLarge.tabular().copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = TextUnit.Unspecified
                        ),
                        color = compactFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 11.sp,
                            maxFontSize = 18.sp,
                            stepSize = 0.5.sp
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bk_preview_today_amount")
                    )
                    val sub = when {
                        isTodayExceeded && snapshot.overBudgetAmount > 0L -> stringResource(
                            R.string.bookkeeping_widget_budget_over_fmt,
                            numFmt.format(snapshot.overBudgetAmount)
                        )
                        isTodayExceeded -> stringResource(R.string.bookkeeping_widget_budget_reached)
                        snapshot.suggestedDailyAllowance != null -> stringResource(
                            R.string.bookkeeping_widget_month_daily_compact,
                            numFmt.format(snapshot.monthTotal),
                            numFmt.format(snapshot.suggestedDailyAllowance)
                        )
                        else -> stringResource(
                            R.string.bookkeeping_widget_month_only_compact,
                            numFmt.format(snapshot.monthTotal)
                        )
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = compactFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (snapshot.monthlyBudget != null) {
                        Spacer(modifier = Modifier.height(5.dp))
                        LinearProgressIndicator(
                            progress = { snapshot.budgetUsageRatio.coerceIn(0f, 1f) },
                            color = if (isTodayExceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                            trackColor = if (isTodayExceeded) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.2f)
                            } else {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                    }
                }

                config.showNetAssetsAndCards -> {
                    Text(
                        text = stringResource(R.string.bookkeeping_widget_net_assets_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = formatSignedCurrency(snapshot.totalNetAssets, numFmt, forcePlus = false),
                        style = MaterialTheme.typography.titleMedium.tabular().copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = TextUnit.Unspecified
                        ),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 11.sp,
                            maxFontSize = 17.sp,
                            stepSize = 0.5.sp
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bk_preview_net_assets_amount")
                    )
                    Text(
                        text = if (snapshot.totalCreditCardDebt == 0L) {
                            stringResource(R.string.bookkeeping_widget_all_cards_clear)
                        } else {
                            stringResource(
                                R.string.bookkeeping_widget_unpaid_cards_fmt,
                                numFmt.format(snapshot.totalCreditCardDebt)
                            )
                        },
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                else -> {
                    Text(
                        text = stringResource(R.string.bookkeeping_widget_net_cashflow_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = formatSignedCurrency(snapshot.monthNetBalance, numFmt, forcePlus = true),
                        style = MaterialTheme.typography.titleMedium.tabular().copy(
                            fontWeight = FontWeight.Bold,
                            lineHeight = TextUnit.Unspecified
                        ),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 11.sp,
                            maxFontSize = 17.sp,
                            stepSize = 0.5.sp
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bk_preview_net_cashflow_amount")
                    )
                }
            }
        }
    }

    if (config.showQuickActions) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PreviewActionPill(
                icon = Icons.Default.Add,
                label = stringResource(R.string.bookkeeping_widget_action_add_short),
                bg = MaterialTheme.colorScheme.primary,
                fg = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.weight(1f)
            )
            PreviewActionPill(
                icon = Icons.Default.QrCodeScanner,
                label = stringResource(R.string.bookkeeping_widget_action_scan_short),
                bg = MaterialTheme.colorScheme.primaryContainer,
                fg = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun PreviewWideContent(
    snapshot: BookkeepingWidgetSnapshot,
    config: BookkeepingWidgetDisplayConfig,
    numFmt: NumberFormat
) {
    val showLeft = config.showTodayAndBudget
    val showRight = config.showNetAssetsAndCards || config.showCashflowSummary
    if (showLeft || showRight) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showLeft) {
                PreviewTodayBudgetCard(
                    snapshot = snapshot,
                    numFmt = numFmt,
                    compact = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
            if (showRight) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.Center
                    ) {
                        if (config.showNetAssetsAndCards) {
                            Text(
                                text = stringResource(R.string.bookkeeping_widget_net_assets_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1
                            )
                            Text(
                                text = formatSignedCurrency(snapshot.totalNetAssets, numFmt, forcePlus = false),
                                style = MaterialTheme.typography.titleMedium.tabular().copy(
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = TextUnit.Unspecified
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                autoSize = TextAutoSize.StepBased(
                                    minFontSize = 10.sp,
                                    maxFontSize = 15.sp,
                                    stepSize = 0.5.sp
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bk_preview_net_assets_amount")
                            )
                            val cardLine = when {
                                snapshot.unpaidCreditCards.size == 1 -> stringResource(
                                    R.string.bookkeeping_widget_single_card_fmt,
                                    snapshot.unpaidCreditCards.first().displayName,
                                    numFmt.format(snapshot.totalCreditCardDebt)
                                )
                                snapshot.unpaidCreditCards.size > 1 -> stringResource(
                                    R.string.bookkeeping_widget_top_card_fmt,
                                    snapshot.unpaidCreditCards.first().displayName,
                                    numFmt.format(snapshot.totalCreditCardDebt)
                                )
                                snapshot.totalCreditCardDebt == 0L -> stringResource(
                                    R.string.bookkeeping_widget_all_cards_clear
                                )
                                else -> stringResource(
                                    R.string.bookkeeping_widget_unpaid_cards_fmt,
                                    numFmt.format(snapshot.totalCreditCardDebt)
                                )
                            }
                            Text(
                                text = cardLine,
                                style = MaterialTheme.typography.labelSmall.tabular(),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (config.showCashflowSummary) {
                                Text(
                                    text = stringResource(
                                        R.string.bookkeeping_widget_net_inline_fmt,
                                        formatSignedCurrency(snapshot.monthNetBalance, numFmt, forcePlus = true)
                                    ),
                                    style = MaterialTheme.typography.labelSmall.tabular().copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.bookkeeping_widget_net_cashflow_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = formatSignedCurrency(snapshot.monthNetBalance, numFmt, forcePlus = true),
                                style = MaterialTheme.typography.titleMedium.tabular().copy(
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = TextUnit.Unspecified
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                autoSize = TextAutoSize.StepBased(
                                    minFontSize = 10.sp,
                                    maxFontSize = 15.sp,
                                    stepSize = 0.5.sp
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bk_preview_net_cashflow_amount")
                            )
                            Text(
                                text = stringResource(
                                    R.string.bookkeeping_widget_income_expense_compact,
                                    numFmt.format(snapshot.monthIncomeTotal),
                                    numFmt.format(snapshot.monthTotal)
                                ),
                                style = MaterialTheme.typography.labelSmall.tabular().copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }

    when {
        config.showQuickTemplates && snapshot.quickTemplates.isNotEmpty() -> {
            PreviewQuickTemplatesRow(templates = snapshot.quickTemplates.take(3), numFmt = numFmt)
        }
        config.showCategoryAlerts && snapshot.categoryAlerts.isNotEmpty() -> {
            PreviewCategoryAlertStrip(alert = snapshot.categoryAlerts.first(), numFmt = numFmt)
        }
        config.showRecentExpenses && snapshot.recentExpenses.isNotEmpty() -> {
            val latest = snapshot.recentExpenses.first()
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${latest.dateShort} ${latest.title}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "-$${numFmt.format(latest.amount)}",
                        style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewExpandedContent(
    snapshot: BookkeepingWidgetSnapshot,
    config: BookkeepingWidgetDisplayConfig,
    numFmt: NumberFormat
) {
    if (config.showQuickActions) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PreviewActionPill(
                icon = Icons.Default.Add,
                label = stringResource(R.string.bookkeeping_widget_action_add_short),
                bg = MaterialTheme.colorScheme.primary,
                fg = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.weight(1f)
            )
            PreviewActionPill(
                icon = Icons.Default.QrCodeScanner,
                label = stringResource(R.string.bookkeeping_widget_action_scan_short),
                bg = MaterialTheme.colorScheme.secondaryContainer,
                fg = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            PreviewActionPill(
                icon = Icons.Default.SwapHoriz,
                label = stringResource(R.string.bookkeeping_widget_action_transfer_short),
                bg = MaterialTheme.colorScheme.secondaryContainer,
                fg = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            PreviewActionPill(
                icon = Icons.Default.AutoAwesome,
                label = stringResource(R.string.bookkeeping_widget_action_ai_short),
                bg = MaterialTheme.colorScheme.tertiaryContainer,
                fg = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (config.showTodayAndBudget) {
        PreviewTodayBudgetCard(
            snapshot = snapshot,
            numFmt = numFmt,
            compact = false,
            modifier = Modifier.fillMaxWidth()
        )
    }

    if (config.showCashflowSummary || config.showNetAssetsAndCards) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (config.showCashflowSummary) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = stringResource(R.string.bookkeeping_widget_net_cashflow_label),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1
                        )
                        Text(
                            text = formatSignedCurrency(snapshot.monthNetBalance, numFmt, forcePlus = true),
                            style = MaterialTheme.typography.titleSmall.tabular().copy(
                                fontWeight = FontWeight.Bold,
                                lineHeight = TextUnit.Unspecified
                            ),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            autoSize = TextAutoSize.StepBased(
                                minFontSize = 10.sp,
                                maxFontSize = 14.sp,
                                stepSize = 0.5.sp
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bk_preview_net_cashflow_amount")
                        )
                        Text(
                            text = stringResource(
                                R.string.bookkeeping_widget_income_line,
                                numFmt.format(snapshot.monthIncomeTotal)
                            ),
                            style = MaterialTheme.typography.labelSmall.tabular().copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1
                        )
                        Text(
                            text = stringResource(
                                R.string.bookkeeping_widget_expense_line,
                                numFmt.format(snapshot.monthTotal)
                            ),
                            style = MaterialTheme.typography.labelSmall.tabular().copy(fontSize = 10.sp),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            maxLines = 1
                        )
                    }
                }
            }
            if (config.showNetAssetsAndCards) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = stringResource(R.string.bookkeeping_widget_net_assets_label),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1
                        )
                        Text(
                            text = formatSignedCurrency(snapshot.totalNetAssets, numFmt, forcePlus = false),
                            style = MaterialTheme.typography.titleSmall.tabular().copy(
                                fontWeight = FontWeight.Bold,
                                lineHeight = TextUnit.Unspecified
                            ),
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            autoSize = TextAutoSize.StepBased(
                                minFontSize = 10.sp,
                                maxFontSize = 14.sp,
                                stepSize = 0.5.sp
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("bk_preview_net_assets_amount")
                        )
                        if (snapshot.unpaidCreditCards.isEmpty()) {
                            Text(
                                text = stringResource(R.string.bookkeeping_widget_all_cards_clear),
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1
                            )
                        } else {
                            snapshot.unpaidCreditCards.take(2).forEach { card ->
                                Text(
                                    text = "${card.displayName} $${numFmt.format(card.unpaidBalance)}",
                                    style = MaterialTheme.typography.labelSmall.tabular().copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (config.showQuickTemplates && snapshot.quickTemplates.isNotEmpty()) {
        PreviewQuickTemplatesRow(templates = snapshot.quickTemplates.take(3), numFmt = numFmt)
    }

    if (config.showCategoryAlerts && snapshot.categoryAlerts.isNotEmpty()) {
        PreviewCategoryAlertStrip(
            alert = snapshot.categoryAlerts.first(),
            numFmt = numFmt,
            extraCount = (snapshot.categoryAlerts.size - 1).coerceAtLeast(0)
        )
    }

    if (config.showRecentExpenses) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = stringResource(R.string.bookkeeping_widget_recent_title),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                snapshot.recentExpenses.take(3).forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${item.dateShort} ${item.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "-$${numFmt.format(item.amount)}",
                            style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewTodayBudgetCard(
    snapshot: BookkeepingWidgetSnapshot,
    numFmt: NumberFormat,
    compact: Boolean,
    modifier: Modifier
) {
    val isExceeded = snapshot.budgetStatus == DailyBudgetStatus.EXCEEDED
    val bg = if (isExceeded) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer
    val fg = if (isExceeded) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer
    val pctText = snapshot.monthlyBudget?.let { "${(snapshot.budgetUsageRatio * 100f).roundToInt()}%" }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.bookkeeping_widget_today_label),
                            style = MaterialTheme.typography.labelSmall,
                            color = fg,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                        if (compact && pctText != null) {
                            Text(
                                text = pctText,
                                style = MaterialTheme.typography.labelSmall.tabular().copy(
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = fg,
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = "NT$${numFmt.format(snapshot.todayTotal)}",
                        style = (if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                            .tabular()
                            .copy(
                                fontWeight = FontWeight.Bold,
                                lineHeight = TextUnit.Unspecified
                            ),
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(
                            minFontSize = 10.sp,
                            maxFontSize = if (compact) 16.sp else 18.sp,
                            stepSize = 0.5.sp
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bk_preview_today_amount")
                    )
                }
                if (!compact) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = stringResource(
                                R.string.bookkeeping_widget_month_only_compact,
                                numFmt.format(snapshot.monthTotal)
                            ),
                            style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.Bold),
                            color = fg,
                            maxLines = 1
                        )
                        val sub = when {
                            isExceeded && snapshot.overBudgetAmount > 0L -> stringResource(
                                R.string.bookkeeping_widget_budget_over_fmt,
                                numFmt.format(snapshot.overBudgetAmount)
                            )
                            isExceeded -> stringResource(R.string.bookkeeping_widget_budget_reached)
                            snapshot.suggestedDailyAllowance != null -> stringResource(
                                R.string.bookkeeping_widget_daily_allowance_fmt,
                                numFmt.format(snapshot.suggestedDailyAllowance)
                            )
                            else -> stringResource(R.string.bookkeeping_widget_budget_unset)
                        }
                        Text(
                            text = if (pctText != null) "$sub · $pctText" else sub,
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = fg,
                            maxLines = 1
                        )
                    }
                }
            }
            if (compact) {
                val sub = when {
                    isExceeded && snapshot.overBudgetAmount > 0L -> stringResource(
                        R.string.bookkeeping_widget_budget_over_fmt,
                        numFmt.format(snapshot.overBudgetAmount)
                    )
                    isExceeded -> stringResource(R.string.bookkeeping_widget_budget_reached)
                    snapshot.suggestedDailyAllowance != null -> stringResource(
                        R.string.bookkeeping_widget_month_daily_compact,
                        numFmt.format(snapshot.monthTotal),
                        numFmt.format(snapshot.suggestedDailyAllowance)
                    )
                    else -> stringResource(
                        R.string.bookkeeping_widget_month_only_compact,
                        numFmt.format(snapshot.monthTotal)
                    )
                }
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall.tabular().copy(
                        lineHeight = TextUnit.Unspecified
                    ),
                    color = fg,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    autoSize = TextAutoSize.StepBased(
                        minFontSize = 8.sp,
                        maxFontSize = 11.sp,
                        stepSize = 0.5.sp
                    )
                )
            }
            if (snapshot.monthlyBudget != null) {
                Spacer(modifier = Modifier.height(5.dp))
                LinearProgressIndicator(
                    progress = { snapshot.budgetUsageRatio.coerceIn(0f, 1f) },
                    color = if (isExceeded) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    trackColor = if (isExceeded) {
                        MaterialTheme.colorScheme.error.copy(alpha = 0.2f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }
        }
    }
}

@Composable
private fun PreviewQuickTemplatesRow(
    templates: List<DailyQuickTemplate>,
    numFmt: NumberFormat
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        templates.forEach { tmpl ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${tmpl.title} $${numFmt.format(tmpl.amount)}",
                        style = MaterialTheme.typography.labelSmall.tabular().copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewCategoryAlertStrip(
    alert: BookkeepingWidgetCategoryAlert,
    numFmt: NumberFormat,
    extraCount: Int = 0
) {
    val isExceeded = alert.status == DailyBudgetStatus.EXCEEDED
    val bg = if (isExceeded) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer
    val fg = if (isExceeded) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onTertiaryContainer
    val pct = (alert.usageRatio * 100f).roundToInt()
    val text = if (isExceeded && alert.overAmount > 0L) {
        stringResource(R.string.bookkeeping_widget_cat_over_fmt, alert.displayLabel, pct, numFmt.format(alert.overAmount))
    } else {
        stringResource(R.string.bookkeeping_widget_cat_warn_fmt, alert.displayLabel, pct)
    }.let { if (extraCount > 0) "$it +$extraCount" else it }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.tabular().copy(fontWeight = FontWeight.Bold),
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@Composable
private fun PreviewActionDot(
    icon: ImageVector,
    bg: Color,
    tint: Color,
    dotSize: androidx.compose.ui.unit.Dp = 26.dp,
    iconSize: androidx.compose.ui.unit.Dp = 14.dp
) {
    Box(
        modifier = Modifier
            .size(dotSize)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun PreviewActionPill(
    icon: ImageVector,
    label: String,
    bg: Color,
    fg: Color,
    modifier: Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bg,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = fg, modifier = Modifier.size(12.dp))
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    lineHeight = TextUnit.Unspecified
                ),
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 8.sp,
                    maxFontSize = 10.sp,
                    stepSize = 0.5.sp
                )
            )
        }
    }
}

internal fun sampleBookkeepingPreviewSnapshot(context: Context): BookkeepingWidgetSnapshot {
    val isEnglish = context.resources.configuration.locales[0]?.language == "en"
    return BookkeepingWidgetSnapshot(
        todayTotal = 380L,
        todayCount = 3,
        monthTotal = 14_250L,
        monthExpenseCount = 26,
        monthIncomeTotal = 65_000L,
        monthNetBalance = 50_750L,
        monthlyBudget = 21_000L,
        budgetUsageRatio = 14_250f / 21_000f,
        budgetStatus = DailyBudgetStatus.HEALTHY,
        remainingBudget = 6_750L,
        overBudgetAmount = 0L,
        suggestedDailyAllowance = 540L,
        totalNetAssets = 186_400L,
        totalAssetBalance = 199_080L,
        totalCreditCardDebt = 12_680L,
        unpaidCreditCards = listOf(
            BookkeepingWidgetCreditCardItem("c1", if (isEnglish) "Cathay Card" else "國泰卡", 8_400L),
            BookkeepingWidgetCreditCardItem("c2", if (isEnglish) "E.SUN Card" else "玉山卡", 4_280L)
        ),
        categoryAlerts = listOf(
            BookkeepingWidgetCategoryAlert(
                categoryKey = DailyExpenseCategory.FOOD.name,
                displayLabel = DailyExpenseCategory.displayLabel(DailyExpenseCategory.FOOD.name, isEnglish),
                budgetAmount = 7_500L,
                spentAmount = 8_120L,
                usageRatio = 1.08f,
                status = DailyBudgetStatus.EXCEEDED,
                overAmount = 620L
            )
        ),
        quickTemplates = listOf(
            DailyQuickTemplate(
                id = "s1",
                title = if (isEnglish) "Latte" else "拿鐵",
                amount = 85L,
                category = DailyExpenseCategory.FOOD.name,
                paymentMethod = DailyPaymentMethod.MOBILE_PAY
            ),
            DailyQuickTemplate(
                id = "s2",
                title = if (isEnglish) "Lunch" else "便當",
                amount = 120L,
                category = DailyExpenseCategory.FOOD.name,
                paymentMethod = DailyPaymentMethod.CASH
            ),
            DailyQuickTemplate(
                id = "s3",
                title = if (isEnglish) "MRT" else "捷運",
                amount = 30L,
                category = DailyExpenseCategory.TRANSPORT.name,
                paymentMethod = DailyPaymentMethod.MOBILE_PAY
            )
        ),
        recentExpenses = listOf(
            BookkeepingWidgetRecentItem(
                id = "r1",
                title = if (isEnglish) "Iced Latte" else "冰拿鐵",
                categoryLabel = if (isEnglish) "Coffee" else "咖啡手搖",
                accountOrMethodLabel = if (isEnglish) "Cash" else "現金",
                dateShort = "05/12",
                amount = 85L
            ),
            BookkeepingWidgetRecentItem(
                id = "r2",
                title = if (isEnglish) "Bento Lunch" else "健康餐盒",
                categoryLabel = if (isEnglish) "Lunch" else "午餐",
                accountOrMethodLabel = if (isEnglish) "E-Wallet" else "行動支付",
                dateShort = "05/12",
                amount = 145L
            ),
            BookkeepingWidgetRecentItem(
                id = "r3",
                title = if (isEnglish) "Supermarket" else "超市採買",
                categoryLabel = if (isEnglish) "Groceries" else "超市生鮮",
                accountOrMethodLabel = if (isEnglish) "Cathay Card" else "國泰卡",
                dateShort = "05/11",
                amount = 640L
            )
        ),
        hasAnyRecord = true,
        updatedTimeText = "14:30"
    )
}

@Preview(showBackground = true, locale = "zh-rTW", widthDp = 220, heightDp = 220)
@Composable
private fun PreviewBookkeepingWidget2x2Zh() {
    val context = androidx.compose.ui.platform.LocalContext.current
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, language = AppLanguage.ZH_TW) {
        Box(modifier = Modifier.padding(10.dp)) {
            BookkeepingWidgetLivePreviewCard(
                snapshot = sampleBookkeepingPreviewSnapshot(context),
                config = BookkeepingWidgetDisplayConfig.DEFAULT,
                previewSize = WidgetPreviewSize.COMPACT_2X2
            )
        }
    }
}

@Preview(showBackground = true, locale = "en", widthDp = 220, heightDp = 220)
@Composable
private fun PreviewBookkeepingWidget2x2En() {
    val context = androidx.compose.ui.platform.LocalContext.current
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, language = AppLanguage.EN) {
        Box(modifier = Modifier.padding(10.dp)) {
            BookkeepingWidgetLivePreviewCard(
                snapshot = sampleBookkeepingPreviewSnapshot(context),
                config = BookkeepingWidgetDisplayConfig.DEFAULT,
                previewSize = WidgetPreviewSize.COMPACT_2X2
            )
        }
    }
}

@Preview(showBackground = true, locale = "zh-rTW", widthDp = 360, heightDp = 240)
@Composable
private fun PreviewBookkeepingWidget4x2Zh() {
    val context = androidx.compose.ui.platform.LocalContext.current
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, language = AppLanguage.ZH_TW) {
        Box(modifier = Modifier.padding(12.dp)) {
            BookkeepingWidgetLivePreviewCard(
                snapshot = sampleBookkeepingPreviewSnapshot(context),
                config = BookkeepingWidgetDisplayConfig.DEFAULT,
                previewSize = WidgetPreviewSize.WIDE_4X2
            )
        }
    }
}

@Preview(showBackground = true, locale = "en", widthDp = 360, heightDp = 240)
@Composable
private fun PreviewBookkeepingWidget4x2En() {
    val context = androidx.compose.ui.platform.LocalContext.current
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, language = AppLanguage.EN) {
        Box(modifier = Modifier.padding(12.dp)) {
            BookkeepingWidgetLivePreviewCard(
                snapshot = sampleBookkeepingPreviewSnapshot(context),
                config = BookkeepingWidgetDisplayConfig.DEFAULT,
                previewSize = WidgetPreviewSize.WIDE_4X2
            )
        }
    }
}

@Preview(showBackground = true, locale = "zh-rTW", widthDp = 360, heightDp = 420)
@Composable
private fun PreviewBookkeepingWidget4x4Zh() {
    val context = androidx.compose.ui.platform.LocalContext.current
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, language = AppLanguage.ZH_TW) {
        Box(modifier = Modifier.padding(12.dp)) {
            BookkeepingWidgetLivePreviewCard(
                snapshot = sampleBookkeepingPreviewSnapshot(context),
                config = BookkeepingWidgetDisplayConfig.DEFAULT,
                previewSize = WidgetPreviewSize.EXPANDED_4X4
            )
        }
    }
}

@Preview(showBackground = true, locale = "en", widthDp = 360, heightDp = 420)
@Composable
private fun PreviewBookkeepingWidget4x4En() {
    val context = androidx.compose.ui.platform.LocalContext.current
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false, language = AppLanguage.EN) {
        Box(modifier = Modifier.padding(12.dp)) {
            BookkeepingWidgetLivePreviewCard(
                snapshot = sampleBookkeepingPreviewSnapshot(context),
                config = BookkeepingWidgetDisplayConfig.DEFAULT,
                previewSize = WidgetPreviewSize.EXPANDED_4X4
            )
        }
    }
}

@Preview(showBackground = true, locale = "zh-rTW", widthDp = 360, heightDp = 240)
@Composable
private fun PreviewBookkeepingWidget4x2DarkExceededZh() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val exceeded = sampleBookkeepingPreviewSnapshot(context).copy(
        todayTotal = 1_680L,
        monthTotal = 22_450L,
        budgetUsageRatio = 22_450f / 21_000f,
        budgetStatus = DailyBudgetStatus.EXCEEDED,
        remainingBudget = 0L,
        overBudgetAmount = 1_450L,
        suggestedDailyAllowance = null,
        unpaidCreditCards = listOf(
            BookkeepingWidgetCreditCardItem("c1", "國泰卡", 8_400L)
        ),
        totalCreditCardDebt = 8_400L
    )
    InstallmentLedgerTheme(themeMode = ThemeMode.DARK, dynamicColor = false, language = AppLanguage.ZH_TW) {
        Box(modifier = Modifier.padding(12.dp)) {
            BookkeepingWidgetLivePreviewCard(
                snapshot = exceeded,
                config = BookkeepingWidgetDisplayConfig.DEFAULT,
                previewSize = WidgetPreviewSize.WIDE_4X2
            )
        }
    }
}
