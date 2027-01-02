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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.model.AccountBalanceSummary
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.time.YearMonth
import java.util.Locale

/**
 * 檔案層級：UI / 單張信用卡當月刷卡明細與待繳／已繳追蹤面板（ModalBottomSheet）
 * 套用模式：Stateless Composite Sheet + State Hoisting
 * 原生 API：Material 3 ModalBottomSheet、M3 Expressive Cards & Badges
 *
 * 為什麼這樣設計（Why）：
 * 1. 使用者點選帳戶頁任一張銀行信用卡時，直接在原位展開該卡專屬明細面板：
 *    一眼區分「待繳卡費」、「本月刷卡總額」與「已繳清金額」，不需跳頁即可逐筆檢視或點開微調。
 * 2. 提供「記一筆繳卡費」一鍵帶入轉帳對象與待繳金額，並可跳轉至明細頁完整篩選。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreditCardAccountDetailSheet(
    summary: AccountBalanceSummary,
    matchedBankSetting: BankSetting?,
    selectedMonth: YearMonth,
    monthExpenses: List<DailyExpense>,
    isEnglish: Boolean,
    onEditExpense: (DailyExpense) -> Unit,
    onPayCardBill: (AccountBalanceSummary) -> Unit,
    onImportPdfStatement: () -> Unit,
    onViewAllInLedger: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberCompatModalBottomSheetState(skipPartiallyExpanded = true, confirmValueChange = { true })
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentWindowInsets = { androidx.compose.foundation.layout.WindowInsets(0) },
        modifier = Modifier.testTag("credit_card_detail_sheet")
    ) {
        CreditCardAccountDetailContent(
            summary = summary,
            matchedBankSetting = matchedBankSetting,
            selectedMonth = selectedMonth,
            monthExpenses = monthExpenses,
            isEnglish = isEnglish,
            onEditExpense = onEditExpense,
            onPayCardBill = onPayCardBill,
            onImportPdfStatement = onImportPdfStatement,
            onViewAllInLedger = onViewAllInLedger,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CreditCardAccountDetailContent(
    summary: AccountBalanceSummary,
    matchedBankSetting: BankSetting?,
    selectedMonth: YearMonth,
    monthExpenses: List<DailyExpense>,
    isEnglish: Boolean,
    onEditExpense: (DailyExpense) -> Unit,
    onPayCardBill: (AccountBalanceSummary) -> Unit,
    onImportPdfStatement: () -> Unit,
    onViewAllInLedger: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val semanticColors = MaterialTheme.semanticColors
    val acct = summary.account

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 頂部標題列
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.tertiaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.CreditCard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.card_detail_sheet_title_fmt, acct.name),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = buildList {
                    add(DailyExpenseEngine.formatYearMonth(selectedMonth))
                    if (acct.linkedBankName.isNotBlank() && !acct.name.contains(acct.linkedBankName, ignoreCase = true)) {
                        add(acct.linkedBankName)
                    }
                    if (matchedBankSetting != null) {
                        add(
                            stringResource(
                                R.string.accounts_card_cycle_fmt,
                                matchedBankSetting.statementClosingDay,
                                matchedBankSetting.paymentDueDay
                            )
                        )
                    }
                }.joinToString(" · ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ExpressiveIconButton(
                onClick = onDismiss,
                icon = Icons.Default.Close,
                contentDescription = stringResource(R.string.action_close),
                style = ExpressiveIconButtonStyle.STANDARD,
                modifier = Modifier.testTag("card_detail_close_btn")
            )
        }

        // 2. 三欄金額摘要：待繳卡費 / 本月刷卡 / 已繳清
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CardMetricTile(
                label = stringResource(R.string.card_detail_unpaid),
                value = DailyExpenseEngine.formatSignedTwd(summary.currentBalance),
                valueColor = when {
                    summary.currentBalance > 0L -> MaterialTheme.colorScheme.error
                    summary.currentBalance < 0L -> semanticColors.paidOff
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("card_detail_unpaid_metric")
            )
            CardMetricTile(
                label = stringResource(R.string.card_detail_month_spend),
                value = DailyExpenseEngine.formatSignedTwd(summary.monthExpenseTotal),
                valueColor = if (summary.monthExpenseTotal < 0L) {
                    semanticColors.paidOff
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f)
            )
            CardMetricTile(
                label = stringResource(R.string.card_detail_settled_total),
                value = DailyExpenseEngine.formatSignedTwd(summary.monthSettledExpenseTotal),
                valueColor = semanticColors.paidOff,
                modifier = Modifier.weight(1f)
            )
        }

        // 3. 快捷操作列：記一筆繳卡費 + 在明細頁查看全部
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ExpressiveButton(
                onClick = { onPayCardBill(summary) },
                variant = ExpressiveButtonVariant.TONAL,
                size = ExpressiveButtonSize.SMALL,
                hasStartIcon = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("card_detail_pay_btn")
            ) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.card_detail_action_pay_bill),
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ExpressiveButton(
                onClick = { onViewAllInLedger(acct.id) },
                variant = ExpressiveButtonVariant.OUTLINED,
                size = ExpressiveButtonSize.SMALL,
                hasStartIcon = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("card_detail_filter_btn")
            ) {
                Icon(Icons.Default.FilterList, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.card_detail_action_full_filter),
                    maxLines = 2,
                    textAlign = TextAlign.Center,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        // 4. 當月該卡刷卡明細清單
        if (monthExpenses.isEmpty()) {
            ExpressiveSurfacePanel(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.card_detail_empty_month),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            ExpressiveSurfacePanel(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
            ) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_detail_expense_list")
                ) {
                    items(monthExpenses, key = { it.id }) { exp ->
                        val catColor = dailyCategoryAccentColor(exp.category)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onEditExpense(exp) }
                                .padding(horizontal = 4.dp, vertical = 10.dp)
                                .testTag("card_detail_exp_${exp.id}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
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
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (exp.isRebateOrRefund) {
                                        ExpressiveBadge(
                                            text = stringResource(R.string.daily_rebate_badge),
                                            containerColor = semanticColors.paidOffContainer,
                                            contentColor = semanticColors.onPaidOffContainer,
                                            horizontalPadding = 6.dp,
                                            verticalPadding = 2.dp,
                                            textStyle = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                    ExpressiveBadge(
                                        text = stringResource(
                                            if (exp.cardBillSettled) {
                                                R.string.card_detail_badge_settled
                                            } else {
                                                R.string.card_detail_badge_unpaid
                                            }
                                        ),
                                        containerColor = if (exp.cardBillSettled) {
                                            semanticColors.paidOffContainer
                                        } else {
                                            MaterialTheme.colorScheme.errorContainer
                                        },
                                        contentColor = if (exp.cardBillSettled) {
                                            semanticColors.onPaidOffContainer
                                        } else {
                                            MaterialTheme.colorScheme.onErrorContainer
                                        },
                                        horizontalPadding = 6.dp,
                                        verticalPadding = 2.dp,
                                        textStyle = MaterialTheme.typography.labelSmall
                                    )
                                }
                                val sub = buildList {
                                    add(exp.expenseDate)
                                    if (exp.subcategory.isNotBlank()) add(exp.subcategory)
                                    exp.tags.take(2).forEach { add("#$it") }
                                    if (exp.notes.isNotBlank()) add(exp.notes)
                                }.joinToString(" · ")
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = if (exp.isRebateOrRefund) {
                                    "+NT$${numFmt.format(-exp.amount)}"
                                } else {
                                    "-NT$${numFmt.format(exp.amount)}"
                                },
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                fontWeight = FontWeight.SemiBold,
                                color = if (exp.isRebateOrRefund) {
                                    semanticColors.paidOff
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                        if (exp.id != monthExpenses.last().id) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun CardMetricTile(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Preview(name = "Card Detail EN", locale = "en", showBackground = true)
@Preview(name = "Card Detail ZH-TW", locale = "zh-rTW", showBackground = true)
@Composable
private fun CreditCardDetailPreview() {
    InstallmentLedgerTheme {
        val card = BookkeepingAccount(
            id = "acc_card_cathay",
            name = "國泰世華信用卡",
            type = BookkeepingAccountType.CREDIT_CARD,
            linkedBankName = "國泰世華"
        )
        CreditCardAccountDetailContent(
            summary = AccountBalanceSummary(
                account = card,
                currentBalance = 1850L,
                monthExpenseTotal = 3050L,
                monthSettledExpenseTotal = 1200L,
                monthUnsettledExpenseTotal = 1850L
            ),
            matchedBankSetting = BankSetting(id = "bank_preview", bankName = "國泰世華", statementClosingDay = 15, paymentDueDay = 5),
            selectedMonth = YearMonth.of(2026, 5),
            monthExpenses = listOf(
                DailyExpense(
                    id = "d1",
                    title = "誠品生活",
                    amount = 1850L,
                    category = DailyExpenseCategory.SHOPPING.name,
                    subcategory = "日用品",
                    paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                    bankName = "國泰世華",
                    accountId = card.id,
                    tags = listOf("五月採購"),
                    expenseDate = "2026-05-12",
                    cardBillSettled = false
                ),
                DailyExpense(
                    id = "d2",
                    title = "高鐵票",
                    amount = 1200L,
                    category = DailyExpenseCategory.TRANSPORT.name,
                    paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                    bankName = "國泰世華",
                    accountId = card.id,
                    expenseDate = "2026-05-02",
                    cardBillSettled = true
                )
            ),
            isEnglish = false,
            onEditExpense = {},
            onPayCardBill = {},
            onImportPdfStatement = {},
            onViewAllInLedger = {},
            onDismiss = {}
        )
    }
}
