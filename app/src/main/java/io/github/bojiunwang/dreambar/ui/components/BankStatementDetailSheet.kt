package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
import io.github.bojiunwang.dreambar.domain.model.BankSummaryRow
import io.github.bojiunwang.dreambar.domain.model.CharityDonationComputedItem
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.MortgageScheduleSummary
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.util.Locale

/**
 * 檔案層級：UI / 總覽「各銀行本期帳單」關聯項目明細抽屜（ModalBottomSheet）
 * 套用模式：Stateless Composite Sheet（State Hoisting）+ Single Source of Truth
 * 原生 API：Material 3 ModalBottomSheet、Edge-to-Edge `navigationBarsPadding()`
 *
 * 為什麼這樣設計（Why）：
 * 1. 直接讀取 `FinancialSummaryCalculator` 產出的 `BankSummaryRow` 內附關聯清單
 *    （分期、當期刷卡小帳、併入房貸、併入愛心定期扣款），不於 UI 層重寫篩選條件，
 *    確保明細筆數與金額加總與總覽卡片 100% 一致（含跨月結帳週期、銀行別名與手動帳單期別）。
 * 2. 抽屜內所有項目點擊直接回調至既有編輯表單或對應分頁；使用者調整金額或更改帳單期別後，
 *    外層依 `bankName` 動態查找最新 `BankSummaryRow`，畫面立即同步更新無須重新開啟。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankStatementDetailSheet(
    row: BankSummaryRow,
    isEnglish: Boolean,
    includeDailyExpensesInDashboard: Boolean,
    onEditInstallment: (InstallmentItem) -> Unit,
    onEditDailyExpense: (DailyExpense) -> Unit,
    onOpenMortgage: (MortgageScheduleSummary) -> Unit,
    onOpenCharity: (CharityDonationComputedItem) -> Unit,
    onEnableDailyExpensesInDashboard: () -> Unit,
    onManageBanksClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberCompatModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { true }
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentWindowInsets = { WindowInsets(0) },
        modifier = Modifier.testTag("bank_statement_detail_sheet")
    ) {
        BankStatementDetailContent(
            row = row,
            isEnglish = isEnglish,
            includeDailyExpensesInDashboard = includeDailyExpensesInDashboard,
            onEditInstallment = onEditInstallment,
            onEditDailyExpense = onEditDailyExpense,
            onOpenMortgage = onOpenMortgage,
            onOpenCharity = onOpenCharity,
            onEnableDailyExpensesInDashboard = onEnableDailyExpensesInDashboard,
            onManageBanksClick = onManageBanksClick,
            onDismiss = onDismiss
        )
    }
}

/**
 * 可獨立預覽與單元測試的銀行本期帳單明細內容（無狀態 Composite 元件）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BankStatementDetailContent(
    row: BankSummaryRow,
    isEnglish: Boolean,
    includeDailyExpensesInDashboard: Boolean,
    onEditInstallment: (InstallmentItem) -> Unit,
    onEditDailyExpense: (DailyExpense) -> Unit,
    onOpenMortgage: (MortgageScheduleSummary) -> Unit,
    onOpenCharity: (CharityDonationComputedItem) -> Unit,
    onEnableDailyExpensesInDashboard: () -> Unit,
    onManageBanksClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val unset = stringResource(R.string.bank_day_unset)
    val installmentCategoryLabels = InstallmentCategory.entries.associateWith { stringResource(it.labelRes) }
    val hasAnyItem = row.relatedInstallments.isNotEmpty() ||
        row.relatedDailyExpenses.isNotEmpty() ||
        row.relatedMortgages.isNotEmpty() ||
        row.relatedCharities.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 標題與結帳週期摘要列
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = row.bankName.take(1).ifBlank { "🏦" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.bank_detail_sheet_title, row.bankName),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (!row.billingCycleLabel.isNullOrBlank()) {
                        stringResource(
                            R.string.bank_col_closing_due_cycle,
                            row.statementClosingDay?.toString() ?: unset,
                            row.paymentDueDay?.toString() ?: unset,
                            row.billingCycleLabel
                        )
                    } else {
                        stringResource(
                            R.string.bank_col_closing_due,
                            row.statementClosingDay?.toString() ?: unset,
                            row.paymentDueDay?.toString() ?: unset
                        )
                    },
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            ExpressiveIconButton(
                onClick = onDismiss,
                icon = Icons.Default.Close,
                contentDescription = stringResource(R.string.action_close),
                style = ExpressiveIconButtonStyle.STANDARD,
                modifier = Modifier.testTag("bank_detail_close_btn")
            )
        }

        // 2. 本期應繳與關聯項目總覽卡條
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text(
                        text = stringResource(R.string.bank_detail_monthly_due_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.84f)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = DailyExpenseEngine.formatSignedTwd(row.monthlyDue),
                        style = MaterialTheme.typography.titleLargeEmphasized.tabular(),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("bank_detail_total_due")
                    )
                }
            }

            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.weight(1f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    if (row.remainingTotal > 0L) {
                        Text(
                            text = stringResource(R.string.bank_detail_remaining_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "NT$${numFmt.format(row.remainingTotal)}",
                            style = MaterialTheme.typography.titleLargeEmphasized.tabular(),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.bank_detail_item_count_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.bank_detail_item_count_value, row.activeCount),
                            style = MaterialTheme.typography.titleLargeEmphasized.tabular(),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // 3. 分組關聯項目清單或空狀態
        if (!hasAnyItem) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bank_detail_empty_state")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccountBalance,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = stringResource(R.string.bank_detail_empty_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.bank_detail_empty_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!includeDailyExpensesInDashboard) {
                        Spacer(modifier = Modifier.height(4.dp))
                        ExpressiveButton(
                            onClick = onEnableDailyExpensesInDashboard,
                            variant = ExpressiveButtonVariant.TONAL,
                            size = ExpressiveButtonSize.SMALL,
                            modifier = Modifier.testTag("bank_detail_enable_daily_btn")
                        ) {
                            Text(stringResource(R.string.bank_detail_enable_daily_btn))
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .testTag("bank_detail_items_list"),
                contentPadding = PaddingValues(vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 3.1 信用卡分期項目
                if (row.relatedInstallments.isNotEmpty()) {
                    item(key = "section_installments") {
                        BankDetailGroupHeader(
                            icon = Icons.Default.CreditCard,
                            title = stringResource(
                                R.string.bank_detail_group_installments,
                                row.relatedInstallments.size
                            ),
                            subtotal = "NT$${numFmt.format(row.relatedInstallments.sumOf { it.currentPeriodAmount })}",
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                    items(
                        items = row.relatedInstallments,
                        key = { "inst_${it.id}" }
                    ) { item ->
                        val catLabel = InstallmentCategory.findPresetOrNull(item.category)
                            ?.let { installmentCategoryLabels[it] }
                            ?: InstallmentCategory.displayLabel(item.category, isEnglish)
                        BankDetailLineRow(
                            title = item.itemName,
                            subtitle = "$catLabel · ${
                                stringResource(
                                    R.string.ledger_period_ratio,
                                    item.remainingPeriods,
                                    item.totalPeriods
                                )
                            }",
                            badgeText = null,
                            amountText = "NT$${numFmt.format(item.currentPeriodAmount)}",
                            secondaryAmountText = stringResource(
                                R.string.ledger_remaining_amount,
                                numFmt.format(item.remainingAmount)
                            ),
                            onClick = { onEditInstallment(item) },
                            modifier = Modifier.testTag("bank_detail_installment_${item.id}")
                        )
                    }
                }

                // 3.2 本期日常刷卡消費（含正數消費、合併折抵淨額與負數現金折抵）
                if (row.relatedDailyExpenses.isNotEmpty()) {
                    item(key = "section_daily") {
                        BankDetailGroupHeader(
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            title = stringResource(
                                R.string.bank_detail_group_daily,
                                row.relatedDailyExpenses.size
                            ),
                            subtotal = DailyExpenseEngine.formatSignedTwd(
                                row.relatedDailyExpenses.sumOf { it.amount }
                            ),
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    items(
                        items = row.relatedDailyExpenses,
                        key = { "daily_${it.id}" }
                    ) { exp ->
                        val catLabel = DailyExpenseCategory.displayLabel(exp.category, isEnglish)
                        val title = exp.title.ifBlank { catLabel }
                        val subtitle = buildList {
                            add(exp.expenseDate)
                            if (exp.title.isNotBlank()) add(catLabel)
                            if (exp.notes.isNotBlank()) add(exp.notes)
                        }.joinToString(" · ")
                        val explicitCycle = FinancialSummaryCalculator.normalizeBillingCycle(exp.billingCycle)
                        val autoCycleStr = remember(exp.expenseDate, row.statementClosingDay, row.paymentDueDay) {
                            val parsedDate = DailyExpenseEngine.parseLocalDate(exp.expenseDate)
                            val closingDay = row.statementClosingDay
                            if (parsedDate != null && closingDay != null) {
                                FinancialSummaryCalculator.resolveBillingCycleForExpenseDate(
                                    closingDay = closingDay,
                                    paymentDueDay = row.paymentDueDay ?: closingDay,
                                    expenseDate = parsedDate
                                ).closingYearMonth.toString()
                            } else {
                                null
                            }
                        }
                        // 僅在明確覆寫且與自然落點期別不同（跨結帳日／手動調整）時才顯示「指定期別」徽章，避免 AI 匯入統一期別造成每列重複洗版
                        val cycleBadge = explicitCycle
                            ?.takeIf { autoCycleStr == null || it != autoCycleStr }
                            ?.let { stringResource(R.string.bank_detail_cycle_override_badge, it) }
                        val rebateBadge = if (exp.isRebateOrRefund) {
                            stringResource(R.string.daily_rebate_badge)
                        } else {
                            null
                        }
                        val displayBadge = listOfNotNull(rebateBadge, cycleBadge).joinToString(" · ").ifBlank { null }
                        BankDetailLineRow(
                            title = title,
                            subtitle = subtitle,
                            badgeText = displayBadge,
                            badgeContainerColor = if (exp.isRebateOrRefund) {
                                MaterialTheme.semanticColors.paidOffContainer
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            },
                            badgeContentColor = if (exp.isRebateOrRefund) {
                                MaterialTheme.semanticColors.onPaidOffContainer
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            },
                            amountText = DailyExpenseEngine.formatSignedTwd(exp.amount),
                            amountColor = if (exp.isRebateOrRefund) {
                                MaterialTheme.semanticColors.paidOff
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            secondaryAmountText = null,
                            onClick = { onEditDailyExpense(exp) },
                            modifier = Modifier.testTag("bank_detail_daily_${exp.id}")
                        )
                    }
                }

                // 3.3 併入的築巢房貸
                if (row.relatedMortgages.isNotEmpty()) {
                    item(key = "section_mortgages") {
                        BankDetailGroupHeader(
                            icon = Icons.Default.HomeWork,
                            title = stringResource(
                                R.string.bank_detail_group_mortgages,
                                row.relatedMortgages.size
                            ),
                            subtotal = "NT$${numFmt.format(row.relatedMortgages.sumOf { it.effectiveCurrentMonthPayment })}",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    items(
                        items = row.relatedMortgages,
                        key = { "mortgage_${it.loan.id}" }
                    ) { mortgage ->
                        BankDetailLineRow(
                            title = mortgage.loan.loanName,
                            subtitle = stringResource(
                                R.string.ledger_remaining_amount,
                                numFmt.format(mortgage.remainingPrincipal)
                            ),
                            badgeText = null,
                            amountText = "NT$${numFmt.format(mortgage.effectiveCurrentMonthPayment)}",
                            secondaryAmountText = null,
                            onClick = { onOpenMortgage(mortgage) },
                            modifier = Modifier.testTag("bank_detail_mortgage_${mortgage.loan.id}")
                        )
                    }
                }

                // 3.4 併入的定期愛心公益扣款
                if (row.relatedCharities.isNotEmpty()) {
                    item(key = "section_charities") {
                        BankDetailGroupHeader(
                            icon = Icons.Default.VolunteerActivism,
                            title = stringResource(
                                R.string.bank_detail_group_charities,
                                row.relatedCharities.size
                            ),
                            subtotal = "NT$${numFmt.format(row.relatedCharities.sumOf { it.currentMonthScheduledDue })}",
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    items(
                        items = row.relatedCharities,
                        key = { "charity_${it.donation.id}" }
                    ) { charity ->
                        val subtitle = charity.donation.notes.ifBlank {
                            stringResource(R.string.charity_dashboard_card_title)
                        }
                        BankDetailLineRow(
                            title = charity.donation.organizationName,
                            subtitle = subtitle,
                            badgeText = null,
                            amountText = "NT$${numFmt.format(charity.currentMonthScheduledDue)}",
                            secondaryAmountText = null,
                            onClick = { onOpenCharity(charity) },
                            modifier = Modifier.testTag("bank_detail_charity_${charity.donation.id}")
                        )
                    }
                }

                // 若尚未開啟日常記帳併入，於清單底部提供提示
                if (!includeDailyExpensesInDashboard) {
                    item(key = "daily_excluded_notice") {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.bank_detail_daily_excluded_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                ExpressiveButton(
                                    onClick = onEnableDailyExpensesInDashboard,
                                    variant = ExpressiveButtonVariant.TONAL,
                                    size = ExpressiveButtonSize.SMALL,
                                    modifier = Modifier.testTag("bank_detail_enable_daily_inline_btn")
                                ) {
                                    Text(stringResource(R.string.bank_detail_enable_daily_short))
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. 底部操作提示與結帳日設定捷徑
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (row.relatedInstallments.isNotEmpty() || row.relatedDailyExpenses.isNotEmpty()) {
                    stringResource(R.string.bank_detail_tap_to_edit_hint)
                } else {
                    ""
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            ExpressiveButton(
                onClick = onManageBanksClick,
                variant = ExpressiveButtonVariant.OUTLINED,
                size = ExpressiveButtonSize.SMALL,
                modifier = Modifier.testTag("bank_detail_manage_banks_btn")
            ) {
                Text(stringResource(R.string.bank_summary_manage))
            }
        }
    }
}

@Composable
private fun BankDetailGroupHeader(
    icon: ImageVector,
    title: String,
    subtotal: String,
    containerColor: Color,
    contentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(MaterialTheme.shapes.small)
                .background(containerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = subtotal,
            style = MaterialTheme.typography.labelLarge.tabular(),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun BankDetailLineRow(
    title: String,
    subtitle: String,
    badgeText: String?,
    amountText: String,
    secondaryAmountText: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    amountColor: Color = MaterialTheme.colorScheme.primary,
    badgeContainerColor: Color = MaterialTheme.colorScheme.tertiaryContainer,
    badgeContentColor: Color = MaterialTheme.colorScheme.onTertiaryContainer
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!badgeText.isNullOrBlank()) {
                        ExpressiveBadge(
                            text = badgeText,
                            containerColor = badgeContainerColor,
                            contentColor = badgeContentColor,
                            textStyle = MaterialTheme.typography.labelSmall,
                            horizontalPadding = 6.dp,
                            verticalPadding = 2.dp
                        )
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = amountText,
                    style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                    color = amountColor
                )
                if (!secondaryAmountText.isNullOrBlank()) {
                    Text(
                        text = secondaryAmountText,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Preview(name = "Bank Statement Detail - zh-TW", locale = "zh-rTW", showBackground = true)
@Composable
private fun BankStatementDetailContentPreviewZh() {
    val sampleRow = BankSummaryRow(
        bankName = "玉山銀行",
        activeCount = 5,
        monthlyDue = 4_825L,
        remainingTotal = 24_000L,
        statementClosingDay = 21,
        paymentDueDay = 6,
        billingCycleLabel = "11/22–12/21",
        relatedInstallments = listOf(
            InstallmentItem(
                id = "inst-1",
                itemName = "MacBook Air M4",
                bankName = "玉山銀行",
                totalAmount = 36_000L,
                totalPeriods = 12,
                remainingPeriods = 8,
                amountPerPeriod = 3_000L,
                billingDay = 6,
                purchaseDate = "2026-08-01",
                category = InstallmentCategory.ELECTRONICS.name
            )
        ),
        relatedDailyExpenses = listOf(
            DailyExpense(
                id = "exp-1",
                title = "全聯採買",
                amount = 1_250L,
                category = DailyExpenseCategory.GROCERIES.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-11-30",
                billingCycle = "2026-12"
            ),
            DailyExpense(
                id = "exp-2",
                title = "網購晚請款",
                amount = 650L,
                category = DailyExpenseCategory.SHOPPING.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-11-20",
                billingCycle = "2026-12"
            ),
            DailyExpense(
                id = "exp-3",
                title = "臺北大眾捷運",
                amount = 21L,
                category = DailyExpenseCategory.TRANSPORT.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-12-01",
                billingCycle = "2026-12",
                notes = "原額 NT$30 · 折抵 -NT$9"
            ),
            DailyExpense(
                id = "exp-4",
                title = "現金回饋折抵",
                amount = -96L,
                category = DailyExpenseCategory.TRANSPORT.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "玉山銀行",
                expenseDate = "2026-12-05",
                billingCycle = "2026-12"
            )
        )
    )
    InstallmentLedgerTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            BankStatementDetailContent(
                row = sampleRow,
                isEnglish = false,
                includeDailyExpensesInDashboard = true,
                onEditInstallment = {},
                onEditDailyExpense = {},
                onOpenMortgage = {},
                onOpenCharity = {},
                onEnableDailyExpensesInDashboard = {},
                onManageBanksClick = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "Bank Statement Detail - en", locale = "en", showBackground = true)
@Composable
private fun BankStatementDetailContentPreviewEn() {
    val sampleRow = BankSummaryRow(
        bankName = "E.SUN Bank",
        activeCount = 5,
        monthlyDue = 4_825L,
        remainingTotal = 24_000L,
        statementClosingDay = 21,
        paymentDueDay = 6,
        billingCycleLabel = "11/22–12/21",
        relatedInstallments = listOf(
            InstallmentItem(
                id = "inst-1",
                itemName = "MacBook Air M4",
                bankName = "E.SUN Bank",
                totalAmount = 36_000L,
                totalPeriods = 12,
                remainingPeriods = 8,
                amountPerPeriod = 3_000L,
                billingDay = 6,
                purchaseDate = "2026-08-01",
                category = InstallmentCategory.ELECTRONICS.name
            )
        ),
        relatedDailyExpenses = listOf(
            DailyExpense(
                id = "exp-1",
                title = "Grocery Run",
                amount = 1_250L,
                category = DailyExpenseCategory.GROCERIES.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "E.SUN Bank",
                expenseDate = "2026-11-30",
                billingCycle = "2026-12"
            ),
            DailyExpense(
                id = "exp-2",
                title = "Delayed Posting",
                amount = 650L,
                category = DailyExpenseCategory.SHOPPING.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "E.SUN Bank",
                expenseDate = "2026-11-20",
                billingCycle = "2026-12"
            ),
            DailyExpense(
                id = "exp-3",
                title = "Taipei MRT",
                amount = 21L,
                category = DailyExpenseCategory.TRANSPORT.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "E.SUN Bank",
                expenseDate = "2026-12-01",
                billingCycle = "2026-12",
                notes = "Orig. NT$30 · Rebate -NT$9"
            ),
            DailyExpense(
                id = "exp-4",
                title = "Cashback Rebate",
                amount = -96L,
                category = DailyExpenseCategory.TRANSPORT.name,
                paymentMethod = DailyPaymentMethod.CREDIT_CARD,
                bankName = "E.SUN Bank",
                expenseDate = "2026-12-05",
                billingCycle = "2026-12"
            )
        )
    )
    InstallmentLedgerTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            BankStatementDetailContent(
                row = sampleRow,
                isEnglish = true,
                includeDailyExpensesInDashboard = true,
                onEditInstallment = {},
                onEditDailyExpense = {},
                onOpenMortgage = {},
                onOpenCharity = {},
                onEnableDailyExpensesInDashboard = {},
                onManageBanksClick = {},
                onDismiss = {}
            )
        }
    }
}
