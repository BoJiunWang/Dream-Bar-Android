package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.AutoSettlementEngine
import io.github.bojiunwang.dreambar.domain.engine.CharityDonationEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationFrequency
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.CharityDonationStatus
import io.github.bojiunwang.dreambar.domain.model.CharityPaymentMethod
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * 檔案層級：UI / 愛心公益互動表單彈窗集合（新增／編輯捐款、調整常態捐款金額）
 * 套用模式：Stateless Modal Dialogs + Live Domain Engine Schedule Preview
 *
 * 為什麼這樣設計（Why）：
 * 1. 將「新建／編輯捐款」與「調整常態金額」拆成獨立對話框，避免使用者直接覆寫原金額而破壞過去已捐總額與往年報稅數字。
 * 2. 表單內嵌 `CharityDonationEngine` 即時試算預估年捐與下次扣款日，送出時使用草稿 ID 與 `isSaving` 防連點鎖確保資料冪等。
 */

@Composable
fun charityFrequencyLabel(frequency: CharityDonationFrequency): String = when (frequency) {
    CharityDonationFrequency.MONTHLY -> stringResource(R.string.charity_freq_monthly)
    CharityDonationFrequency.QUARTERLY -> stringResource(R.string.charity_freq_quarterly)
    CharityDonationFrequency.YEARLY -> stringResource(R.string.charity_freq_yearly)
    CharityDonationFrequency.CUSTOM_MONTHS -> stringResource(R.string.charity_freq_custom_months)
    CharityDonationFrequency.ONE_TIME -> stringResource(R.string.charity_kind_one_time)
}

/**
 * 卡片與摘要專用的週期顯示文案：自訂月份顯示實際勾選月份（如「1、8、12 月」／「Jan, Aug, Dec」），
 * 其餘固定週期回傳標準週期標籤（每月／每季／每年）。
 */
@Composable
fun charityScheduleFrequencyDisplay(donation: CharityDonation): String {
    if (donation.frequency != CharityDonationFrequency.CUSTOM_MONTHS) {
        return charityFrequencyLabel(donation.frequency)
    }
    val isEnglish = LocalConfiguration.current.locales.get(0)?.language == "en"
    val fallbackMonth = CharityDonationEngine.parseLocalDate(donation.startDate)?.monthValue ?: 1
    val effectiveMonths = CharityDonationEngine.effectiveCustomMonths(donation, fallbackMonth)
    return CharityDonationEngine.formatCustomMonthsSummary(effectiveMonths, isEnglish)
}

@Composable
fun charityPaymentMethodLabel(method: CharityPaymentMethod): String = when (method) {
    CharityPaymentMethod.CREDIT_CARD -> stringResource(R.string.charity_method_credit_card)
    CharityPaymentMethod.BANK_TRANSFER -> stringResource(R.string.charity_method_bank_transfer)
    CharityPaymentMethod.OTHER -> stringResource(R.string.charity_method_other)
}

/**
 * 新增或編輯愛心公益捐款彈窗（支援常態定額含自訂月份複選、單筆捐款、信用卡銀行扣款日自動同步與原生日期選擇器）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharityDonationFormDialog(
    initialDonation: CharityDonation?,
    initialKind: CharityDonationKind = CharityDonationKind.RECURRING,
    existingBanks: List<String>,
    bankSettings: List<BankSetting> = emptyList(),
    onDismiss: () -> Unit,
    onSave: (CharityDonation, Boolean) -> Unit
) {
    val isNew = initialDonation == null
    val draftId = remember(initialDonation) {
        initialDonation?.id?.takeIf { it.isNotBlank() }
            ?: "chr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    }
    val today = remember { LocalDate.now() }
    val todayStr = remember(today) { today.format(DateTimeFormatter.ISO_LOCAL_DATE) }
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val isEnglish = LocalConfiguration.current.locales.get(0)?.language == "en"
    val monthShortLabels = stringArrayResource(R.array.charity_month_short_labels)

    // 合併既有銀行名稱與銀行帳單設定名稱，確保已設定信用卡繳款日的銀行一律出現在快選列中
    val mergedBanks = remember(existingBanks, bankSettings) {
        (bankSettings.map { it.bankName.trim() } + existingBanks.map { it.trim() })
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase(Locale.ROOT) }
    }

    var isSaving by remember(initialDonation) { mutableStateOf(false) }
    var orgName by remember(initialDonation) { mutableStateOf(initialDonation?.organizationName.orEmpty()) }
    var kind by remember(initialDonation, initialKind) {
        mutableStateOf(initialDonation?.kind ?: initialKind)
    }
    var amountText by remember(initialDonation) {
        mutableStateOf(initialDonation?.amount?.toString() ?: "500")
    }
    var frequency by remember(initialDonation) {
        mutableStateOf(
            initialDonation?.frequency?.takeUnless { it == CharityDonationFrequency.ONE_TIME }
                ?: CharityDonationFrequency.MONTHLY
        )
    }
    var startDate by remember(initialDonation) {
        mutableStateOf(initialDonation?.startDate?.ifBlank { todayStr } ?: todayStr)
    }
    val initialStartMonth = remember(initialDonation, today) {
        CharityDonationEngine.parseLocalDate(initialDonation?.startDate)?.monthValue ?: today.monthValue
    }
    var customMonths by remember(initialDonation, initialStartMonth) {
        mutableStateOf(
            initialDonation?.normalizedCustomMonths?.ifEmpty { listOf(initialStartMonth) }
                ?: listOf(initialStartMonth)
        )
    }
    var showCustomMonthMinHint by remember { mutableStateOf(false) }
    var deductionDayText by remember(initialDonation) {
        mutableStateOf((initialDonation?.deductionDay ?: today.dayOfMonth).toString())
    }
    var paymentMethod by remember(initialDonation) {
        mutableStateOf(initialDonation?.paymentMethod ?: CharityPaymentMethod.CREDIT_CARD)
    }
    var bankName by remember(initialDonation) { mutableStateOf(initialDonation?.bankName.orEmpty()) }
    var reminderEnabled by remember(initialDonation) {
        mutableStateOf(initialDonation?.reminderEnabled ?: true)
    }
    var notes by remember(initialDonation) { mutableStateOf(initialDonation?.notes.orEmpty()) }
    var showValidationError by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    // 當「信用卡扣款」搭配已設定繳款日的銀行時，自動連動並鎖定為該銀行信用卡的扣款日
    val matchedBankSetting = remember(paymentMethod, bankName, bankSettings) {
        if (paymentMethod == CharityPaymentMethod.CREDIT_CARD && bankName.isNotBlank()) {
            AutoSettlementEngine.findBankSetting(bankName, bankSettings)
        } else {
            null
        }
    }
    val isBankDueDayLinked = kind == CharityDonationKind.RECURRING && matchedBankSetting != null

    LaunchedEffect(isBankDueDayLinked, matchedBankSetting?.paymentDueDay) {
        val syncedDay = matchedBankSetting?.paymentDueDay?.coerceIn(1, 31)
        if (isBankDueDayLinked && syncedDay != null) {
            deductionDayText = syncedDay.toString()
        }
    }

    val parsedAmount = amountText.replace(",", "").trim().toLongOrNull()
    val parsedDay = deductionDayText.trim().toIntOrNull()?.coerceIn(1, 31) ?: today.dayOfMonth
    val effectiveDeductionDay = if (isBankDueDayLinked) {
        matchedBankSetting.paymentDueDay.coerceIn(1, 31)
    } else {
        parsedDay
    }
    val normalizedCustomMonths = remember(customMonths, startDate, today) {
        val fallbackMonth = CharityDonationEngine.parseLocalDate(startDate)?.monthValue ?: today.monthValue
        customMonths.filter { it in 1..12 }.distinct().sorted().ifEmpty { listOf(fallbackMonth) }
    }

    // 即時試算常態定額預估年捐與下次扣款日（含自訂月份與銀行信用卡扣款日連動）
    val livePreview = remember(
        kind,
        parsedAmount,
        frequency,
        startDate,
        effectiveDeductionDay,
        normalizedCustomMonths
    ) {
        if (kind != CharityDonationKind.RECURRING || parsedAmount == null || parsedAmount <= 0L) {
            null
        } else {
            val safeAmt = parsedAmount.coerceIn(1L, CharityDonationEngine.MAX_AMOUNT)
            val annualEst = when (frequency) {
                CharityDonationFrequency.MONTHLY -> safeAmt * 12L
                CharityDonationFrequency.QUARTERLY -> safeAmt * 4L
                CharityDonationFrequency.YEARLY -> safeAmt
                CharityDonationFrequency.CUSTOM_MONTHS -> safeAmt * normalizedCustomMonths.size.toLong()
                CharityDonationFrequency.ONE_TIME -> safeAmt
            }
            val draft = CharityDonation(
                id = draftId,
                organizationName = orgName.ifBlank { "Preview" },
                kind = CharityDonationKind.RECURRING,
                amount = safeAmt,
                frequency = frequency,
                customMonths = if (frequency == CharityDonationFrequency.CUSTOM_MONTHS) {
                    normalizedCustomMonths
                } else {
                    emptyList()
                },
                deductionDay = effectiveDeductionDay,
                startDate = startDate.ifBlank { todayStr },
                status = CharityDonationStatus.ACTIVE
            )
            val nextDate = CharityDonationEngine.nextDeductionDate(draft, today)
            annualEst to (nextDate?.format(DateTimeFormatter.ISO_LOCAL_DATE) ?: startDate)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveDialogSurface(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.VolunteerActivism,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (isNew) R.string.charity_form_title_new else R.string.charity_form_title_edit
                        ),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                ExpressiveIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    style = ExpressiveIconButtonStyle.STANDARD,
                    modifier = Modifier.testTag("charity_form_close_btn")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 固定捲動表單視口高度（小螢幕或鍵盤彈出時自動受限於父容器上限），
            // 避免切換「常態定額／單筆捐款」展開或收合週期與扣款日欄位時，整張彈窗上下跳動。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(500.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 捐款型態（常態定額／單筆捐款）
                Text(
                    text = stringResource(R.string.charity_form_kind_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ExpressiveConnectedButtonGroup(
                    items = CharityDonationKind.entries,
                    selectedItem = kind,
                    onItemSelected = { kind = it },
                    labelProvider = { item ->
                        stringResource(
                            if (item == CharityDonationKind.RECURRING) {
                                R.string.charity_kind_recurring
                            } else {
                                R.string.charity_kind_one_time
                            }
                        )
                    },
                    tagProvider = { item -> "charity_kind_${item.name.lowercase()}" },
                    equalWeights = true,
                    showCheckmarkWhenSelected = true,
                    onElevatedSurface = true
                )

                // 受贈單位名稱
                ExpressiveTextField(
                    value = orgName,
                    onValueChange = {
                        orgName = it.take(120)
                        showValidationError = false
                    },
                    label = stringResource(R.string.charity_form_org_label),
                    placeholder = stringResource(R.string.charity_form_org_placeholder),
                    isError = showValidationError && orgName.isBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("charity_form_org_input")
                )

                // 金額
                ExpressiveTextField(
                    value = amountText,
                    onValueChange = { raw ->
                        amountText = raw.filter { it.isDigit() }.take(9)
                        showValidationError = false
                    },
                    label = stringResource(R.string.charity_form_amount_label),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = showValidationError && (parsedAmount == null || parsedAmount <= 0L),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("charity_form_amount_input")
                )

                // 常態定額專屬設定：週期與自訂扣款月份
                if (kind == CharityDonationKind.RECURRING) {
                    Text(
                        text = stringResource(R.string.charity_form_freq_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    ExpressiveConnectedButtonGroup(
                        items = CharityDonationFrequency.recurringOptions,
                        selectedItem = frequency,
                        onItemSelected = { selectedFreq ->
                            frequency = selectedFreq
                            showCustomMonthMinHint = false
                            if (selectedFreq == CharityDonationFrequency.CUSTOM_MONTHS && customMonths.isEmpty()) {
                                val fallbackMonth = CharityDonationEngine.parseLocalDate(startDate)?.monthValue
                                    ?: today.monthValue
                                customMonths = listOf(fallbackMonth)
                            }
                        },
                        labelProvider = { freq -> charityFrequencyLabel(freq) },
                        tagProvider = { freq -> "charity_freq_${freq.name.lowercase()}" },
                        equalWeights = true,
                        onElevatedSurface = true
                    )

                    if (frequency == CharityDonationFrequency.CUSTOM_MONTHS) {
                        val selectedMonthSet = remember(customMonths) { customMonths.toSet() }
                        val monthRows = remember { listOf(listOf(1, 2, 3, 4), listOf(5, 6, 7, 8), listOf(9, 10, 11, 12)) }
                        val toggleMonth: (Int) -> Unit = { month ->
                            if (month in selectedMonthSet) {
                                if (selectedMonthSet.size > 1) {
                                    customMonths = (selectedMonthSet - month).sorted()
                                    showCustomMonthMinHint = false
                                } else {
                                    showCustomMonthMinHint = true
                                }
                            } else {
                                customMonths = (selectedMonthSet + month).sorted()
                                showCustomMonthMinHint = false
                            }
                        }

                        ExpressiveSurfacePanel(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            shape = MaterialTheme.shapes.large,
                            contentPadding = PaddingValues(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("charity_custom_months_panel")
                        ) {
                            Text(
                                text = stringResource(R.string.charity_form_custom_months_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                monthRows.forEach { rowMonths ->
                                    ExpressiveMultiSelectButtonGroup(
                                        items = rowMonths,
                                        selectedItems = selectedMonthSet,
                                        onItemToggle = toggleMonth,
                                        labelProvider = { m ->
                                            monthShortLabels.getOrElse(m - 1) { "$m" }
                                        },
                                        tagProvider = { m -> "charity_custom_month_$m" },
                                        equalWeights = true,
                                        showCheckmarkWhenSelected = false,
                                        onElevatedSurface = true
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(
                                    R.string.charity_form_custom_months_summary,
                                    normalizedCustomMonths.size,
                                    CharityDonationEngine.formatCustomMonthsSummary(normalizedCustomMonths, isEnglish)
                                ),
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("charity_custom_months_summary")
                            )
                            if (showCustomMonthMinHint) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.charity_form_custom_months_min_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.testTag("charity_custom_months_min_hint")
                                )
                            }
                        }
                    }
                }

                // 起始日／捐款日 + 扣款日並排
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    val dateLabel = stringResource(
                        if (kind == CharityDonationKind.RECURRING) {
                            R.string.charity_form_start_date_label
                        } else {
                            R.string.charity_form_donation_date_label
                        }
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        ExpressiveTextField(
                            value = startDate,
                            onValueChange = {},
                            label = dateLabel,
                            readOnly = true,
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = dateLabel
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(MaterialTheme.shapes.small)
                                .semantics { contentDescription = dateLabel }
                                .clickable(role = Role.Button) { showDatePicker = true }
                                .testTag("charity_form_date_picker_btn")
                        )
                    }

                    if (kind == CharityDonationKind.RECURRING) {
                        ExpressiveTextField(
                            value = if (isBankDueDayLinked) effectiveDeductionDay.toString() else deductionDayText,
                            onValueChange = { raw ->
                                if (!isBankDueDayLinked) {
                                    deductionDayText = raw.filter { it.isDigit() }.take(2)
                                }
                            },
                            label = stringResource(
                                if (isBankDueDayLinked) {
                                    R.string.charity_form_deduction_day_linked_label
                                } else {
                                    R.string.charity_form_deduction_day_label
                                }
                            ),
                            readOnly = isBankDueDayLinked,
                            trailingIcon = if (isBankDueDayLinked) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            } else {
                                null
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(0.85f)
                                .testTag("charity_form_deduction_day_input")
                        )
                    }
                }

                // 付款方式
                Text(
                    text = stringResource(R.string.charity_form_payment_method_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ExpressiveConnectedButtonGroup(
                    items = CharityPaymentMethod.entries,
                    selectedItem = paymentMethod,
                    onItemSelected = { paymentMethod = it },
                    labelProvider = { method -> charityPaymentMethodLabel(method) },
                    tagProvider = { method -> "charity_method_${method.name.lowercase()}" },
                    equalWeights = true,
                    onElevatedSurface = true
                )

                // 扣款銀行／信用卡（選填＋快速選擇列）
                ExpressiveTextField(
                    value = bankName,
                    onValueChange = { bankName = it.take(60) },
                    label = stringResource(R.string.charity_form_bank_label),
                    placeholder = stringResource(R.string.charity_form_bank_placeholder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("charity_form_bank_input")
                )

                if (mergedBanks.isNotEmpty()) {
                    ExpressiveSelectChipRow(
                        items = mergedBanks,
                        isSelected = { bank -> bankName.trim().equals(bank, ignoreCase = true) },
                        labelProvider = { bank -> bank },
                        onItemClick = { bank -> bankName = bank },
                        tagProvider = { bank -> "charity_form_bank_chip_$bank" }
                    )
                }

                if (isBankDueDayLinked) {
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("charity_form_bank_due_day_hint")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CreditCard,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Text(
                                text = stringResource(
                                    R.string.charity_form_bank_due_day_synced,
                                    matchedBankSetting.bankName,
                                    effectiveDeductionDay
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                if (kind == CharityDonationKind.RECURRING) {
                    ExpressiveSwitchRow(
                        title = stringResource(R.string.charity_form_reminder_label),
                        subtitle = stringResource(R.string.charity_form_reminder_desc),
                        checked = reminderEnabled,
                        onCheckedChange = { reminderEnabled = it },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        switchModifier = Modifier.testTag("charity_form_reminder_switch")
                    )
                }

                ExpressiveTextField(
                    value = notes,
                    onValueChange = { notes = it.take(500) },
                    label = stringResource(R.string.charity_form_notes_label),
                    singleLine = false,
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("charity_form_notes_input")
                )

                if (livePreview != null) {
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.72f),
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        shape = MaterialTheme.shapes.large,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.charity_form_preview_title),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(
                                R.string.charity_form_preview_annual,
                                "NT$${numFmt.format(livePreview.first)}",
                                livePreview.second
                            ),
                            style = MaterialTheme.typography.titleSmall.tabular(),
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }

                if (showValidationError) {
                    Text(
                        text = stringResource(R.string.charity_form_validation_error),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.OUTLINED,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("charity_form_cancel_btn")
                ) {
                    Text(stringResource(R.string.ledger_cancel))
                }
                ExpressiveButton(
                    onClick = {
                        if (isSaving) return@ExpressiveButton
                        val trimmedOrg = orgName.trim()
                        val validAmount = parsedAmount?.takeIf { it > 0L }
                        if (trimmedOrg.isEmpty() || validAmount == null) {
                            showValidationError = true
                            return@ExpressiveButton
                        }
                        isSaving = true
                        val resolvedDay = if (kind == CharityDonationKind.RECURRING) {
                            effectiveDeductionDay
                        } else {
                            runCatching { LocalDate.parse(startDate).dayOfMonth }.getOrDefault(today.dayOfMonth)
                        }
                        val resolvedStatus = when {
                            kind == CharityDonationKind.ONE_TIME -> CharityDonationStatus.COMPLETED
                            initialDonation?.status == CharityDonationStatus.PAUSED -> CharityDonationStatus.PAUSED
                            else -> CharityDonationStatus.ACTIVE
                        }
                        val resolvedFrequency = if (kind == CharityDonationKind.RECURRING) {
                            if (frequency == CharityDonationFrequency.ONE_TIME) {
                                CharityDonationFrequency.MONTHLY
                            } else {
                                frequency
                            }
                        } else {
                            CharityDonationFrequency.ONE_TIME
                        }
                        val resolvedCustomMonths = if (
                            kind == CharityDonationKind.RECURRING &&
                            resolvedFrequency == CharityDonationFrequency.CUSTOM_MONTHS
                        ) {
                            normalizedCustomMonths
                        } else {
                            emptyList()
                        }
                        val result = CharityDonation(
                            id = draftId,
                            organizationName = trimmedOrg,
                            kind = kind,
                            amount = validAmount.coerceIn(1L, CharityDonationEngine.MAX_AMOUNT),
                            frequency = resolvedFrequency,
                            customMonths = resolvedCustomMonths,
                            deductionDay = resolvedDay.coerceIn(1, 31),
                            startDate = startDate.ifBlank { todayStr },
                            status = resolvedStatus,
                            pausedSince = if (resolvedStatus == CharityDonationStatus.PAUSED) initialDonation?.pausedSince else null,
                            paymentMethod = paymentMethod,
                            bankName = bankName.trim(),
                            reminderEnabled = if (kind == CharityDonationKind.RECURRING) reminderEnabled else false,
                            notes = notes.trim(),
                            amountHistory = initialDonation?.amountHistory.orEmpty(),
                            pauseIntervals = initialDonation?.pauseIntervals.orEmpty(),
                            createdAt = initialDonation?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                        onSave(result, isNew)
                    },
                    enabled = !isSaving,
                    variant = ExpressiveButtonVariant.FILLED,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("charity_form_save_btn")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = remember(startDate) {
            runCatching {
                LocalDate.parse(startDate).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }.getOrElse {
                today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
            }
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                ExpressiveButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            startDate = picked.format(DateTimeFormatter.ISO_LOCAL_DATE)
                            if (isNew && !isBankDueDayLinked) {
                                deductionDayText = picked.dayOfMonth.toString()
                            }
                        }
                        showDatePicker = false
                    },
                    variant = ExpressiveButtonVariant.TEXT
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                ExpressiveButton(
                    onClick = { showDatePicker = false },
                    variant = ExpressiveButtonVariant.TEXT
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
 * 調整常態定額捐款金額彈窗：透過 `effectiveYearMonth` 保留過去已扣款歷史，不回溯污染歷年報稅總額。
 */
@Composable
fun CharityAdjustAmountDialog(
    donation: CharityDonation,
    onDismiss: () -> Unit,
    onConfirm: (newAmount: Long, effectiveYearMonth: YearMonth, note: String) -> Unit
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val thisMonth = remember { YearMonth.now() }
    val nextMonth = remember(thisMonth) { thisMonth.plusMonths(1) }
    val ymFmt = remember { DateTimeFormatter.ofPattern("yyyy-MM", Locale.US) }

    var newAmountText by remember(donation) { mutableStateOf(donation.amount.toString()) }
    var useNextMonth by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }

    val selectedYm = if (useNextMonth) nextMonth else thisMonth

    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        ExpressiveDialogSurface(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.charity_adjust_title),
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
                text = donation.organizationName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.charity_adjust_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(12.dp))
            ExpressiveBadge(
                text = stringResource(
                    R.string.charity_adjust_current_label,
                    "NT$${numFmt.format(donation.amount)}"
                ),
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
            )

            Spacer(modifier = Modifier.height(12.dp))
            ExpressiveTextField(
                value = newAmountText,
                onValueChange = { raw ->
                    newAmountText = raw.filter { it.isDigit() }.take(9)
                    showError = false
                },
                label = stringResource(R.string.charity_adjust_new_amount_label),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = showError,
                supportingText = stringResource(R.string.charity_adjust_error).takeIf { showError },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("charity_adjust_amount_input")
            )

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = stringResource(R.string.charity_adjust_effective_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(6.dp))
            ExpressiveConnectedButtonGroup(
                items = listOf(false, true),
                selectedItem = useNextMonth,
                onItemSelected = { useNextMonth = it },
                labelProvider = { isNext ->
                    if (isNext) {
                        stringResource(R.string.charity_adjust_next_month, nextMonth.format(ymFmt))
                    } else {
                        stringResource(R.string.charity_adjust_this_month, thisMonth.format(ymFmt))
                    }
                },
                tagProvider = { isNext -> if (isNext) "charity_adjust_next_ym" else "charity_adjust_this_ym" },
                equalWeights = true,
                onElevatedSurface = true
            )

            Spacer(modifier = Modifier.height(12.dp))
            ExpressiveTextField(
                value = note,
                onValueChange = { note = it.take(80) },
                label = stringResource(R.string.charity_adjust_note_label),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("charity_adjust_note_input")
            )

            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.OUTLINED,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.ledger_cancel))
                }
                ExpressiveButton(
                    onClick = {
                        val parsed = newAmountText.toLongOrNull()
                        if (parsed == null || parsed <= 0L) {
                            showError = true
                            return@ExpressiveButton
                        }
                        onConfirm(
                            parsed.coerceIn(1L, CharityDonationEngine.MAX_AMOUNT),
                            selectedYm,
                            note.trim()
                        )
                    },
                    variant = ExpressiveButtonVariant.FILLED,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("charity_adjust_confirm_btn")
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            }
        }
    }
}
