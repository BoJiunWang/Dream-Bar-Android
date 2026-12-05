package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.domain.model.BankSetting
import com.example.domain.model.InstallmentCategory
import com.example.domain.model.InstallmentItem
import com.example.ui.theme.monoNumericStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 檔案層級：UI / 新增編輯分期與銀行設定表單彈窗（M3 Expressive 版本）
 * 套用模式：Controlled Form Composable（State Hoisting + 邊界驗證對齊 Firestore Rules）
 *
 * 為什麼這樣設計（Why）：
 * 全表單採用 M3 Expressive 高層級表面（surfaceContainerHigh）、膠囊形 Tonal 輸入欄位、
 * Connected Button Group 分類切換與 Shape-Morphing 操作按鈕，並於前端落實所有欄位邊界檢查。
 */
private val DEFAULT_TW_BANKS = listOf(
    "玉山銀行", "國泰世華", "中國信託", "台新銀行",
    "台北富邦", "永豐銀行", "聯邦銀行", "星展銀行"
)

@Composable
private fun expressiveFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = Color.Transparent
)

@Composable
fun InstallmentFormDialog(
    initialItem: InstallmentItem?,
    existingBanks: List<String>,
    bankSettings: List<BankSetting>,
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
    var category by remember(initialItem) {
        mutableStateOf(initialItem?.category ?: InstallmentCategory.ELECTRONICS)
    }
    var notes by remember(initialItem) { mutableStateOf(initialItem?.notes ?: "") }
    var reminderEnabled by remember(initialItem) {
        mutableStateOf(initialItem?.reminderEnabled ?: true)
    }
    var validationError by remember { mutableStateOf(false) }

    val quickBanks = remember(existingBanks) {
        (existingBanks + DEFAULT_TW_BANKS).distinct().take(8)
    }
    val fieldShape = RoundedCornerShape(18.dp)
    val fieldColors = expressiveFieldColors()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 690.dp)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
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
                    OutlinedTextField(
                        value = itemName,
                        onValueChange = { itemName = it; validationError = false },
                        label = { Text(stringResource(R.string.field_item_name)) },
                        singleLine = true,
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_item_name")
                    )

                    OutlinedTextField(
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
                        label = { Text(stringResource(R.string.field_bank_name)) },
                        singleLine = true,
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_bank_name")
                    )

                    // 常用銀行快選膠囊列
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickBanks.forEach { bank ->
                            val isChosen = bankName.trim().equals(bank.trim(), ignoreCase = true)
                            ExpressiveButton(
                                onClick = {
                                    bankName = bank
                                    validationError = false
                                    if (isNew) {
                                        bankSettings.firstOrNull {
                                            it.bankName.trim().equals(bank.trim(), ignoreCase = true)
                                        }?.let { matched ->
                                            billingDayText = matched.statementClosingDay.toString()
                                        }
                                    }
                                },
                                variant = if (isChosen) ExpressiveButtonVariant.FILLED else ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(bank, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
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
                            label = { Text(stringResource(R.string.field_total_amount)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = monoNumericStyle(15f),
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_total_amount")
                        )
                        OutlinedTextField(
                            value = perPeriodText,
                            onValueChange = { perPeriodText = it.filter { c -> c.isDigit() } },
                            label = { Text(stringResource(R.string.field_amount_per_period)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = monoNumericStyle(15f),
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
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
                            label = { Text(stringResource(R.string.field_total_periods)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = monoNumericStyle(15f),
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_total_periods")
                        )
                        OutlinedTextField(
                            value = remainingPeriodsText,
                            onValueChange = { remainingPeriodsText = it.filter { c -> c.isDigit() } },
                            label = { Text(stringResource(R.string.field_remaining_periods)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = monoNumericStyle(15f),
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = billingDayText,
                            onValueChange = { billingDayText = it.filter { c -> c.isDigit() }.take(2) },
                            label = { Text(stringResource(R.string.field_billing_day)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = monoNumericStyle(15f),
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = purchaseDate,
                            onValueChange = { purchaseDate = it.take(10) },
                            label = { Text(stringResource(R.string.field_purchase_date)) },
                            textStyle = monoNumericStyle(14f),
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier.weight(1.3f)
                        )
                    }

                    Text(
                        text = stringResource(R.string.field_category),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveConnectedButtonGroup(
                        items = InstallmentCategory.entries,
                        selectedItem = category,
                        onItemSelected = { category = it },
                        labelProvider = { cat -> stringResource(cat.labelRes) },
                        equalWeights = false,
                        showCheckmarkWhenSelected = true
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it.take(500) },
                        label = { Text(stringResource(R.string.field_notes)) },
                        maxLines = 2,
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.field_reminder_enabled),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Switch(
                                checked = reminderEnabled,
                                onCheckedChange = { reminderEnabled = it }
                            )
                        }
                    }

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
                                category = category,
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
    }
}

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

    val fieldShape = RoundedCornerShape(18.dp)
    val fieldColors = expressiveFieldColors()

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
        Surface(
            shape = RoundedCornerShape(32.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 700.dp)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            unconfiguredLedgerBanks.forEach { bank ->
                                val isChosen = bankName.trim().equals(bank.trim(), ignoreCase = true)
                                ExpressiveButton(
                                    onClick = { selectBankForForm(bank) },
                                    variant = if (isChosen) ExpressiveButtonVariant.FILLED else ExpressiveButtonVariant.TONAL,
                                    size = ExpressiveButtonSize.SMALL,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Text(bank, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.bank_quick_pick),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickPickBanks.forEach { bank ->
                            val isChosen = bankName.trim().equals(bank.trim(), ignoreCase = true)
                            ExpressiveButton(
                                onClick = { selectBankForForm(bank) },
                                variant = if (isChosen) ExpressiveButtonVariant.FILLED else ExpressiveButtonVariant.OUTLINED,
                                size = ExpressiveButtonSize.SMALL,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(bank, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = bankName,
                        onValueChange = {
                            bankName = it.take(60)
                            validationError = false
                        },
                        label = { Text(stringResource(R.string.field_bank_name)) },
                        singleLine = true,
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bank_setting_name_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = closingDay,
                            onValueChange = {
                                closingDay = it.filter { c -> c.isDigit() }.take(2)
                                validationError = false
                            },
                            label = { Text(stringResource(R.string.bank_field_closing)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = monoNumericStyle(15f),
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bank_setting_closing_input")
                        )
                        OutlinedTextField(
                            value = dueDay,
                            onValueChange = {
                                dueDay = it.filter { c -> c.isDigit() }.take(2)
                                validationError = false
                            },
                            label = { Text(stringResource(R.string.bank_field_due)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            textStyle = monoNumericStyle(15f),
                            singleLine = true,
                            shape = fieldShape,
                            colors = fieldColors,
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
                            val isConfirmingDelete = pendingDeleteId == bank.id
                            Surface(
                                color = if (editingId == bank.id) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                },
                                shape = RoundedCornerShape(18.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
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

                                    AnimatedContent(
                                        targetState = isConfirmingDelete,
                                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                                        label = "bank_dialog_delete_confirm_${bank.id}"
                                    ) { confirming ->
                                        if (confirming) {
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                ExpressiveButton(
                                                    onClick = { pendingDeleteId = null },
                                                    variant = ExpressiveButtonVariant.TEXT,
                                                    size = ExpressiveButtonSize.SMALL,
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                                ) {
                                                    Text(stringResource(R.string.ledger_cancel))
                                                }
                                                ExpressiveButton(
                                                    onClick = {
                                                        pendingDeleteId = null
                                                        if (editingId == bank.id) {
                                                            editingId = null
                                                            bankName = ""
                                                        }
                                                        onDeleteBank(bank.id)
                                                        onDeletedFeedback(bank.bankName)
                                                    },
                                                    variant = ExpressiveButtonVariant.DANGER,
                                                    size = ExpressiveButtonSize.SMALL,
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    modifier = Modifier.testTag("confirm_delete_bank_${bank.id}")
                                                ) {
                                                    Text(stringResource(R.string.ledger_delete_confirm))
                                                }
                                            }
                                        } else {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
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
                                                ExpressiveIconButton(
                                                    onClick = { pendingDeleteId = bank.id },
                                                    icon = Icons.Default.Delete,
                                                    contentDescription = stringResource(R.string.ledger_delete),
                                                    style = ExpressiveIconButtonStyle.DANGER_TONAL,
                                                    visualSize = 38.dp,
                                                    iconSize = 18.dp,
                                                    modifier = Modifier.testTag("delete_bank_${bank.id}")
                                                )
                                            }
                                        }
                                    }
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
}
