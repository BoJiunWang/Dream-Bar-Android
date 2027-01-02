package io.github.bojiunwang.dreambar.ui.components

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.MortgageAmortizationEngine
import io.github.bojiunwang.dreambar.domain.model.BankDiffDiagnostic
import io.github.bojiunwang.dreambar.domain.model.BankDiffReasonType
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.MortgagePaymentOverride
import io.github.bojiunwang.dreambar.domain.model.MortgagePrepayment
import io.github.bojiunwang.dreambar.domain.model.MortgageRateSegment
import io.github.bojiunwang.dreambar.domain.model.MortgageRepaymentMethod
import io.github.bojiunwang.dreambar.domain.model.MortgageScheduleSummary
import io.github.bojiunwang.dreambar.domain.model.PrepaymentStrategy
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

/**
 * 檔案層級：UI / 築巢房貸互動表單集合（新增編輯、丟大招還本、利率風向、帳單捉蟲雷達）
 * 套用模式：Stateless Adaptive Form Sheet / Modal Dialogs + Live Domain Engine Preview
 *
 * 為什麼這樣設計（Why）：
 * 新增／編輯房貸表單統一採用共用 `ExpressiveAdaptiveFormSheet`（手機為底部工作表、寬螢幕為自適應對話框），
 * 並搭配 `isDirty` 兩段式防誤關保護（`DiscardFormChangesDialog`）；其餘輕量彈窗統一採用 M3 Expressive
 * 高色階容器（`ExpressiveDialogSurface` -> `surfaceContainerHigh`），內部巢狀試算預覽與按鈕群組一律提升至
 * `surfaceContainerHighest`，維持清晰色彩層次並確保雙 SDK 相容。
 */

@Composable
fun formatMortgageCurrency(amount: Long): String {
    val fmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    return "NT$${fmt.format(amount)}"
}

@Composable
fun formatSignedCurrencyDelta(delta: Long): String {
    val fmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    return when {
        delta > 0L -> "+NT$${fmt.format(delta)}"
        delta < 0L -> "-NT$${fmt.format(abs(delta))}"
        else -> "NT$0"
    }
}

@Composable
fun formatSavedMonthsText(months: Int): String {
    val safe = months.coerceAtLeast(0)
    val years = safe / 12
    val rem = safe % 12
    return if (years > 0) {
        stringResource(R.string.mortgage_duration_years_months, years, rem)
    } else {
        stringResource(R.string.mortgage_duration_months_only, rem)
    }
}

fun formatRateString(rate: Double): String =
    String.format(Locale.US, "%.3f", rate).trimEnd('0').trimEnd('.')

@Composable
fun bankDiffReasonDescription(diagnostic: BankDiffDiagnostic): String = when (diagnostic.likelyReason) {
    BankDiffReasonType.EXACT_MATCH -> stringResource(R.string.mortgage_diag_reason_exact)
    BankDiffReasonType.ROUNDING_ONLY -> stringResource(R.string.mortgage_diag_reason_rounding)
    BankDiffReasonType.ACTUAL_365_DAYS -> stringResource(R.string.mortgage_diag_reason_365, diagnostic.daysInMonth)
    BankDiffReasonType.ACTUAL_366_DAYS -> stringResource(R.string.mortgage_diag_reason_366, diagnostic.daysInMonth)
    BankDiffReasonType.MID_CYCLE_RATE_CHANGE -> stringResource(R.string.mortgage_diag_reason_mid_rate)
    BankDiffReasonType.ODD_FIRST_PERIOD_DAYS -> stringResource(R.string.mortgage_diag_reason_first_period)
    BankDiffReasonType.OTHER_BANK_RULE -> stringResource(R.string.mortgage_diag_reason_other)
}

/**
 * 新增或編輯築巢房貸表單（支援最長 40 年、寬限期、本息／本金均攤與即時試算預覽）。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MortgageFormDialog(
    initialLoan: MortgageLoan?,
    existingBanks: List<String>,
    onDismiss: () -> Unit,
    onSave: (MortgageLoan, Boolean) -> Unit
) {
    val isNew = initialLoan == null
    val draftLoanId = remember(initialLoan) {
        initialLoan?.id?.takeIf { it.isNotBlank() }
            ?: "mort_${UUID.randomUUID().toString().replace("-", "").take(12)}"
    }
    val todayStr = remember { LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE) }
    var isSaving by remember(initialLoan) { mutableStateOf(false) }

    var loanName by remember { mutableStateOf(initialLoan?.loanName.orEmpty()) }
    var bankName by remember { mutableStateOf(initialLoan?.bankName.orEmpty()) }
    var principalText by remember { mutableStateOf(initialLoan?.principalAmount?.toString() ?: "10000000") }
    var yearsText by remember { mutableStateOf(((initialLoan?.totalMonths ?: 360) / 12).coerceIn(1, 40).toString()) }
    var graceYearsText by remember { mutableStateOf(((initialLoan?.gracePeriodMonths ?: 0) / 12).coerceIn(0, 10).toString()) }
    var rateText by remember { mutableStateOf(initialLoan?.initialAnnualRate?.let { formatRateString(it) } ?: "2.185") }
    var startDate by remember { mutableStateOf(initialLoan?.startDate ?: todayStr) }
    var paymentDay by remember { mutableStateOf((initialLoan?.paymentDay ?: 15).coerceIn(1, 31)) }
    var method by remember { mutableStateOf(initialLoan?.repaymentMethod ?: MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT) }
    var bankActualText by remember { mutableStateOf(initialLoan?.bankActualMonthlyPayment?.toString().orEmpty()) }
    var notes by remember { mutableStateOf(initialLoan?.notes.orEmpty()) }
    var showValidationError by remember { mutableStateOf(false) }
    var showStartDatePicker by remember { mutableStateOf(false) }

    val parsedPrincipal = principalText.replace(",", "").trim().toLongOrNull()
    val parsedYears = yearsText.trim().toIntOrNull()
    val parsedGraceYears = graceYearsText.trim().toIntOrNull() ?: 0
    val parsedRate = rateText.trim().toDoubleOrNull()
    val parsedBankActual = bankActualText.replace(",", "").trim().toLongOrNull()?.takeIf { it > 0L }

    val previewSummary = remember(
        parsedPrincipal,
        parsedYears,
        parsedGraceYears,
        parsedRate,
        method,
        startDate,
        paymentDay
    ) {
        if (parsedPrincipal != null && parsedPrincipal > 0L && parsedYears != null && parsedYears in 1..40 && parsedRate != null && parsedRate in 0.0..30.0) {
            val months = (parsedYears * 12).coerceIn(12, 480)
            val grace = (parsedGraceYears * 12).coerceIn(0, (months - 1).coerceAtLeast(0))
            val draft = MortgageLoan(
                id = initialLoan?.id ?: "preview",
                loanName = loanName.ifBlank { "Preview" },
                bankName = bankName.ifBlank { "Bank" },
                principalAmount = parsedPrincipal.coerceIn(1L, MortgageAmortizationEngine.MAX_PRINCIPAL),
                totalMonths = months,
                gracePeriodMonths = grace,
                repaymentMethod = method,
                startDate = startDate.ifBlank { todayStr },
                paymentDay = paymentDay.coerceIn(1, 31),
                initialAnnualRate = parsedRate,
                rateSegments = initialLoan?.rateSegments.orEmpty(),
                prepayments = initialLoan?.prepayments.orEmpty(),
                paymentOverrides = initialLoan?.paymentOverrides.orEmpty()
            )
            MortgageAmortizationEngine.calculateSchedule(draft)
        } else {
            null
        }
    }

    val initialPrincipalText = initialLoan?.principalAmount?.toString() ?: "10000000"
    val initialYearsText = ((initialLoan?.totalMonths ?: 360) / 12).coerceIn(1, 40).toString()
    val initialGraceYearsText = ((initialLoan?.gracePeriodMonths ?: 0) / 12).coerceIn(0, 10).toString()
    val initialRateText = initialLoan?.initialAnnualRate?.let { formatRateString(it) } ?: "2.185"
    val initialStartDate = initialLoan?.startDate ?: todayStr
    val initialPaymentDay = (initialLoan?.paymentDay ?: 15).coerceIn(1, 31)
    val isDirty = loanName != initialLoan?.loanName.orEmpty() ||
        bankName != initialLoan?.bankName.orEmpty() ||
        principalText != initialPrincipalText ||
        yearsText != initialYearsText ||
        graceYearsText != initialGraceYearsText ||
        rateText != initialRateText ||
        startDate != initialStartDate ||
        paymentDay != initialPaymentDay ||
        method != (initialLoan?.repaymentMethod ?: MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT) ||
        bankActualText != initialLoan?.bankActualMonthlyPayment?.toString().orEmpty() ||
        notes != initialLoan?.notes.orEmpty()

    ExpressiveAdaptiveFormSheet(
        onDismiss = onDismiss,
        isDirty = isDirty,
        sheetTestTag = "mortgage_form_sheet"
    ) { requestDismiss ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.HomeWork,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(if (isNew) R.string.mortgage_add else R.string.mortgage_edit),
                    style = MaterialTheme.typography.titleLarge
                )
            }
            ExpressiveIconButton(
                onClick = requestDismiss,
                icon = Icons.Default.Close,
                contentDescription = stringResource(R.string.action_close),
                style = ExpressiveIconButtonStyle.STANDARD,
                modifier = Modifier.testTag("mortgage_form_close_btn")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 使用 weight(1f) 撐滿共用自適應工作表捲動視口，避免即時試算卡與寬限期切換造成高度跳動
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                ExpressiveTextField(
                    value = loanName,
                    onValueChange = { loanName = it },
                    label = stringResource(R.string.mortgage_field_name),
                    isError = showValidationError && loanName.isBlank(),
                    supportingText = if (showValidationError && loanName.isBlank()) stringResource(R.string.validation_field_invalid) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mortgage_name_input")
                )

                ExpressiveTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = stringResource(R.string.mortgage_field_bank),
                    isError = showValidationError && bankName.isBlank(),
                    supportingText = if (showValidationError && bankName.isBlank()) stringResource(R.string.validation_field_invalid) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("mortgage_bank_input")
                )

                if (existingBanks.isNotEmpty()) {
                    ExpressiveSelectChipRow(
                        items = existingBanks,
                        isSelected = { it == bankName },
                        labelProvider = { it },
                        onItemClick = { bankName = it }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    ExpressiveTextField(
                        value = principalText,
                        onValueChange = { principalText = it.filter { ch -> ch.isDigit() } },
                        label = stringResource(R.string.mortgage_field_principal),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = showValidationError && (parsedPrincipal == null || parsedPrincipal <= 0L),
                        modifier = Modifier
                            .weight(1.3f)
                            .testTag("mortgage_principal_input")
                    )
                    ExpressiveTextField(
                        value = rateText,
                        onValueChange = { rateText = it.filter { ch -> ch.isDigit() || ch == '.' } },
                        label = stringResource(R.string.mortgage_field_rate),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = showValidationError && (parsedRate == null || parsedRate !in 0.0..30.0),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mortgage_rate_input")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    ExpressiveTextField(
                        value = yearsText,
                        onValueChange = { yearsText = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = stringResource(R.string.mortgage_field_years),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = showValidationError && (parsedYears == null || parsedYears !in 1..40),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mortgage_years_input")
                    )
                    ExpressiveTextField(
                        value = graceYearsText,
                        onValueChange = { graceYearsText = it.filter { ch -> ch.isDigit() }.take(2) },
                        label = stringResource(R.string.mortgage_field_grace_years),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = showValidationError && (parsedGraceYears < 0 || parsedGraceYears >= (parsedYears ?: 1) || parsedGraceYears > 10),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mortgage_grace_input")
                    )
                }

                Text(
                    text = stringResource(R.string.mortgage_field_method),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ExpressiveConnectedButtonGroup(
                    items = MortgageRepaymentMethod.entries,
                    selectedItem = method,
                    onItemSelected = { method = it },
                    labelProvider = { m ->
                        stringResource(
                            when (m) {
                                MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT -> R.string.mortgage_method_equal_total
                                MortgageRepaymentMethod.EQUAL_PRINCIPAL -> R.string.mortgage_method_equal_principal
                            }
                        )
                    },
                    onElevatedSurface = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    val startDateLabel = stringResource(R.string.mortgage_field_start_date)
                    Box(modifier = Modifier.weight(1.3f)) {
                        ExpressiveTextField(
                            value = startDate,
                            onValueChange = {},
                            label = startDateLabel,
                            readOnly = true,
                            textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = startDateLabel,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        // 透明覆蓋層攔截整欄點擊，確保點選日期文字或圖示皆開啟 M3 DatePicker
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(OutlinedTextFieldDefaults.shape)
                                .clickable(
                                    role = Role.Button,
                                    onClick = { showStartDatePicker = true }
                                )
                                .semantics { contentDescription = startDateLabel }
                                .testTag("mortgage_start_date_input")
                        )
                    }
                    ExpressiveDayOfMonthField(
                        day = paymentDay,
                        onDaySelected = { paymentDay = it },
                        label = stringResource(R.string.mortgage_field_payment_day),
                        fieldTestTag = "mortgage_payment_day_input",
                        modifier = Modifier.weight(1f)
                    )
                }

                ExpressiveTextField(
                    value = bankActualText,
                    onValueChange = { bankActualText = it.filter { ch -> ch.isDigit() } },
                    label = stringResource(R.string.mortgage_field_bank_actual),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                ExpressiveTextField(
                    value = notes,
                    onValueChange = { notes = it.take(500) },
                    label = stringResource(R.string.mortgage_field_notes),
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (previewSummary != null) {
                    val firstPay = previewSummary.schedule.firstOrNull()?.scheduledPayment ?: 0L
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.mortgage_form_preview_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(
                                R.string.mortgage_form_preview_monthly,
                                formatMortgageCurrency(firstPay)
                            ),
                            style = MaterialTheme.typography.bodyMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(
                                R.string.mortgage_form_preview_total_interest,
                                formatMortgageCurrency(previewSummary.actualTotalInterest)
                            ),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                ExpressiveButton(
                    onClick = requestDismiss,
                    variant = ExpressiveButtonVariant.TEXT,
                    modifier = Modifier.testTag("mortgage_form_cancel_btn")
                ) {
                    Text(stringResource(R.string.ledger_cancel))
                }
                Spacer(modifier = Modifier.width(8.dp))
                ExpressiveButton(
                    onClick = {
                        if (isSaving) return@ExpressiveButton
                        val validPrincipal = parsedPrincipal != null && parsedPrincipal in 1L..MortgageAmortizationEngine.MAX_PRINCIPAL
                        val validYears = parsedYears != null && parsedYears in 1..40
                        val validGrace = validYears && parsedGraceYears in 0..10 && parsedGraceYears < parsedYears
                        val validRate = parsedRate != null && parsedRate in 0.0..30.0
                        if (loanName.isBlank() || bankName.isBlank() || !validPrincipal || !validYears || !validGrace || !validRate) {
                            showValidationError = true
                            return@ExpressiveButton
                        }
                        isSaving = true
                        val totalMonths = parsedYears * 12
                        val graceMonths = parsedGraceYears * 12
                        val result = MortgageLoan(
                            id = draftLoanId,
                            loanName = loanName.trim(),
                            bankName = bankName.trim(),
                            principalAmount = parsedPrincipal,
                            totalMonths = totalMonths,
                            gracePeriodMonths = graceMonths,
                            repaymentMethod = method,
                            startDate = startDate.trim().ifBlank { todayStr },
                            paymentDay = paymentDay.coerceIn(1, 31),
                            initialAnnualRate = parsedRate,
                            rateSegments = initialLoan?.rateSegments.orEmpty(),
                            prepayments = initialLoan?.prepayments.orEmpty(),
                            paymentOverrides = initialLoan?.paymentOverrides.orEmpty(),
                            bankActualMonthlyPayment = parsedBankActual,
                            notes = notes.trim(),
                            reminderEnabled = initialLoan?.reminderEnabled ?: true,
                            createdAt = initialLoan?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                        onSave(result, isNew)
                    },
                    enabled = !isSaving,
                    variant = ExpressiveButtonVariant.FILLED,
                    modifier = Modifier.testTag("mortgage_save_btn")
                ) {
                    Text(stringResource(R.string.action_save))
                }
            }
    }

    if (showStartDatePicker) {
        val initialDateMillis = remember(startDate) {
            parseMortgageUtcDateMillis(startDate) ?: parseMortgageUtcDateMillis(todayStr)
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialDateMillis)

        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                ExpressiveButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            startDate = formatMortgageUtcDateMillis(millis)
                        }
                        showStartDatePicker = false
                    },
                    variant = ExpressiveButtonVariant.FILLED,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier.testTag("confirm_mortgage_start_date_button")
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                ExpressiveButton(
                    onClick = { showStartDatePicker = false },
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

private fun parseMortgageUtcDateMillis(dateStr: String): Long? = runCatching {
    LocalDate.parse(dateStr.trim(), DateTimeFormatter.ISO_LOCAL_DATE)
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
}.getOrNull()

private fun formatMortgageUtcDateMillis(millis: Long): String =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .format(DateTimeFormatter.ISO_LOCAL_DATE)

/**
 * 丟大招提前還本彈窗：自由選擇「暴擊縮期」或「減壓護盾」，即時試算多省下的利息與提早月數！
 */
@Composable
fun MortgagePrepaymentDialog(
    summary: MortgageScheduleSummary,
    onDismiss: () -> Unit,
    onConfirm: (MortgagePrepayment) -> Unit
) {
    var isDirty by remember { mutableStateOf(false) }

    ExpressiveAdaptiveFormSheet(
        onDismiss = onDismiss,
        isDirty = isDirty,
        sheetTestTag = "mortgage_prepayment_sheet",
        sheetHeightFraction = 0.86f,
        wideDialogHeight = 620.dp
    ) { requestDismiss ->
        MortgagePrepaymentContent(
            summary = summary,
            onDismiss = requestDismiss,
            onConfirm = onConfirm,
            embeddedInSheet = true,
            onDirtyChange = { isDirty = it }
        )
    }
}

/**
 * 提前還本表單內層內容，供正式 [ExpressiveAdaptiveFormSheet] 與無模擬器 `@Preview` 共用。
 */
@Composable
internal fun MortgagePrepaymentContent(
    summary: MortgageScheduleSummary,
    onDismiss: () -> Unit,
    onConfirm: (MortgagePrepayment) -> Unit,
    embeddedInSheet: Boolean = false,
    onDirtyChange: (Boolean) -> Unit = {}
) {
    val defaultPeriod = summary.currentPeriodIndex.coerceIn(1, summary.loan.totalMonths)
    val draftPrepayId = remember(summary.loan.id) {
        "pre_${UUID.randomUUID().toString().replace("-", "").take(10)}"
    }
    var amountText by remember { mutableStateOf("500000") }
    var periodText by remember { mutableStateOf(defaultPeriod.toString()) }
    var strategy by remember { mutableStateOf(PrepaymentStrategy.SHORTEN_TERM) }
    var note by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    var isSaving by remember(summary.loan.id) { mutableStateOf(false) }

    val isDirty = amountText != "500000" ||
        periodText != defaultPeriod.toString() ||
        strategy != PrepaymentStrategy.SHORTEN_TERM ||
        note.isNotBlank()
    LaunchedEffect(isDirty) {
        onDirtyChange(isDirty)
    }

    val parsedAmount = amountText.replace(",", "").trim().toLongOrNull()
    val parsedPeriod = periodText.trim().toIntOrNull()

    val impactPreview = remember(parsedAmount, parsedPeriod, strategy, summary.loan) {
        if (parsedAmount != null && parsedAmount > 0L && parsedPeriod != null && parsedPeriod in 1..summary.loan.totalMonths) {
            MortgageAmortizationEngine.previewPrepaymentImpact(
                loan = summary.loan,
                candidate = MortgagePrepayment(
                    id = "preview",
                    targetPeriod = parsedPeriod,
                    amount = parsedAmount,
                    strategy = strategy,
                    note = note
                )
            )
        } else {
            null
        }
    }

    val body: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        ExpressiveModalHeader(
            title = stringResource(R.string.mortgage_prepay_title),
            subtitle = stringResource(R.string.mortgage_prepay_subtitle),
            icon = Icons.Default.Bolt,
            onClose = onDismiss
        )
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            modifier = if (embeddedInSheet) {
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
            } else {
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState())
            },
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    ExpressiveTextField(
                        value = amountText,
                        onValueChange = { amountText = it.filter { ch -> ch.isDigit() } },
                        label = stringResource(R.string.mortgage_prepay_amount),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = showError && (parsedAmount == null || parsedAmount <= 0L),
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("prepay_amount_input")
                    )
                    ExpressiveTextField(
                        value = periodText,
                        onValueChange = { periodText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = stringResource(R.string.mortgage_prepay_period),
                        placeholder = stringResource(R.string.mortgage_prepay_period_hint),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = showError && (parsedPeriod == null || parsedPeriod !in 1..summary.loan.totalMonths),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(
                    text = stringResource(R.string.mortgage_prepay_strategy_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ExpressiveConnectedButtonGroup(
                    items = PrepaymentStrategy.entries,
                    selectedItem = strategy,
                    onItemSelected = { strategy = it },
                    labelProvider = { s ->
                        stringResource(
                            when (s) {
                                PrepaymentStrategy.SHORTEN_TERM -> R.string.mortgage_strategy_shorten
                                PrepaymentStrategy.REDUCE_PAYMENT -> R.string.mortgage_strategy_reduce
                            }
                        ).replace("・", "\n")
                    },
                    onElevatedSurface = true
                )

                Text(
                    text = stringResource(
                        when (strategy) {
                            PrepaymentStrategy.SHORTEN_TERM -> R.string.mortgage_strategy_shorten_desc
                            PrepaymentStrategy.REDUCE_PAYMENT -> R.string.mortgage_strategy_reduce_desc
                        }
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                ExpressiveTextField(
                    value = note,
                    onValueChange = { note = it.take(120) },
                    label = stringResource(R.string.mortgage_prepay_note),
                    modifier = Modifier.fillMaxWidth()
                )

                if (impactPreview != null) {
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.mortgage_prepay_preview_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.semanticColors.paidOff
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(
                                R.string.mortgage_prepay_preview_saved,
                                formatMortgageCurrency(impactPreview.interestSavedDelta)
                            ),
                            style = MaterialTheme.typography.titleMedium.tabular(),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (impactPreview.monthsSavedDelta > 0) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.mortgage_prepay_preview_months,
                                    formatSavedMonthsText(impactPreview.monthsSavedDelta),
                                    impactPreview.newPayoffYearMonth ?: "—"
                                ),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (strategy == PrepaymentStrategy.REDUCE_PAYMENT && impactPreview.beforeMonthlyPayment != impactPreview.afterMonthlyPayment) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(
                                    R.string.mortgage_prepay_preview_payment,
                                    formatMortgageCurrency(impactPreview.beforeMonthlyPayment),
                                    formatMortgageCurrency(impactPreview.afterMonthlyPayment)
                                ),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            val hasFieldError = showError && (
                parsedAmount == null || parsedAmount <= 0L ||
                    parsedPeriod == null || parsedPeriod !in 1..summary.loan.totalMonths
                )
            ExpressiveFormFooter(
                errorMessage = if (hasFieldError) stringResource(R.string.validation_field_invalid) else null,
                onCancel = onDismiss,
                onConfirm = {
                    if (isSaving) return@ExpressiveFormFooter
                    if (parsedAmount == null || parsedAmount <= 0L || parsedPeriod == null || parsedPeriod !in 1..summary.loan.totalMonths) {
                        showError = true
                        return@ExpressiveFormFooter
                    }
                    isSaving = true
                    onConfirm(
                        MortgagePrepayment(
                            id = draftPrepayId,
                            targetPeriod = parsedPeriod,
                            amount = parsedAmount,
                            strategy = strategy,
                            note = note.trim()
                        )
                    )
                },
                confirmText = stringResource(R.string.mortgage_prepay_submit),
                cancelText = stringResource(R.string.ledger_cancel),
                confirmEnabled = !isSaving,
                confirmTestTag = "prepay_confirm_btn"
            )
    }

    if (embeddedInSheet) {
        Column(modifier = Modifier.fillMaxWidth()) {
            body()
        }
    } else {
        ExpressiveDialogSurface(
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 20.dp)
                .fillMaxWidth()
        ) {
            body()
        }
    }
}

/**
 * 利率風向彈窗：管理多段利率（如新青安第 4 年起）或新增升息／降息生效期數，自動重算後續利息。
 */
@Composable
fun MortgageRateChangeDialog(
    loan: MortgageLoan,
    currentPeriod: Int,
    onDismiss: () -> Unit,
    onAddSegment: (MortgageRateSegment) -> Unit,
    onRemoveSegment: (String) -> Unit
) {
    var periodText by remember { mutableStateOf(currentPeriod.coerceIn(2, loan.totalMonths).toString()) }
    var rateText by remember { mutableStateOf(formatRateString(loan.initialAnnualRate)) }
    var label by remember { mutableStateOf("") }
    var showError by remember { mutableStateOf(false) }
    var duplicateError by remember { mutableStateOf<Pair<Int, Double>?>(null) }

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
                    Icon(Icons.Default.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.mortgage_rate_modal_title), style = MaterialTheme.typography.titleLarge)
                }
                ExpressiveIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    style = ExpressiveIconButtonStyle.STANDARD
                )
            }
            Text(
                text = stringResource(R.string.mortgage_rate_modal_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            // 固定捲動視口高度，新增或刪除分段利率紀錄時保持彈窗穩固不跳動
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    ExpressiveTextField(
                        value = periodText,
                        onValueChange = {
                            periodText = it.filter { ch -> ch.isDigit() }.take(3)
                            showError = false
                            duplicateError = null
                        },
                        label = stringResource(R.string.mortgage_rate_effective_period),
                        placeholder = stringResource(R.string.mortgage_rate_effective_period_hint),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = duplicateError != null || (showError && (periodText.toIntOrNull() !in 1..loan.totalMonths)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rate_period_input")
                    )
                    ExpressiveTextField(
                        value = rateText,
                        onValueChange = {
                            rateText = it.filter { ch -> ch.isDigit() || ch == '.' }
                            showError = false
                            duplicateError = null
                        },
                        label = stringResource(R.string.mortgage_rate_new_value),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        isError = duplicateError != null || (showError && (rateText.toDoubleOrNull()?.let { it in 0.0..30.0 } != true)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rate_value_input")
                    )
                }

                ExpressiveTextField(
                    value = label,
                    onValueChange = { label = it.take(60) },
                    label = stringResource(R.string.mortgage_rate_label_field),
                    modifier = Modifier.fillMaxWidth()
                )

                val activeDuplicate = duplicateError
                if (activeDuplicate != null) {
                    Text(
                        text = stringResource(
                            R.string.mortgage_rate_duplicate_error,
                            activeDuplicate.first,
                            formatRateString(activeDuplicate.second)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("rate_duplicate_error")
                    )
                }

                ExpressiveButton(
                    onClick = {
                        val p = periodText.trim().toIntOrNull()
                        val r = rateText.trim().toDoubleOrNull()
                        if (p == null || p !in 1..loan.totalMonths || r == null || r !in 0.0..30.0) {
                            showError = true
                            duplicateError = null
                            return@ExpressiveButton
                        }
                        // 防呆阻擋「相同期數＋相同年利率」重複新增（含第 1 期起始利率）
                        if (loan.hasDuplicateRateSegment(effectiveFromPeriod = p, annualRatePercent = r)) {
                            showError = false
                            duplicateError = p to r
                            return@ExpressiveButton
                        }
                        showError = false
                        duplicateError = null
                        onAddSegment(
                            MortgageRateSegment(
                                id = "",
                                effectiveFromPeriod = p,
                                annualRatePercent = r,
                                label = label.trim()
                            )
                        )
                        label = ""
                    },
                    variant = ExpressiveButtonVariant.FILLED,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rate_add_btn")
                ) {
                    Text(stringResource(R.string.mortgage_rate_add_btn))
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(
                    text = stringResource(R.string.mortgage_rate_history_title),
                    style = MaterialTheme.typography.titleSmall
                )

                ExpressiveSurfacePanel(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                    contentPadding = PaddingValues(12.dp)
                ) {
                    Text(
                        text = stringResource(
                            R.string.mortgage_rate_initial_item,
                            formatRateString(loan.initialAnnualRate)
                        ),
                        style = MaterialTheme.typography.bodyMedium.tabular()
                    )
                }

                loan.rateSegments.sortedBy { it.effectiveFromPeriod }.forEach { seg ->
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        R.string.mortgage_rate_segment_item,
                                        seg.effectiveFromPeriod,
                                        formatRateString(seg.annualRatePercent)
                                    ),
                                    style = MaterialTheme.typography.bodyMedium.tabular()
                                )
                                if (seg.label.isNotBlank()) {
                                    Text(
                                        text = seg.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            ExpressiveIconButton(
                                onClick = { onRemoveSegment(seg.id) },
                                icon = Icons.Default.DeleteOutline,
                                contentDescription = stringResource(R.string.ledger_delete),
                                style = ExpressiveIconButtonStyle.DANGER_TONAL
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                ExpressiveButton(onClick = onDismiss, variant = ExpressiveButtonVariant.TEXT) {
                    Text(stringResource(R.string.action_close))
                }
            }
        }
    }
}

/**
 * 帳單捉蟲雷達彈窗：設定銀行實際應繳月付金或特定期數實繳覆寫，即時比對試算公式並診斷差異原因。
 */
@Composable
fun MortgageReconcileDialog(
    summary: MortgageScheduleSummary,
    initialPeriod: Int? = null,
    onDismiss: () -> Unit,
    onSave: (
        bankActualMonthlyPayment: Long?,
        periodOverride: MortgagePaymentOverride?,
        removePeriodOverrideFor: Int?
    ) -> Unit
) {
    val loan = summary.loan
    val defaultPeriod = (initialPeriod ?: summary.currentPeriodIndex).coerceIn(1, summary.schedule.size.coerceAtLeast(1))
    val existingOverride = loan.paymentOverrides.firstOrNull { it.period == defaultPeriod }

    var loanLevelActualText by remember { mutableStateOf(loan.bankActualMonthlyPayment?.toString().orEmpty()) }
    var periodText by remember { mutableStateOf(defaultPeriod.toString()) }
    var periodActualTotalText by remember { mutableStateOf(existingOverride?.actualTotalPayment?.toString().orEmpty()) }
    var periodActualPrincipalText by remember { mutableStateOf(existingOverride?.actualPrincipal?.toString().orEmpty()) }
    var periodActualInterestText by remember { mutableStateOf(existingOverride?.actualInterest?.toString().orEmpty()) }
    var periodEndingPrincipalText by remember { mutableStateOf(existingOverride?.overrideEndingPrincipal?.toString().orEmpty()) }
    var periodNote by remember { mutableStateOf(existingOverride?.note.orEmpty()) }
    var isSaving by remember(loan.id, defaultPeriod) { mutableStateOf(false) }

    val activePeriod = periodText.trim().toIntOrNull()?.coerceIn(1, summary.schedule.size.coerceAtLeast(1)) ?: defaultPeriod
    val targetRow = summary.schedule.getOrNull(activePeriod - 1)
    val previewBankBill = periodActualTotalText.replace(",", "").trim().toLongOrNull()?.takeIf { it > 0L }
        ?: loanLevelActualText.replace(",", "").trim().toLongOrNull()?.takeIf { it > 0L }

    val liveDiagnostic = remember(targetRow, previewBankBill) {
        if (targetRow != null && previewBankBill != null && previewBankBill > 0L) {
            MortgageAmortizationEngine.diagnoseBankDifference(targetRow, previewBankBill)
        } else {
            null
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
                    Icon(Icons.Default.Radar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.mortgage_reconcile_title), style = MaterialTheme.typography.titleLarge)
                }
                ExpressiveIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    style = ExpressiveIconButtonStyle.STANDARD
                )
            }
            Text(
                text = stringResource(R.string.mortgage_reconcile_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(12.dp))

            // 固定捲動視口高度，避免輸入實扣金額展開差異診斷卡時造成彈窗跳動
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveTextField(
                    value = loanLevelActualText,
                    onValueChange = { loanLevelActualText = it.filter { ch -> ch.isDigit() } },
                    label = stringResource(R.string.mortgage_reconcile_loan_level_label),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reconcile_loan_actual_input")
                )

                if (liveDiagnostic != null) {
                    val isExact = liveDiagnostic.delta == 0L
                    ExpressiveSurfacePanel(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentPadding = PaddingValues(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = if (isExact) MaterialTheme.semanticColors.paidOff else MaterialTheme.semanticColors.almostDone,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    R.string.mortgage_diag_delta,
                                    formatSignedCurrencyDelta(liveDiagnostic.delta)
                                ),
                                style = MaterialTheme.typography.titleSmall.tabular(),
                                color = if (isExact) MaterialTheme.semanticColors.paidOff else MaterialTheme.semanticColors.almostDone
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.mortgage_diag_formula, formatMortgageCurrency(liveDiagnostic.formulaPayment)),
                            style = MaterialTheme.typography.bodySmall.tabular()
                        )
                        Text(
                            text = stringResource(R.string.mortgage_diag_bank, formatMortgageCurrency(liveDiagnostic.bankActualPayment)),
                            style = MaterialTheme.typography.bodySmall.tabular()
                        )
                        Text(
                            text = stringResource(
                                R.string.mortgage_diag_actual365,
                                liveDiagnostic.daysInMonth,
                                formatMortgageCurrency(liveDiagnostic.actual365EstimatedPayment)
                            ),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = bankDiffReasonDescription(liveDiagnostic),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                Text(
                    text = stringResource(R.string.mortgage_reconcile_period_section),
                    style = MaterialTheme.typography.titleSmall
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    ExpressiveTextField(
                        value = periodText,
                        onValueChange = { periodText = it.filter { ch -> ch.isDigit() }.take(3) },
                        label = stringResource(R.string.mortgage_reconcile_period_num),
                        placeholder = stringResource(R.string.mortgage_reconcile_period_num_hint),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(0.9f)
                    )
                    ExpressiveTextField(
                        value = periodActualTotalText,
                        onValueChange = { periodActualTotalText = it.filter { ch -> ch.isDigit() } },
                        label = stringResource(R.string.mortgage_reconcile_actual_total),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1.4f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    ExpressiveTextField(
                        value = periodActualPrincipalText,
                        onValueChange = { periodActualPrincipalText = it.filter { ch -> ch.isDigit() } },
                        label = stringResource(R.string.mortgage_reconcile_actual_principal),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    ExpressiveTextField(
                        value = periodActualInterestText,
                        onValueChange = { periodActualInterestText = it.filter { ch -> ch.isDigit() } },
                        label = stringResource(R.string.mortgage_reconcile_actual_interest),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                ExpressiveTextField(
                    value = periodEndingPrincipalText,
                    onValueChange = { periodEndingPrincipalText = it.filter { ch -> ch.isDigit() } },
                    label = stringResource(R.string.mortgage_reconcile_ending_principal),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )

                ExpressiveTextField(
                    value = periodNote,
                    onValueChange = { periodNote = it.take(120) },
                    label = stringResource(R.string.mortgage_reconcile_note),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (existingOverride != null) {
                    ExpressiveButton(
                        onClick = {
                            val loanActual = loanLevelActualText.replace(",", "").trim().toLongOrNull()?.takeIf { it > 0L }
                            onSave(loanActual, null, existingOverride.period)
                        },
                        variant = ExpressiveButtonVariant.TEXT
                    ) {
                        Text(
                            stringResource(R.string.mortgage_reconcile_clear_override),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Row {
                    ExpressiveButton(onClick = onDismiss, variant = ExpressiveButtonVariant.TEXT) {
                        Text(stringResource(R.string.ledger_cancel))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    ExpressiveButton(
                        onClick = {
                            if (isSaving) return@ExpressiveButton
                            isSaving = true
                            val loanActual = loanLevelActualText.replace(",", "").trim().toLongOrNull()?.takeIf { it > 0L }
                            val overrideTotal = periodActualTotalText.replace(",", "").trim().toLongOrNull()?.takeIf { it >= 0L }
                            val periodOverride = if (overrideTotal != null) {
                                MortgagePaymentOverride(
                                    period = activePeriod,
                                    actualTotalPayment = overrideTotal,
                                    actualPrincipal = periodActualPrincipalText.replace(",", "").trim().toLongOrNull(),
                                    actualInterest = periodActualInterestText.replace(",", "").trim().toLongOrNull(),
                                    overrideEndingPrincipal = periodEndingPrincipalText.replace(",", "").trim().toLongOrNull(),
                                    note = periodNote.trim()
                                )
                            } else {
                                null
                            }
                            onSave(loanActual, periodOverride, null)
                        },
                        enabled = !isSaving,
                        variant = ExpressiveButtonVariant.FILLED,
                        modifier = Modifier.testTag("reconcile_save_btn")
                    ) {
                        Text(stringResource(R.string.mortgage_reconcile_save))
                    }
                }
            }
        }
    }
}

@Preview(name = "MortgagePrepayment ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 412)
@Composable
private fun MortgagePrepaymentPreviewZh() {
    val sampleLoan = MortgageLoan(
        id = "loan_preview",
        loanName = "築巢計畫",
        bankName = "玉山銀行",
        principalAmount = 10_000_000L,
        totalMonths = 360,
        gracePeriodMonths = 36,
        initialAnnualRate = 1.775,
        startDate = "2024-06-01",
        paymentDay = 15,
        repaymentMethod = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT
    )
    val summary = MortgageAmortizationEngine.calculateSchedule(sampleLoan)
    io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme(
        language = io.github.bojiunwang.dreambar.domain.model.AppLanguage.ZH_TW,
        dynamicColor = false
    ) {
        MortgagePrepaymentContent(
            summary = summary,
            onDismiss = {},
            onConfirm = {}
        )
    }
}

@Preview(name = "MortgagePrepayment EN", locale = "en", showBackground = true, widthDp = 412)
@Composable
private fun MortgagePrepaymentPreviewEn() {
    val sampleLoan = MortgageLoan(
        id = "loan_preview",
        loanName = "Dream Nest",
        bankName = "E.SUN Bank",
        principalAmount = 10_000_000L,
        totalMonths = 360,
        gracePeriodMonths = 36,
        initialAnnualRate = 1.775,
        startDate = "2024-06-01",
        paymentDay = 15,
        repaymentMethod = MortgageRepaymentMethod.EQUAL_TOTAL_PAYMENT
    )
    val summary = MortgageAmortizationEngine.calculateSchedule(sampleLoan)
    io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme(
        language = io.github.bojiunwang.dreambar.domain.model.AppLanguage.EN,
        dynamicColor = false
    ) {
        MortgagePrepaymentContent(
            summary = summary,
            onDismiss = {},
            onConfirm = {}
        )
    }
}
