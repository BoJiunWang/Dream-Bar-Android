package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import kotlinx.coroutines.launch
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.AutoSettlementEngine
import io.github.bojiunwang.dreambar.domain.engine.InstallmentCalculator
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * 檔案層級：UI / 新增編輯分期與銀行設定表單彈窗（完全共用 M3 Expressive 元件庫）
 * 套用模式：Controlled Form Composable（State Hoisting + 邊界驗證對齊 Firestore Rules）
 *
 * 為什麼這樣設計（Why）：
 * 全彈窗統一採用共用 `ExpressiveAdaptiveFormSheet`（新增／編輯夢想分期）、`ExpressiveDialogSurface`、
 * `ExpressiveTextField`、`ExpressiveSelectChipRow`（讓「新增分期」與「銀行資訊與結帳日」的銀行快選樣式在明亮／深色模式下 100% 一致且清晰）、
 * `ExpressiveConnectedButtonGroup(onElevatedSurface = true)`、`ExpressiveSwitchRow` 與
 * `ExpressiveInlineDeleteAction`，徹底消除重複樣式定義。
 */

// 夢想分期表單已統一採用共用自適應表單容器 ExpressiveAdaptiveFormSheet（定義於 ExpressiveSurfaces.kt）

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun InstallmentFormDialog(
    initialItem: InstallmentItem?,
    existingBanks: List<String>,
    bankSettings: List<BankSetting>,
    customCategories: List<String>,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onSave: (InstallmentItem, Boolean) -> Unit,
    creditCardAccounts: List<BookkeepingAccount> = emptyList()
) {
    val isNew = initialItem == null
    val formDraftId = remember(initialItem) {
        initialItem?.id?.takeIf { it.isNotBlank() }
            ?: "inst_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    }
    val todayStr = remember { LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE) }
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }

    var itemName by remember(initialItem) { mutableStateOf(initialItem?.itemName ?: "") }
    var bankName by remember(initialItem) { mutableStateOf(initialItem?.bankName ?: "") }
    var totalAmountText by remember(initialItem) {
        mutableStateOf(initialItem?.totalAmount?.toString() ?: "")
    }
    var totalPeriodsText by remember(initialItem) {
        mutableStateOf(initialItem?.totalPeriods?.toString() ?: "12")
    }
    var hasInterest by remember(initialItem) {
        mutableStateOf((initialItem?.interestRate ?: 0.0) > 0.0)
    }
    var interestRateText by remember(initialItem) {
        val initialRate = initialItem?.interestRate ?: 0.0
        mutableStateOf(
            if (initialRate > 0.0) formatInterestRate(initialRate) else ""
        )
    }
    var purchaseDate by remember(initialItem) {
        mutableStateOf(initialItem?.purchaseDate ?: todayStr)
    }
    // 內建 7 種分類統一由 strings.xml（preset.labelRes）解析，與「工具箱 → 自訂夢想分類」完全一致
    val builtinCategoryLabels = InstallmentCategory.entries.map { stringResource(it.labelRes) }
    val initialCategoryLabel = remember(initialItem, builtinCategoryLabels) {
        val raw = initialItem?.category ?: InstallmentCategory.ELECTRONICS.name
        val preset = InstallmentCategory.findPresetOrNull(raw)
        if (preset != null) {
            builtinCategoryLabels[preset.ordinal]
        } else {
            raw.trim().ifEmpty { builtinCategoryLabels[InstallmentCategory.OTHER.ordinal] }
        }
    }
    var categoryText by remember(initialItem, initialCategoryLabel) {
        mutableStateOf(initialCategoryLabel)
    }
    var notes by remember(initialItem) { mutableStateOf(initialItem?.notes ?: "") }
    var reminderEnabled by remember(initialItem) {
        mutableStateOf(initialItem?.reminderEnabled ?: true)
    }
    var validationError by remember { mutableStateOf(false) }
    var showPurchaseDatePicker by remember { mutableStateOf(false) }
    var isSaving by remember(initialItem) { mutableStateOf(false) }

    val parsedTotalAmount = totalAmountText.toLongOrNull() ?: 0L
    val parsedTotalPeriods = totalPeriodsText.toIntOrNull() ?: 0
    val matchedBankSetting = remember(bankName, bankSettings) {
        AutoSettlementEngine.findBankSetting(bankName, bankSettings)
    }
    val fallbackDueDay = initialItem?.billingDay ?: 15
    val progressPreview = remember(purchaseDate, parsedTotalPeriods, matchedBankSetting, fallbackDueDay) {
        if (parsedTotalPeriods in 1..360) {
            AutoSettlementEngine.calculateInitialProgress(
                purchaseDateStr = purchaseDate,
                totalPeriods = parsedTotalPeriods,
                bankSetting = matchedBankSetting,
                fallbackBillingDay = fallbackDueDay
            )
        } else {
            null
        }
    }
    val shouldRecalculateProgress = initialItem == null ||
        purchaseDate != initialItem.purchaseDate ||
        parsedTotalPeriods != initialItem.totalPeriods ||
        !bankName.trim().equals(initialItem.bankName.trim(), ignoreCase = true)
    val effectiveRemainingPeriods = if (initialItem == null || shouldRecalculateProgress) {
        progressPreview?.remainingPeriods ?: parsedTotalPeriods.coerceIn(0, 360)
    } else {
        initialItem.remainingPeriods.coerceIn(0, parsedTotalPeriods.coerceAtLeast(1))
    }
    val effectivePaidPeriods = (parsedTotalPeriods.coerceAtLeast(0) - effectiveRemainingPeriods).coerceAtLeast(0)
    val effectiveInterestRate = if (hasInterest) {
        (interestRateText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, 100.0)
    } else {
        0.0
    }
    val calculatedSchedule = remember(parsedTotalAmount, parsedTotalPeriods, effectiveInterestRate) {
        if (parsedTotalAmount > 0L && parsedTotalPeriods in 1..360) {
            InstallmentCalculator.calculate(
                totalAmount = parsedTotalAmount,
                totalPeriods = parsedTotalPeriods,
                annualInterestRatePercent = effectiveInterestRate
            )
        } else {
            null
        }
    }

    val activeCreditCards = remember(creditCardAccounts, bankSettings) {
        creditCardAccounts.filter { card ->
            card.active &&
                card.type == BookkeepingAccountType.CREDIT_CARD &&
                (
                    card.linkedBankName.isNotBlank() ||
                        StatementReconciliationEngine.matchExistingBank(card.name, bankSettings) != null
                    )
        }
    }
    var selectedCreditCardId by remember(initialItem) { mutableStateOf<String?>(null) }
    val quickBanks = remember(existingBanks, bankSettings) {
        (bankSettings.map { it.bankName } + existingBanks + AccountBalanceEngine.DEFAULT_TW_BANKS)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { StatementReconciliationEngine.normalizeBankKey(it).ifBlank { it.lowercase() } }
            .take(10)
    }
    val quickCategories = remember(customCategories, builtinCategoryLabels) {
        val seen = LinkedHashSet<String>()
        buildList {
            (customCategories + builtinCategoryLabels).forEach { label ->
                val clean = label.trim()
                if (clean.isNotEmpty() && seen.add(clean.lowercase())) {
                    add(clean)
                }
            }
        }
    }

    val fieldInvalidMsg = stringResource(R.string.validation_field_invalid)
    val itemNameInvalid = validationError && itemName.isBlank()
    val bankNameInvalid = validationError && bankName.isBlank()
    val totalAmountInvalid = validationError && parsedTotalAmount <= 0L
    val totalPeriodsInvalid = validationError && parsedTotalPeriods !in 1..360

    val initialInterestRateText = remember(initialItem) {
        val initialRate = initialItem?.interestRate ?: 0.0
        if (initialRate > 0.0) formatInterestRate(initialRate) else ""
    }
    val isDirty = itemName != (initialItem?.itemName ?: "") ||
        bankName != (initialItem?.bankName ?: "") ||
        totalAmountText != (initialItem?.totalAmount?.toString() ?: "") ||
        totalPeriodsText != (initialItem?.totalPeriods?.toString() ?: "12") ||
        hasInterest != ((initialItem?.interestRate ?: 0.0) > 0.0) ||
        interestRateText != initialInterestRateText ||
        purchaseDate != (initialItem?.purchaseDate ?: todayStr) ||
        categoryText != initialCategoryLabel ||
        notes != (initialItem?.notes ?: "") ||
        reminderEnabled != (initialItem?.reminderEnabled ?: true)

    // 儲存失敗時把第一個錯誤欄位捲進畫面；各欄位各一個 requester
    val scope = rememberCoroutineScope()
    val itemNameBring = remember { BringIntoViewRequester() }
    val bankNameBring = remember { BringIntoViewRequester() }
    val totalAmountBring = remember { BringIntoViewRequester() }
    val totalPeriodsBring = remember { BringIntoViewRequester() }

    ExpressiveAdaptiveFormSheet(
        onDismiss = onDismiss,
        isDirty = isDirty,
        sheetTestTag = "installment_form_sheet"
    ) { requestDismiss ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        if (isNew) R.string.modal_add_installment else R.string.modal_edit_installment
                    ),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            ExpressiveIconButton(
                onClick = requestDismiss,
                icon = Icons.Default.Close,
                contentDescription = stringResource(R.string.action_close),
                style = ExpressiveIconButtonStyle.STANDARD,
                modifier = Modifier.testTag("installment_form_close_btn")
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
                ExpressiveTextField(
                    value = itemName,
                    onValueChange = { itemName = it; validationError = false },
                    label = stringResource(R.string.field_item_name),
                    isError = itemNameInvalid,
                    supportingText = fieldInvalidMsg.takeIf { itemNameInvalid },
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(itemNameBring)
                        .testTag("input_item_name")
                )

                if (activeCreditCards.isNotEmpty()) {
                    Text(
                        text = stringResource(R.string.installment_credit_card_quick_pick),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveSelectChipRow(
                        items = activeCreditCards,
                        isSelected = { card ->
                            if (selectedCreditCardId != null) {
                                selectedCreditCardId == card.id
                            } else {
                                val cardBank = card.linkedBankName.trim().ifBlank {
                                    StatementReconciliationEngine.matchExistingBank(card.name, bankSettings)?.bankName.orEmpty()
                                }
                                val matchingCount = activeCreditCards.count { other ->
                                    val otherBank = other.linkedBankName.trim().ifBlank {
                                        StatementReconciliationEngine.matchExistingBank(other.name, bankSettings)?.bankName.orEmpty()
                                    }
                                    cardBank.isNotEmpty() && otherBank.isNotEmpty() &&
                                        StatementReconciliationEngine.isSameBank(cardBank, otherBank)
                                }
                                matchingCount == 1 &&
                                    bankName.isNotBlank() &&
                                    cardBank.isNotEmpty() &&
                                    StatementReconciliationEngine.isSameBank(bankName, cardBank)
                            }
                        },
                        labelProvider = { card ->
                            if (card.linkedBankName.isNotBlank() &&
                                !card.name.contains(card.linkedBankName, ignoreCase = true)
                            ) {
                                "${card.name} · ${card.linkedBankName}"
                            } else {
                                card.name
                            }
                        },
                        onItemClick = { card ->
                            val resolvedBank = card.linkedBankName.trim().ifBlank {
                                StatementReconciliationEngine.matchExistingBank(card.name, bankSettings)?.bankName
                                    ?: ""
                            }
                            if (resolvedBank.isNotBlank()) {
                                selectedCreditCardId = card.id
                                bankName = resolvedBank
                                validationError = false
                            }
                        },
                        tagProvider = { "installment_card_chip_${it.id}" }
                    )
                }

                ExpressiveTextField(
                    value = bankName,
                    onValueChange = { input ->
                        bankName = input
                        selectedCreditCardId?.let { cardId ->
                            val selectedCard = activeCreditCards.firstOrNull { it.id == cardId }
                            val cardBank = selectedCard?.linkedBankName?.trim().orEmpty()
                            if (cardBank.isEmpty() || !StatementReconciliationEngine.isSameBank(input, cardBank)) {
                                selectedCreditCardId = null
                            }
                        }
                        validationError = false
                    },
                    label = stringResource(R.string.field_bank_name),
                    isError = bankNameInvalid,
                    supportingText = fieldInvalidMsg.takeIf { bankNameInvalid },
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(bankNameBring)
                        .testTag("input_bank_name")
                )

                // 統一共用 M3 Expressive 高辨識度銀行快選列（與「銀行資訊與結帳日」100% 一致）
                ExpressiveSelectChipRow(
                    items = quickBanks,
                    isSelected = { bank ->
                        bankName.isNotBlank() && StatementReconciliationEngine.isSameBank(bankName, bank)
                    },
                    labelProvider = { it },
                    onItemClick = { bank ->
                        selectedCreditCardId?.let { cardId ->
                            val selectedCard = activeCreditCards.firstOrNull { it.id == cardId }
                            val cardBank = selectedCard?.linkedBankName?.trim().orEmpty()
                            if (cardBank.isEmpty() || !StatementReconciliationEngine.isSameBank(bank, cardBank)) {
                                selectedCreditCardId = null
                            }
                        }
                        bankName = bank
                        validationError = false
                    },
                    tagProvider = { "installment_bank_chip_$it" }
                )

                ExpressiveTextField(
                    value = totalAmountText,
                    onValueChange = { raw ->
                        totalAmountText = raw.filter { it.isDigit() }
                        validationError = false
                    },
                    label = stringResource(R.string.field_total_amount),
                    isError = totalAmountInvalid,
                    supportingText = fieldInvalidMsg.takeIf { totalAmountInvalid },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(totalAmountBring)
                        .testTag("input_total_amount")
                )

                ExpressiveTextField(
                    value = totalPeriodsText,
                    onValueChange = { raw ->
                        totalPeriodsText = raw.filter { it.isDigit() }
                        validationError = false
                    },
                    label = stringResource(R.string.field_total_periods),
                    isError = totalPeriodsInvalid,
                    supportingText = fieldInvalidMsg.takeIf { totalPeriodsInvalid },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .bringIntoViewRequester(totalPeriodsBring)
                        .testTag("input_total_periods")
                )

                // 勾選式分期利率開關（預設 0%，打勾才展開年利率設定欄）
                ExpressiveSurfacePanel(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                // 整列 toggleable：標籤 + 勾選狀態合併為單一 Checkbox 語意節點
                                .toggleable(
                                    value = hasInterest,
                                    role = Role.Checkbox,
                                    onValueChange = { checked ->
                                        hasInterest = checked
                                        if (!checked) interestRateText = ""
                                    }
                                )
                                .padding(vertical = 4.dp)
                                .testTag("checkbox_has_interest"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = hasInterest,
                                onCheckedChange = null
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.field_has_interest_checkbox),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        val motion = MaterialTheme.motionScheme
                        CompatCapturedAnimatedVisibility(
                            visible = hasInterest,
                            enter = fadeIn(motion.fastEffectsSpec()) +
                                expandVertically(motion.defaultSpatialSpec()),
                            exit = fadeOut(motion.fastEffectsSpec()) +
                                shrinkVertically(motion.defaultSpatialSpec())
                        ) {
                            ExpressiveTextField(
                                value = interestRateText,
                                onValueChange = { raw ->
                                    interestRateText = sanitizeDecimalRateInput(raw)
                                },
                                label = stringResource(R.string.field_interest_rate_label),
                                placeholder = stringResource(R.string.field_interest_rate_hint),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                                    .testTag("input_interest_rate")
                            )
                        }
                    }
                }

                // 自動試算分期明細摘要卡片（遵循 M3 primaryContainer / onPrimaryContainer 嚴格配對）
                val previewOnContainer = MaterialTheme.colorScheme.onPrimaryContainer
                val previewOnContainerMuted = previewOnContainer.copy(alpha = 0.78f)
                ExpressiveSurfacePanel(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = previewOnContainer,
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = stringResource(R.string.calc_schedule_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = previewOnContainer
                        )
                        if (calculatedSchedule == null) {
                            Text(
                                text = stringResource(R.string.calc_schedule_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = previewOnContainerMuted
                            )
                        } else if (calculatedSchedule.hasDistinctFirstPeriod) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.calc_first_period_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = previewOnContainerMuted
                                    )
                                    Text(
                                        text = "NT$${numFmt.format(calculatedSchedule.firstPeriodAmount)}",
                                        style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                                        color = previewOnContainer,
                                        modifier = Modifier.testTag("preview_first_period_amount")
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(
                                            R.string.calc_regular_period_label,
                                            calculatedSchedule.totalPeriods
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = previewOnContainerMuted
                                    )
                                    Text(
                                        text = "NT$${numFmt.format(calculatedSchedule.regularPeriodAmount)}",
                                        style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                                        color = previewOnContainer,
                                        modifier = Modifier.testTag("preview_regular_period_amount")
                                    )
                                }
                            }
                            Text(
                                text = stringResource(
                                    R.string.calc_remainder_note,
                                    numFmt.format(calculatedSchedule.firstPeriodRemainder)
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = previewOnContainerMuted
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(
                                        R.string.calc_even_period_label,
                                        calculatedSchedule.totalPeriods
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = previewOnContainerMuted
                                )
                                Text(
                                    text = "NT$${numFmt.format(calculatedSchedule.regularPeriodAmount)}",
                                    style = MaterialTheme.typography.titleLargeEmphasized.tabular(),
                                    color = previewOnContainer,
                                    modifier = Modifier.testTag("preview_regular_period_amount")
                                )
                            }
                        }

                        if (calculatedSchedule != null && calculatedSchedule.totalInterest > 0L) {
                            HorizontalDivider(
                                color = previewOnContainer.copy(alpha = 0.22f)
                            )
                            Text(
                                text = stringResource(
                                    R.string.calc_interest_summary,
                                    numFmt.format(calculatedSchedule.totalInterest),
                                    numFmt.format(calculatedSchedule.totalPayable)
                                ),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = previewOnContainerMuted
                            )
                        }

                        if (parsedTotalPeriods in 1..360) {
                            HorizontalDivider(
                                color = previewOnContainer.copy(alpha = 0.22f)
                            )
                            val progressSummaryText = if (effectiveRemainingPeriods == 0) {
                                stringResource(R.string.calc_initial_progress_paid_off, parsedTotalPeriods)
                            } else {
                                stringResource(
                                    R.string.calc_initial_progress_summary,
                                    effectivePaidPeriods,
                                    parsedTotalPeriods,
                                    effectiveRemainingPeriods
                                )
                            }
                            Text(
                                text = progressSummaryText,
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = previewOnContainer,
                                modifier = Modifier.testTag("preview_initial_progress")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    ExpressiveTextField(
                        value = purchaseDate,
                        onValueChange = {},
                        label = stringResource(R.string.field_purchase_date),
                        readOnly = true,
                        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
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
                    val purchaseDateLabel = stringResource(R.string.field_purchase_date)
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(androidx.compose.material3.OutlinedTextFieldDefaults.shape)
                            .clickable(
                                role = Role.Button,
                                onClick = { showPurchaseDatePicker = true }
                            )
                            // 覆蓋層是唯一的點擊目標，補上標籤讓 TalkBack 讀得出是哪個欄位
                            .semantics { contentDescription = purchaseDateLabel }
                            .testTag("input_purchase_date")
                    )
                }

                ExpressiveSurfacePanel(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    val scheduleHint = if (matchedBankSetting != null) {
                        stringResource(
                            R.string.field_bank_schedule_synced,
                            matchedBankSetting.statementClosingDay,
                            matchedBankSetting.paymentDueDay
                        )
                    } else {
                        stringResource(R.string.field_bank_schedule_unconfigured, fallbackDueDay)
                    }
                    Text(
                        text = scheduleHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("bank_schedule_sync_hint")
                    )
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
                    minLines = 2,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )

                ExpressiveSwitchRow(
                    title = stringResource(R.string.field_reminder_enabled),
                    checked = reminderEnabled,
                    onCheckedChange = { reminderEnabled = it },
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                )

            }

            Spacer(modifier = Modifier.height(16.dp))

            // 捲動區外的固定錯誤摘要：不論捲到哪都看得到；liveRegion 讓 TalkBack 在出現時播報
            if (validationError) {
                Text(
                    text = fieldInvalidMsg,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                ExpressiveButton(
                    onClick = requestDismiss,
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier.testTag("installment_form_cancel_btn")
                ) {
                    Text(stringResource(R.string.ledger_cancel))
                }
                Spacer(modifier = Modifier.width(8.dp))
                ExpressiveButton(
                    onClick = {
                        if (isSaving) return@ExpressiveButton
                        val totalAmt = totalAmountText.toLongOrNull() ?: 0L
                        val totalP = totalPeriodsText.toIntOrNull() ?: 0

                        if (itemName.isBlank() || bankName.isBlank() || totalAmt <= 0L || totalP !in 1..360) {
                            validationError = true
                            val firstInvalid = when {
                                itemName.isBlank() -> itemNameBring
                                bankName.isBlank() -> bankNameBring
                                totalAmt <= 0L -> totalAmountBring
                                else -> totalPeriodsBring
                            }
                            scope.launch { firstInvalid.bringIntoView() }
                            return@ExpressiveButton
                        }
                        isSaving = true
                        val resolvedDueDay = AutoSettlementEngine.effectiveDueDay(fallbackDueDay, matchedBankSetting)
                        val schedule = InstallmentCalculator.calculate(
                            totalAmount = totalAmt,
                            totalPeriods = totalP,
                            annualInterestRatePercent = effectiveInterestRate
                        )
                        val resolvedCycle = if (initialItem == null || shouldRecalculateProgress) {
                            progressPreview?.lastAutoSettledCycle
                        } else {
                            initialItem.lastAutoSettledCycle ?: progressPreview?.lastAutoSettledCycle
                        }
                        val result = InstallmentItem(
                            id = formDraftId,
                            itemName = itemName.trim(),
                            bankName = bankName.trim(),
                            totalAmount = totalAmt,
                            totalPeriods = totalP,
                            remainingPeriods = effectiveRemainingPeriods.coerceIn(0, totalP),
                            amountPerPeriod = schedule.regularPeriodAmount,
                            firstPeriodAmount = schedule.firstPeriodAmount,
                            interestRate = schedule.annualInterestRatePercent,
                            billingDay = resolvedDueDay,
                            purchaseDate = purchaseDate.ifBlank { todayStr },
                            category = InstallmentCategory.normalizeForStorage(categoryText),
                            notes = notes.trim(),
                            reminderEnabled = reminderEnabled,
                            lastAutoSettledCycle = resolvedCycle,
                            createdAt = initialItem?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                        onSave(result, isNew)
                    },
                    enabled = !isSaving,
                    variant = ExpressiveButtonVariant.FILLED,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier.testTag("save_installment_button")
                ) {
                    Text(stringResource(R.string.action_save))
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
 * 使用不可變 java.time API 將 yyyy-MM-dd 字串以 UTC 午夜解析為毫秒，避免 DatePicker 跨時區偏移一天。
 */
private fun parseUtcDateMillis(dateStr: String): Long? = runCatching {
    LocalDate.parse(dateStr.trim(), DateTimeFormatter.ISO_LOCAL_DATE)
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
}.getOrNull()

private fun formatUtcDateMillis(millis: Long): String =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .format(DateTimeFormatter.ISO_LOCAL_DATE)

private fun sanitizeDecimalRateInput(raw: String): String {
    var dotSeen = false
    val sb = StringBuilder()
    for (ch in raw) {
        when {
            ch.isDigit() -> sb.append(ch)
            ch == '.' && !dotSeen -> {
                dotSeen = true
                if (sb.isEmpty()) sb.append('0')
                sb.append('.')
            }
        }
    }
    val cleaned = sb.toString().take(6)
    val parsed = cleaned.toDoubleOrNull()
    return if (parsed != null && parsed > 100.0) "100" else cleaned
}

private fun formatInterestRate(rate: Double): String {
    return if (rate % 1.0 == 0.0) {
        rate.toInt().toString()
    } else {
        String.format(Locale.US, "%.2f", rate).trimEnd('0').trimEnd('.')
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BankSettingsDialog(
    bankSettings: List<BankSetting>,
    existingBanks: List<String>,
    onDismiss: () -> Unit,
    onSaveBank: (BankSetting, Boolean) -> Unit,
    onDeleteBank: (String) -> Unit,
    onSavedFeedback: (String) -> Unit = {},
    onDeletedFeedback: (String) -> Unit = {},
    unconfiguredBanks: List<String>? = null,
    initialSelectedBankName: String? = null,
    accounts: List<BookkeepingAccount> = emptyList(),
    onQuickAddAccountForBank: ((BookkeepingAccountType, String) -> Unit)? = null,
    onEditAccount: ((BookkeepingAccount) -> Unit)? = null,
    onBindExistingAccountToBank: ((BookkeepingAccount, String) -> Unit)? = null,
    isEnglish: Boolean = false
) {
    var isDirty by remember { mutableStateOf(false) }

    ExpressiveAdaptiveFormSheet(
        onDismiss = onDismiss,
        isDirty = isDirty,
        sheetTestTag = "bank_settings_sheet",
        sheetHeightFraction = 0.90f,
        wideDialogHeight = 680.dp
    ) { requestDismiss ->
        BankSettingsDialogContent(
            bankSettings = bankSettings,
            existingBanks = existingBanks,
            onDismiss = requestDismiss,
            onSaveBank = onSaveBank,
            onDeleteBank = onDeleteBank,
            onSavedFeedback = onSavedFeedback,
            onDeletedFeedback = onDeletedFeedback,
            unconfiguredBanks = unconfiguredBanks,
            initialSelectedBankName = initialSelectedBankName,
            accounts = accounts,
            onQuickAddAccountForBank = onQuickAddAccountForBank,
            onEditAccount = onEditAccount,
            onBindExistingAccountToBank = onBindExistingAccountToBank,
            isEnglish = isEnglish,
            embeddedInSheet = true,
            onDirtyChange = { isDirty = it }
        )
    }
}

/**
 * [BankSettingsDialog] 之無外層 Window 內容元件，供正式對話框與 `android preview render` 靜態預覽共用。
 *
 * 設計亮點：
 * 1. 「新增／更新銀行設定」常駐底部操作列與「關閉」並列，移除中段「取消編輯」按鈕；儲存完成後自動關閉彈窗，
 *    並透過 Snackbar 提示已儲存的銀行名稱。
 * 2. 關聯帳戶區塊支援三種操作：點擊既有已關聯帳戶晶片開啟編輯／刪除彈窗、點擊「綁定既有帳戶」一鍵關聯未綁定或他行帳戶、
 *    以及「＋信用卡／＋行動支付／＋活存」快速建立新帳戶。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun BankSettingsDialogContent(
    bankSettings: List<BankSetting>,
    existingBanks: List<String>,
    onDismiss: () -> Unit,
    onSaveBank: (BankSetting, Boolean) -> Unit,
    onDeleteBank: (String) -> Unit,
    onSavedFeedback: (String) -> Unit = {},
    onDeletedFeedback: (String) -> Unit = {},
    unconfiguredBanks: List<String>? = null,
    initialSelectedBankName: String? = null,
    accounts: List<BookkeepingAccount> = emptyList(),
    onQuickAddAccountForBank: ((BookkeepingAccountType, String) -> Unit)? = null,
    onEditAccount: ((BookkeepingAccount) -> Unit)? = null,
    onBindExistingAccountToBank: ((BookkeepingAccount, String) -> Unit)? = null,
    isEnglish: Boolean = false,
    embeddedInSheet: Boolean = false,
    onDirtyChange: (Boolean) -> Unit = {}
) {
    var editingId by remember { mutableStateOf<String?>(null) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    var bankName by remember { mutableStateOf("") }
    var closingDay by remember { mutableStateOf(15) }
    var dueDay by remember { mutableStateOf(28) }
    var baselineBankName by remember { mutableStateOf("") }
    var baselineClosingDay by remember { mutableStateOf(15) }
    var baselineDueDay by remember { mutableStateOf(28) }
    var validationError by remember { mutableStateOf(false) }

    val isDirty = bankName != baselineBankName ||
        closingDay != baselineClosingDay ||
        dueDay != baselineDueDay
    LaunchedEffect(isDirty) {
        onDirtyChange(isDirty)
    }

    val unconfiguredLedgerBanks = remember(unconfiguredBanks, existingBanks, bankSettings) {
        unconfiguredBanks ?: existingBanks.filter { candidate ->
            bankSettings.none { setting ->
                StatementReconciliationEngine.isSameBank(candidate, setting.bankName)
            }
        }
    }
    val quickPickBanks = remember(bankSettings, existingBanks) {
        (bankSettings.map { it.bankName } + existingBanks + AccountBalanceEngine.DEFAULT_TW_BANKS)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { StatementReconciliationEngine.normalizeBankKey(it).ifBlank { it.lowercase() } }
            .take(10)
    }

    // 選擇銀行（點擊已設定列、未設定提示或快選晶片）皆透過別名引擎自動帶入既有結帳／繳款日；若為新銀行則重設為預設 15／28 日
    fun selectBankForForm(name: String) {
        validationError = false
        pendingDeleteId = null
        val matched = StatementReconciliationEngine.matchExistingBank(name, bankSettings)
        if (matched != null) {
            editingId = matched.id
            bankName = matched.bankName
            closingDay = matched.statementClosingDay.coerceIn(1, 31)
            dueDay = matched.paymentDueDay.coerceIn(1, 31)
        } else {
            editingId = null
            bankName = name.trim()
            closingDay = 15
            dueDay = 28
        }
        baselineBankName = bankName
        baselineClosingDay = closingDay
        baselineDueDay = dueDay
    }

    LaunchedEffect(initialSelectedBankName) {
        if (!initialSelectedBankName.isNullOrBlank()) {
            selectBankForForm(initialSelectedBankName)
        }
    }

    // 新增銀行完成後，當 bankSettings 同步回填新紀錄時自動對齊 editingId，讓按鈕平滑切換為「更新銀行設定」
    LaunchedEffect(bankSettings, bankName) {
        val trimmed = bankName.trim()
        if (trimmed.isNotEmpty()) {
            val matched = StatementReconciliationEngine.matchExistingBank(trimmed, bankSettings)
            if (matched != null && editingId == null) {
                editingId = matched.id
            } else if (editingId != null && bankSettings.none { it.id == editingId }) {
                editingId = matched?.id
            }
        }
    }

    val linkedAccountsForCurrentBank = remember(bankName, accounts) {
        if (bankName.isBlank()) {
            emptyList()
        } else {
            AccountBalanceEngine.findLinkedAccountsForBank(bankName, accounts)
        }
    }

    // 篩選可一鍵綁定至目前銀行的既有帳戶（信用卡／行動支付／活存，且尚未綁定此銀行；未綁定者排在最前）
    val bindableExistingAccounts = remember(bankName, accounts) {
        val activeBank = bankName.trim()
        if (activeBank.isEmpty()) {
            emptyList()
        } else {
            accounts
                .filter { acct ->
                    acct.active &&
                        (acct.type == BookkeepingAccountType.CREDIT_CARD ||
                            acct.type == BookkeepingAccountType.E_WALLET ||
                            acct.type == BookkeepingAccountType.BANK) &&
                        !(acct.linkedBankName.isNotBlank() &&
                            StatementReconciliationEngine.isSameBank(acct.linkedBankName, activeBank))
                }
                .sortedWith(
                    compareBy<BookkeepingAccount>(
                        { if (it.linkedBankName.isBlank()) 0 else 1 },
                        { it.type.ordinal },
                        { it.sortOrder },
                        { it.name }
                    )
                )
        }
    }

    fun saveCurrentBank() {
        val trimmedName = bankName.trim()
        if (trimmedName.isEmpty()) {
            validationError = true
            return
        }
        val existing = bankSettings.firstOrNull { it.id == editingId }
            ?: StatementReconciliationEngine.matchExistingBank(trimmedName, bankSettings)
        val setting = BankSetting(
            id = existing?.id ?: "",
            bankName = trimmedName,
            statementClosingDay = closingDay.coerceIn(1, 31),
            paymentDueDay = dueDay.coerceIn(1, 31),
            createdAt = existing?.createdAt ?: System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        onSaveBank(setting, existing == null)
        onSavedFeedback(trimmedName)
        baselineBankName = bankName
        baselineClosingDay = closingDay
        baselineDueDay = dueDay
        validationError = false
        onDismiss()
    }

    val bankNameInvalid = validationError && bankName.trim().isEmpty()
    val fieldInvalidMsg = stringResource(R.string.validation_field_invalid)

    val body: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
            ExpressiveModalHeader(
                title = stringResource(R.string.bank_modal_title),
                icon = Icons.Default.AccountBalance,
                onClose = onDismiss
            )

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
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
                        isSelected = { bank ->
                            bankName.isNotBlank() && StatementReconciliationEngine.isSameBank(bankName, bank)
                        },
                        labelProvider = { it },
                        onItemClick = { selectBankForForm(it) },
                        tagProvider = { "bank_unconfigured_chip_$it" }
                    )
                }

                Text(
                    text = stringResource(R.string.bank_quick_pick),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ExpressiveSelectChipRow(
                    items = quickPickBanks,
                    isSelected = { bank ->
                        bankName.isNotBlank() && StatementReconciliationEngine.isSameBank(bankName, bank)
                    },
                    labelProvider = { it },
                    onItemClick = { selectBankForForm(it) },
                    tagProvider = { "bank_quick_chip_$it" }
                )

                ExpressiveTextField(
                    value = bankName,
                    onValueChange = {
                        bankName = it.take(60)
                        if (it.isBlank()) {
                            editingId = null
                        }
                        validationError = false
                    },
                    label = stringResource(R.string.field_bank_name),
                    isError = bankNameInvalid,
                    supportingText = fieldInvalidMsg.takeIf { bankNameInvalid },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bank_setting_name_input")
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    ExpressiveDayOfMonthField(
                        day = closingDay,
                        onDaySelected = { closingDay = it },
                        label = stringResource(R.string.bank_field_closing),
                        fieldTestTag = "bank_setting_closing_input",
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveDayOfMonthField(
                        day = dueDay,
                        onDaySelected = { dueDay = it },
                        label = stringResource(R.string.bank_field_due),
                        fieldTestTag = "bank_setting_due_input",
                        modifier = Modifier.weight(1f)
                    )
                }

                // 1:N 銀行關聯帳戶管理區（點擊編輯／刪除、綁定既有帳戶、快速新增信用卡／行動支付／活存）
                if (bankName.trim().isNotEmpty()) {
                    val activeBankLabel = bankName.trim()
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier.testTag("bank_setting_linked_accounts_panel")
                    ) {
                        Text(
                            text = stringResource(R.string.bank_linked_accounts_title, activeBankLabel),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (linkedAccountsForCurrentBank.isNotEmpty() && onEditAccount != null) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.bank_linked_accounts_tap_edit_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        if (linkedAccountsForCurrentBank.isEmpty()) {
                            Text(
                                text = stringResource(R.string.bank_linked_accounts_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                linkedAccountsForCurrentBank.forEach { linked ->
                                    val chipContainer = when (linked.type) {
                                        BookkeepingAccountType.CREDIT_CARD -> MaterialTheme.colorScheme.primaryContainer
                                        BookkeepingAccountType.E_WALLET -> MaterialTheme.colorScheme.tertiaryContainer
                                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                    val chipContent = when (linked.type) {
                                        BookkeepingAccountType.CREDIT_CARD -> MaterialTheme.colorScheme.onPrimaryContainer
                                        BookkeepingAccountType.E_WALLET -> MaterialTheme.colorScheme.onTertiaryContainer
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    val chipLabel = "${linked.name} · ${stringResource(linked.type.labelRes)}"
                                    ExpressiveBadge(
                                        text = chipLabel,
                                        leadingIcon = bookkeepingAccountIcon(linked.type),
                                        containerColor = chipContainer,
                                        contentColor = chipContent,
                                        horizontalPadding = 8.dp,
                                        verticalPadding = 4.dp,
                                        textStyle = MaterialTheme.typography.labelSmall,
                                        onClick = onEditAccount?.let { cb -> { cb(linked) } },
                                        modifier = Modifier.testTag("bank_linked_account_badge_${linked.id}")
                                    )
                                }
                            }
                        }

                        if (onBindExistingAccountToBank != null && bindableExistingAccounts.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.bank_bind_existing_accounts_title),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bank_bind_existing_accounts_row"),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                bindableExistingAccounts.forEach { candidate ->
                                    val candidateLabel = if (candidate.linkedBankName.isNotBlank()) {
                                        "${candidate.name} (${candidate.linkedBankName})"
                                    } else {
                                        "${candidate.name} · ${stringResource(candidate.type.labelRes)}"
                                    }
                                    ExpressiveBadge(
                                        text = candidateLabel,
                                        leadingIcon = Icons.Default.Link,
                                        leadingIconTint = MaterialTheme.colorScheme.primary,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        contentColor = MaterialTheme.colorScheme.onSurface,
                                        onClick = { onBindExistingAccountToBank(candidate, activeBankLabel) },
                                        modifier = Modifier.testTag("bank_bind_existing_account_${candidate.id}")
                                    )
                                }
                            }
                        }

                        if (onQuickAddAccountForBank != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                ExpressiveButton(
                                    onClick = {
                                        onQuickAddAccountForBank(BookkeepingAccountType.CREDIT_CARD, activeBankLabel)
                                    },
                                    variant = ExpressiveButtonVariant.TONAL,
                                    size = ExpressiveButtonSize.SMALL,
                                    hasStartIcon = true,
                                    modifier = Modifier.testTag("bank_quick_add_credit_card_btn")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.bank_quick_add_credit_card))
                                }
                                ExpressiveButton(
                                    onClick = {
                                        onQuickAddAccountForBank(BookkeepingAccountType.E_WALLET, activeBankLabel)
                                    },
                                    variant = ExpressiveButtonVariant.TONAL,
                                    size = ExpressiveButtonSize.SMALL,
                                    hasStartIcon = true,
                                    modifier = Modifier.testTag("bank_quick_add_e_wallet_btn")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.bank_quick_add_e_wallet))
                                }
                                ExpressiveButton(
                                    onClick = {
                                        onQuickAddAccountForBank(BookkeepingAccountType.BANK, activeBankLabel)
                                    },
                                    variant = ExpressiveButtonVariant.TONAL,
                                    size = ExpressiveButtonSize.SMALL,
                                    hasStartIcon = true,
                                    modifier = Modifier.testTag("bank_quick_add_bank_btn")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.bank_quick_add_bank))
                                }
                            }
                        }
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
                        val isEditing = editingId == bank.id
                        val bankContentColor = if (isEditing) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                        val bankSubtitleColor = if (isEditing) {
                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val rowLinkedAccounts = remember(bank.bankName, accounts) {
                            AccountBalanceEngine.findLinkedAccountsForBank(bank.bankName, accounts)
                        }
                        ExpressiveListRow(
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.large)
                                .clickable(role = Role.Button) { selectBankForForm(bank.bankName) }
                                .testTag("bank_setting_row_${bank.id}"),
                            containerColor = if (isEditing) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            headline = {
                                Text(
                                    text = bank.bankName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = bankContentColor
                                )
                            },
                            supporting = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = stringResource(
                                            R.string.bank_col_closing_due,
                                            bank.statementClosingDay.toString(),
                                            bank.paymentDueDay.toString()
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = bankSubtitleColor
                                    )
                                    if (rowLinkedAccounts.isNotEmpty()) {
                                        Text(
                                            text = stringResource(
                                                R.string.bank_linked_accounts_summary_fmt,
                                                rowLinkedAccounts.size,
                                                AccountBalanceEngine.formatLinkedAccountsSummaryNames(
                                                    accounts = rowLinkedAccounts,
                                                    isEnglish = isEnglish
                                                )
                                            ),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = bankSubtitleColor
                                        )
                                    }
                                }
                            },
                            trailing = {
                                ExpressiveInlineDeleteAction(
                                    isConfirming = pendingDeleteId == bank.id,
                                    onRequestDelete = { pendingDeleteId = bank.id },
                                    onCancelDelete = { pendingDeleteId = null },
                                    onConfirmDelete = {
                                        pendingDeleteId = null
                                        if (editingId == bank.id) {
                                            editingId = null
                                            bankName = ""
                                            closingDay = 15
                                            dueDay = 28
                                            baselineBankName = ""
                                            baselineClosingDay = 15
                                            baselineDueDay = 28
                                        }
                                        onDeleteBank(bank.id)
                                        onDeletedFeedback(bank.bankName)
                                    },
                                    deleteButtonTag = "delete_bank_${bank.id}",
                                    confirmButtonTag = "confirm_delete_bank_${bank.id}",
                                    leadingActions = {
                                        ExpressiveIconButton(
                                            onClick = { selectBankForForm(bank.bankName) },
                                            icon = Icons.Default.Edit,
                                            contentDescription = stringResource(R.string.ledger_edit),
                                            style = ExpressiveIconButtonStyle.STANDARD,
                                            iconSize = 18.dp,
                                            modifier = Modifier.testTag("edit_bank_${bank.id}")
                                        )
                                    }
                                )
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.TONAL,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier.testTag("close_bank_settings_btn")
                ) {
                    Text(stringResource(R.string.action_close))
                }
                ExpressiveButton(
                    onClick = { saveCurrentBank() },
                    variant = ExpressiveButtonVariant.FILLED,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_bank_setting_btn")
                ) {
                    Text(
                        text = stringResource(
                            if (editingId != null) R.string.bank_update_button else R.string.bank_add_button
                        ),
                        maxLines = 2,
                        textAlign = TextAlign.Center,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
    }

    if (embeddedInSheet) {
        Column(modifier = Modifier.fillMaxWidth()) {
            body()
        }
    } else {
        // 固定銀行設定彈窗高度，避免編輯、新增或刪除銀行時造成整體彈窗高度跳動
        ExpressiveDialogSurface(
            modifier = Modifier
                .padding(16.dp)
                .height(640.dp)
        ) {
            body()
        }
    }
}

@Preview(name = "BankSettingsDialog ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 412)
@Composable
private fun BankSettingsDialogPreviewZh() {
    InstallmentLedgerTheme {
        BankSettingsDialogContent(
            bankSettings = listOf(
                BankSetting(id = "b-esun", bankName = "玉山銀行", statementClosingDay = 7, paymentDueDay = 22),
                BankSetting(id = "b-cathay", bankName = "國泰世華", statementClosingDay = 5, paymentDueDay = 20)
            ),
            existingBanks = listOf("玉山銀行", "國泰世華", "中國信託"),
            unconfiguredBanks = listOf("中國信託"),
            initialSelectedBankName = "玉山銀行",
            accounts = listOf(
                BookkeepingAccount(
                    id = "c-ubear",
                    name = "U Bear",
                    type = BookkeepingAccountType.CREDIT_CARD,
                    linkedBankName = "玉山銀行"
                ),
                BookkeepingAccount(
                    id = "c-unicard",
                    name = "Unicard",
                    type = BookkeepingAccountType.CREDIT_CARD,
                    linkedBankName = "玉山銀行"
                ),
                BookkeepingAccount(
                    id = "w-pxpay",
                    name = "全支付",
                    type = BookkeepingAccountType.E_WALLET,
                    linkedBankName = "玉山銀行"
                ),
                BookkeepingAccount(
                    id = "c-unlinked",
                    name = "信用卡",
                    type = BookkeepingAccountType.CREDIT_CARD,
                    linkedBankName = ""
                )
            ),
            onQuickAddAccountForBank = { _, _ -> },
            onEditAccount = {},
            onBindExistingAccountToBank = { _, _ -> },
            onDismiss = {},
            onSaveBank = { _, _ -> },
            onDeleteBank = {},
            isEnglish = false
        )
    }
}

@Preview(name = "BankSettingsDialog EN", locale = "en", showBackground = true, widthDp = 412)
@Composable
private fun BankSettingsDialogPreviewEn() {
    InstallmentLedgerTheme {
        BankSettingsDialogContent(
            bankSettings = listOf(
                BankSetting(id = "b-esun", bankName = "E.SUN Bank", statementClosingDay = 7, paymentDueDay = 22),
                BankSetting(id = "b-cathay", bankName = "Cathay United", statementClosingDay = 5, paymentDueDay = 20)
            ),
            existingBanks = listOf("E.SUN Bank", "Cathay United", "CTBC Bank"),
            unconfiguredBanks = listOf("CTBC Bank"),
            initialSelectedBankName = "E.SUN Bank",
            accounts = listOf(
                BookkeepingAccount(
                    id = "c-ubear",
                    name = "U Bear",
                    type = BookkeepingAccountType.CREDIT_CARD,
                    linkedBankName = "E.SUN Bank"
                ),
                BookkeepingAccount(
                    id = "c-unicard",
                    name = "Unicard",
                    type = BookkeepingAccountType.CREDIT_CARD,
                    linkedBankName = "E.SUN Bank"
                ),
                BookkeepingAccount(
                    id = "w-pxpay",
                    name = "PX Pay Plus",
                    type = BookkeepingAccountType.E_WALLET,
                    linkedBankName = "E.SUN Bank"
                ),
                BookkeepingAccount(
                    id = "c-unlinked",
                    name = "Credit Card",
                    type = BookkeepingAccountType.CREDIT_CARD,
                    linkedBankName = ""
                )
            ),
            onQuickAddAccountForBank = { _, _ -> },
            onEditAccount = {},
            onBindExistingAccountToBank = { _, _ -> },
            onDismiss = {},
            onSaveBank = { _, _ -> },
            onDeleteBank = {},
            isEnglish = true
        )
    }
}
