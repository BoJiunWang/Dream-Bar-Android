package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Savings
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.DailyCalendarCell
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyLedgerDayGroup
import io.github.bojiunwang.dreambar.domain.model.DailyLedgerEntry
import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.ProjectedScheduledBill
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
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
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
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
    onEditIncome: (IncomeRecord) -> Unit = {},
    onEditFixedIncome: ((IncomeRecord, String) -> Unit)? = null,
    onEditScheduledBill: ((ProjectedScheduledBill) -> Unit)? = null,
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
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayLabels.forEachIndexed { idx, label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmallEmphasized,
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

                            val spendLabel = if (cell.expenseTotal > 0L && cell.inSelectedMonth) {
                                stringResource(R.string.cal_a11y_spend_fmt, numFmt.format(cell.expenseTotal))
                            } else {
                                null
                            }
                            val overPaceLabel = if (overDaily && cell.inSelectedMonth) {
                                stringResource(R.string.cal_a11y_over_pace)
                            } else {
                                null
                            }
                            val rebateLabel = if (cell.expenseTotal < 0L && cell.inSelectedMonth) {
                                stringResource(R.string.cal_a11y_rebate_fmt, numFmt.format(-cell.expenseTotal))
                            } else {
                                null
                            }
                            val a11ySummary = buildString {
                                append(cell.dateIso)
                                if (spendLabel != null) {
                                    append(" · ")
                                    append(spendLabel)
                                    if (overPaceLabel != null) {
                                        append(overPaceLabel)
                                    }
                                } else if (rebateLabel != null) {
                                    append(" · ")
                                    append(rebateLabel)
                                }
                            }

                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = cellBg,
                                border = border,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 58.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .selectable(
                                        selected = isSelected,
                                        role = Role.Button,
                                        onClick = { onSelectDate(cell.dateIso) }
                                    )
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = a11ySummary
                                    }
                                    .testTag("cal_cell_${cell.dateIso}")
                            ) {
                                // 外框 12dp + 1.5dp 邊框，內層留 4dp 水平 / 4.5dp 底部間距並搭配 8dp 同心圓角膠囊，避免金額外框壓到選取邊框
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 4.dp, end = 4.dp, top = 5.dp, bottom = 4.5.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        val dayNumberStyle = if (cell.isToday || isSelected) {
                                            MaterialTheme.typography.labelMediumEmphasized.tabular()
                                        } else {
                                            MaterialTheme.typography.labelMedium.tabular()
                                        }
                                        Text(
                                            text = cell.dayOfMonth.toString(),
                                            style = dayNumberStyle,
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
                                        if (cell.transferCount > 0 && cell.inSelectedMonth) {
                                            Box(
                                                modifier = Modifier
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.tertiary)
                                            )
                                        }
                                    }

                                    if (cell.expenseTotal != 0L && cell.inSelectedMonth) {
                                        val isNetRebate = cell.expenseTotal < 0L
                                        val pillContainer = when {
                                            isNetRebate -> semanticColors.paidOffContainer
                                            overDaily -> MaterialTheme.colorScheme.errorContainer
                                            isSelected -> MaterialTheme.colorScheme.surfaceContainerLowest
                                            else -> MaterialTheme.colorScheme.secondaryContainer
                                        }
                                        val pillContent = when {
                                            isNetRebate -> semanticColors.onPaidOffContainer
                                            overDaily -> MaterialTheme.colorScheme.onErrorContainer
                                            isSelected -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                                        }
                                        val pillBaseStyle = if (overDaily) {
                                            MaterialTheme.typography.labelSmallEmphasized.tabular()
                                        } else {
                                            MaterialTheme.typography.labelSmall.tabular()
                                        }
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(MaterialTheme.shapes.small)
                                                .background(pillContainer)
                                                .padding(horizontal = 2.dp, vertical = 1.5.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = formatCompactCalendarAmount(cell.expenseTotal),
                                                style = pillBaseStyle.copy(
                                                    lineHeight = TextUnit.Unspecified
                                                ),
                                                color = pillContent,
                                                maxLines = 1,
                                                softWrap = false,
                                                autoSize = TextAutoSize.StepBased(
                                                    minFontSize = 7.sp,
                                                    maxFontSize = pillBaseStyle.fontSize,
                                                    stepSize = 0.5.sp
                                                ),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.height(16.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 月曆極簡圖例列：結合 -$ 符號、容器色與圓點，色弱與首次使用者都能一眼判讀
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.extraSmall)
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = "-$",
                            style = MaterialTheme.typography.labelSmallEmphasized.tabular(),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    Text(
                        text = stringResource(R.string.cal_legend_expense),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (suggestedDailyAllowance != null && suggestedDailyAllowance > 0L) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.extraSmall)
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "-$",
                                style = MaterialTheme.typography.labelSmallEmphasized.tabular(),
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                        Text(
                            text = stringResource(R.string.cal_legend_over_pace),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(semanticColors.paidOff)
                    )
                    Text(
                        text = stringResource(R.string.cal_legend_income),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.tertiary)
                    )
                    Text(
                        text = stringResource(R.string.cal_legend_transfer),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                    val selectedDayNet = selectedCell?.expenseTotal ?: selectedDayGroup?.expenseTotal ?: 0L
                    Text(
                        text = if (selectedDayNet < 0L) {
                            stringResource(
                                R.string.calendar_day_rebate_summary_fmt,
                                selectedDateIso,
                                numFmt.format(-selectedDayNet)
                            )
                        } else {
                            stringResource(
                                R.string.calendar_day_summary_fmt,
                                selectedDateIso,
                                numFmt.format(selectedDayNet)
                            )
                        },
                        style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                        color = if (selectedDayNet < 0L) semanticColors.paidOff else MaterialTheme.colorScheme.onSurface,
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = exp.title.ifBlank { dailyCategoryDisplayLabel(exp.category, isEnglish) },
                                            style = MaterialTheme.typography.bodyMediumEmphasized,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (exp.hasExternalTransferInfo) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.bookkeeping_external_out_badge),
                                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        if (exp.isRebateOrRefund) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.daily_rebate_badge),
                                                containerColor = semanticColors.paidOffContainer,
                                                contentColor = semanticColors.onPaidOffContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    val subMeta = listOfNotNull(
                                        if (exp.hasExternalTransferInfo) {
                                            listOfNotNull(
                                                exp.counterpartyName.trim().takeIf { it.isNotEmpty() },
                                                exp.counterpartyBank.trim().takeIf { it.isNotEmpty() }
                                            ).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { "→ $it" }
                                        } else {
                                            null
                                        },
                                        if (exp.safeTransferFee > 0L) {
                                            stringResource(R.string.bookkeeping_transfer_fee_fmt, numFmt.format(exp.safeTransferFee))
                                        } else {
                                            null
                                        },
                                        exp.subcategory.takeIf { it.isNotBlank() },
                                        dailyExpensePaymentSourceLabel(
                                            expense = exp,
                                            account = accountMap[exp.accountId],
                                            allAccounts = accounts
                                        ).takeIf { it.isNotBlank() },
                                        exp.notes.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    if (subMeta.isNotBlank()) {
                                        Text(
                                            text = subMeta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = if (exp.isRebateOrRefund) {
                                        "+NT$${numFmt.format(-exp.amount)}"
                                    } else {
                                        "-NT$${numFmt.format(exp.amount)}"
                                    },
                                    style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                                    color = if (exp.isRebateOrRefund) {
                                        semanticColors.paidOff
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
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
                                    .heightIn(min = 48.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(role = Role.Button) { onEditTransfer(tr) }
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
                                        style = MaterialTheme.typography.bodyMediumEmphasized,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val subMeta = listOfNotNull(
                                        if (tr.fee > 0L) {
                                            stringResource(R.string.bookkeeping_transfer_fee_fmt, numFmt.format(tr.fee))
                                        } else {
                                            null
                                        },
                                        tr.notes.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    if (subMeta.isNotBlank()) {
                                        Text(
                                            text = subMeta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = "NT$${numFmt.format(tr.amount)}",
                                    style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                        is DailyLedgerEntry.IncomeEntry -> {
                            val inc = entry.income
                            val acctName = accountMap[inc.accountId]?.name.orEmpty()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(role = Role.Button) {
                                        val cycle = entry.fixedCycleYearMonth
                                        if (inc.isFixedMonthly && !cycle.isNullOrBlank()) {
                                            onEditFixedIncome?.invoke(inc, cycle) ?: onEditIncome(inc)
                                        } else {
                                            onEditIncome(inc)
                                        }
                                    }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(semanticColors.paidOffContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Savings,
                                        contentDescription = null,
                                        tint = semanticColors.onPaidOffContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = inc.title.ifBlank { IncomeCategory.displayLabel(inc.category, isEnglish) },
                                            style = MaterialTheme.typography.bodyMediumEmphasized,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (inc.isFixedMonthly) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.bookkeeping_fixed_income_badge),
                                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        if (entry.isDateOverridden) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.bookkeeping_fixed_income_date_adjusted_badge),
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        if (inc.hasExternalTransferInfo) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.bookkeeping_external_in_badge),
                                                containerColor = semanticColors.paidOffContainer,
                                                contentColor = semanticColors.onPaidOffContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    val subMeta = listOfNotNull(
                                        if (inc.hasExternalTransferInfo) {
                                            listOfNotNull(
                                                inc.counterpartyName.trim().takeIf { it.isNotEmpty() },
                                                inc.counterpartyBank.trim().takeIf { it.isNotEmpty() }
                                            ).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { "← $it" }
                                        } else {
                                            null
                                        },
                                        IncomeCategory.displayLabel(inc.category, isEnglish),
                                        acctName.takeIf { it.isNotBlank() },
                                        inc.notes.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    if (subMeta.isNotBlank()) {
                                        Text(
                                            text = subMeta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Text(
                                    text = "+NT$${numFmt.format(inc.amount)}",
                                    style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                                    color = semanticColors.paidOff
                                )
                            }
                        }
                        is DailyLedgerEntry.ScheduledBillEntry -> {
                            val bill = entry.bill
                            val (iconBg, iconTint) = scheduledBillBadgeColors(bill.kind)
                            val fromAccountName = accountMap[bill.paymentAccountId]?.name.orEmpty()
                            val toCardName = accountMap[bill.targetCreditCardAccountId]?.name.orEmpty()
                            val rowAlpha = if (bill.isSkipped) 0.52f else 1f
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable(role = Role.Button) { onEditScheduledBill?.invoke(bill) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp)
                                    .testTag("calendar_scheduled_bill_${bill.overrideKey}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(iconBg.copy(alpha = rowAlpha)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = scheduledBillIcon(bill.kind),
                                        contentDescription = null,
                                        tint = iconTint.copy(alpha = rowAlpha),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = bill.title,
                                        style = MaterialTheme.typography.bodyMediumEmphasized,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = rowAlpha),
                                        textDecoration = if (bill.isSkipped) TextDecoration.LineThrough else null,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        ExpressiveBadge(
                                            text = scheduledBillKindLabel(bill.kind),
                                            containerColor = iconBg.copy(alpha = rowAlpha),
                                            contentColor = iconTint.copy(alpha = rowAlpha),
                                            horizontalPadding = 5.dp,
                                            verticalPadding = 1.dp,
                                            textStyle = MaterialTheme.typography.labelSmall
                                        )
                                        if (bill.isSkipped) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.scheduled_bill_badge_skipped),
                                                containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        } else if (bill.isDateOverridden) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.scheduled_bill_badge_date_adjusted),
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        } else if (bill.isAmountOverridden || bill.isAccountOverridden) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.scheduled_bill_badge_adjusted),
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                                horizontalPadding = 5.dp,
                                                verticalPadding = 1.dp,
                                                textStyle = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                    val accountLabel = formatScheduledBillAccountLabel(
                                        bill = bill,
                                        fromAccountName = fromAccountName,
                                        toCardName = toCardName,
                                        unlinkedBankLabel = stringResource(R.string.scheduled_bill_card_unlinked_bank),
                                        unlinkedCreditCardLabel = stringResource(R.string.daily_method_unlinked_credit_card)
                                    )
                                    val subMeta = listOfNotNull(
                                        if (bill.periodIndex != null && bill.totalPeriods != null) {
                                            stringResource(
                                                R.string.scheduled_bill_installment_period_fmt,
                                                bill.periodIndex,
                                                bill.totalPeriods
                                            )
                                        } else {
                                            null
                                        },
                                        accountLabel,
                                        if (bill.kind == ScheduledBillKind.CREDIT_CARD_BILL) {
                                            stringResource(R.string.scheduled_bill_card_non_expense_hint)
                                        } else {
                                            null
                                        },
                                        bill.notes.takeIf { it.isNotBlank() }
                                    ).joinToString(" · ")
                                    if (subMeta.isNotBlank()) {
                                        Text(
                                            text = subMeta,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = rowAlpha),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                val amountText = if (bill.kind == ScheduledBillKind.CREDIT_CARD_BILL) {
                                    "NT$${numFmt.format(bill.amount)}"
                                } else {
                                    "-NT$${numFmt.format(bill.amount)}"
                                }
                                val amountColor = when {
                                    bill.isSkipped -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                    bill.kind == ScheduledBillKind.CREDIT_CARD_BILL -> MaterialTheme.colorScheme.tertiary
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                                Text(
                                    text = amountText,
                                    style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                                    textDecoration = if (bill.isSkipped) TextDecoration.LineThrough else null,
                                    color = amountColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 將單日花費格式化為帶支出貨幣前綴 `-$` 的緊湊標籤（例如 `-$450`、`-$1250`、`-$12.5k`、`-$120k`），
 * 搭配 [TextAutoSize.StepBased] 確保在 360dp 七欄月曆格內不換行、不省略。
 */
internal fun formatCompactCalendarAmount(amount: Long): String {
    val prefix = if (amount < 0L) "+$" else "-$"
    val absVal = kotlin.math.abs(amount)
    return when {
        absVal >= 100_000L -> "$prefix${absVal / 1000}k"
        absVal >= 10_000L -> {
            val compact = String.format(Locale.US, "%.1fk", absVal / 1000.0).replace(".0k", "k")
            "$prefix$compact"
        }
        else -> "$prefix$absVal"
    }
}

private fun buildSampleCalendarCells(): List<DailyCalendarCell> = (1..28).map { d ->
    DailyCalendarCell(
        dateIso = "2026-12-${d.toString().padStart(2, '0')}",
        dayOfMonth = d,
        inSelectedMonth = true,
        isToday = d == 27,
        expenseTotal = when (d) {
            3, 9, 15, 21, 27 -> 450L
            12 -> 1_250L
            18 -> 12_500L
            else -> 0L
        },
        incomeTotal = if (d == 5) 50_000L else 0L,
        transferCount = if (d == 10) 1 else 0
    )
}

@Preview(name = "Calendar EN", locale = "en", showBackground = true, widthDp = 360)
@Composable
private fun DailyExpenseCalendarPreviewEn() {
    InstallmentLedgerTheme {
        DailyExpenseCalendarView(
            calendarCells = buildSampleCalendarCells(),
            selectedDateIso = "2026-12-27",
            dayGroups = emptyList(),
            accounts = emptyList(),
            suggestedDailyAllowance = 600L,
            isEnglish = true,
            onSelectDate = {},
            onAddForDate = {},
            onEditExpense = {},
            onEditTransfer = {}
        )
    }
}

@Preview(name = "Calendar ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 360)
@Composable
private fun DailyExpenseCalendarPreviewZh() {
    InstallmentLedgerTheme {
        DailyExpenseCalendarView(
            calendarCells = buildSampleCalendarCells(),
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
