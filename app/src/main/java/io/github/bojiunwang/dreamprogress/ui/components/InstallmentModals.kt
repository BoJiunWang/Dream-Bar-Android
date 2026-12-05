package io.github.bojiunwang.dreamprogress.ui.components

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bojiunwang.dreamprogress.R
import io.github.bojiunwang.dreamprogress.domain.model.BankSetting
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentCategory
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentItem
import io.github.bojiunwang.dreamprogress.ui.theme.monoNumericStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 檔案層級：UI / 新增編輯分期與銀行設定表單彈窗（完全共用 M3 Expressive 元件庫）
 * 套用模式：Controlled Form Composable（State Hoisting + 邊界驗證對齊 Firestore Rules）
 *
 * 為什麼這樣設計（Why）：
 * 全彈窗統一採用共用 `ExpressiveDialogSurface`、`ExpressiveTextField`、`ExpressiveSelectChipRow`
 * （讓「新增分期」與「銀行資訊與結帳日」的銀行快選樣式在明亮／深色模式下 100% 一致且清晰）、
 * `ExpressiveConnectedButtonGroup(onElevatedSurface = true)`、`ExpressiveSwitchRow` 與
 * `ExpressiveInlineDeleteAction`，徹底消除重複樣式定義。
 */
private val DEFAULT_TW_BANKS = listOf(
    "玉山銀行", "國泰世華", "中國信託", "台新銀行",
    "台北富邦", "永豐銀行", "聯邦銀行", "星展銀行"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InstallmentFormDialog(
    initialItem: InstallmentItem?,
    existingBanks: List<String>,
    bankSettings: List<BankSetting>,
    customCategories: List<String>,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onSave: (InstallmentItem, Boolean) -> Unit
) {
    val isNew = initialItem == null
    val todayStr = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) }

    var itemName by remember(initialItem) { mutableStateOf(initialItem?.itemName ?: "") }
    var bankName by remember(initialItem) { mutableStateOf(initialItem?.bankName ?: "") }
    var totalAmountText by remember(initialItem) {
        mutableStateOf(initialItem?.totalAmount?.toString() ?: "")
    }
    var totalPeriodsText by remember(initialItem) {
        mutableStateOf(initialItem?.totalPeriods?.toString() ?: "12")
    }
    var remainingPeriodsText by remember(initialItem) {
        mutableStateOf(initialItem?.remainingPeriods?.toString() ?: "12")
    }
    var perPeriodText by remember(initialItem) {
        mutableStateOf(initialItem?.amountPerPeriod?.toString() ?: "")
    }
    var billingDayText by remember(initialItem) {
        mutableStateOf(initialItem?.billingDay?.toString() ?: "15")
    }
    var purchaseDate by remember(initialItem) {
        mutableStateOf(initialItem?.purchaseDate ?: todayStr)
    }
    var categoryText by remember(initialItem, isEnglish) {
        mutableStateOf(
            InstallmentCategory.displayLabel(
                initialItem?.category ?: InstallmentCategory.ELECTRONICS.name,
                isEnglish = isEnglish
            )
        )
    }
    var notes by remember(initialItem) { mutableStateOf(initialItem?.notes ?: "") }
    var reminderEnabled by remember(initialItem) {
        mutableStateOf(initialItem?.reminderEnabled ?: true)
    }
    var validationError by remember { mutableStateOf(false) }
    var showPurchaseDatePicker by remember { mutableStateOf(false) }

    val quickBanks = remember(existingBanks) {
        (existingBanks + DEFAULT_TW_BANKS).distinct().take(8)
    }
    val quickCategories = remember(customCategories, isEnglish) {
        val builtins = InstallmentCategory.entries.map { if (isEnglish) it.enLabel else it.zhLabel }
        val seen = LinkedHashSet<String>()
        buildList {
            (customCategories + builtins).forEach { label ->
                val clean = label.trim()
                if (clean.isNotEmpty() && seen.add(clean.lowercase())) {
                    add(clean)
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveDialogSurface(
            modifier = Modifier
                .padding(16.dp)
                .heightIn(max = 690.dp)
        ) {
            Text(
                text = stringResource(
                    if (isNew) R.string.modal_add_installment else R.string.modal_edit_installment
                ),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(14.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveTextField(
                    value = itemName,
                    onValueChange = { itemName = it; validationError = false },
                    label = stringResource(R.string.field_item_name),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_item_name")
                )

                ExpressiveTextField(
                    value = bankName,
                    onValueChange = { input ->
                        bankName = input
                        validationError = false
                        if (isNew) {
                            bankSettings.firstOrNull {
                                it.bankName.trim().equals(input.trim(), ignoreCase = true)
                            }?.let { matched ->
                                billingDayText = matched.statementClosingDay.toString()
                            }
                        }
                    },
                    label = stringResource(R.string.field_bank_name),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_bank_name")
                )

                // 統一共用 M3 Expressive 高辨識度銀行快選列（與「銀行資訊與結帳日」100% 一致）
                ExpressiveSelectChipRow(
                    items = quickBanks,
                    isSelected = { bank -> bankName.trim().equals(bank.trim(), ignoreCase = true) },
                    labelProvider = { it },
                    onItemClick = { bank ->
                        bankName = bank
                        validationError = false
                        if (isNew) {
                            bankSettings.firstOrNull {
                                it.bankName.trim().equals(bank.trim(), ignoreCase = true)
                            }?.let { matched ->
                                billingDayText = matched.statementClosingDay.toString()
                            }
                        }
                    }
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExpressiveTextField(
                        value = totalAmountText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() }
                            totalAmountText = clean
                            validationError = false
                            val amt = clean.toLongOrNull()
                            val tp = totalPeriodsText.toIntOrNull()
                            if (amt != null && tp != null && tp > 0) {
                                perPeriodText = ((amt + tp / 2) / tp).toString()
                            }
                        },
                        label = stringResource(R.string.field_total_amount),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = monoNumericStyle(15f),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_total_amount")
                    )
                    ExpressiveTextField(
                        value = perPeriodText,
                        onValueChange = { perPeriodText = it.filter { c -> c.isDigit() } },
                        label = stringResource(R.string.field_amount_per_period),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = monoNumericStyle(15f),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExpressiveTextField(
                        value = totalPeriodsText,
                        onValueChange = { raw ->
                            val clean = raw.filter { it.isDigit() }
                            totalPeriodsText = clean
                            if (isNew) remainingPeriodsText = clean
                            val amt = totalAmountText.toLongOrNull()
                            val tp = clean.toIntOrNull()
                            if (amt != null && tp != null && tp > 0) {
                                perPeriodText = ((amt + tp / 2) / tp).toString()
                            }
                        },
                        label = stringResource(R.string.field_total_periods),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = monoNumericStyle(15f),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("input_total_periods")
                    )
                    ExpressiveTextField(
                        value = remainingPeriodsText,
                        onValueChange = { remainingPeriodsText = it.filter { c -> c.isDigit() } },
                        label = stringResource(R.string.field_remaining_periods),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = monoNumericStyle(15f),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExpressiveTextField(
                        value = billingDayText,
                        onValueChange = { billingDayText = it.filter { c -> c.isDigit() }.take(2) },
                        label = stringResource(R.string.field_billing_day),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = monoNumericStyle(15f),
                        modifier = Modifier.weight(1f)
                    )
                    Box(modifier = Modifier.weight(1.3f)) {
                        ExpressiveTextField(
                            value = purchaseDate,
                            onValueChange = {},
                            label = stringResource(R.string.field_purchase_date),
                            readOnly = true,
                            textStyle = monoNumericStyle(14f),
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = stringResource(R.string.field_purchase_date),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        // 透明覆蓋層攔截整個欄位點擊，確保點選日期文字或圖示皆直接開啟 M3 DatePicker
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(
                                    role = Role.Button,
                                    onClick = { showPurchaseDatePicker = true }
                                )
                                .testTag("input_purchase_date")
                        )
                    }
                }

                ExpressiveTextField(
                    value = categoryText,
                    onValueChange = { categoryText = it.take(40) },
                    label = stringResource(R.string.field_category),
                    placeholder = stringResource(R.string.field_category_hint),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_category")
                )
                // 統一共用 M3 Expressive 高辨識度快選列（自訂分類優先 + 7 種內建分類）
                ExpressiveSelectChipRow(
                    items = quickCategories,
                    isSelected = { label -> InstallmentCategory.isSameCategory(categoryText, label) },
                    labelProvider = { it },
                    onItemClick = { label -> categoryText = label }
                )

                ExpressiveTextField(
                    value = notes,
                    onValueChange = { notes = it.take(500) },
                    label = stringResource(R.string.field_notes),
                    singleLine = false,
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                ExpressiveSwitchRow(
                    title = stringResource(R.string.field_reminder_enabled),
                    checked = reminderEnabled,
                    onCheckedChange = { reminderEnabled = it },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                )

                if (validationError) {
                    Text(
                        text = stringResource(R.string.validation_required),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.SMALL
                ) {
                    Text(stringResource(R.string.ledger_cancel))
                }
                Spacer(modifier = Modifier.width(8.dp))
                ExpressiveButton(
                    onClick = {
                        val totalAmt = totalAmountText.toLongOrNull() ?: 0L
                        val totalP = totalPeriodsText.toIntOrNull() ?: 0
                        val remP = (remainingPeriodsText.toIntOrNull() ?: totalP).coerceIn(0, totalP.coerceAtLeast(1))
                        val billingD = (billingDayText.toIntOrNull() ?: 15).coerceIn(1, 31)
                        val perP = perPeriodText.toLongOrNull()
                            ?: if (totalP > 0) ((totalAmt + totalP / 2) / totalP) else 0L

                        if (itemName.isBlank() || bankName.isBlank() || totalAmt <= 0L || totalP !in 1..360) {
                            validationError = true
                            return@ExpressiveButton
                        }
                        val result = InstallmentItem(
                            id = initialItem?.id ?: "",
                            itemName = itemName.trim(),
                            bankName = bankName.trim(),
                            totalAmount = totalAmt,
                            totalPeriods = totalP,
                            remainingPeriods = remP,
                            amountPerPeriod = perP.coerceAtLeast(0L),
                            billingDay = billingD,
                            purchaseDate = purchaseDate.ifBlank { todayStr },
                            category = InstallmentCategory.normalizeForStorage(categoryText),
                            notes = notes.trim(),
                            reminderEnabled = reminderEnabled,
                            lastAutoSettledCycle = initialItem?.lastAutoSettledCycle,
                            createdAt = initialItem?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                        onSave(result, isNew)
                    },
                    variant = ExpressiveButtonVariant.FILLED,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier.testTag("save_installment_button")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }

    if (showPurchaseDatePicker) {
        val initialDateMillis = remember(purchaseDate) {
            parseUtcDateMillis(purchaseDate) ?: parseUtcDateMillis(todayStr)
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialDateMillis)

        DatePickerDialog(
            onDismissRequest = { showPurchaseDatePicker = false },
            confirmButton = {
                ExpressiveButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            purchaseDate = formatUtcDateMillis(millis)
                        }
                        showPurchaseDatePicker = false
                    },
                    variant = ExpressiveButtonVariant.FILLED,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier.testTag("confirm_purchase_date_button")
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                ExpressiveButton(
                    onClick = { showPurchaseDatePicker = false },
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.SMALL
                ) {
                    Text(stringResource(R.string.ledger_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

/**
 * 將 yyyy-MM-dd 字串以 UTC 午夜解析為毫秒，避免 Material 3 DatePicker 在跨時區下出現日期偏移一天。
 */
private fun parseUtcDateMillis(dateStr: String): Long? = runCatching {
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
        isLenient = false
    }.parse(dateStr.trim())?.time
}.getOrNull()

private fun formatUtcDateMillis(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }.format(Date(millis))

@Composable
fun BankSettingsDialog(
    bankSettings: List<BankSetting>,
    existingBanks: List<String>,
    onDismiss: () -> Unit,
    onSaveBank: (BankSetting, Boolean) -> Unit,
    onDeleteBank: (String) -> Unit,
    onSavedFeedback: (String) -> Unit = {},
    onDeletedFeedback: (String) -> Unit = {}
) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    var bankName by remember { mutableStateOf("") }
    var closingDay by remember { mutableStateOf("15") }
    var dueDay by remember { mutableStateOf("28") }
    var validationError by remember { mutableStateOf(false) }

    val configuredNames = remember(bankSettings) {
        bankSettings.map { it.bankName.trim().lowercase() }.toSet()
    }
    val unconfiguredLedgerBanks = remember(existingBanks, configuredNames) {
        existingBanks.filter { it.trim().lowercase() !in configuredNames }
    }
    val quickPickBanks = remember(existingBanks) {
        (existingBanks + DEFAULT_TW_BANKS).distinct().take(10)
    }

    fun selectBankForForm(name: String) {
        validationError = false
        val matched = bankSettings.firstOrNull {
            it.bankName.trim().equals(name.trim(), ignoreCase = true)
        }
        if (matched != null) {
            editingId = matched.id
            bankName = matched.bankName
            closingDay = matched.statementClosingDay.toString()
            dueDay = matched.paymentDueDay.toString()
        } else {
            editingId = null
            bankName = name
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveDialogSurface(
            modifier = Modifier
                .padding(16.dp)
                .heightIn(max = 700.dp)
        ) {
            Text(
                text = stringResource(R.string.bank_modal_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (unconfiguredLedgerBanks.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.bank_unconfigured_hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    ExpressiveSelectChipRow(
                        items = unconfiguredLedgerBanks,
                        isSelected = { bank -> bankName.trim().equals(bank.trim(), ignoreCase = true) },
                        labelProvider = { it },
                        onItemClick = { selectBankForForm(it) }
                    )
                }

                Text(
                    text = stringResource(R.string.bank_quick_pick),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ExpressiveSelectChipRow(
                    items = quickPickBanks,
                    isSelected = { bank -> bankName.trim().equals(bank.trim(), ignoreCase = true) },
                    labelProvider = { it },
                    onItemClick = { selectBankForForm(it) }
                )

                ExpressiveTextField(
                    value = bankName,
                    onValueChange = {
                        bankName = it.take(60)
                        validationError = false
                    },
                    label = stringResource(R.string.field_bank_name),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bank_setting_name_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExpressiveTextField(
                        value = closingDay,
                        onValueChange = {
                            closingDay = it.filter { c -> c.isDigit() }.take(2)
                            validationError = false
                        },
                        label = stringResource(R.string.bank_field_closing),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = monoNumericStyle(15f),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bank_setting_closing_input")
                    )
                    ExpressiveTextField(
                        value = dueDay,
                        onValueChange = {
                            dueDay = it.filter { c -> c.isDigit() }.take(2)
                            validationError = false
                        },
                        label = stringResource(R.string.bank_field_due),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = monoNumericStyle(15f),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bank_setting_due_input")
                    )
                }

                if (validationError) {
                    Text(
                        text = stringResource(R.string.bank_validation_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (editingId != null) {
                        ExpressiveButton(
                            onClick = {
                                editingId = null
                                bankName = ""
                                closingDay = "15"
                                dueDay = "28"
                                validationError = false
                            },
                            variant = ExpressiveButtonVariant.TEXT,
                            size = ExpressiveButtonSize.MEDIUM
                        ) {
                            Text(stringResource(R.string.bank_cancel_edit))
                        }
                    }
                    ExpressiveButton(
                        onClick = {
                            val trimmedName = bankName.trim()
                            val cDay = closingDay.toIntOrNull()
                            val dDay = dueDay.toIntOrNull()
                            if (trimmedName.isEmpty() || cDay == null || cDay !in 1..31 || dDay == null || dDay !in 1..31) {
                                validationError = true
                                return@ExpressiveButton
                            }
                            val existing = bankSettings.firstOrNull { it.id == editingId }
                                ?: bankSettings.firstOrNull {
                                    it.bankName.trim().equals(trimmedName, ignoreCase = true)
                                }
                            val setting = BankSetting(
                                id = existing?.id ?: "",
                                bankName = trimmedName,
                                statementClosingDay = cDay,
                                paymentDueDay = dDay,
                                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                                updatedAt = System.currentTimeMillis()
                            )
                            onSaveBank(setting, existing == null)
                            onSavedFeedback(trimmedName)
                            editingId = null
                            bankName = ""
                            closingDay = "15"
                            dueDay = "28"
                            validationError = false
                        },
                        variant = ExpressiveButtonVariant.FILLED,
                        size = ExpressiveButtonSize.MEDIUM,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_bank_setting_btn")
                    ) {
                        Text(
                            stringResource(
                                if (editingId != null) R.string.bank_update_button else R.string.bank_add_button
                            )
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                )

                if (bankSettings.isEmpty()) {
                    Text(
                        text = stringResource(R.string.bank_empty_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    bankSettings.forEach { bank ->
                        ExpressiveSurfacePanel(
                            containerColor = if (editingId == bank.id) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLowest
                            },
                            cornerRadius = 18.dp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = bank.bankName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.bank_col_closing_due,
                                            bank.statementClosingDay.toString(),
                                            bank.paymentDueDay.toString()
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                ExpressiveInlineDeleteAction(
                                    isConfirming = pendingDeleteId == bank.id,
                                    onRequestDelete = { pendingDeleteId = bank.id },
                                    onCancelDelete = { pendingDeleteId = null },
                                    onConfirmDelete = {
                                        pendingDeleteId = null
                                        if (editingId == bank.id) {
                                            editingId = null
                                            bankName = ""
                                        }
                                        onDeleteBank(bank.id)
                                        onDeletedFeedback(bank.bankName)
                                    },
                                    deleteButtonTag = "delete_bank_${bank.id}",
                                    confirmButtonTag = "confirm_delete_bank_${bank.id}",
                                    leadingActions = {
                                        ExpressiveIconButton(
                                            onClick = {
                                                pendingDeleteId = null
                                                editingId = bank.id
                                                bankName = bank.bankName
                                                closingDay = bank.statementClosingDay.toString()
                                                dueDay = bank.paymentDueDay.toString()
                                                validationError = false
                                            },
                                            icon = Icons.Default.Edit,
                                            contentDescription = stringResource(R.string.ledger_edit),
                                            style = ExpressiveIconButtonStyle.STANDARD,
                                            visualSize = 38.dp,
                                            iconSize = 18.dp,
                                            modifier = Modifier.testTag("edit_bank_${bank.id}")
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.TONAL,
                    size = ExpressiveButtonSize.SMALL
                ) {
                    Text(stringResource(R.string.action_close))
                }
            }
        }
    }
}
