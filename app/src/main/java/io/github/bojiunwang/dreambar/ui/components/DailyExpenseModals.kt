package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategoryValidationResult
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * 檔案層級：UI / 一般日常記帳互動彈窗集合（記一筆、月預算、每月固定開銷、自訂日常分類）
 * 套用模式：Stateless Modal Dialogs + Fixed-Height Scroll Viewport + Idempotent Draft IDs
 * 原生 API：Material 3 DatePickerDialog、ExpressiveConnectedButtonGroup、ExpressiveSwitch
 *
 * 為什麼這樣設計（Why）：
 * 1. 將日常記帳的四個表單與管理彈窗集中在同一模組，使用固定高度捲動區確保底部操作按鈕永不超出螢幕。
 * 2. 新增／編輯表單支援「金額快填、9 大預設＋自訂分類行內秒增、4 種付款方式與信用卡銀行快選」，
 *    未填品項名稱時會自動貼心帶入分類名稱，讓日常記帳真正做到 3 秒完成。
 */

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun DailyExpenseFormDialog(
    initialExpense: DailyExpense?,
    existingBanks: List<String>,
    bankSettings: List<BankSetting>,
    customCategories: List<String>,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onAddCustomCategory: (String) -> Unit,
    onSave: (DailyExpense, Boolean) -> Unit
) {
    val isNew = initialExpense == null
    val draftId = remember(initialExpense) {
        initialExpense?.id?.takeIf { it.isNotBlank() }
            ?: "dexp_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    }
    val today = remember { LocalDate.now() }
    val todayStr = remember(today) { today.format(DateTimeFormatter.ISO_LOCAL_DATE) }
    val yesterdayStr = remember(today) { today.minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE) }

    val mergedBanks = remember(existingBanks, bankSettings) {
        (bankSettings.map { it.bankName.trim() } + existingBanks.map { it.trim() })
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
    }

    var isSaving by remember(initialExpense) { mutableStateOf(false) }
    var isRebateCredit by remember(initialExpense) {
        mutableStateOf(initialExpense?.isRebateOrRefund == true)
    }
    var amountText by remember(initialExpense) {
        mutableStateOf(initialExpense?.amount?.let { kotlin.math.abs(it).toString() }.orEmpty())
    }
    var title by remember(initialExpense) { mutableStateOf(initialExpense?.title.orEmpty()) }
    var selectedCategory by remember(initialExpense) {
        mutableStateOf(initialExpense?.category ?: DailyExpenseCategory.FOOD.name)
    }
    var paymentMethod by remember(initialExpense) {
        mutableStateOf(initialExpense?.paymentMethod ?: DailyPaymentMethod.CASH)
    }
    var bankName by remember(initialExpense) { mutableStateOf(initialExpense?.bankName.orEmpty()) }
    var expenseDate by remember(initialExpense) {
        mutableStateOf(initialExpense?.expenseDate?.ifBlank { todayStr } ?: todayStr)
    }
    var billingCycle by remember(initialExpense) {
        mutableStateOf(initialExpense?.billingCycle)
    }
    var notes by remember(initialExpense) { mutableStateOf(initialExpense?.notes.orEmpty()) }

    var showInlineCustomCat by remember { mutableStateOf(false) }
    var inlineCustomCatInput by remember { mutableStateOf("") }
    var inlineCatErrorRes by remember { mutableStateOf<Int?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    val parsedAmount = amountText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val fallbackTitle = dailyCategoryDisplayLabel(selectedCategory, isEnglish)
    val canSave = !isSaving && parsedAmount in 1L..DailyExpenseEngine.MAX_AMOUNT

    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveDialogSurface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("daily_expense_form_dialog"),
            contentPadding = PaddingValues(20.dp)
        ) {
            // 標題列
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (isNew) R.string.daily_form_title_new else R.string.daily_form_title_edit
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                ExpressiveIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    style = ExpressiveIconButtonStyle.STANDARD
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 採 weight(1f, fill = false) + 捲動容器，在任意螢幕高度下皆確保底部儲存／取消按鈕完整可見不被裁切
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .heightIn(max = 470.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. 品項名稱優先（與夢想清單新增表單一致，留白會自動帶入分類名稱）
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.daily_form_item_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveTextField(
                        value = title,
                        onValueChange = { title = it.take(120) },
                        placeholder = stringResource(R.string.daily_form_item_placeholder, fallbackTitle),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_form_title_input")
                    )
                }

                // 2. 金額輸入 + 快選金額小按鈕
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.daily_form_amount_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveTextField(
                        value = amountText,
                        onValueChange = { raw ->
                            amountText = raw.filter { it.isDigit() }.take(9)
                        },
                        placeholder = stringResource(R.string.daily_form_amount_placeholder),
                        leadingIcon = {
                            Text(
                                text = if (isRebateCredit) {
                                    stringResource(R.string.daily_entry_rebate_amount_prefix)
                                } else {
                                    "NT$"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isRebateCredit) {
                                    MaterialTheme.semanticColors.paidOff
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_form_amount_input")
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ExpressiveSelectChip(
                            label = stringResource(R.string.daily_entry_rebate_toggle),
                            selected = isRebateCredit,
                            onClick = { isRebateCredit = !isRebateCredit },
                            modifier = Modifier.testTag("daily_form_rebate_toggle")
                        )
                        listOf(100L, 200L, 350L, 500L, 1_000L).forEach { preset ->
                            ExpressiveSelectChip(
                                label = "+$preset",
                                selected = false,
                                onClick = {
                                    val next = (parsedAmount + preset).coerceAtMost(DailyExpenseEngine.MAX_AMOUNT)
                                    amountText = next.toString()
                                },
                                modifier = Modifier.testTag("daily_quick_amount_$preset")
                            )
                        }
                    }
                }

                // 3. 支出分類（9 大預設＋自訂分類＋行內「+ 自訂」）
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.daily_form_category_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        DailyExpenseCategory.entries.forEach { preset ->
                            ExpressiveSelectChip(
                                label = stringResource(preset.labelRes),
                                selected = DailyExpenseCategory.isSameCategory(selectedCategory, preset.name),
                                onClick = { selectedCategory = preset.name },
                                modifier = Modifier.testTag("daily_cat_chip_${preset.name.lowercase()}")
                            )
                        }
                        customCategories.forEach { custom ->
                            ExpressiveSelectChip(
                                label = custom,
                                selected = DailyExpenseCategory.isSameCategory(selectedCategory, custom),
                                onClick = { selectedCategory = custom },
                                modifier = Modifier.testTag("daily_cat_chip_custom_$custom")
                            )
                        }
                        ExpressiveSelectChip(
                            label = stringResource(R.string.daily_cat_inline_add_chip),
                            selected = showInlineCustomCat,
                            onClick = {
                                showInlineCustomCat = !showInlineCustomCat
                                inlineCatErrorRes = null
                            },
                            modifier = Modifier.testTag("daily_cat_inline_add_btn")
                        )
                    }

                    AnimatedVisibility(visible = showInlineCustomCat) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExpressiveTextField(
                                    value = inlineCustomCatInput,
                                    onValueChange = {
                                        inlineCustomCatInput = it.take(DailyExpenseCategory.MAX_CATEGORY_LENGTH)
                                        inlineCatErrorRes = null
                                    },
                                    placeholder = stringResource(R.string.daily_cat_custom_input_hint),
                                    isError = inlineCatErrorRes != null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("daily_cat_inline_input")
                                )
                                ExpressiveButton(
                                    onClick = {
                                        when (
                                            val result = DailyExpenseEngine.validateCustomCategory(
                                                rawName = inlineCustomCatInput,
                                                existingCustomCategories = customCategories
                                            )
                                        ) {
                                            is DailyExpenseCategoryValidationResult.Valid -> {
                                                onAddCustomCategory(result.normalizedName)
                                                selectedCategory = result.normalizedName
                                                inlineCustomCatInput = ""
                                                showInlineCustomCat = false
                                                inlineCatErrorRes = null
                                            }
                                            DailyExpenseCategoryValidationResult.Empty -> {
                                                inlineCatErrorRes = R.string.daily_cat_err_empty
                                            }
                                            DailyExpenseCategoryValidationResult.TooLong -> {
                                                inlineCatErrorRes = R.string.daily_cat_err_too_long
                                            }
                                            DailyExpenseCategoryValidationResult.DuplicateBuiltin,
                                            DailyExpenseCategoryValidationResult.DuplicateCustom -> {
                                                inlineCatErrorRes = R.string.daily_cat_err_duplicate
                                            }
                                            DailyExpenseCategoryValidationResult.LimitReached -> {
                                                inlineCatErrorRes = R.string.daily_cat_err_limit
                                            }
                                        }
                                    },
                                    variant = ExpressiveButtonVariant.TONAL,
                                    size = ExpressiveButtonSize.SMALL,
                                    modifier = Modifier.testTag("daily_cat_inline_confirm_btn")
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.action_add))
                                }
                            }
                            inlineCatErrorRes?.let { errRes ->
                                Text(
                                    text = stringResource(errRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }

                // 4. 付款方式四選一（現金／刷卡／行動支付／轉帳）
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.daily_form_payment_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveConnectedButtonGroup(
                        items = DailyPaymentMethod.entries,
                        selectedItem = paymentMethod,
                        onItemSelected = { method ->
                            paymentMethod = method
                            if (!method.supportsBankAssociation()) {
                                bankName = ""
                            }
                        },
                        labelProvider = { method -> dailyPaymentMethodLabel(method) },
                        tagProvider = { method -> "daily_payment_${method.name.lowercase()}" },
                        equalWeights = false
                    )
                }

                // 5. 歸屬銀行區塊（信用卡、行動支付、銀行活存轉帳皆支援設定關聯銀行）
                AnimatedVisibility(visible = paymentMethod.supportsBankAssociation()) {
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(12.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CreditCard,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.daily_form_bank_label),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = stringResource(R.string.daily_form_bank_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (mergedBanks.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    mergedBanks.forEach { bank ->
                                        ExpressiveSelectChip(
                                            label = bank,
                                            selected = bankName.trim().equals(bank, ignoreCase = true),
                                            onClick = {
                                                bankName = if (bankName.trim().equals(bank, ignoreCase = true)) "" else bank
                                            },
                                            modifier = Modifier.testTag("daily_bank_chip_$bank")
                                        )
                                    }
                                }
                            }
                            ExpressiveTextField(
                                value = bankName,
                                onValueChange = { bankName = it.take(60) },
                                placeholder = stringResource(R.string.daily_form_bank_placeholder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("daily_form_bank_input")
                            )
                            if (paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
                                val matchedSetting = remember(bankName, bankSettings) {
                                    if (bankName.isBlank()) {
                                        null
                                    } else {
                                        io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
                                            .matchExistingBank(bankName, bankSettings)
                                    }
                                }
                                val parsedExpDate = remember(expenseDate) {
                                    DailyExpenseEngine.parseLocalDate(expenseDate) ?: today
                                }
                                val autoCycleYm = remember(matchedSetting, parsedExpDate) {
                                    if (matchedSetting != null) {
                                        io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
                                            .resolveBillingCycleForExpenseDate(
                                                closingDay = matchedSetting.statementClosingDay,
                                                paymentDueDay = matchedSetting.paymentDueDay,
                                                expenseDate = parsedExpDate
                                            ).closingYearMonth
                                    } else {
                                        java.time.YearMonth.from(parsedExpDate)
                                    }
                                }
                                val autoCycleStr = autoCycleYm.toString()
                                val nextCycleStr = autoCycleYm.plusMonths(1).toString()
                                val prevCycleStr = autoCycleYm.minusMonths(1).toString()

                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = stringResource(R.string.daily_billing_cycle_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                        modifier = Modifier.testTag("daily_form_billing_cycle_row")
                                    ) {
                                        ExpressiveSelectChip(
                                            label = stringResource(R.string.daily_billing_cycle_auto_fmt, autoCycleStr),
                                            selected = billingCycle.isNullOrBlank() || billingCycle == autoCycleStr,
                                            onClick = { billingCycle = null },
                                            showCheckmark = true
                                        )
                                        ExpressiveSelectChip(
                                            label = stringResource(R.string.daily_billing_cycle_next_fmt, nextCycleStr),
                                            selected = billingCycle == nextCycleStr,
                                            onClick = { billingCycle = if (billingCycle == nextCycleStr) null else nextCycleStr },
                                            showCheckmark = true
                                        )
                                        ExpressiveSelectChip(
                                            label = stringResource(R.string.daily_billing_cycle_prev_fmt, prevCycleStr),
                                            selected = billingCycle == prevCycleStr,
                                            onClick = { billingCycle = if (billingCycle == prevCycleStr) null else prevCycleStr },
                                            showCheckmark = true
                                        )
                                        val customCycle = billingCycle?.takeIf {
                                            it.isNotBlank() && it != autoCycleStr && it != nextCycleStr && it != prevCycleStr
                                        }
                                        if (customCycle != null) {
                                            ExpressiveSelectChip(
                                                label = stringResource(R.string.daily_billing_cycle_custom_fmt, customCycle),
                                                selected = true,
                                                onClick = { billingCycle = null },
                                                showCheckmark = true
                                            )
                                        }
                                    }
                                    Text(
                                        text = stringResource(R.string.daily_billing_cycle_hint),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                // 6. 消費日期（含「今天／昨天」一鍵切＋原生日期選擇器）
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.daily_form_date_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressiveSelectChip(
                            label = stringResource(R.string.daily_date_today),
                            selected = expenseDate == todayStr,
                            onClick = { expenseDate = todayStr }
                        )
                        ExpressiveSelectChip(
                            label = stringResource(R.string.daily_date_yesterday),
                            selected = expenseDate == yesterdayStr,
                            onClick = { expenseDate = yesterdayStr }
                        )
                        ExpressiveButton(
                            onClick = { showDatePicker = true },
                            variant = ExpressiveButtonVariant.OUTLINED,
                            size = ExpressiveButtonSize.SMALL,
                            hasStartIcon = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("daily_form_date_picker_btn")
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = expenseDate,
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                maxLines = 1
                            )
                        }
                    }
                }

                // 7. 備註（選填）
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = stringResource(R.string.daily_form_notes_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveTextField(
                        value = notes,
                        onValueChange = { notes = it.take(500) },
                        placeholder = stringResource(R.string.daily_form_notes_placeholder),
                        singleLine = false,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("daily_form_notes_input")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 底部儲存／取消列
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.OUTLINED,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                ExpressiveButton(
                    onClick = {
                        if (!canSave) return@ExpressiveButton
                        isSaving = true
                        val finalTitle = title.trim().ifBlank { fallbackTitle }
                        val signedAmount = if (isRebateCredit) -parsedAmount else parsedAmount
                        val record = DailyExpense(
                            id = draftId,
                            title = finalTitle,
                            amount = signedAmount,
                            category = selectedCategory,
                            paymentMethod = paymentMethod,
                            bankName = if (paymentMethod.supportsBankAssociation()) bankName.trim() else "",
                            expenseDate = expenseDate,
                            notes = notes.trim(),
                            recurringTemplateId = initialExpense?.recurringTemplateId,
                            generatedCycle = initialExpense?.generatedCycle,
                            accountId = initialExpense?.accountId.orEmpty(),
                            subcategory = initialExpense?.subcategory.orEmpty(),
                            tags = initialExpense?.tags.orEmpty(),
                            invoiceNumber = initialExpense?.invoiceNumber.orEmpty(),
                            cardBillSettled = paymentMethod == DailyPaymentMethod.CREDIT_CARD && (initialExpense?.cardBillSettled ?: false),
                            billingCycle = if (paymentMethod == DailyPaymentMethod.CREDIT_CARD) billingCycle else null,
                            transferFee = if (!isRebateCredit && paymentMethod.supportsExternalTransfer()) {
                                initialExpense?.transferFee?.coerceIn(0L, DailyExpenseEngine.MAX_AMOUNT) ?: 0L
                            } else {
                                0L
                            },
                            counterpartyName = initialExpense?.counterpartyName.orEmpty(),
                            counterpartyBank = initialExpense?.counterpartyBank.orEmpty(),
                            createdAt = initialExpense?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                        onSave(record, isNew)
                    },
                    enabled = canSave,
                    variant = ExpressiveButtonVariant.FILLED,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("daily_form_save_btn")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(expenseDate) {
            (DailyExpenseEngine.parseLocalDate(expenseDate) ?: today)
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
                            expenseDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .format(DateTimeFormatter.ISO_LOCAL_DATE)
                        }
                        showDatePicker = false
                    },
                    variant = ExpressiveButtonVariant.FILLED,
                    size = ExpressiveButtonSize.SMALL
                ) {
                    Text(stringResource(R.string.action_confirm))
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

/**
 * 每月日常預算設定彈窗（支援快選常用預算、自由輸入或清除預算）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun DailyBudgetDialog(
    currentBudget: Long?,
    onDismiss: () -> Unit,
    onSave: (Long?) -> Unit
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    var budgetText by remember(currentBudget) {
        mutableStateOf(currentBudget?.takeIf { it > 0L }?.toString().orEmpty())
    }
    val parsed = budgetText.filter { it.isDigit() }.toLongOrNull()

    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = true)
    ) {
        ExpressiveDialogSurface(
            modifier = Modifier.testTag("daily_budget_dialog"),
            contentPadding = PaddingValues(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Savings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.daily_budget_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.daily_budget_dialog_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))

            ExpressiveTextField(
                value = budgetText,
                onValueChange = { budgetText = it.filter { ch -> ch.isDigit() }.take(9) },
                placeholder = stringResource(R.string.daily_budget_input_hint),
                leadingIcon = {
                    Text(
                        text = "NT$",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("daily_budget_input")
            )

            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(8_000L, 12_000L, 15_000L, 20_000L, 30_000L).forEach { preset ->
                    ExpressiveSelectChip(
                        label = "NT$${numFmt.format(preset)}",
                        selected = parsed == preset,
                        onClick = { budgetText = preset.toString() }
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentBudget != null && currentBudget > 0L) {
                    ExpressiveButton(
                        onClick = {
                            onSave(null)
                            onDismiss()
                        },
                        variant = ExpressiveButtonVariant.TEXT,
                        size = ExpressiveButtonSize.SMALL,
                        modifier = Modifier.testTag("daily_budget_clear_btn")
                    ) {
                        Text(stringResource(R.string.daily_budget_clear_btn))
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.OUTLINED,
                    size = ExpressiveButtonSize.SMALL
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                ExpressiveButton(
                    onClick = {
                        onSave(parsed?.takeIf { it > 0L })
                        onDismiss()
                    },
                    variant = ExpressiveButtonVariant.FILLED,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier.testTag("daily_budget_save_btn")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

/**
 * 每月固定日常開銷管理彈窗（如房租、訂閱、電信費）：
 * 支援檢視月度固定開銷預估、開關啟用／暫停、一鍵立即冪等補帶本月項目與新增／編輯範本。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun RecurringExpensesDialog(
    templates: List<RecurringExpenseTemplate>,
    existingBanks: List<String>,
    bankSettings: List<BankSetting>,
    customCategories: List<String>,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onSaveTemplate: (RecurringExpenseTemplate, Boolean) -> Unit,
    onToggleActive: (RecurringExpenseTemplate, Boolean) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onMaterializeNow: () -> Unit,
    onAddCustomCategory: (String) -> Unit
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    var editingTemplate by remember { mutableStateOf<RecurringExpenseTemplate?>(null) }
    var showTemplateForm by remember { mutableStateOf(false) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    val activeMonthlyTotal = remember(templates) {
        templates.filter { it.active }.sumOf { it.amount }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveDialogSurface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("daily_recurring_dialog"),
            contentPadding = PaddingValues(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Autorenew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.daily_recurring_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                ExpressiveIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    style = ExpressiveIconButtonStyle.STANDARD
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(
                    R.string.daily_recurring_subtitle,
                    templates.count { it.active },
                    "NT$${numFmt.format(activeMonthlyTotal)}"
                ),
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExpressiveButton(
                    onClick = {
                        editingTemplate = null
                        showTemplateForm = true
                    },
                    variant = ExpressiveButtonVariant.FILLED,
                    size = ExpressiveButtonSize.SMALL,
                    hasStartIcon = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("daily_recurring_add_btn")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.daily_recurring_add_btn), maxLines = 1)
                }
                if (templates.any { it.active }) {
                    ExpressiveButton(
                        onClick = onMaterializeNow,
                        variant = ExpressiveButtonVariant.TONAL,
                        size = ExpressiveButtonSize.SMALL,
                        hasStartIcon = true,
                        modifier = Modifier.testTag("daily_recurring_sync_now_btn")
                    ) {
                        Icon(Icons.Default.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.daily_recurring_sync_now_btn), maxLines = 1)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (templates.isEmpty()) {
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentPadding = PaddingValues(18.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.daily_recurring_empty_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.daily_recurring_empty_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    templates.forEach { tpl ->
                        ExpressiveSurfacePanel(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            shape = MaterialTheme.shapes.large,
                            contentPadding = PaddingValues(12.dp),
                            modifier = Modifier.testTag("daily_recurring_item_${tpl.id}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tpl.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        ExpressiveBadge(
                                            text = dailyCategoryDisplayLabel(tpl.category, isEnglish),
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            horizontalPadding = 8.dp,
                                            verticalPadding = 2.dp
                                        )
                                        ExpressiveBadge(
                                            text = stringResource(R.string.daily_recurring_day_badge, tpl.dayOfMonth),
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                            horizontalPadding = 8.dp,
                                            verticalPadding = 2.dp
                                        )
                                        val methodText = AccountBalanceEngine.formatPaymentSourceLabel(
                                            paymentMethod = tpl.paymentMethod,
                                            expenseBankName = tpl.bankName,
                                            account = null,
                                            paymentMethodLabel = dailyPaymentMethodLabel(tpl.paymentMethod)
                                        )
                                        ExpressiveBadge(
                                            text = methodText,
                                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                            horizontalPadding = 8.dp,
                                            verticalPadding = 2.dp
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "NT$${numFmt.format(tpl.amount)}",
                                        style = MaterialTheme.typography.titleSmall.tabular(),
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    ExpressiveSwitch(
                                        checked = tpl.active,
                                        onCheckedChange = { onToggleActive(tpl, it) },
                                        modifier = Modifier.testTag("daily_recurring_toggle_${tpl.id}")
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExpressiveInlineDeleteAction(
                                    isConfirming = pendingDeleteId == tpl.id,
                                    onRequestDelete = { pendingDeleteId = tpl.id },
                                    onCancelDelete = { pendingDeleteId = null },
                                    onConfirmDelete = {
                                        pendingDeleteId = null
                                        onDeleteTemplate(tpl.id)
                                    },
                                    deleteButtonTag = "delete_recurring_${tpl.id}",
                                    confirmButtonTag = "confirm_delete_recurring_${tpl.id}",
                                    leadingActions = {
                                        ExpressiveIconButton(
                                            onClick = {
                                                editingTemplate = tpl
                                                showTemplateForm = true
                                            },
                                            icon = Icons.Default.Edit,
                                            contentDescription = stringResource(R.string.ledger_edit),
                                            style = ExpressiveIconButtonStyle.STANDARD,
                                            iconSize = 18.dp
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTemplateForm) {
        RecurringExpenseFormDialog(
            initialTemplate = editingTemplate,
            existingBanks = existingBanks,
            bankSettings = bankSettings,
            customCategories = customCategories,
            isEnglish = isEnglish,
            onDismiss = { showTemplateForm = false },
            onAddCustomCategory = onAddCustomCategory,
            onSave = { tpl, isNew ->
                onSaveTemplate(tpl, isNew)
                showTemplateForm = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun RecurringExpenseFormDialog(
    initialTemplate: RecurringExpenseTemplate?,
    existingBanks: List<String>,
    bankSettings: List<BankSetting>,
    customCategories: List<String>,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onAddCustomCategory: (String) -> Unit,
    onSave: (RecurringExpenseTemplate, Boolean) -> Unit
) {
    val isNew = initialTemplate == null
    val draftId = remember(initialTemplate) {
        initialTemplate?.id?.takeIf { it.isNotBlank() }
            ?: "drec_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    }
    val todayStr = remember { DailyExpenseEngine.todayIsoString() }
    val mergedBanks = remember(existingBanks, bankSettings) {
        (bankSettings.map { it.bankName.trim() } + existingBanks.map { it.trim() })
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
    }

    var title by remember(initialTemplate) { mutableStateOf(initialTemplate?.title.orEmpty()) }
    var amountText by remember(initialTemplate) { mutableStateOf(initialTemplate?.amount?.toString().orEmpty()) }
    var selectedCategory by remember(initialTemplate) {
        mutableStateOf(initialTemplate?.category ?: DailyExpenseCategory.HOUSING_BILLS.name)
    }
    var paymentMethod by remember(initialTemplate) {
        mutableStateOf(initialTemplate?.paymentMethod ?: DailyPaymentMethod.BANK_TRANSFER)
    }
    var bankName by remember(initialTemplate) { mutableStateOf(initialTemplate?.bankName.orEmpty()) }
    var dayText by remember(initialTemplate) {
        mutableStateOf((initialTemplate?.dayOfMonth ?: 1).toString())
    }
    var notes by remember(initialTemplate) { mutableStateOf(initialTemplate?.notes.orEmpty()) }

    val parsedAmount = amountText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val parsedDay = (dayText.filter { it.isDigit() }.toIntOrNull() ?: 1).coerceIn(1, 31)
    val canSave = title.trim().isNotEmpty() && parsedAmount in 1L..DailyExpenseEngine.MAX_AMOUNT

    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveDialogSurface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .testTag("daily_recurring_form_dialog"),
            contentPadding = PaddingValues(20.dp)
        ) {
            Text(
                text = stringResource(
                    if (isNew) R.string.daily_recurring_form_new else R.string.daily_recurring_form_edit
                ),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpressiveTextField(
                    value = title,
                    onValueChange = { title = it.take(120) },
                    placeholder = stringResource(R.string.daily_recurring_name_placeholder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("daily_recurring_title_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpressiveTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { ch -> ch.isDigit() }.take(9) },
                        placeholder = stringResource(R.string.daily_form_amount_placeholder),
                        leadingIcon = {
                            Text(
                                text = "NT$",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("daily_recurring_amount_input")
                    )
                    ExpressiveTextField(
                        value = dayText,
                        onValueChange = { dayText = it.filter { ch -> ch.isDigit() }.take(2) },
                        placeholder = stringResource(R.string.daily_recurring_day_placeholder),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("daily_recurring_day_input")
                    )
                }

                // 分類選擇
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    DailyExpenseCategory.entries.forEach { preset ->
                        ExpressiveSelectChip(
                            label = stringResource(preset.labelRes),
                            selected = DailyExpenseCategory.isSameCategory(selectedCategory, preset.name),
                            onClick = { selectedCategory = preset.name }
                        )
                    }
                    customCategories.forEach { custom ->
                        ExpressiveSelectChip(
                            label = custom,
                            selected = DailyExpenseCategory.isSameCategory(selectedCategory, custom),
                            onClick = { selectedCategory = custom }
                        )
                    }
                }

                // 付款方式四選一
                ExpressiveConnectedButtonGroup(
                    items = DailyPaymentMethod.entries,
                    selectedItem = paymentMethod,
                    onItemSelected = { method ->
                        paymentMethod = method
                        if (!method.supportsBankAssociation()) bankName = ""
                    },
                    labelProvider = { dailyPaymentMethodLabel(it) },
                    tagProvider = { "daily_recurring_payment_${it.name.lowercase()}" },
                    equalWeights = false
                )

                AnimatedVisibility(visible = paymentMethod.supportsBankAssociation()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (mergedBanks.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                mergedBanks.forEach { bank ->
                                    ExpressiveSelectChip(
                                        label = bank,
                                        selected = bankName.trim().equals(bank, ignoreCase = true),
                                        onClick = { bankName = bank }
                                    )
                                }
                            }
                        }
                        ExpressiveTextField(
                            value = bankName,
                            onValueChange = { bankName = it.take(60) },
                            placeholder = stringResource(R.string.daily_form_bank_placeholder),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                ExpressiveTextField(
                    value = notes,
                    onValueChange = { notes = it.take(500) },
                    placeholder = stringResource(R.string.daily_form_notes_placeholder),
                    singleLine = false,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.OUTLINED,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                ExpressiveButton(
                    onClick = {
                        if (!canSave) return@ExpressiveButton
                        val tpl = RecurringExpenseTemplate(
                            id = draftId,
                            title = title.trim(),
                            amount = parsedAmount,
                            category = selectedCategory,
                            paymentMethod = paymentMethod,
                            bankName = if (paymentMethod.supportsBankAssociation()) bankName.trim() else "",
                            dayOfMonth = parsedDay,
                            startDate = initialTemplate?.startDate?.ifBlank { todayStr } ?: todayStr,
                            active = initialTemplate?.active ?: true,
                            lastGeneratedCycle = initialTemplate?.lastGeneratedCycle,
                            notes = notes.trim(),
                            createdAt = initialTemplate?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                        onSave(tpl, isNew)
                    },
                    enabled = canSave,
                    variant = ExpressiveButtonVariant.FILLED,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("daily_recurring_save_btn")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }
}

/**
 * 自訂日常支出分類管理彈窗（新增、更名連帶更新歷史紀錄、安全刪除回退至其他日常）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun CustomExpenseCategoriesDialog(
    customCategories: List<String>,
    onDismiss: () -> Unit,
    onAddCategory: (String) -> Unit,
    onRenameCategory: (oldName: String, newName: String) -> Unit,
    onDeleteCategory: (String) -> Unit
) {
    var newInput by remember { mutableStateOf("") }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    var renamingTarget by remember { mutableStateOf<String?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var pendingDeleteName by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveDialogSurface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .testTag("daily_custom_categories_dialog"),
            contentPadding = PaddingValues(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Category,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.daily_cat_manage_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                ExpressiveIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    style = ExpressiveIconButtonStyle.STANDARD
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.daily_cat_manage_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveTextField(
                    value = newInput,
                    onValueChange = {
                        newInput = it.take(DailyExpenseCategory.MAX_CATEGORY_LENGTH)
                        errorRes = null
                    },
                    placeholder = stringResource(R.string.daily_cat_custom_input_hint),
                    isError = errorRes != null,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("daily_cat_manage_input")
                )
                ExpressiveButton(
                    onClick = {
                        when (
                            val res = DailyExpenseEngine.validateCustomCategory(
                                rawName = newInput,
                                existingCustomCategories = customCategories
                            )
                        ) {
                            is DailyExpenseCategoryValidationResult.Valid -> {
                                onAddCategory(res.normalizedName)
                                newInput = ""
                                errorRes = null
                            }
                            DailyExpenseCategoryValidationResult.Empty -> errorRes = R.string.daily_cat_err_empty
                            DailyExpenseCategoryValidationResult.TooLong -> errorRes = R.string.daily_cat_err_too_long
                            DailyExpenseCategoryValidationResult.DuplicateBuiltin,
                            DailyExpenseCategoryValidationResult.DuplicateCustom -> errorRes = R.string.daily_cat_err_duplicate
                            DailyExpenseCategoryValidationResult.LimitReached -> errorRes = R.string.daily_cat_err_limit
                        }
                    },
                    enabled = newInput.isNotBlank(),
                    variant = ExpressiveButtonVariant.FILLED,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier.testTag("daily_cat_manage_add_btn")
                ) {
                    Text(stringResource(R.string.action_add))
                }
            }
            errorRes?.let { err ->
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(err),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (customCategories.isEmpty()) {
                    Text(
                        text = stringResource(R.string.daily_cat_manage_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    customCategories.forEach { catName ->
                        if (renamingTarget == catName) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExpressiveTextField(
                                    value = renameInput,
                                    onValueChange = { renameInput = it.take(DailyExpenseCategory.MAX_CATEGORY_LENGTH) },
                                    modifier = Modifier.weight(1f)
                                )
                                ExpressiveIconButton(
                                    onClick = {
                                        val res = DailyExpenseEngine.validateCustomCategory(
                                            rawName = renameInput,
                                            existingCustomCategories = customCategories,
                                            ignoreCategoryName = catName
                                        )
                                        if (res is DailyExpenseCategoryValidationResult.Valid) {
                                            onRenameCategory(catName, res.normalizedName)
                                            renamingTarget = null
                                        }
                                    },
                                    icon = Icons.Default.Check,
                                    contentDescription = stringResource(R.string.action_save),
                                    style = ExpressiveIconButtonStyle.TONAL
                                )
                                ExpressiveIconButton(
                                    onClick = { renamingTarget = null },
                                    icon = Icons.Default.Close,
                                    contentDescription = stringResource(R.string.action_cancel),
                                    style = ExpressiveIconButtonStyle.STANDARD
                                )
                            }
                        } else {
                            ExpressiveListRow(
                                headline = {
                                    Text(
                                        text = catName,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                trailing = {
                                    ExpressiveInlineDeleteAction(
                                        isConfirming = pendingDeleteName == catName,
                                        onRequestDelete = { pendingDeleteName = catName },
                                        onCancelDelete = { pendingDeleteName = null },
                                        onConfirmDelete = {
                                            pendingDeleteName = null
                                            onDeleteCategory(catName)
                                        },
                                        deleteButtonTag = "delete_daily_cat_$catName",
                                        confirmButtonTag = "confirm_delete_daily_cat_$catName",
                                        leadingActions = {
                                            ExpressiveIconButton(
                                                onClick = {
                                                    renamingTarget = catName
                                                    renameInput = catName
                                                },
                                                icon = Icons.Default.Edit,
                                                contentDescription = stringResource(R.string.ledger_edit),
                                                style = ExpressiveIconButtonStyle.STANDARD,
                                                iconSize = 18.dp
                                            )
                                        }
                                    )
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.daily_cat_builtin_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DailyExpenseCategory.entries.forEach { preset ->
                        ExpressiveBadge(
                            text = stringResource(preset.labelRes),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            horizontalPadding = 9.dp,
                            verticalPadding = 4.dp
                        )
                    }
                }
            }
        }
    }
}

/** 信用卡、行動支付與銀行活存轉帳皆支援設定歸屬銀行。 */
private fun DailyPaymentMethod.supportsBankAssociation(): Boolean =
    this == DailyPaymentMethod.CREDIT_CARD ||
        this == DailyPaymentMethod.MOBILE_PAY ||
        this == DailyPaymentMethod.BANK_TRANSFER

