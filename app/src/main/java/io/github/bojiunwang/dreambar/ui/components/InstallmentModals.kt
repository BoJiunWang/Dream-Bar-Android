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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import kotlinx.coroutines.launch
import io.github.bojiunwang.dreambar.domain.engine.AutoSettlementEngine
import io.github.bojiunwang.dreambar.domain.engine.InstallmentCalculator
import io.github.bojiunwang.dreambar.domain.model.BankSetting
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
 * 全彈窗統一採用共用 `ExpressiveDialogSurface`、`ExpressiveTextField`、`ExpressiveSelectChipRow`
 * （讓「新增分期」與「銀行資訊與結帳日」的銀行快選樣式在明亮／深色模式下 100% 一致且清晰）、
 * `ExpressiveConnectedButtonGroup(onElevatedSurface = true)`、`ExpressiveSwitchRow` 與
 * `ExpressiveInlineDeleteAction`，徹底消除重複樣式定義。
 */
private val DEFAULT_TW_BANKS = listOf(
    "玉山銀行", "中國信託", "台新銀行",
    "台北富邦", "永豐銀行"
)

/**
 * 長表單的自適應容器（官方 M3 對話框規範：長表單不放在 basic dialog，compact 寬度改用 bottom sheet）。
 * - compact（寬 < 600dp，與 MainActivity 的導覽切換門檻一致）：`ModalBottomSheet`，展開到全高，
 *   內建 safeDrawing insets（含 IME），表單捲動區才不會被鍵盤蓋住。
 * - 其他寬度：`BasicAlertDialog` + `ExpressiveDialogSurface`（自帶 pane 語意，寬度上限 560dp）。
 * `isDirty` 只影響 compact 的 sheet：true 時下滑／點外側不會關閉（確認值變更被否決，簡化取捨：表單內的取消鈕不受影響）。
 * 兩者都把內容交給 `ColumnScope`，呼叫端可用 `Modifier.weight(1f, fill = false)` 放捲動區。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdaptiveFormContainer(
    onDismiss: () -> Unit,
    isDirty: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    val isCompact = LocalConfiguration.current.screenWidthDp < 600
    if (isCompact) {
        // 有未儲存輸入時擋下 Hidden（下滑、點 scrim），避免誤丟資料；使用者仍可按「取消」明確關閉
        val dirtyState = rememberUpdatedState(isDirty)
        ModalBottomSheet(
            onDismissRequest = onDismiss,
            sheetState = rememberCompatModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { it != SheetValue.Hidden || !dirtyState.value }
            )
        ) {
            // 固定工作表高度比例，避免切換「有息分期」或輸入金額展開試算卡時造成工作表上下跳動
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.88f)
                    .padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
                content = content
            )
        }
    } else {
        BasicAlertDialog(
            onDismissRequest = onDismiss,
            properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
        ) {
            ExpressiveDialogSurface(
                modifier = Modifier
                    .padding(16.dp)
                    .height(660.dp),
                content = content
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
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

    val quickBanks = remember(existingBanks) {
        (existingBanks + DEFAULT_TW_BANKS).distinct().take(8)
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

    val isDirty = itemName != (initialItem?.itemName ?: "") ||
        bankName != (initialItem?.bankName ?: "") ||
        totalAmountText != (initialItem?.totalAmount?.toString() ?: "") ||
        notes != (initialItem?.notes ?: "")

    // 儲存失敗時把第一個錯誤欄位捲進畫面；各欄位各一個 requester
    val scope = rememberCoroutineScope()
    val itemNameBring = remember { BringIntoViewRequester() }
    val bankNameBring = remember { BringIntoViewRequester() }
    val totalAmountBring = remember { BringIntoViewRequester() }
    val totalPeriodsBring = remember { BringIntoViewRequester() }

    AdaptiveFormContainer(onDismiss = onDismiss, isDirty = isDirty) {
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

                ExpressiveTextField(
                    value = bankName,
                    onValueChange = { input ->
                        bankName = input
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
                    isSelected = { bank -> bankName.trim().equals(bank.trim(), ignoreCase = true) },
                    labelProvider = { it },
                    onItemClick = { bank ->
                        bankName = bank
                        validationError = false
                    }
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
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.SMALL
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

@OptIn(ExperimentalMaterial3Api::class)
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

    val bankNameInvalid = validationError && bankName.trim().isEmpty()
    val closingDayInvalid = validationError && closingDay.toIntOrNull()?.let { it in 1..31 } != true
    val dueDayInvalid = validationError && dueDay.toIntOrNull()?.let { it in 1..31 } != true
    val fieldInvalidMsg = stringResource(R.string.validation_field_invalid)
    val dayRangeMsg = stringResource(R.string.validation_day_range)

    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        // 固定銀行設定彈窗高度，避免編輯、新增或刪除銀行時造成整體彈窗高度跳動
        ExpressiveDialogSurface(
            modifier = Modifier
                .padding(16.dp)
                .height(620.dp)
        ) {
            Text(
                text = stringResource(R.string.bank_modal_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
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
                    ExpressiveTextField(
                        value = closingDay,
                        onValueChange = {
                            closingDay = it.filter { c -> c.isDigit() }.take(2)
                            validationError = false
                        },
                        label = stringResource(R.string.bank_field_closing),
                        isError = closingDayInvalid,
                        supportingText = dayRangeMsg.takeIf { closingDayInvalid },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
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
                        isError = dueDayInvalid,
                        supportingText = dayRangeMsg.takeIf { dueDayInvalid },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MaterialTheme.typography.bodyLarge.tabular(),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("bank_setting_due_input")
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
                            size = ExpressiveButtonSize.SMALL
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
                        size = ExpressiveButtonSize.SMALL,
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
                        ExpressiveListRow(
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
                                Text(
                                    text = stringResource(
                                        R.string.bank_col_closing_due,
                                        bank.statementClosingDay.toString(),
                                        bank.paymentDueDay.toString()
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = bankSubtitleColor
                                )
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
