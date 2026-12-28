package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.DailyCalendarCell
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyLedgerDayGroup
import io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.util.Locale

/**
 * 檔案層級：UI / 記帳月曆檢視元件（7 欄日～六格網 + 單日明細與「補記這一天」快鍵）
 * 套用模式：Stateless Composite Component + State Hoisting
 * 原生 API：Jetpack Compose Grid Layout、M3 Expressive Surfaces & Semantic Tokens
 *
 * 為什麼這樣設計（Why）：
 * 主流記帳使用者經常回頭核對某一天有沒有漏記，月曆檢視能在單一畫面一目了然整月每日花費分布；
 * 若某日超過每日建議零用額度，即以 Dream Bar 語意警示色提示，點選任一天可立即查看明細並一鍵「補記這一天」。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DailyExpenseCalendarView(
    calendarCells: List<DailyCalendarCell>,
    selectedDateIso: String,
    dayGroups: List<DailyLedgerDayGroup>,
    accounts: List<BookkeepingAccount>,
    suggestedDailyAllowance: Long?,
    isEnglish: Boolean,
    onSelectDate: (String) -> Unit,
    onAddForDate: (String) -> Unit,
    onEditExpense: (DailyExpense) -> Unit,
    onEditTransfer: (AccountTransfer) -> Unit,
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }
    val weekdayLabels = listOf(
        stringResource(R.string.calendar_weekday_sun),
        stringResource(R.string.calendar_weekday_mon),
        stringResource(R.string.calendar_weekday_tue),
        stringResource(R.string.calendar_weekday_wed),
        stringResource(R.string.calendar_weekday_thu),
        stringResource(R.string.calendar_weekday_fri),
        stringResource(R.string.calendar_weekday_sat)
    )
    val selectedDayGroup = remember(dayGroups, selectedDateIso) {
        dayGroups.firstOrNull { it.dateIso == selectedDateIso }
    }
    val selectedCell = remember(calendarCells, selectedDateIso) {
        calendarCells.firstOrNull { it.dateIso == selectedDateIso }
    }
    val semanticColors = MaterialTheme.semanticColors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("daily_calendar_view"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 七欄月曆格網卡片
        ExpressiveCard(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentPadding = PaddingValues(12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayLabels.forEachIndexed { idx, label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = if (idx == 0 || idx == 6) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))

            val weeks = calendarCells.chunked(7)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                weeks.forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        week.forEach { cell ->
                            val isSelected = cell.dateIso == selectedDateIso
                            val overDaily = suggestedDailyAllowance != null &&
                                suggestedDailyAllowance > 0L &&
                                cell.expenseTotal > suggestedDailyAllowance
                            val cellBg = when {
                                isSelected -> MaterialTheme.colorScheme.primaryContainer
                                cell.isToday -> MaterialTheme.colorScheme.surfaceContainerHigh
                                cell.inSelectedMonth -> MaterialTheme.colorScheme.surfaceContainer
                                else -> MaterialTheme.colorScheme.surfaceContainerLowest
                            }
                            val border = when {
                                isSelected -> BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                cell.isToday -> BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                                else -> null
                            }

                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = cellBg,
                                border = border,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 52.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .selectable(
                                        selected = isSelected,
                                        role = Role.Button,
                                        onClick = { onSelectDate(cell.dateIso) }
                                    )
                                    .testTag("cal_cell_${cell.dateIso}")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 2.dp, vertical = 5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = cell.dayOfMonth.toString(),
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            fontWeight = if (cell.isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = when {
                                                !cell.inSelectedMonth -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                                isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                                else -> MaterialTheme.colorScheme.onSurface
                                            }
                                        )
                                        if (cell.incomeTotal > 0L && cell.inSelectedMonth) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(semanticColors.paidOff)
                                            )
                                        }
                                    }

                                    if (cell.expenseTotal > 0L && cell.inSelectedMonth) {
                                        Text(
                                            text = formatCompactCalendarAmount(cell.expenseTotal),
                                            style = MaterialTheme.typography.labelSmall.tabular(),
                                            color = when {
                                                overDaily -> MaterialTheme.colorScheme.error
                                                isSelected -> MaterialTheme.colorScheme.onPrimaryContainer
                                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            textAlign = TextAlign.Center
                                        )
                                    } else if (cell.transferCount > 0 && cell.inSelectedMonth) {
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.tertiary)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.height(12.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. 選定日期的明細摘要卡片 + 「補記這一天」按鈕
        ExpressiveCard(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentPadding = PaddingValues(14.dp),
            modifier = Modifier.testTag("calendar_selected_day_card")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(
                            R.string.calendar_day_summary_fmt,
                            selectedDateIso,
                            numFmt.format(selectedCell?.expenseTotal ?: selectedDayGroup?.expenseTotal ?: 0L)
                        ),
                        style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                ExpressiveButton(
                    onClick = { onAddForDate(selectedDateIso) },
                    variant = ExpressiveButtonVariant.TONAL,
                    size = ExpressiveButtonSize.EXTRA_SMALL,
                    hasStartIcon = true,
                    modifier = Modifier.testTag("calendar_add_for_day_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.calendar_add_for_day))
                }
            }

            val entries = selectedDayGroup?.entries.orEmpty()
            if (entries.isEmpty()) {
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.calendar_day_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Spacer(modifier = Modifier.height(8.dp))
                entries.forEachIndexed { idx, entry ->
                    if (idx > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )
                    }
                    when (entry) {
                        is DailyLedgerEntry.ExpenseEntry -> {
                            val exp = entry.expense
                            val catColor = dailyCategoryAccentColor(exp.category)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable { onEditExpense(exp) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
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
                                    Text(
                                        text = exp.title.ifBlank { dailyCategoryDisplayLabel(exp.category, isEnglish) },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subMeta = listOfNotNull(
                                        exp.subcategory.takeIf { it.isNotBlank() },
                                        accountMap[exp.accountId]?.name
                                    ).joinToString(" · ")
                                    if (subMeta.isNotBlank()) {
                                        Text(
                                            text = subMeta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = "-$${numFmt.format(exp.amount)}",
                                    style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                                    color = MaterialTheme.colorScheme.onSurface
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
                                    .clickable { onEditTransfer(tr) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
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
                                    if (tr.fee > 0L) {
                                        Text(
                                            text = stringResource(R.string.bookkeeping_transfer_fee_fmt, numFmt.format(tr.fee)),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = "$${numFmt.format(tr.amount)}",
                                    style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatCompactCalendarAmount(amount: Long): String = when {
    amount >= 100_000L -> "${amount / 1000}k"
    amount >= 10_000L -> String.format(Locale.US, "%.1fk", amount / 1000.0)
    else -> amount.toString()
}

@Preview(name = "Calendar EN", locale = "en", showBackground = true)
@Preview(name = "Calendar ZH-TW", locale = "zh-rTW", showBackground = true)
@Composable
private fun DailyExpenseCalendarPreview() {
    InstallmentLedgerTheme {
        val sampleCells = (1..28).map { d ->
            DailyCalendarCell(
                dateIso = "2026-12-${d.toString().padStart(2, '0')}",
                dayOfMonth = d,
                inSelectedMonth = true,
                isToday = d == 27,
                expenseTotal = if (d % 3 == 0) 450L else 0L
            )
        }
        DailyExpenseCalendarView(
            calendarCells = sampleCells,
            selectedDateIso = "2026-12-27",
            dayGroups = emptyList(),
            accounts = emptyList(),
            suggestedDailyAllowance = 600L,
            isEnglish = false,
            onSelectDate = {},
            onAddForDate = {},
            onEditExpense = {},
            onEditTransfer = {}
        )
    }
}
