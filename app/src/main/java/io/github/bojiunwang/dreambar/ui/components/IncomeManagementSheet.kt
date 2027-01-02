package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.IncomeEngine
import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.IncomeCategoryValidationResult
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomePortfolioSummary
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

/**
 * 檔案層級：UI / 多元收入與自訂收入類別管理底部工作表（IncomeManagementSheet）
 * 套用模式：Composite Pattern + State Hoisting（無狀態 UI 由上層 ViewModel 驅動）
 * 原生 API：Material 3 Expressive ModalBottomSheet + ConnectedButtonGroup + FilterChip + DatePickerDialog
 *
 * 為什麼這樣設計（Why）：
 * 將「收入來源列表（固定月收 / 單筆收入）」、「新增／編輯表單（含行內即時新增自訂類別與 M3 DatePicker）」與
 * 「自訂收入類別完整 CRUD（新增、重新命名連帶更新、刪除安全轉移）」整合在同一座統一入口，
 * 讓使用者從總覽卡片、工具箱或圓夢小精靈點進來皆享有一致流暢的體驗，且免去多個跳轉頁面。
 */

enum class IncomeSheetTab {
    RECORDS,
    CATEGORIES
}

private enum class IncomeRecordFilter {
    ALL,
    FIXED_MONTHLY,
    ONE_TIME_BONUS
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IncomeManagementSheet(
    portfolio: IncomePortfolioSummary,
    customIncomeCategories: List<String>,
    isEnglish: Boolean,
    initialTab: IncomeSheetTab = IncomeSheetTab.RECORDS,
    onDismiss: () -> Unit,
    onSaveIncomeRecord: (IncomeRecord, Boolean) -> Unit,
    onToggleIncomeActive: (IncomeRecord, Boolean) -> Unit,
    onDeleteIncomeRecord: (IncomeRecord) -> Unit,
    onToggleIncludeBonusInBurden: (Boolean) -> Unit,
    onAddCustomCategory: (String) -> Unit,
    onRenameCustomCategory: (oldName: String, newName: String) -> Unit,
    onDeleteCustomCategory: (String) -> Unit
) {
    val sheetState = rememberCompatModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { true }
    )
    var activeTab by remember(initialTab) { mutableStateOf(initialTab) }
    var editingRecord by remember { mutableStateOf<IncomeRecord?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentWindowInsets = { androidx.compose.foundation.layout.WindowInsets(0) },
        modifier = Modifier.testTag("income_management_sheet")
    ) {
        IncomeManagementSheetContent(
            portfolio = portfolio,
            customIncomeCategories = customIncomeCategories,
            isEnglish = isEnglish,
            activeTab = activeTab,
            onTabChange = { activeTab = it },
            onDismiss = onDismiss,
            onRequestAddRecord = {
                editingRecord = null
                showFormDialog = true
            },
            onRequestEditRecord = { record ->
                editingRecord = record
                showFormDialog = true
            },
            onToggleIncomeActive = onToggleIncomeActive,
            onDeleteIncomeRecord = onDeleteIncomeRecord,
            onToggleIncludeBonusInBurden = onToggleIncludeBonusInBurden,
            onAddCustomCategory = onAddCustomCategory,
            onRenameCustomCategory = onRenameCustomCategory,
            onDeleteCustomCategory = onDeleteCustomCategory
        )
    }

    if (showFormDialog) {
        IncomeRecordFormDialog(
            initialRecord = editingRecord,
            customIncomeCategories = customIncomeCategories,
            isEnglish = isEnglish,
            onDismiss = { showFormDialog = false },
            onAddCustomCategoryInline = onAddCustomCategory,
            onSave = { record, isNew ->
                onSaveIncomeRecord(record, isNew)
                showFormDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun IncomeManagementSheetContent(
    portfolio: IncomePortfolioSummary,
    customIncomeCategories: List<String>,
    isEnglish: Boolean,
    activeTab: IncomeSheetTab,
    onTabChange: (IncomeSheetTab) -> Unit,
    onDismiss: () -> Unit,
    onRequestAddRecord: () -> Unit,
    onRequestEditRecord: (IncomeRecord) -> Unit,
    onToggleIncomeActive: (IncomeRecord, Boolean) -> Unit,
    onDeleteIncomeRecord: (IncomeRecord) -> Unit,
    onToggleIncludeBonusInBurden: (Boolean) -> Unit,
    onAddCustomCategory: (String) -> Unit,
    onRenameCustomCategory: (oldName: String, newName: String) -> Unit,
    onDeleteCustomCategory: (String) -> Unit,
    modifier: Modifier = Modifier.fillMaxHeight(0.85f)
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    var selectedFilter by remember { mutableStateOf(IncomeRecordFilter.ALL) }
    var pendingDeleteRecordId by remember { mutableStateOf<String?>(null) }

    // 自訂類別分頁狀態
    var newCategoryInput by remember { mutableStateOf("") }
    var categoryValidationError by remember { mutableStateOf<IncomeCategoryValidationResult?>(null) }
    var renamingCategory by remember { mutableStateOf<String?>(null) }
    var deletingCategory by remember { mutableStateOf<String?>(null) }

    val filteredRecords = remember(portfolio.records, selectedFilter) {
        when (selectedFilter) {
            IncomeRecordFilter.ALL -> portfolio.records
            IncomeRecordFilter.FIXED_MONTHLY -> portfolio.records.filter { it.isFixedMonthly }
            IncomeRecordFilter.ONE_TIME_BONUS -> portfolio.records.filter { it.isOneTimeBonus }
        }
    }

    // 固定底部工作表高度比例，並由分頁內容區以 weight(1f) 填滿剩餘空間，
    // 確保在「收入紀錄／自訂類別」分頁與「全部／每月固定／單筆獎金」篩選切換時，工作表高度完全不跳動。
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp)
    ) {
        // 頂部標題列與關閉按鈕
        ExpressiveSectionHeader(
            icon = Icons.Default.AccountBalanceWallet,
            title = stringResource(R.string.income_sheet_title),
            subtitle = stringResource(R.string.income_sheet_subtitle),
            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
            trailing = {
                ExpressiveIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    style = ExpressiveIconButtonStyle.STANDARD,
                    modifier = Modifier.testTag("income_sheet_close_btn")
                )
            }
        )

        Spacer(modifier = Modifier.height(14.dp))

        // 三項核心指標卡（固定月收 / 本月獎金 / 今年獎金）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IncomeMetricTile(
                label = stringResource(R.string.income_metric_fixed),
                value = "NT$${numFmt.format(portfolio.fixedMonthlyTotal)}",
                emphasized = true,
                modifier = Modifier.weight(1f)
            )
            IncomeMetricTile(
                label = stringResource(R.string.income_metric_month_bonus),
                value = "NT$${numFmt.format(portfolio.currentMonthBonusTotal)}",
                emphasized = portfolio.currentMonthBonusTotal > 0L,
                modifier = Modifier.weight(1f)
            )
            IncomeMetricTile(
                label = stringResource(R.string.income_metric_year_bonus),
                value = "NT$${numFmt.format(portfolio.currentYearBonusTotal)}",
                emphasized = false,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // M3 Expressive 連接按鈕群組：收入紀錄 / 自訂類別
        ExpressiveConnectedButtonGroup(
            items = IncomeSheetTab.entries,
            selectedItem = activeTab,
            onItemSelected = onTabChange,
            labelProvider = { tab ->
                when (tab) {
                    IncomeSheetTab.RECORDS -> stringResource(R.string.income_sheet_tab_records)
                    IncomeSheetTab.CATEGORIES -> stringResource(R.string.income_sheet_tab_categories)
                }
            },
            iconProvider = { tab ->
                when (tab) {
                    IncomeSheetTab.RECORDS -> Icons.Default.Payments
                    IncomeSheetTab.CATEGORIES -> Icons.Default.Category
                }
            },
            tagProvider = { tab -> "income_sheet_tab_${tab.name.lowercase()}" },
            onElevatedSurface = true
        )

        Spacer(modifier = Modifier.height(14.dp))

        if (activeTab == IncomeSheetTab.RECORDS) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 單筆獎金是否併入月負擔比開關
                item(key = "bonus_burden_toggle") {
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        ExpressiveSwitchRow(
                            title = stringResource(R.string.income_include_bonus_toggle),
                            subtitle = stringResource(R.string.income_include_bonus_toggle_desc),
                            checked = portfolio.includeBonusInBurdenRatio,
                            onCheckedChange = onToggleIncludeBonusInBurden,
                            switchModifier = Modifier.testTag("income_sheet_include_bonus_switch")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                R.string.income_effective_monthly_hint,
                                "NT$${numFmt.format(portfolio.effectiveMonthlyIncome)}"
                            ),
                            style = MaterialTheme.typography.labelMedium.tabular(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // 篩選晶片與主按鈕：改用 FlowRow 自動換行，避免窄螢幕下右側篩選晶片被按鈕擠壓裁切
                item(key = "filter_and_add") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IncomeRecordFilter.entries.forEach { filter ->
                                val label = when (filter) {
                                    IncomeRecordFilter.ALL -> stringResource(R.string.income_filter_all)
                                    IncomeRecordFilter.FIXED_MONTHLY -> stringResource(R.string.income_kind_fixed)
                                    IncomeRecordFilter.ONE_TIME_BONUS -> stringResource(R.string.income_kind_bonus)
                                }
                                ExpressiveSelectChip(
                                    label = label,
                                    selected = selectedFilter == filter,
                                    onClick = { selectedFilter = filter },
                                    showCheckmark = false,
                                    modifier = Modifier.testTag("income_filter_${filter.name.lowercase()}")
                                )
                            }
                        }
                        // 採用 EXTRA_SMALL（32.dp）並移除上下內距，確保與左側 FilterChip（FilterChipDefaults.Height = 32.dp，
                        // 無上下內距）在繁中／英文字型行高下視覺高度皆 100% 齊平，同時由 M3 自動維持 48dp 無障礙觸控目標。
                        ExpressiveButton(
                            onClick = onRequestAddRecord,
                            variant = ExpressiveButtonVariant.FILLED,
                            size = ExpressiveButtonSize.EXTRA_SMALL,
                            contentPadding = PaddingValues(start = 10.dp, end = 12.dp, top = 0.dp, bottom = 0.dp),
                            hasStartIcon = true,
                            modifier = Modifier.testTag("income_add_record_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(ExpressiveButtonSize.EXTRA_SMALL.iconSize())
                            )
                            Spacer(modifier = Modifier.width(ExpressiveButtonSize.EXTRA_SMALL.iconSpacing()))
                            Text(
                                text = stringResource(R.string.income_add_record_btn),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }

                if (filteredRecords.isEmpty()) {
                    item(key = "empty_income") {
                        ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WorkOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = stringResource(R.string.income_empty_list_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = stringResource(R.string.income_empty_list_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(items = filteredRecords, key = { it.id }) { record ->
                        IncomeRecordItemCard(
                            record = record,
                            isEnglish = isEnglish,
                            formattedAmount = "NT$${numFmt.format(record.amount)}",
                            isConfirmingDelete = pendingDeleteRecordId == record.id,
                            onToggleActive = { checked -> onToggleIncomeActive(record, checked) },
                            onEdit = { onRequestEditRecord(record) },
                            onRequestDelete = { pendingDeleteRecordId = record.id },
                            onCancelDelete = { pendingDeleteRecordId = null },
                            onConfirmDelete = {
                                pendingDeleteRecordId = null
                                onDeleteIncomeRecord(record)
                            }
                        )
                    }
                }
            }
        } else {
            // 分頁二：自訂收入類別管理（新增 / 重新命名 / 刪除 / 內建預覽）
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.income_cat_manager_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 將標籤與錯誤訊息抽離至輸入列外，確保輸入框本體與右側「新增」按鈕共用完全一致的水平中軸線
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.income_cat_input_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressiveTextField(
                            value = newCategoryInput,
                            onValueChange = {
                                newCategoryInput = it.take(IncomeCategory.MAX_CATEGORY_LENGTH)
                                categoryValidationError = null
                            },
                            placeholder = stringResource(R.string.income_cat_input_label),
                            isError = categoryValidationError != null,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("income_custom_category_input")
                        )
                        ExpressiveButton(
                            onClick = {
                                when (val check = IncomeEngine.validateCategoryName(newCategoryInput, customIncomeCategories)) {
                                    is IncomeCategoryValidationResult.Valid -> {
                                        onAddCustomCategory(check.normalizedName)
                                        newCategoryInput = ""
                                        categoryValidationError = null
                                    }
                                    else -> {
                                        categoryValidationError = check
                                    }
                                }
                            },
                            enabled = newCategoryInput.isNotBlank(),
                            variant = ExpressiveButtonVariant.FILLED,
                            size = ExpressiveButtonSize.SMALL,
                            hasStartIcon = true,
                            modifier = Modifier.testTag("income_add_custom_category_btn")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.custom_category_add_btn),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    categoryValidationError?.let { err ->
                        Text(
                            text = validationMessage(err),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(start = 12.dp)
                        )
                    }
                }

                if (customIncomeCategories.isEmpty()) {
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        Text(
                            text = stringResource(R.string.income_cat_empty_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        customIncomeCategories.forEach { catName ->
                            val usageCount = portfolio.records.count {
                                IncomeCategory.isSameCategory(it.category, catName)
                            }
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
                                supporting = if (usageCount > 0) {
                                    {
                                        Text(
                                            text = stringResource(R.string.income_cat_usage_count, usageCount),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                } else {
                                    null
                                },
                                trailing = {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ExpressiveIconButton(
                                            onClick = { renamingCategory = catName },
                                            icon = Icons.Default.Edit,
                                            contentDescription = stringResource(R.string.income_cat_rename_cd),
                                            style = ExpressiveIconButtonStyle.TONAL,
                                            modifier = Modifier.testTag("rename_income_category_$catName")
                                        )
                                        ExpressiveIconButton(
                                            onClick = { deletingCategory = catName },
                                            icon = Icons.Default.Delete,
                                            contentDescription = stringResource(R.string.action_delete),
                                            style = ExpressiveIconButtonStyle.DANGER_TONAL,
                                            modifier = Modifier.testTag("delete_income_category_$catName")
                                        )
                                    }
                                }
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Text(
                    text = stringResource(R.string.income_cat_builtin_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IncomeCategory.entries.forEach { preset ->
                        ExpressiveBadge(
                            text = stringResource(preset.labelRes),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            horizontalPadding = 10.dp,
                            verticalPadding = 6.dp
                        )
                    }
                }
            }
        }
    }

    // 重新命名自訂類別 Dialog
    val targetRename = renamingCategory
    if (targetRename != null) {
        RenameIncomeCategoryDialog(
            oldName = targetRename,
            existingCustomCategories = customIncomeCategories,
            onDismiss = { renamingCategory = null },
            onConfirm = { newName ->
                onRenameCustomCategory(targetRename, newName)
                renamingCategory = null
            }
        )
    }

    // 刪除自訂類別確認 Dialog（提示受影響筆數並說明安全轉移至「其他收入」）
    val targetDelete = deletingCategory
    if (targetDelete != null) {
        val affectedCount = portfolio.records.count {
            IncomeCategory.isSameCategory(it.category, targetDelete)
        }
        AlertDialog(
            properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = true),
            onDismissRequest = { deletingCategory = null },
            title = { Text(stringResource(R.string.income_cat_delete_title)) },
            text = {
                Text(
                    text = if (affectedCount > 0) {
                        stringResource(
                            R.string.income_cat_delete_confirm_with_records,
                            targetDelete,
                            affectedCount
                        )
                    } else {
                        stringResource(R.string.income_cat_delete_confirm_empty, targetDelete)
                    }
                )
            },
            confirmButton = {
                ExpressiveButton(
                    onClick = {
                        onDeleteCustomCategory(targetDelete)
                        deletingCategory = null
                    },
                    variant = ExpressiveButtonVariant.DANGER,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier.testTag("confirm_delete_income_category_btn")
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                ExpressiveButton(
                    onClick = { deletingCategory = null },
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.SMALL
                ) {
                    Text(stringResource(R.string.ledger_cancel))
                }
            }
        )
    }
}

@Composable
private fun IncomeMetricTile(
    label: String,
    value: String,
    emphasized: Boolean,
    modifier: Modifier = Modifier
) {
    ExpressiveCard(
        containerColor = if (emphasized) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (emphasized) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall.tabular(),
            fontWeight = FontWeight.Bold,
            color = if (emphasized) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun IncomeRecordItemCard(
    record: IncomeRecord,
    isEnglish: Boolean,
    formattedAmount: String,
    isConfirmingDelete: Boolean,
    onToggleActive: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onRequestDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val categoryLabel = IncomeCategory.displayLabel(record.category, isEnglish = isEnglish)
    val kindLabel = stringResource(
        if (record.isFixedMonthly) R.string.income_kind_fixed else R.string.income_kind_bonus
    )
    val activeSwitchCd = stringResource(R.string.income_active_switch_cd)
    val isDimmed = record.isFixedMonthly && !record.active

    ExpressiveCard(
        containerColor = if (isDimmed) {
            MaterialTheme.colorScheme.surfaceContainerLowest
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        contentPadding = PaddingValues(14.dp),
        modifier = Modifier.testTag("income_record_card_${record.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressiveBadge(
                        text = categoryLabel,
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp
                    )
                    ExpressiveBadge(
                        text = kindLabel,
                        containerColor = if (record.isFixedMonthly) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.tertiaryContainer
                        },
                        contentColor = if (record.isFixedMonthly) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onTertiaryContainer
                        },
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp
                    )
                    if (isDimmed) {
                        ExpressiveBadge(
                            text = stringResource(R.string.income_paused_badge),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            horizontalPadding = 8.dp,
                            verticalPadding = 3.dp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = record.title.ifBlank { categoryLabel },
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isDimmed) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (record.isOneTimeBonus) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.income_received_date_prefix, record.receivedDate),
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val payday = remember(record.receivedDate) {
                        IncomeEngine.parseLocalDateOrNull(record.receivedDate)?.dayOfMonth ?: 1
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.income_fixed_payday_fmt, payday),
                        style = MaterialTheme.typography.bodySmall.tabular(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (record.notes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = record.notes,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formattedAmount,
                    style = MaterialTheme.typography.titleMedium.tabular(),
                    fontWeight = FontWeight.Bold,
                    color = if (isDimmed) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.semanticColors.paidOff
                    }
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (record.isFixedMonthly) {
                        ExpressiveSwitch(
                            checked = record.active,
                            onCheckedChange = onToggleActive,
                            modifier = Modifier
                                .semantics { contentDescription = activeSwitchCd }
                                .testTag("income_active_switch_${record.id}")
                        )
                    }
                    ExpressiveIconButton(
                        onClick = onEdit,
                        icon = Icons.Default.Edit,
                        contentDescription = stringResource(R.string.income_edit_cd),
                        style = ExpressiveIconButtonStyle.TONAL,
                        modifier = Modifier.testTag("income_edit_btn_${record.id}")
                    )
                    ExpressiveInlineDeleteAction(
                        isConfirming = isConfirmingDelete,
                        onRequestDelete = onRequestDelete,
                        onCancelDelete = onCancelDelete,
                        onConfirmDelete = onConfirmDelete,
                        deleteButtonTag = "income_delete_btn_${record.id}",
                        confirmButtonTag = "income_confirm_delete_btn_${record.id}"
                    )
                }
            }
        }
    }
}

/**
 * 新增／編輯收入紀錄表單（內建「+ 自訂類別」行內快速建立，輸入完馬上選取不中斷流程）。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun IncomeRecordFormDialog(
    initialRecord: IncomeRecord?,
    customIncomeCategories: List<String>,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onAddCustomCategoryInline: (String) -> Unit,
    onSave: (IncomeRecord, Boolean) -> Unit
) {
    var isDirty by remember { mutableStateOf(false) }

    ExpressiveAdaptiveFormSheet(
        onDismiss = onDismiss,
        isDirty = isDirty,
        sheetTestTag = "income_record_form_sheet",
        sheetHeightFraction = 0.86f,
        wideDialogHeight = 620.dp
    ) { requestDismiss ->
        IncomeRecordFormContent(
            initialRecord = initialRecord,
            customIncomeCategories = customIncomeCategories,
            isEnglish = isEnglish,
            onDismiss = requestDismiss,
            onAddCustomCategoryInline = onAddCustomCategoryInline,
            onSave = onSave,
            embeddedInSheet = true,
            onDirtyChange = { isDirty = it }
        )
    }
}

/**
 * 收入紀錄表單內層內容，供正式 [ExpressiveAdaptiveFormSheet] 與無模擬器 `@Preview` 共用。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun IncomeRecordFormContent(
    initialRecord: IncomeRecord?,
    customIncomeCategories: List<String>,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onAddCustomCategoryInline: (String) -> Unit,
    onSave: (IncomeRecord, Boolean) -> Unit,
    embeddedInSheet: Boolean = false,
    onDirtyChange: (Boolean) -> Unit = {}
) {
    val isEdit = initialRecord != null
    val today = remember { LocalDate.now() }
    val initialKind = initialRecord?.kind ?: IncomeKind.FIXED_MONTHLY
    val initialCategory = initialRecord?.category ?: IncomeCategory.SALARY.name
    val initialDate = remember(initialRecord, today) {
        initialRecord?.receivedDate?.takeIf { it.isNotBlank() }
            ?: IncomeEngine.todayIsoString(today)
    }

    var kind by remember(initialRecord) { mutableStateOf(initialKind) }
    var selectedCategory by remember(initialRecord) { mutableStateOf(initialCategory) }
    var titleInput by remember(initialRecord) { mutableStateOf(initialRecord?.title.orEmpty()) }
    var amountInput by remember(initialRecord) { mutableStateOf(initialRecord?.amount?.toString().orEmpty()) }
    var receivedDateInput by remember(initialRecord) { mutableStateOf(initialDate) }
    var showDatePicker by remember { mutableStateOf(false) }
    var notesInput by remember(initialRecord) { mutableStateOf(initialRecord?.notes.orEmpty()) }

    var showInlineCategoryCreator by remember { mutableStateOf(false) }
    var inlineCategoryInput by remember { mutableStateOf("") }
    var inlineCategoryError by remember { mutableStateOf<IncomeCategoryValidationResult?>(null) }
    var formErrorRes by remember { mutableStateOf<Int?>(null) }

    val isDirty = if (initialRecord == null) {
        titleInput.isNotBlank() ||
            amountInput.isNotBlank() ||
            notesInput.isNotBlank() ||
            showInlineCategoryCreator
    } else {
        kind != initialKind ||
            selectedCategory != initialCategory ||
            titleInput != initialRecord.title ||
            amountInput != initialRecord.amount.toString() ||
            receivedDateInput != initialDate ||
            notesInput != initialRecord.notes
    }
    LaunchedEffect(isDirty) {
        onDirtyChange(isDirty)
    }

    val allCustomOptions = remember(customIncomeCategories, selectedCategory) {
        val list = customIncomeCategories.toMutableList()
        if (IncomeCategory.isCustom(selectedCategory) &&
            list.none { it.equals(selectedCategory, ignoreCase = true) }
        ) {
            list.add(selectedCategory)
        }
        list
    }

    val body: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        ExpressiveModalHeader(
            title = stringResource(
                if (isEdit) R.string.income_form_edit_title else R.string.income_form_add_title
            ),
            icon = Icons.Default.Payments,
            onClose = onDismiss,
            closeTestTag = "income_form_close_btn"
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
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            },
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
                // 1. 收入型態切換（每月固定 / 單筆收入）
                Text(
                    text = stringResource(R.string.income_form_kind_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ExpressiveConnectedButtonGroup(
                    items = IncomeKind.entries,
                    selectedItem = kind,
                    onItemSelected = { nextKind -> kind = nextKind },
                    labelProvider = { item ->
                        stringResource(
                            if (item == IncomeKind.FIXED_MONTHLY) R.string.income_kind_fixed
                            else R.string.income_kind_bonus
                        )
                    },
                    tagProvider = { item -> "income_form_kind_${item.name.lowercase()}" },
                    onElevatedSurface = true
                )

                // 2. 收入類別快選列（6 種預設 + 所有自訂類別 + 行內 + 自訂類別）
                Text(
                    text = stringResource(R.string.income_form_category_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IncomeCategory.entries.forEach { preset ->
                        val isSelected = IncomeCategory.isSameCategory(selectedCategory, preset.name)
                        ExpressiveSelectChip(
                            label = stringResource(preset.labelRes),
                            selected = isSelected,
                            onClick = {
                                selectedCategory = preset.name
                                if (!isEdit) {
                                    kind = preset.defaultKind
                                }
                            },
                            modifier = Modifier.testTag("income_form_cat_${preset.name.lowercase()}")
                        )
                    }
                    allCustomOptions.forEach { customCat ->
                        val isSelected = IncomeCategory.isSameCategory(selectedCategory, customCat)
                        ExpressiveSelectChip(
                            label = customCat,
                            selected = isSelected,
                            onClick = { selectedCategory = customCat },
                            modifier = Modifier.testTag("income_form_cat_custom_$customCat")
                        )
                    }
                    ExpressiveSelectChip(
                        label = stringResource(R.string.income_form_add_custom_cat_chip),
                        selected = showInlineCategoryCreator,
                        onClick = {
                            showInlineCategoryCreator = !showInlineCategoryCreator
                            inlineCategoryError = null
                        },
                        showCheckmark = false,
                        modifier = Modifier.testTag("income_form_inline_add_cat_chip")
                    )
                }

                // 行內快速建立自訂類別輸入框（標籤與錯誤提示置於列外，讓輸入框與右側按鈕嚴格水平置中）
                AnimatedVisibility(visible = showInlineCategoryCreator) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.income_form_custom_cat_input_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExpressiveTextField(
                                value = inlineCategoryInput,
                                onValueChange = {
                                    inlineCategoryInput = it.take(IncomeCategory.MAX_CATEGORY_LENGTH)
                                    inlineCategoryError = null
                                },
                                placeholder = stringResource(R.string.income_form_custom_cat_input_label),
                                isError = inlineCategoryError != null,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("income_form_inline_cat_input")
                            )
                            ExpressiveButton(
                                onClick = {
                                    when (val res = IncomeEngine.validateCategoryName(inlineCategoryInput, allCustomOptions)) {
                                        is IncomeCategoryValidationResult.Valid -> {
                                            onAddCustomCategoryInline(res.normalizedName)
                                            selectedCategory = res.normalizedName
                                            inlineCategoryInput = ""
                                            inlineCategoryError = null
                                            showInlineCategoryCreator = false
                                        }
                                        else -> {
                                            inlineCategoryError = res
                                        }
                                    }
                                },
                                enabled = inlineCategoryInput.isNotBlank(),
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                modifier = Modifier.testTag("income_form_inline_cat_confirm_btn")
                            ) {
                                Text(
                                    text = stringResource(R.string.income_form_custom_cat_add_btn),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        inlineCategoryError?.let { err ->
                            Text(
                                text = validationMessage(err),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }
                    }
                }

                // 3. 金額（NT$）
                ExpressiveTextField(
                    value = amountInput,
                    onValueChange = { raw ->
                        amountInput = raw.filter { it.isDigit() }.take(9)
                        formErrorRes = null
                    },
                    label = stringResource(R.string.income_form_amount_label),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = formErrorRes == R.string.income_form_validation_amount,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("income_form_amount_input")
                )

                // 4. 項目名稱（選填，留空自動帶入類別名稱）
                ExpressiveTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it.take(120) },
                    label = stringResource(R.string.income_form_title_label),
                    placeholder = stringResource(R.string.income_form_title_placeholder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("income_form_title_input")
                )

                // 5. 入帳日期選擇器（單筆收入＝實際入帳日；固定收入＝每月預設入帳日／起算日）
                run {
                    val dateLabel = stringResource(
                        if (kind == IncomeKind.FIXED_MONTHLY) {
                            R.string.income_form_fixed_date_label
                        } else {
                            R.string.income_form_date_label
                        }
                    )
                    Box(modifier = Modifier.fillMaxWidth()) {
                        ExpressiveTextField(
                            value = receivedDateInput,
                            onValueChange = {},
                            label = dateLabel,
                            readOnly = true,
                            isError = formErrorRes == R.string.income_form_validation_date,
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = dateLabel
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("income_form_date_input")
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clip(MaterialTheme.shapes.small)
                                .semantics { contentDescription = dateLabel }
                                .clickable(role = Role.Button) { showDatePicker = true }
                                .testTag("income_form_date_picker_btn")
                        )
                    }
                }

                // 6. 備註（選填）
                ExpressiveTextField(
                    value = notesInput,
                    onValueChange = { notesInput = it.take(500) },
                    label = stringResource(R.string.income_form_notes_label),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("income_form_notes_input")
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
            ExpressiveFormFooter(
                errorMessage = formErrorRes?.let { stringResource(it) },
                onCancel = onDismiss,
                onConfirm = {
                    val parsedAmount = amountInput.toLongOrNull()?.takeIf { it > 0L }
                    if (parsedAmount == null) {
                        formErrorRes = R.string.income_form_validation_amount
                        return@ExpressiveFormFooter
                    }
                    val safeDate = if (IncomeEngine.parseLocalDateOrNull(receivedDateInput) == null) {
                        formErrorRes = R.string.income_form_validation_date
                        return@ExpressiveFormFooter
                    } else {
                        receivedDateInput.trim()
                    }
                    val normalizedCategory = IncomeCategory.normalizeForStorage(selectedCategory)
                    val resolvedTitle = titleInput.trim().ifEmpty {
                        IncomeCategory.displayLabel(normalizedCategory, isEnglish = isEnglish)
                    }
                    val now = System.currentTimeMillis()
                    val record = IncomeRecord(
                        id = initialRecord?.id.orEmpty(),
                        title = resolvedTitle,
                        category = normalizedCategory,
                        kind = kind,
                        amount = parsedAmount.coerceIn(1L, IncomeEngine.MAX_AMOUNT),
                        receivedDate = safeDate,
                        active = if (kind == IncomeKind.ONE_TIME_BONUS) true else (initialRecord?.active ?: true),
                        notes = notesInput.trim(),
                        accountId = initialRecord?.accountId.orEmpty(),
                        counterpartyName = initialRecord?.counterpartyName.orEmpty(),
                        counterpartyBank = initialRecord?.counterpartyBank.orEmpty(),
                        createdAt = initialRecord?.createdAt ?: now,
                        updatedAt = now
                    )
                    onSave(record, !isEdit)
                },
                confirmText = stringResource(R.string.action_save),
                cancelText = stringResource(R.string.ledger_cancel),
                confirmTestTag = "income_form_save_btn"
            )
    }

    if (embeddedInSheet) {
        Column(modifier = Modifier.fillMaxWidth()) {
            body()
        }
    } else {
        ExpressiveDialogSurface(
            modifier = Modifier.padding(16.dp),
            contentPadding = PaddingValues(24.dp)
        ) {
            body()
        }
    }

    // 原生 Material 3 DatePickerDialog：以 UTC 毫秒與 LocalDate 互轉，避免時區偏移跨日
    if (showDatePicker) {
        val initialMillis = remember(receivedDateInput) {
            (IncomeEngine.parseLocalDateOrNull(receivedDateInput) ?: today)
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
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            receivedDateInput = IncomeEngine.todayIsoString(picked)
                            formErrorRes = null
                        }
                        showDatePicker = false
                    },
                    variant = ExpressiveButtonVariant.TEXT,
                    modifier = Modifier.testTag("income_form_date_picker_confirm_btn")
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                ExpressiveButton(
                    onClick = { showDatePicker = false },
                    variant = ExpressiveButtonVariant.TEXT,
                    modifier = Modifier.testTag("income_form_date_picker_cancel_btn")
                ) {
                    Text(stringResource(R.string.ledger_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun RenameIncomeCategoryDialog(
    oldName: String,
    existingCustomCategories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var draft by remember(oldName) { mutableStateOf(oldName) }
    var errorState by remember { mutableStateOf<IncomeCategoryValidationResult?>(null) }

    AlertDialog(
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = true),
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.income_cat_rename_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.income_cat_rename_desc, oldName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ExpressiveTextField(
                    value = draft,
                    onValueChange = {
                        draft = it.take(IncomeCategory.MAX_CATEGORY_LENGTH)
                        errorState = null
                    },
                    label = stringResource(R.string.income_cat_rename_input_label),
                    isError = errorState != null,
                    supportingText = errorState?.let { validationMessage(it) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("income_cat_rename_input")
                )
            }
        },
        confirmButton = {
            ExpressiveButton(
                onClick = {
                    val res = IncomeEngine.validateCategoryName(
                        rawName = draft,
                        existingCustomCategories = existingCustomCategories,
                        excludeExistingName = oldName
                    )
                    when (res) {
                        is IncomeCategoryValidationResult.Valid -> onConfirm(res.normalizedName)
                        else -> errorState = res
                    }
                },
                variant = ExpressiveButtonVariant.FILLED,
                size = ExpressiveButtonSize.SMALL,
                modifier = Modifier.testTag("income_cat_rename_confirm_btn")
            ) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            ExpressiveButton(
                onClick = onDismiss,
                variant = ExpressiveButtonVariant.TEXT,
                size = ExpressiveButtonSize.SMALL
            ) {
                Text(stringResource(R.string.ledger_cancel))
            }
        }
    )
}

@Composable
private fun validationMessage(result: IncomeCategoryValidationResult): String = when (result) {
    is IncomeCategoryValidationResult.Valid -> ""
    IncomeCategoryValidationResult.Empty -> stringResource(R.string.income_cat_err_empty)
    IncomeCategoryValidationResult.TooLong -> stringResource(R.string.income_cat_err_too_long)
    IncomeCategoryValidationResult.DuplicateBuiltin -> stringResource(R.string.income_cat_err_builtin)
    IncomeCategoryValidationResult.DuplicateCustom -> stringResource(R.string.income_cat_err_duplicate)
    IncomeCategoryValidationResult.LimitReached -> stringResource(R.string.income_cat_err_limit)
}

@Preview(showBackground = true, locale = "zh-rTW")
@Composable
private fun PreviewIncomeManagementSheetZh() {
    val sampleRecords = listOf(
        IncomeRecord(
            id = "inc_1",
            title = "本業工程師月薪",
            category = IncomeCategory.SALARY.name,
            kind = IncomeKind.FIXED_MONTHLY,
            amount = 68000L,
            receivedDate = "2026-12-05"
        ),
        IncomeRecord(
            id = "inc_2",
            title = "週末外送兼職",
            category = "外送兼職",
            kind = IncomeKind.FIXED_MONTHLY,
            amount = 12000L,
            receivedDate = "2026-12-10"
        ),
        IncomeRecord(
            id = "inc_3",
            title = "Q4 專案績效獎金",
            category = IncomeCategory.BONUS.name,
            kind = IncomeKind.ONE_TIME_BONUS,
            amount = 25000L,
            receivedDate = "2026-12-12"
        )
    )
    InstallmentLedgerTheme {
        IncomeManagementSheetContent(
            portfolio = IncomeEngine.summarize(sampleRecords, includeBonusInBurdenRatio = false),
            customIncomeCategories = listOf("外送兼職", "家教收入"),
            isEnglish = false,
            activeTab = IncomeSheetTab.RECORDS,
            onTabChange = {},
            onDismiss = {},
            onRequestAddRecord = {},
            onRequestEditRecord = {},
            onToggleIncomeActive = { _, _ -> },
            onDeleteIncomeRecord = {},
            onToggleIncludeBonusInBurden = {},
            onAddCustomCategory = {},
            onRenameCustomCategory = { _, _ -> },
            onDeleteCustomCategory = {}
        )
    }
}

@Preview(showBackground = true, locale = "en")
@Composable
private fun PreviewIncomeManagementSheetEn() {
    val sampleRecords = listOf(
        IncomeRecord(
            id = "inc_1",
            title = "Main Salary",
            category = IncomeCategory.SALARY.name,
            kind = IncomeKind.FIXED_MONTHLY,
            amount = 68000L,
            receivedDate = "2026-12-05"
        ),
        IncomeRecord(
            id = "inc_2",
            title = "Weekend Delivery",
            category = "Delivery Gig",
            kind = IncomeKind.ONE_TIME_BONUS,
            amount = 8500L,
            receivedDate = "2026-12-12"
        )
    )
    InstallmentLedgerTheme {
        IncomeManagementSheetContent(
            portfolio = IncomeEngine.summarize(sampleRecords, includeBonusInBurdenRatio = true),
            customIncomeCategories = listOf("Delivery Gig", "Tutoring"),
            isEnglish = true,
            activeTab = IncomeSheetTab.RECORDS,
            onTabChange = {},
            onDismiss = {},
            onRequestAddRecord = {},
            onRequestEditRecord = {},
            onToggleIncomeActive = { _, _ -> },
            onDeleteIncomeRecord = {},
            onToggleIncludeBonusInBurden = {},
            onAddCustomCategory = {},
            onRenameCustomCategory = { _, _ -> },
            onDeleteCustomCategory = {}
        )
    }
}

@Preview(name = "IncomeRecordForm ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 412)
@Composable
private fun IncomeRecordFormPreviewZh() {
    InstallmentLedgerTheme(language = io.github.bojiunwang.dreambar.domain.model.AppLanguage.ZH_TW, dynamicColor = false) {
        IncomeRecordFormContent(
            initialRecord = null,
            customIncomeCategories = listOf("家教鐘點"),
            isEnglish = false,
            onDismiss = {},
            onAddCustomCategoryInline = {},
            onSave = { _, _ -> }
        )
    }
}

@Preview(name = "IncomeRecordForm EN", locale = "en", showBackground = true, widthDp = 412)
@Composable
private fun IncomeRecordFormPreviewEn() {
    InstallmentLedgerTheme(language = io.github.bojiunwang.dreambar.domain.model.AppLanguage.EN, dynamicColor = false) {
        IncomeRecordFormContent(
            initialRecord = null,
            customIncomeCategories = listOf("Tutoring"),
            isEnglish = true,
            onDismiss = {},
            onAddCustomCategoryInline = {},
            onSave = { _, _ -> }
        )
    }
}
