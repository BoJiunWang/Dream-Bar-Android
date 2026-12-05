package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
 * 檔案層級：UI / 新增編輯分期與銀行設定表單彈窗
 * 套用模式：Controlled Form Composable（State Hoisting + 邊界驗證對齊 Firestore Rules）
 *
 * 為什麼這樣設計（Why）：
 * 在前端表單層先完成與 firestore.rules 一致的邊界檢查（金額 > 0、期數 1..360、日期 1..31），
 * 避免無效資料寫入本地或觸發遠端規則拒絕，同時提供自動計算每期金額與常用銀行快選晶片。
 */
private val DEFAULT_TW_BANKS = listOf("玉山銀行", "國泰世華", "中國信託", "台新銀行", "台北富邦", "永豐銀行")

@Composable
fun InstallmentFormDialog(
    initialItem: InstallmentItem?,
    existingBanks: List<String>,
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 680.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(
                        if (isNew) R.string.modal_add_installment else R.string.modal_edit_installment
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(12.dp))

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
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_item_name")
                    )

                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it; validationError = false },
                        label = { Text(stringResource(R.string.field_bank_name)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_bank_name")
                    )

                    // 常用銀行快選列
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickBanks.forEach { bank ->
                            AssistChip(
                                onClick = { bankName = bank },
                                label = { Text(bank) }
                            )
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
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = purchaseDate,
                            onValueChange = { purchaseDate = it.take(10) },
                            label = { Text(stringResource(R.string.field_purchase_date)) },
                            textStyle = monoNumericStyle(14f),
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                    }

                    Text(
                        text = stringResource(R.string.field_category),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        InstallmentCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(stringResource(cat.labelRes)) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it.take(500) },
                        label = { Text(stringResource(R.string.field_notes)) },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.ledger_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val totalAmt = totalAmountText.toLongOrNull() ?: 0L
                            val totalP = totalPeriodsText.toIntOrNull() ?: 0
                            val remP = (remainingPeriodsText.toIntOrNull() ?: totalP).coerceIn(0, totalP.coerceAtLeast(1))
                            val billingD = (billingDayText.toIntOrNull() ?: 15).coerceIn(1, 31)
                            val perP = perPeriodText.toLongOrNull()
                                ?: if (totalP > 0) ((totalAmt + totalP / 2) / totalP) else 0L

                            if (itemName.isBlank() || bankName.isBlank() || totalAmt <= 0L || totalP !in 1..360) {
                                validationError = true
                                return@Button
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
    onDismiss: () -> Unit,
    onSaveBank: (BankSetting, Boolean) -> Unit,
    onDeleteBank: (String) -> Unit
) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var bankName by remember { mutableStateOf("") }
    var closingDay by remember { mutableStateOf("15") }
    var dueDay by remember { mutableStateOf("28") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .heightIn(max = 620.dp)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResource(R.string.bank_modal_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it.take(60) },
                    label = { Text(stringResource(R.string.field_bank_name)) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bank_setting_name_input")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = closingDay,
                        onValueChange = { closingDay = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text(stringResource(R.string.bank_field_closing)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = monoNumericStyle(15f),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueDay,
                        onValueChange = { dueDay = it.filter { c -> c.isDigit() }.take(2) },
                        label = { Text(stringResource(R.string.bank_field_due)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = monoNumericStyle(15f),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = {
                        if (bankName.isBlank()) return@Button
                        val cDay = (closingDay.toIntOrNull() ?: 15).coerceIn(1, 31)
                        val dDay = (dueDay.toIntOrNull() ?: 28).coerceIn(1, 31)
                        val existing = bankSettings.firstOrNull { it.id == editingId }
                        val setting = BankSetting(
                            id = existing?.id ?: "",
                            bankName = bankName.trim(),
                            statementClosingDay = cDay,
                            paymentDueDay = dDay,
                            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                        onSaveBank(setting, existing == null)
                        editingId = null
                        bankName = ""
                        closingDay = "15"
                        dueDay = "28"
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_bank_setting_btn")
                ) {
                    Text(stringResource(R.string.bank_add_button))
                }

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (bankSettings.isEmpty()) {
                        Text(
                            text = stringResource(R.string.bank_empty_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        bankSettings.forEach { bank ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                                    IconButton(onClick = {
                                        editingId = bank.id
                                        bankName = bank.bankName
                                        closingDay = bank.statementClosingDay.toString()
                                        dueDay = bank.paymentDueDay.toString()
                                    }) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = stringResource(R.string.ledger_edit)
                                        )
                                    }
                                    IconButton(onClick = { onDeleteBank(bank.id) }) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.ledger_delete),
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            }
        }
    }
}
