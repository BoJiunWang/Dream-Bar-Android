package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.ProjectedScheduledBill
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillKind
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillMonthlyOverride
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/**
 * 檔案層級：UI / 記帳自動帶入帳單「單月編輯覆寫」底部表單與共用視覺輔助
 * 套用模式：Stateless Composite Component + State Hoisting + Modal Split Pattern
 * 原生 API：Material 3 Expressive ModalBottomSheet、DatePickerDialog、ExpressiveCard / SwitchRow / SelectChip
 *
 * 為什麼這樣設計（Why）：
 * 1. 比照「固定月收入」的單月日期覆寫體驗，讓使用者點擊記帳本中自動投影的房貸、信用卡分期、愛心定期扣款
 *    或銀行信用卡帳單扣款時，可快速微調該月份的實際扣款日（含假日順延／跨月）、實際扣款金額、扣款活存帳戶、
 *    備註，或勾選「本月略過」，同時提供一鍵捷徑直達原主設定編輯表單。
 * 2. 依循專案彈窗預覽規範，將內層拆分為無 Window 包裝的 `internal fun ScheduledBillOverrideContent`，
 *    供正式 `ModalBottomSheet` 與雙語 `@Preview` 共用。
 */
@Composable
internal fun scheduledBillIcon(kind: ScheduledBillKind): ImageVector = when (kind) {
    ScheduledBillKind.MORTGAGE -> Icons.Default.Home
    ScheduledBillKind.INSTALLMENT -> Icons.Default.CreditCard
    ScheduledBillKind.CHARITY -> Icons.Default.VolunteerActivism
    ScheduledBillKind.CREDIT_CARD_BILL -> Icons.Default.AccountBalance
}

@Composable
internal fun scheduledBillKindLabel(kind: ScheduledBillKind): String = when (kind) {
    ScheduledBillKind.MORTGAGE -> stringResource(R.string.scheduled_bill_kind_mortgage)
    ScheduledBillKind.INSTALLMENT -> stringResource(R.string.scheduled_bill_kind_installment)
    ScheduledBillKind.CHARITY -> stringResource(R.string.scheduled_bill_kind_charity)
    ScheduledBillKind.CREDIT_CARD_BILL -> stringResource(R.string.scheduled_bill_kind_card_bill)
}

@Composable
internal fun scheduledBillBadgeColors(kind: ScheduledBillKind): Pair<Color, Color> = when (kind) {
    ScheduledBillKind.MORTGAGE ->
        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
    ScheduledBillKind.INSTALLMENT ->
        MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
    ScheduledBillKind.CHARITY ->
        MaterialTheme.semanticColors.paidOffContainer to MaterialTheme.semanticColors.onPaidOffContainer
    ScheduledBillKind.CREDIT_CARD_BILL ->
        MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
}

/**
 * 統一格式化自動帶入帳單在清單與月曆上的付款來源副標：
 * - 卡費扣款：`活存帳戶 → 信用卡帳戶`（或銀行名／未綁定提示）
 * - 刷卡類（分期／刷卡愛心）：優先顯示信用卡帳戶，依「銀行-卡名」慣例且不重複銀行名稱；無對應卡則顯示「銀行-未關聯信用卡」
 * - 其餘（房貸／轉帳或現金愛心）：優先顯示活存／現金帳戶，退回銀行名
 */
internal fun formatScheduledBillAccountLabel(
    bill: ProjectedScheduledBill,
    fromAccountName: String,
    toCardName: String,
    unlinkedBankLabel: String,
    unlinkedCreditCardLabel: String
): String? = when {
    bill.kind == ScheduledBillKind.CREDIT_CARD_BILL -> when {
        fromAccountName.isNotBlank() && toCardName.isNotBlank() -> "$fromAccountName → $toCardName"
        fromAccountName.isNotBlank() -> "$fromAccountName → ${bill.bankName}"
        else -> unlinkedBankLabel
    }

    bill.isViaCreditCard -> when {
        toCardName.isNotBlank() && bill.bankName.isNotBlank() &&
            !toCardName.contains(bill.bankName, ignoreCase = true) -> "${bill.bankName}-$toCardName"
        toCardName.isNotBlank() -> toCardName
        bill.bankName.isNotBlank() -> "${bill.bankName}-$unlinkedCreditCardLabel"
        else -> unlinkedCreditCardLabel
    }

    else -> fromAccountName.ifBlank { bill.bankName }.takeIf { it.isNotBlank() }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ScheduledBillOverrideSheet(
    bill: ProjectedScheduledBill,
    accounts: List<BookkeepingAccount>,
    onSaveOverride: (ProjectedScheduledBill, ScheduledBillMonthlyOverride) -> Unit,
    onResetOverride: (ProjectedScheduledBill) -> Unit,
    onOpenSourceEditor: (ProjectedScheduledBill) -> Unit,
    onDismiss: () -> Unit
) {
    var isDirty by remember { mutableStateOf(false) }

    ExpressiveAdaptiveFormSheet(
        onDismiss = onDismiss,
        isDirty = isDirty,
        sheetTestTag = "scheduled_bill_override_sheet",
        fullBleedContent = true,
        sheetHeightFraction = 0.88f,
        wideDialogHeight = 640.dp
    ) { requestDismiss ->
        ScheduledBillOverrideContent(
            bill = bill,
            accounts = accounts,
            onSaveOverride = { override ->
                onSaveOverride(bill, override)
                onDismiss()
            },
            onResetOverride = {
                onResetOverride(bill)
                onDismiss()
            },
            onOpenSourceEditor = {
                onDismiss()
                onOpenSourceEditor(bill)
            },
            onDismiss = requestDismiss,
            onDirtyChange = { isDirty = it }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ScheduledBillOverrideContent(
    bill: ProjectedScheduledBill,
    accounts: List<BookkeepingAccount>,
    onSaveOverride: (ScheduledBillMonthlyOverride) -> Unit,
    onResetOverride: () -> Unit,
    onOpenSourceEditor: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onDirtyChange: (Boolean) -> Unit = {}
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val assetAccounts = remember(accounts) {
        accounts.filter { it.active && it.type != BookkeepingAccountType.CREDIT_CARD }
    }
    val accountMap = remember(accounts) { accounts.associateBy { it.id } }

    val initialAmountStr = if (bill.isAmountOverridden) bill.amount.toString() else ""
    val initialAccountId = if (bill.isAccountOverridden) bill.paymentAccountId else ""
    var selectedDateIso by rememberSaveable(bill.overrideKey) { mutableStateOf(bill.dateIso) }
    var amountInput by rememberSaveable(bill.overrideKey) { mutableStateOf(initialAmountStr) }
    var selectedAccountId by rememberSaveable(bill.overrideKey) { mutableStateOf(initialAccountId) }
    var noteInput by rememberSaveable(bill.overrideKey) { mutableStateOf(bill.notes) }
    var skipped by rememberSaveable(bill.overrideKey) { mutableStateOf(bill.isSkipped) }
    var showDatePicker by remember { mutableStateOf(false) }

    val isDirty = selectedDateIso != bill.dateIso ||
        amountInput != initialAmountStr ||
        selectedAccountId != initialAccountId ||
        noteInput != bill.notes ||
        skipped != bill.isSkipped
    LaunchedEffect(isDirty) {
        onDirtyChange(isDirty)
    }

    val isAmountZeroOrInvalid = amountInput.isNotBlank() &&
        ((amountInput.trim().toLongOrNull() ?: 0L) <= 0L)

    val (iconBg, iconTint) = scheduledBillBadgeColors(bill.kind)
    val supportsAccountSelector = bill.kind == ScheduledBillKind.MORTGAGE ||
        bill.kind == ScheduledBillKind.CREDIT_CARD_BILL ||
        (bill.kind == ScheduledBillKind.CHARITY && !bill.isViaCreditCard)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. 標題列與歸屬月份說明（共用 ExpressiveModalHeader）
        ExpressiveModalHeader(
            title = stringResource(R.string.scheduled_bill_sheet_title),
            subtitle = stringResource(R.string.scheduled_bill_sheet_cycle_fmt, bill.cycleYearMonth),
            icon = Icons.Default.EventRepeat,
            onClose = onDismiss
        )

        // 2. 帳單摘要卡片（顯示名稱、類型徽章、系統預設金額與日期，以及卡費細項拆解）
        ExpressiveCard(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentPadding = PaddingValues(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = scheduledBillIcon(bill.kind),
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = bill.title,
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressiveBadge(
                            text = scheduledBillKindLabel(bill.kind),
                            containerColor = iconBg,
                            contentColor = iconTint,
                            horizontalPadding = 6.dp,
                            verticalPadding = 2.dp,
                            textStyle = MaterialTheme.typography.labelSmall
                        )
                        if (bill.periodIndex != null && bill.totalPeriods != null) {
                            ExpressiveBadge(
                                text = stringResource(
                                    R.string.scheduled_bill_installment_period_fmt,
                                    bill.periodIndex,
                                    bill.totalPeriods
                                ),
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                horizontalPadding = 6.dp,
                                verticalPadding = 2.dp,
                                textStyle = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    Text(
                        text = stringResource(
                            R.string.scheduled_bill_default_summary_fmt,
                            bill.defaultDateIso,
                            numFmt.format(bill.defaultAmount)
                        ),
                        style = MaterialTheme.typography.labelMedium.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (bill.kind == ScheduledBillKind.CREDIT_CARD_BILL) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.scheduled_bill_card_breakdown_title),
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (bill.cardDailyAmount != 0L) {
                        Text(
                            text = stringResource(
                                R.string.scheduled_bill_card_breakdown_daily_fmt,
                                numFmt.format(bill.cardDailyAmount)
                            ),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (bill.cardInstallmentAmount > 0L) {
                        Text(
                            text = stringResource(
                                R.string.scheduled_bill_card_breakdown_installment_fmt,
                                numFmt.format(bill.cardInstallmentAmount)
                            ),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (bill.cardCharityAmount > 0L) {
                        Text(
                            text = stringResource(
                                R.string.scheduled_bill_card_breakdown_charity_fmt,
                                numFmt.format(bill.cardCharityAmount)
                            ),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (bill.cardManualPaidAmount > 0L) {
                        Text(
                            text = stringResource(
                                R.string.scheduled_bill_card_breakdown_manual_paid_fmt,
                                numFmt.format(bill.cardManualPaidAmount)
                            ),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.semanticColors.paidOff
                        )
                    }
                    Text(
                        text = stringResource(R.string.scheduled_bill_card_non_expense_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }

        // 3. 實際扣款日期設定列（支援跨月順延／提前，並可一鍵恢復系統預設日）
        ExpressiveSurfacePanel(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.scheduled_bill_field_date_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = selectedDateIso,
                        style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (selectedDateIso != bill.defaultDateIso) {
                        ExpressiveButton(
                            onClick = { selectedDateIso = bill.defaultDateIso },
                            variant = ExpressiveButtonVariant.TEXT,
                            size = ExpressiveButtonSize.EXTRA_SMALL,
                            modifier = Modifier.testTag("scheduled_bill_reset_date_btn")
                        ) {
                            Text(stringResource(R.string.scheduled_bill_field_date_reset_action))
                        }
                    }
                    ExpressiveButton(
                        onClick = { showDatePicker = true },
                        variant = ExpressiveButtonVariant.TONAL,
                        size = ExpressiveButtonSize.EXTRA_SMALL,
                        hasStartIcon = true,
                        modifier = Modifier.testTag("scheduled_bill_pick_date_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.scheduled_bill_field_date_pick_action))
                    }
                }
            }
        }

        // 4. 本月實際扣款金額（留空自動跟隨系統預設；改用共用 ExpressiveTextField）
        ExpressiveTextField(
            value = amountInput,
            onValueChange = { raw ->
                amountInput = raw.filter { it.isDigit() }.take(10)
            },
            label = stringResource(R.string.scheduled_bill_field_amount_label),
            placeholder = stringResource(
                R.string.scheduled_bill_field_amount_placeholder_fmt,
                numFmt.format(bill.defaultAmount)
            ),
            leadingIcon = {
                Text(
                    text = "NT$",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            isError = isAmountZeroOrInvalid,
            supportingText = if (isAmountZeroOrInvalid) {
                stringResource(R.string.scheduled_bill_field_amount_zero_error)
            } else {
                null
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("scheduled_bill_amount_input")
        )

        // 5. 實際扣款活存帳戶選擇（僅房貸／卡費／非信用卡愛心扣款顯示）
        if (supportsAccountSelector && assetAccounts.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.scheduled_bill_field_account_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val defaultAcctName = accountMap[bill.defaultPaymentAccountId]?.name
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpressiveSelectChip(
                        selected = selectedAccountId.isBlank(),
                        onClick = { selectedAccountId = "" },
                        label = if (!defaultAcctName.isNullOrBlank()) {
                            "${stringResource(R.string.scheduled_bill_field_account_default)} ($defaultAcctName)"
                        } else {
                            stringResource(R.string.scheduled_bill_field_account_none)
                        },
                        modifier = Modifier.testTag("scheduled_bill_acct_default")
                    )
                    assetAccounts.forEach { acct ->
                        ExpressiveSelectChip(
                            selected = selectedAccountId == acct.id,
                            onClick = { selectedAccountId = acct.id },
                            label = acct.name,
                            modifier = Modifier.testTag("scheduled_bill_acct_${acct.id}")
                        )
                    }
                }
            }
        }

        // 6. 單月備註（改用共用 ExpressiveTextField）
        ExpressiveTextField(
            value = noteInput,
            onValueChange = { noteInput = it.take(200) },
            label = stringResource(R.string.scheduled_bill_field_note_label),
            placeholder = stringResource(R.string.scheduled_bill_field_note_placeholder),
            singleLine = false,
            minLines = 2,
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("scheduled_bill_note_input")
        )

        // 7. 本月略過開關
        ExpressiveSwitchRow(
            title = stringResource(R.string.scheduled_bill_skip_title),
            subtitle = stringResource(R.string.scheduled_bill_skip_subtitle),
            checked = skipped,
            onCheckedChange = { skipped = it },
            modifier = Modifier.testTag("scheduled_bill_skip_switch")
        )

        // 8. 前往原主設定按鈕
        val openSourceLabel = when (bill.kind) {
            ScheduledBillKind.MORTGAGE -> stringResource(R.string.scheduled_bill_open_source_mortgage)
            ScheduledBillKind.INSTALLMENT -> stringResource(R.string.scheduled_bill_open_source_installment)
            ScheduledBillKind.CHARITY -> stringResource(R.string.scheduled_bill_open_source_charity)
            ScheduledBillKind.CREDIT_CARD_BILL -> stringResource(R.string.scheduled_bill_open_source_card_bill)
        }
        ExpressiveButton(
            onClick = onOpenSourceEditor,
            variant = ExpressiveButtonVariant.OUTLINED,
            size = ExpressiveButtonSize.SMALL,
            hasStartIcon = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("scheduled_bill_open_source_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(openSourceLabel)
        }

        // 9. 底部儲存／恢復本月預設操作列
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (bill.hasAnyOverride) {
                ExpressiveButton(
                    onClick = onResetOverride,
                    variant = ExpressiveButtonVariant.TONAL,
                    size = ExpressiveButtonSize.SMALL,
                    hasStartIcon = true,
                    modifier = Modifier.testTag("scheduled_bill_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Restore,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.scheduled_bill_reset_month_action))
                }
            } else {
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier.testTag("scheduled_bill_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }

            ExpressiveButton(
                onClick = {
                    val parsedAmount = amountInput.trim().toLongOrNull()
                    val overrideAmount = parsedAmount?.takeIf { it > 0L && it != bill.defaultAmount }
                    val overrideDate = selectedDateIso.takeIf { it != bill.defaultDateIso }
                    val overrideAccount = selectedAccountId.trim().takeIf {
                        it.isNotEmpty() && it != bill.defaultPaymentAccountId
                    }
                    val overrideNote = noteInput.trim().ifEmpty { null }
                    onSaveOverride(
                        ScheduledBillMonthlyOverride(
                            overrideDateIso = overrideDate,
                            overrideAmount = overrideAmount,
                            overrideAccountId = overrideAccount,
                            overrideNote = overrideNote,
                            skipped = skipped
                        )
                    )
                },
                enabled = !isAmountZeroOrInvalid,
                variant = ExpressiveButtonVariant.FILLED,
                size = ExpressiveButtonSize.SMALL,
                modifier = Modifier
                    .weight(1f)
                    .testTag("scheduled_bill_save_button")
            ) {
                Text(stringResource(R.string.scheduled_bill_save_month_action))
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(selectedDateIso) {
            (DailyExpenseEngine.parseLocalDate(selectedDateIso) ?: LocalDate.now())
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
                .toEpochMilli()
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                ExpressiveButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                            selectedDateIso = picked.toString()
                        }
                        showDatePicker = false
                    },
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.SMALL
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                ExpressiveButton(
                    onClick = { showDatePicker = false },
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.SMALL
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

private fun sampleScheduledBill(): ProjectedScheduledBill = ProjectedScheduledBill(
    kind = ScheduledBillKind.CREDIT_CARD_BILL,
    sourceId = "玉山銀行",
    cycleYearMonth = "2026-12",
    overrideKey = "CREDIT_CARD_BILL|玉山銀行|2026-12",
    title = "玉山銀行",
    bankName = "玉山銀行",
    amount = 14850L,
    defaultAmount = 14850L,
    dateIso = "2026-12-22",
    defaultDateIso = "2026-12-22",
    paymentAccountId = "acct_esun_bank",
    defaultPaymentAccountId = "acct_esun_bank",
    targetCreditCardAccountId = "acct_esun_card",
    cardDailyAmount = 8850L,
    cardInstallmentAmount = 5000L,
    cardCharityAmount = 1000L,
    cardManualPaidAmount = 0L
)

private fun sampleMortgageScheduledBill(): ProjectedScheduledBill = ProjectedScheduledBill(
    kind = ScheduledBillKind.MORTGAGE,
    sourceId = "loan_home",
    cycleYearMonth = "2026-12",
    overrideKey = "MORTGAGE|loan_home|2026-12",
    title = "溫馨小窩房貸",
    bankName = "玉山銀行",
    amount = 25000L,
    defaultAmount = 25000L,
    dateIso = "2026-12-15",
    defaultDateIso = "2026-12-15",
    paymentAccountId = "acct_esun_bank",
    defaultPaymentAccountId = "acct_esun_bank",
    periodIndex = 12,
    totalPeriods = 360
)

private fun sampleOverrideAccounts(): List<BookkeepingAccount> = listOf(
    BookkeepingAccount(
        id = "acct_esun_bank",
        name = "玉山活存",
        type = BookkeepingAccountType.BANK,
        linkedBankName = "玉山銀行",
        initialBalance = 120000L
    ),
    BookkeepingAccount(
        id = "acct_cathay_bank",
        name = "國泰薪轉",
        type = BookkeepingAccountType.BANK,
        linkedBankName = "國泰世華",
        initialBalance = 85000L
    )
)

@Preview(showBackground = true, locale = "zh-rTW", widthDp = 412)
@Composable
private fun ScheduledBillOverridePreviewZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            ScheduledBillOverrideContent(
                bill = sampleScheduledBill(),
                accounts = sampleOverrideAccounts(),
                onSaveOverride = {},
                onResetOverride = {},
                onOpenSourceEditor = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(showBackground = true, locale = "en", widthDp = 412)
@Composable
private fun ScheduledBillOverridePreviewEn() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            ScheduledBillOverrideContent(
                bill = sampleScheduledBill(),
                accounts = sampleOverrideAccounts(),
                onSaveOverride = {},
                onResetOverride = {},
                onOpenSourceEditor = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(showBackground = true, locale = "zh-rTW", widthDp = 412)
@Composable
private fun ScheduledBillOverridePreviewZhDark() {
    InstallmentLedgerTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            ScheduledBillOverrideContent(
                bill = sampleScheduledBill(),
                accounts = sampleOverrideAccounts(),
                onSaveOverride = {},
                onResetOverride = {},
                onOpenSourceEditor = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(showBackground = true, locale = "en", widthDp = 412)
@Composable
private fun ScheduledBillOverridePreviewEnDark() {
    InstallmentLedgerTheme(themeMode = ThemeMode.DARK, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            ScheduledBillOverrideContent(
                bill = sampleScheduledBill(),
                accounts = sampleOverrideAccounts(),
                onSaveOverride = {},
                onResetOverride = {},
                onOpenSourceEditor = {},
                onDismiss = {}
            )
        }
    }
}

@Preview(showBackground = true, locale = "zh-rTW", widthDp = 412)
@Composable
private fun ScheduledBillOverrideMortgagePreviewZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            ScheduledBillOverrideContent(
                bill = sampleMortgageScheduledBill(),
                accounts = sampleOverrideAccounts(),
                onSaveOverride = {},
                onResetOverride = {},
                onOpenSourceEditor = {},
                onDismiss = {}
            )
        }
    }
}
