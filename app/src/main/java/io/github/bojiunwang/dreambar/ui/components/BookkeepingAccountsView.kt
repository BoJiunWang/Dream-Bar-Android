package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.AccountBalanceSummary
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.util.Locale

/**
 * 檔案層級：UI / 多帳戶即時餘額與淨資產總覽視圖（獨立記帳「帳戶」分頁）
 * 套用模式：Stateless Composite Component + State Hoisting
 * 原生 API：M3 Expressive Cards、ExpressiveButton、ExpressiveIconButton
 *
 * 為什麼這樣設計（Why）：
 * 提供 CWMoney 等級的多帳戶管理視野：頂部即時呈現「總淨資產 = 資產總計 − 信用卡待繳」，
 * 並以一鍵「記轉帳」與「新增帳戶」串連所有帳戶卡片；點選任一帳戶卡片可直接篩選該帳戶的消費明細。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun BookkeepingAccountsView(
    totalNetAssets: Long,
    totalAssetBalance: Long,
    totalCreditCardDebt: Long,
    accountSummaries: List<AccountBalanceSummary>,
    bankSettings: List<BankSetting> = emptyList(),
    isEnglish: Boolean,
    onOpenTransfer: () -> Unit,
    onOpenAddAccount: () -> Unit,
    onEditAccount: (BookkeepingAccount) -> Unit,
    onFilterByAccount: (String) -> Unit,
    onOpenCardDetail: (AccountBalanceSummary) -> Unit = { onFilterByAccount(it.account.id) },
    onPayCardBill: (AccountBalanceSummary) -> Unit = { onOpenTransfer() },
    onImportPdfStatement: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val semanticColors = MaterialTheme.semanticColors
    val creditCardSummaries = remember(accountSummaries) {
        accountSummaries.filter { it.account.type == BookkeepingAccountType.CREDIT_CARD }
    }
    val assetSummaries = remember(accountSummaries) {
        accountSummaries.filter { it.account.type != BookkeepingAccountType.CREDIT_CARD }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bookkeeping_accounts_view"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. 淨資產總覽主卡 + 記轉帳／新增帳戶快鍵
        ExpressiveCard(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentPadding = PaddingValues(18.dp),
            modifier = Modifier.testTag("accounts_net_worth_card")
        ) {
            Text(
                text = stringResource(R.string.accounts_net_worth_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formatSignedCurrency(totalNetAssets, numFmt),
                style = MaterialTheme.typography.headlineMediumEmphasized.tabular(),
                color = if (totalNetAssets >= 0L) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("accounts_net_worth_amount")
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressiveSurfacePanel(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.accounts_assets_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = DailyExpenseEngine.formatSignedTwd(totalAssetBalance),
                        style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                        color = semanticColors.paidOff,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ExpressiveSurfacePanel(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = stringResource(R.string.accounts_credit_debt_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "NT$${numFmt.format(totalCreditCardDebt)}",
                        style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                        color = if (totalCreditCardDebt > 0L) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExpressiveButton(
                    onClick = onOpenTransfer,
                    variant = ExpressiveButtonVariant.TONAL,
                    size = ExpressiveButtonSize.SMALL,
                    hasStartIcon = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("accounts_transfer_btn")
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.accounts_action_transfer))
                }
                ExpressiveButton(
                    onClick = onOpenAddAccount,
                    variant = ExpressiveButtonVariant.OUTLINED,
                    size = ExpressiveButtonSize.SMALL,
                    hasStartIcon = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("accounts_add_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.accounts_action_add))
                }
            }
        }

        // 2. 信用卡帳單專區（依銀行顯示待繳卡費、結帳／繳款日、本月刷卡與一鍵繳卡費／點開明細）
        if (creditCardSummaries.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.CreditCard,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.accounts_section_credit_cards),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            creditCardSummaries.forEach { summary ->
                val acct = summary.account
                val matchedBank = remember(acct.linkedBankName, acct.name, bankSettings) {
                    val lookup = acct.linkedBankName.ifBlank { acct.name }
                    StatementReconciliationEngine.matchExistingBank(lookup, bankSettings)
                }
                ExpressiveCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    onClick = { onOpenCardDetail(summary) },
                    modifier = Modifier.testTag("account_card_${acct.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.tertiaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = bookkeepingAccountIcon(acct.type),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = acct.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (acct.linkedBankName.isNotBlank() && !acct.name.contains(acct.linkedBankName, ignoreCase = true)) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ExpressiveBadge(
                                        text = acct.linkedBankName,
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        horizontalPadding = 6.dp,
                                        verticalPadding = 2.dp,
                                        textStyle = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                            if (matchedBank != null) {
                                Text(
                                    text = stringResource(
                                        R.string.accounts_card_cycle_fmt,
                                        matchedBank.statementClosingDay,
                                        matchedBank.paymentDueDay
                                    ),
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val spendLine = buildString {
                                append(
                                    stringResource(
                                        R.string.accounts_card_month_spend_fmt,
                                        numFmt.format(summary.monthExpenseTotal)
                                    )
                                )
                                if (summary.monthSettledExpenseTotal > 0L) {
                                    append(" · ")
                                    append(
                                        stringResource(
                                            R.string.accounts_card_settled_fmt,
                                            numFmt.format(summary.monthSettledExpenseTotal)
                                        )
                                    )
                                }
                            }
                            Text(
                                text = spendLine,
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.accounts_unpaid_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = DailyExpenseEngine.formatSignedTwd(summary.currentBalance),
                                style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                                color = when {
                                    summary.currentBalance > 0L -> MaterialTheme.colorScheme.error
                                    summary.currentBalance < 0L -> semanticColors.paidOff
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                        ExpressiveIconButton(
                            onClick = { onEditAccount(acct) },
                            icon = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.ledger_edit),
                            style = ExpressiveIconButtonStyle.STANDARD,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("account_edit_${acct.id}")
                        )
                    }
                    if (summary.currentBalance > 0L) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            ExpressiveButton(
                                onClick = { onPayCardBill(summary) },
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.EXTRA_SMALL,
                                hasStartIcon = true,
                                modifier = Modifier.testTag("account_pay_card_${acct.id}")
                            ) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.accounts_card_action_pay))
                            }
                        }
                    }
                }
            }
        }

        // 3. 一般資產帳戶卡片（點擊即篩選明細，右側筆圖示編輯）
        if (assetSummaries.isNotEmpty()) {
            Text(
                text = stringResource(R.string.accounts_section_assets),
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = MaterialTheme.colorScheme.onSurface
            )
            assetSummaries.forEach { summary ->
                val acct = summary.account
                ExpressiveCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                    onClick = { onFilterByAccount(acct.id) },
                    modifier = Modifier.testTag("account_card_${acct.id}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = bookkeepingAccountIcon(acct.type),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = acct.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ExpressiveBadge(
                                    text = stringResource(acct.type.labelRes),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    horizontalPadding = 6.dp,
                                    verticalPadding = 2.dp,
                                    textStyle = MaterialTheme.typography.labelSmall
                                )
                                if (acct.linkedBankName.isNotBlank() &&
                                    !acct.name.contains(acct.linkedBankName, ignoreCase = true)
                                ) {
                                    ExpressiveBadge(
                                        text = acct.linkedBankName,
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                        horizontalPadding = 6.dp,
                                        verticalPadding = 2.dp,
                                        textStyle = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.testTag("account_bank_badge_${acct.id}")
                                    )
                                }
                            }
                            Text(
                                text = stringResource(
                                    R.string.accounts_month_flow_fmt,
                                    numFmt.format(summary.monthIncomeTotal + summary.monthTransferInTotal),
                                    numFmt.format(summary.monthExpenseTotal + summary.monthTransferOutTotal + summary.monthFeeTotal)
                                ),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = stringResource(R.string.accounts_balance_label),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = DailyExpenseEngine.formatSignedTwd(summary.currentBalance),
                                style = MaterialTheme.typography.titleSmallEmphasized.tabular(),
                                color = if (summary.currentBalance < 0L) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                        ExpressiveIconButton(
                            onClick = { onEditAccount(acct) },
                            icon = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.ledger_edit),
                            style = ExpressiveIconButtonStyle.STANDARD,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("account_edit_${acct.id}")
                        )
                    }
                }
            }
        }
    }
}

private fun formatSignedCurrency(amount: Long, numFmt: NumberFormat): String =
    if (amount < 0L) "-NT$${numFmt.format(-amount)}" else "NT$${numFmt.format(amount)}"

@Preview(name = "Accounts EN", locale = "en", showBackground = true, widthDp = 412)
@Composable
private fun BookkeepingAccountsPreviewEn() {
    InstallmentLedgerTheme {
        val accounts = listOf(
            BookkeepingAccount(
                id = "c-cube",
                name = "CUBE Rewards Card",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "Cathay United Bank"
            ),
            BookkeepingAccount(
                id = "w-linepay",
                name = "LINE Pay",
                type = BookkeepingAccountType.E_WALLET,
                linkedBankName = "E.SUN Bank"
            ),
            BookkeepingAccount(
                id = "b-salary",
                name = "Salary Savings",
                type = BookkeepingAccountType.BANK,
                linkedBankName = "CTBC Bank"
            )
        )
        BookkeepingAccountsView(
            totalNetAssets = 85_000L,
            totalAssetBalance = 92_000L,
            totalCreditCardDebt = 7_000L,
            accountSummaries = accounts.mapIndexed { idx, acct ->
                AccountBalanceSummary(account = acct, currentBalance = if (idx == 0) 7_000L else 46_000L)
            },
            isEnglish = true,
            onOpenTransfer = {},
            onOpenAddAccount = {},
            onEditAccount = {},
            onFilterByAccount = {}
        )
    }
}

@Preview(name = "Accounts ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 412)
@Composable
private fun BookkeepingAccountsPreviewZh() {
    InstallmentLedgerTheme {
        val accounts = listOf(
            BookkeepingAccount(
                id = "c-cube",
                name = "CUBE 信用卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "國泰世華"
            ),
            BookkeepingAccount(
                id = "w-linepay",
                name = "LINE Pay",
                type = BookkeepingAccountType.E_WALLET,
                linkedBankName = "玉山銀行"
            ),
            BookkeepingAccount(
                id = "b-salary",
                name = "薪轉活存",
                type = BookkeepingAccountType.BANK,
                linkedBankName = "中國信託"
            )
        )
        BookkeepingAccountsView(
            totalNetAssets = 85_000L,
            totalAssetBalance = 92_000L,
            totalCreditCardDebt = 7_000L,
            accountSummaries = accounts.mapIndexed { idx, acct ->
                AccountBalanceSummary(account = acct, currentBalance = if (idx == 0) 7_000L else 46_000L)
            },
            isEnglish = false,
            onOpenTransfer = {},
            onOpenAddAccount = {},
            onEditAccount = {},
            onFilterByAccount = {}
        )
    }
}
