package io.github.bojiunwang.dreambar.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.AutoSettlementEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.LedgerSortOption
import io.github.bojiunwang.dreambar.domain.model.LedgerStatusFilter
import io.github.bojiunwang.dreambar.domain.model.LedgerSubTab
import java.time.YearMonth
import io.github.bojiunwang.dreambar.ui.components.CompatCapturedAnimatedVisibility
import io.github.bojiunwang.dreambar.ui.components.ExpressiveBadge
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonSize
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonVariant
import io.github.bojiunwang.dreambar.ui.components.ExpressiveCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveConnectedButtonGroup
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButtonStyle
import io.github.bojiunwang.dreambar.ui.components.ExpressiveInlineDeleteAction
import io.github.bojiunwang.dreambar.ui.components.ExpressiveLinearProgressBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSearchBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSelectChip
import io.github.bojiunwang.dreambar.ui.components.iconSize
import io.github.bojiunwang.dreambar.ui.components.iconSpacing
import io.github.bojiunwang.dreambar.ui.theme.tabular
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import java.text.NumberFormat
import java.util.Locale

/**
 * 檔案層級：UI / 分期帳本清單畫面（LedgerScreen - M3 Expressive 版本）
 * 套用模式：Stateless List Screen + M3 Expressive Action Row & Connected Button Group
 *
 * 為什麼這樣設計（Why）：
 * - 頂部操作列聚焦於附帶旋轉箭頭的「排序」選單，銀行與帳單日設定已統一收斂至「工具箱（ToolsSettingsScreen）」管理，讓清單頁更專注於搜尋、篩選與檢視分期進度。
 * - 狀態篩選（4 個固定選項）用 Connected Button Group；銀行篩選數量不定，改用 FilterChip + FlowRow。
 * - 每筆分期卡片採 Tonal Surface 分層、端點停駐進度條、圓形形變微調按鈕與固定寬度原地確認刪除。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun LedgerScreen(
    uiState: LedgerUiState,
    isEnglish: Boolean,
    onSearchChange: (String) -> Unit,
    onBankFilterChange: (String?) -> Unit,
    onStatusFilterChange: (LedgerStatusFilter) -> Unit,
    onSortChange: (LedgerSortOption) -> Unit,
    onAdjustPeriod: (InstallmentItem, Int) -> Unit,
    onEditItem: (InstallmentItem) -> Unit,
    onShareItemCard: (InstallmentItem) -> Unit,
    onDeleteItem: (String) -> Unit,
    onSubTabChange: (LedgerSubTab) -> Unit = {},
    onSelectExpenseMonth: (YearMonth) -> Unit = {},
    onDailySearchChange: (String) -> Unit = {},
    onDailyCategoryFilterChange: (String?) -> Unit = {},
    onDailyPaymentFilterChange: (DailyPaymentMethod?) -> Unit = {},
    onToggleIncludeDailyInDashboard: (Boolean) -> Unit = {},
    onOpenAddDailyExpense: () -> Unit = {},
    onEditDailyExpense: (DailyExpense) -> Unit = {},
    onDeleteDailyExpense: (String) -> Unit = {},
    onOpenDailyBudgetDialog: () -> Unit = {},
    onOpenRecurringExpensesDialog: () -> Unit = {},
    onOpenCustomExpenseCategoriesDialog: () -> Unit = {},
    onExportDailyCsv: () -> Unit = {},
    onImportPdfStatement: () -> Unit = {},
    highlightedItemId: String? = null,
    onHighlightConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    LaunchedEffect(highlightedItemId, uiState.filteredInstallments) {
        if (highlightedItemId.isNullOrBlank()) return@LaunchedEffect
        val targetIdx = uiState.filteredInstallments.indexOfFirst { it.id == highlightedItemId }
        if (targetIdx >= 0) {
            listState.animateScrollToItem(targetIdx + 1)
        }
        delay(2600L)
        onHighlightConsumed()
    }

    val allBanksLabel = stringResource(R.string.ledger_all_banks)
    val bankFilterOptions = remember(uiState.availableBanks, allBanksLabel) {
        listOf<String?>(null) + uiState.availableBanks
    }

    Column(
        modifier = modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 頂部子分頁切換：圓夢分期 vs 日常小帳（保留底部 5 分頁零擁擠）＋ 右側 AI 讀帳單 PDF 快捷按鈕
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 840.dp)
                .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ExpressiveConnectedButtonGroup(
                items = LedgerSubTab.entries,
                selectedItem = uiState.filters.ledgerSubTab,
                onItemSelected = onSubTabChange,
                labelProvider = { tab ->
                    when (tab) {
                        LedgerSubTab.INSTALLMENTS -> stringResource(R.string.ledger_subtab_installments)
                        LedgerSubTab.DAILY_EXPENSES -> stringResource(R.string.ledger_subtab_daily_expenses)
                    }
                },
                tagProvider = { tab -> "ledger_subtab_${tab.name.lowercase()}" },
                equalWeights = true,
                modifier = Modifier.weight(1f)
            )

            val aiPdfCd = stringResource(R.string.ledger_ai_import_pdf_cd)
            // 與左側 ExpressiveConnectedButtonGroup 同用 SMALL（40dp），維持頂部操作列視覺齊平
            ExpressiveButton(
                onClick = onImportPdfStatement,
                variant = ExpressiveButtonVariant.TONAL,
                size = ExpressiveButtonSize.SMALL,
                hasStartIcon = true,
                modifier = Modifier
                    .semantics { contentDescription = aiPdfCd }
                    .testTag("ledger_ai_import_pdf_button")
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(ExpressiveButtonSize.SMALL.iconSize())
                )
                Spacer(modifier = Modifier.width(ExpressiveButtonSize.SMALL.iconSpacing()))
                Text(
                    text = stringResource(R.string.ledger_ai_import_pdf_btn),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (uiState.filters.ledgerSubTab == LedgerSubTab.DAILY_EXPENSES) {
            DailyExpenseLedgerSection(
                uiState = uiState,
                isEnglish = isEnglish,
                onSelectMonth = onSelectExpenseMonth,
                onSearchChange = onDailySearchChange,
                onCategoryFilterChange = onDailyCategoryFilterChange,
                onPaymentFilterChange = onDailyPaymentFilterChange,
                onToggleIncludeInDashboard = onToggleIncludeDailyInDashboard,
                onOpenAddExpense = onOpenAddDailyExpense,
                onEditExpense = onEditDailyExpense,
                onDeleteExpense = onDeleteDailyExpense,
                onOpenBudgetDialog = onOpenDailyBudgetDialog,
                onOpenRecurringDialog = onOpenRecurringExpensesDialog,
                onOpenCustomCategoriesDialog = onOpenCustomExpenseCategoriesDialog,
                onExportDailyCsv = onExportDailyCsv,
                modifier = Modifier.weight(1f)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.TopCenter
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 840.dp),
                    contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 64.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
            // 獨立頁面操作列（排序選單；無分期項目時自動收合不留空白，銀行設定統一收納於工具箱）
            item(key = "ledger_header") {
                val sortArrowRotation by animateFloatAsState(
                    targetValue = if (sortMenuExpanded) 180f else 0f,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "ledger_sort_arrow"
                )
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CompatCapturedAnimatedVisibility(
                        visible = uiState.installments.isNotEmpty(),
                        enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                            expandVertically(MaterialTheme.motionScheme.defaultSpatialSpec()),
                        exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                            shrinkVertically(MaterialTheme.motionScheme.defaultSpatialSpec())
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box {
                                ExpressiveButton(
                                    onClick = { sortMenuExpanded = !sortMenuExpanded },
                                    variant = if (sortMenuExpanded) {
                                        ExpressiveButtonVariant.FILLED
                                    } else {
                                        ExpressiveButtonVariant.OUTLINED
                                    },
                                    size = ExpressiveButtonSize.SMALL,
                                    hasStartIcon = true,
                                    modifier = Modifier.testTag("ledger_sort_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = null,
                                        modifier = Modifier.size(ExpressiveButtonSize.SMALL.iconSize())
                                    )
                                    Spacer(modifier = Modifier.width(ExpressiveButtonSize.SMALL.iconSpacing()))
                                    Text(
                                        text = stringResource(R.string.ledger_sort_label),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowDown,
                                        contentDescription = null,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .graphicsLayer { rotationZ = sortArrowRotation }
                                    )
                                }

                                // 官方 Expressive 選單：DropdownMenuPopup + DropdownMenuGroup，
                                // 單選項用 DropdownMenuItem(selected, …)，選取外觀（形狀、色、勾選圖示）由官方負責
                                DropdownMenuPopup(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false }
                                ) {
                                    val sortOptions = LedgerSortOption.entries
                                    DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1)) {
                                        Text(
                                            text = stringResource(R.string.ledger_sort_label),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                        )
                                        sortOptions.forEachIndexed { index, opt ->
                                            val isSelected = uiState.filters.sortOption == opt
                                            val labelRes = when (opt) {
                                                LedgerSortOption.REMAINING_ASC -> R.string.sort_remaining_asc
                                                LedgerSortOption.REMAINING_DESC -> R.string.sort_remaining_desc
                                                LedgerSortOption.MONTHLY_DESC -> R.string.sort_monthly_desc
                                                LedgerSortOption.BILLING_DAY_ASC -> R.string.sort_billing_day
                                                LedgerSortOption.PURCHASE_DATE_DESC -> R.string.sort_purchase_desc
                                            }
                                            val itemShapes = MenuDefaults.itemShape(index, sortOptions.size)
                                            val itemShape = if (isSelected) itemShapes.selectedShape else itemShapes.shape
                                            val itemTint = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            }
                                            DropdownMenuItem(
                                                onClick = {
                                                    onSortChange(opt)
                                                    sortMenuExpanded = false
                                                },
                                                text = {
                                                    Text(
                                                        text = stringResource(labelRes),
                                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                        color = itemTint
                                                    )
                                                },
                                                shape = itemShape,
                                                modifier = if (isSelected) {
                                                    Modifier
                                                        .clip(itemShape)
                                                        .background(MaterialTheme.colorScheme.primaryContainer)
                                                } else {
                                                    Modifier
                                                },
                                                leadingIcon = if (isSelected) {
                                                    {
                                                        Icon(
                                                            Icons.Default.Check,
                                                            contentDescription = null,
                                                            tint = itemTint,
                                                            modifier = Modifier.size(MenuDefaults.LeadingIconSize)
                                                        )
                                                    }
                                                } else null
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // M3 Expressive 共用膠囊搜尋列
                    ExpressiveSearchBar(
                        query = uiState.filters.searchQuery,
                        onQueryChange = onSearchChange,
                        placeholder = stringResource(R.string.ledger_search_hint),
                        clearContentDescription = stringResource(R.string.action_close),
                        modifier = Modifier.testTag("ledger_search_input")
                    )

                    // M3 Expressive Connected Button Group：4 段狀態篩選
                    ExpressiveConnectedButtonGroup(
                        items = LedgerStatusFilter.entries,
                        selectedItem = uiState.filters.statusFilter,
                        onItemSelected = onStatusFilterChange,
                        labelProvider = { status ->
                            val labelRes = when (status) {
                                LedgerStatusFilter.ALL -> R.string.ledger_filter_all
                                LedgerStatusFilter.ACTIVE -> R.string.ledger_filter_active
                                LedgerStatusFilter.ALMOST_DONE -> R.string.ledger_filter_almost
                                LedgerStatusFilter.PAID_OFF -> R.string.ledger_filter_paid
                            }
                            stringResource(labelRes)
                        },
                        tagProvider = { status -> "status_filter_${status.name.lowercase()}" },
                        equalWeights = false
                    )

                    // 銀行篩選（數量不固定）：官方 FilterChip + FlowRow 自動換行，不隱藏在橫向捲動裡
                    if (uiState.availableBanks.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            bankFilterOptions.forEach { bank ->
                                ExpressiveSelectChip(
                                    label = bank ?: allBanksLabel,
                                    selected = uiState.filters.selectedBank == bank,
                                    onClick = {
                                        onBankFilterChange(
                                            if (bank != null && uiState.filters.selectedBank == bank) null else bank
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.filteredInstallments.isEmpty()) {
                item(key = "ledger_empty") {
                    ExpressiveCard(
                        modifier = Modifier.padding(vertical = 20.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentPadding = PaddingValues(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(MaterialTheme.shapes.large)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CreditCard,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.ledger_empty_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.ledger_empty_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(
                    items = uiState.filteredInstallments,
                    key = { it.id }
                ) { item ->
                    val matchedBankSetting = AutoSettlementEngine.findBankSetting(
                        item.bankName,
                        uiState.bankSettings
                    )
                    InstallmentItemCard(
                        item = item,
                        bankSetting = matchedBankSetting,
                        isEnglish = isEnglish,
                        isConfirmingDelete = pendingDeleteId == item.id,
                        isHighlighted = highlightedItemId == item.id,
                        onAdjustPeriod = { delta -> onAdjustPeriod(item, delta) },
                        onEdit = { onEditItem(item) },
                        onShareCard = { onShareItemCard(item) },
                        onRequestDelete = { pendingDeleteId = item.id },
                        onCancelDelete = { pendingDeleteId = null },
                        onConfirmDelete = {
                            pendingDeleteId = null
                            onDeleteItem(item.id)
                        },
                        modifier = Modifier.animateItem()
                    )
                }
            }

        }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun InstallmentItemCard(
    item: InstallmentItem,
    bankSetting: BankSetting?,
    isEnglish: Boolean,
    isConfirmingDelete: Boolean,
    isHighlighted: Boolean = false,
    onAdjustPeriod: (Int) -> Unit,
    onEdit: () -> Unit,
    onShareCard: () -> Unit,
    onRequestDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    modifier: Modifier = Modifier
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val haptic = LocalHapticFeedback.current
    var notesExpanded by rememberSaveable(item.id) { mutableStateOf(false) }
    var hasNotesOverflow by remember(item.id, item.notes) { mutableStateOf(false) }

    val semanticColors = MaterialTheme.semanticColors
    val accentColor = when {
        item.isPaidOff -> semanticColors.paidOff
        item.isAlmostDone -> semanticColors.almostDone
        else -> MaterialTheme.colorScheme.primary
    }
    val badgeContainerColor = when {
        item.isPaidOff -> semanticColors.paidOffContainer
        item.isAlmostDone -> semanticColors.almostDoneContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val badgeContentColor = when {
        item.isPaidOff -> semanticColors.onPaidOffContainer
        item.isAlmostDone -> semanticColors.onAlmostDoneContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }
    val cardContainerColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        label = "installment_highlight_bg"
    )
    val highlightModifier = if (isHighlighted) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraLarge)
    } else {
        Modifier
    }

    ExpressiveCard(
        modifier = modifier
            .then(highlightModifier)
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec())
            .testTag("installment_card_${item.id}"),
        containerColor = cardContainerColor,
        contentPadding = PaddingValues(18.dp),
        onClick = if (item.notes.isNotBlank()) ({ notesExpanded = !notesExpanded }) else null
    ) {
        // 第一列：名稱 + 銀行／分類／帳單日膠囊徽章 + 金額
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.itemName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.reminderEnabled && !item.isPaidOff) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                // 大字體時徽章換行，避免被省略號截掉
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressiveBadge(
                        text = item.bankName,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        horizontalPadding = 9.dp,
                        verticalPadding = 3.dp
                    )
                    val categoryPreset = InstallmentCategory.findPresetOrNull(item.category)
                    val categoryLabel = if (categoryPreset != null) {
                        stringResource(categoryPreset.labelRes)
                    } else {
                        InstallmentCategory.displayLabel(item.category, isEnglish)
                    }
                    ExpressiveBadge(
                        text = categoryLabel,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        horizontalPadding = 9.dp,
                        verticalPadding = 3.dp
                    )
                    val scheduleBadgeText = if (bankSetting != null) {
                        stringResource(
                            R.string.ledger_closing_due_badge,
                            bankSetting.statementClosingDay,
                            bankSetting.paymentDueDay
                        )
                    } else {
                        stringResource(R.string.ledger_due_day_badge, item.billingDay)
                    }
                    Text(
                        text = scheduleBadgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    // 即將繳清：圖示 + 文字標籤，不只靠顏色（比照已繳清的 ✔ 標籤）
                    if (item.isAlmostDone && !item.isPaidOff) {
                        ExpressiveBadge(
                            text = stringResource(R.string.ledger_filter_almost),
                            containerColor = semanticColors.almostDoneContainer,
                            contentColor = semanticColors.onAlmostDoneContainer,
                            leadingIcon = Icons.Default.HourglassBottom,
                            horizontalPadding = 9.dp,
                            verticalPadding = 3.dp
                        )
                    }
                }
                if (item.hasDistinctFirstPeriod || item.hasInterest) {
                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        if (item.hasDistinctFirstPeriod) {
                            ExpressiveBadge(
                                text = stringResource(
                                    R.string.ledger_first_period_badge,
                                    numFmt.format(item.effectiveFirstPeriodAmount)
                                ),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                horizontalPadding = 8.dp,
                                verticalPadding = 2.dp
                            )
                        }
                        if (item.hasInterest) {
                            val rateLabel = if (item.interestRate % 1.0 == 0.0) {
                                item.interestRate.toInt().toString()
                            } else {
                                String.format(Locale.US, "%.2f", item.interestRate)
                                    .trimEnd('0')
                                    .trimEnd('.')
                            }
                            ExpressiveBadge(
                                text = stringResource(R.string.ledger_interest_badge, rateLabel),
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                horizontalPadding = 8.dp,
                                verticalPadding = 2.dp
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = stringResource(R.string.ledger_per_month, numFmt.format(item.currentPeriodAmount)),
                    style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                    color = accentColor
                )
                Text(
                    text = stringResource(R.string.ledger_remaining_amount, numFmt.format(item.remainingAmount)),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // 於「還差 NT$xx」正下方補齊該筆圓夢項目總額，字級與色彩對齊上一行方便一眼對照
                Text(
                    text = stringResource(R.string.ledger_total_amount, numFmt.format(item.totalPayableAmount)),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("installment_total_amount_${item.id}")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // M3 Expressive 粗軌端點進度條 + 期數膠囊
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ExpressiveLinearProgressBar(
                progress = item.progressRatio,
                activeColor = accentColor,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.weight(1f)
            )
            ExpressiveBadge(
                text = stringResource(R.string.ledger_period_ratio, item.remainingPeriods, item.totalPeriods),
                containerColor = badgeContainerColor,
                contentColor = badgeContentColor,
                textStyle = MaterialTheme.typography.labelMediumEmphasized.tabular(),
                horizontalPadding = 9.dp,
                verticalPadding = 3.dp
            )
        }

        if (item.notes.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = if (notesExpanded) Int.MAX_VALUE else 2,
                    overflow = TextOverflow.Ellipsis,
                    onTextLayout = { layoutResult ->
                        if (!notesExpanded) {
                            hasNotesOverflow = layoutResult.hasVisualOverflow
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("installment_notes_${item.id}")
                )
                if (hasNotesOverflow || notesExpanded) {
                    val arrowRotation by animateFloatAsState(
                        targetValue = if (notesExpanded) 180f else 0f,
                        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                        label = "notes_expand_arrow"
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(
                            if (notesExpanded) R.string.ledger_notes_collapse else R.string.ledger_notes_expand
                        ),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(18.dp)
                            .graphicsLayer { rotationZ = arrowRotation }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 底部控制列：左側形變微調按鈕 (-1/+1)，右側最小寬 184dp 原地刪除確認
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.isPaidOff) {
                    ExpressiveBadge(
                        text = stringResource(R.string.ledger_filter_paid),
                        containerColor = semanticColors.paidOffContainer,
                        contentColor = semanticColors.onPaidOffContainer,
                        leadingIcon = Icons.Default.Check,
                        horizontalPadding = 10.dp,
                        verticalPadding = 6.dp
                    )
                } else {
                    ExpressiveIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAdjustPeriod(-1)
                        },
                        icon = Icons.Default.Remove,
                        contentDescription = stringResource(R.string.ledger_minus_one),
                        style = ExpressiveIconButtonStyle.TONAL,
                        iconSize = 18.dp,
                        modifier = Modifier.testTag("minus_period_${item.id}")
                    )
                }
                ExpressiveIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAdjustPeriod(+1)
                    },
                    icon = Icons.Default.Add,
                    contentDescription = stringResource(R.string.ledger_plus_one),
                    style = ExpressiveIconButtonStyle.TONAL,
                    enabled = item.remainingPeriods < item.totalPeriods,
                    iconSize = 18.dp,
                    modifier = Modifier.testTag("plus_period_${item.id}")
                )
            }

            // 操作欄最小寬 184.dp（大字體時可撐開），共用 M3 Expressive 原地刪除確認元件
            Box(
                modifier = Modifier.widthIn(min = 184.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                ExpressiveInlineDeleteAction(
                    isConfirming = isConfirmingDelete,
                    onRequestDelete = onRequestDelete,
                    onCancelDelete = onCancelDelete,
                    onConfirmDelete = onConfirmDelete,
                    deleteButtonTag = "delete_item_${item.id}",
                    confirmButtonTag = "confirm_delete_${item.id}",
                    leadingActions = {
                        ExpressiveIconButton(
                            onClick = onShareCard,
                            icon = Icons.Default.Share,
                            contentDescription = stringResource(R.string.ledger_share_card),
                            style = ExpressiveIconButtonStyle.STANDARD,
                            iconSize = 19.dp,
                            modifier = Modifier.testTag("share_card_${item.id}")
                        )
                        ExpressiveIconButton(
                            onClick = onEdit,
                            icon = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.ledger_edit),
                            style = ExpressiveIconButtonStyle.STANDARD,
                            iconSize = 19.dp,
                            modifier = Modifier.testTag("edit_item_${item.id}")
                        )
                    }
                )
            }
        }
    }
}
