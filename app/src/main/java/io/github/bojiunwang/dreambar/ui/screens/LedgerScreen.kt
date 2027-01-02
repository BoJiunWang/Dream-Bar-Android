package io.github.bojiunwang.dreambar.ui.screens

import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.togetherWith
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.LedgerSortOption
import io.github.bojiunwang.dreambar.domain.model.LedgerStatusFilter
import io.github.bojiunwang.dreambar.ui.components.ExpressiveAnimatedAmount
import io.github.bojiunwang.dreambar.ui.components.ExpressiveBadge
import io.github.bojiunwang.dreambar.ui.components.ExpressiveCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveCardShape
import io.github.bojiunwang.dreambar.ui.components.ExpressiveFilterSortBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveIconButtonStyle
import io.github.bojiunwang.dreambar.ui.components.ExpressiveInlineDeleteAction
import io.github.bojiunwang.dreambar.ui.components.ExpressiveLinearProgressBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSearchBar
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSelectChip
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
 * - 頂部以 `ExpressiveSearchBar` 置頂，下方複用共用單列 `ExpressiveFilterSortBar` 整合 4 段狀態篩選與固定右側排序圖示鈕（銀行與帳單日設定統一收斂至「工具箱」管理），省下垂直空間並與愛心公益頁保持一致樣式。
 * - 銀行篩選數量不定，維持 `ExpressiveSelectChip` + `FlowRow` 自動換行。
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
    onImportPdfStatement: () -> Unit = {},
    highlightedItemId: String? = null,
    onHighlightConsumed: () -> Unit = {},
    modifier: Modifier = Modifier
) {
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
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
            // 頂部搜尋列＋共用單列「狀態篩選＋排序」操作列（銀行設定統一收納於工具箱）
            item(key = "ledger_header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // M3 Expressive 共用膠囊搜尋列
                    ExpressiveSearchBar(
                        query = uiState.filters.searchQuery,
                        onQueryChange = onSearchChange,
                        placeholder = stringResource(R.string.ledger_search_hint),
                        clearContentDescription = stringResource(R.string.action_close),
                        modifier = Modifier.testTag("ledger_search_input")
                    )

                    // 共用單列「狀態篩選＋排序」操作列（與愛心公益頁完全統一樣式與無障礙語意）
                    ExpressiveFilterSortBar(
                        filterItems = LedgerStatusFilter.entries,
                        selectedFilter = uiState.filters.statusFilter,
                        onFilterSelected = onStatusFilterChange,
                        filterLabelProvider = { status ->
                            val labelRes = when (status) {
                                LedgerStatusFilter.ALL -> R.string.ledger_filter_all
                                LedgerStatusFilter.ACTIVE -> R.string.ledger_filter_active
                                LedgerStatusFilter.ALMOST_DONE -> R.string.ledger_filter_almost
                                LedgerStatusFilter.PAID_OFF -> R.string.ledger_filter_paid
                            }
                            stringResource(labelRes)
                        },
                        sortOptions = LedgerSortOption.entries,
                        selectedSortOption = uiState.filters.sortOption,
                        onSortOptionSelected = onSortChange,
                        sortOptionLabelProvider = { stringResource(ledgerSortOptionLabelRes(it)) },
                        showSortButton = uiState.installments.isNotEmpty(),
                        isActiveSort = uiState.filters.sortOption != LedgerSortOption.REMAINING_ASC,
                        filterTagProvider = { status -> "status_filter_${status.name.lowercase()}" },
                        sortButtonTestTag = "ledger_sort_button",
                        sortOptionTagProvider = { option -> "ledger_sort_option_${option.name.lowercase()}" },
                        activeSortLabelTestTag = "ledger_active_sort_label"
                    )

                    // 銀行篩選（數量不固定）：官方 FilterChip + FlowRow 自動換行，不隱藏在橫向捲動裡
                    if (uiState.availableBanks.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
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

/**
 * 將領域層 [LedgerSortOption] 映射至多語系字串資源。
 * 為什麼保留在 UI 層：避免純 Kotlin Domain Model 直接依賴 Android `R.string`，維持架構分層潔淨。
 */
@StringRes
private fun ledgerSortOptionLabelRes(option: LedgerSortOption): Int = when (option) {
    LedgerSortOption.REMAINING_ASC -> R.string.sort_remaining_asc
    LedgerSortOption.REMAINING_DESC -> R.string.sort_remaining_desc
    LedgerSortOption.MONTHLY_DESC -> R.string.sort_monthly_desc
    LedgerSortOption.BILLING_DAY_ASC -> R.string.sort_billing_day
    LedgerSortOption.PURCHASE_DATE_DESC -> R.string.sort_purchase_desc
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
    val motion = MaterialTheme.motionScheme
    val accentColor by animateColorAsState(
        targetValue = when {
            item.isPaidOff -> semanticColors.paidOff
            item.isAlmostDone -> semanticColors.almostDone
            else -> MaterialTheme.colorScheme.primary
        },
        animationSpec = motion.defaultEffectsSpec(),
        label = "installment_accent_color"
    )
    val badgeContainerColor by animateColorAsState(
        targetValue = when {
            item.isPaidOff -> semanticColors.paidOffContainer
            item.isAlmostDone -> semanticColors.almostDoneContainer
            else -> MaterialTheme.colorScheme.primaryContainer
        },
        animationSpec = motion.defaultEffectsSpec(),
        label = "installment_badge_bg"
    )
    val badgeContentColor by animateColorAsState(
        targetValue = when {
            item.isPaidOff -> semanticColors.onPaidOffContainer
            item.isAlmostDone -> semanticColors.onAlmostDoneContainer
            else -> MaterialTheme.colorScheme.onPrimaryContainer
        },
        animationSpec = motion.defaultEffectsSpec(),
        label = "installment_badge_fg"
    )
    val cardContainerColor by animateColorAsState(
        targetValue = if (isHighlighted) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        animationSpec = motion.fastEffectsSpec(),
        label = "installment_highlight_bg"
    )
    val highlightModifier = if (isHighlighted) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, ExpressiveCardShape)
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
                ExpressiveAnimatedAmount(
                    text = stringResource(R.string.ledger_per_month, numFmt.format(item.currentPeriodAmount)),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = accentColor
                )
                ExpressiveAnimatedAmount(
                    text = stringResource(R.string.ledger_remaining_amount, numFmt.format(item.remainingAmount)),
                    style = MaterialTheme.typography.bodySmall,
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
                androidx.compose.animation.AnimatedContent(
                    targetState = item.isPaidOff,
                    transitionSpec = {
                        (androidx.compose.animation.fadeIn(motion.fastEffectsSpec()) +
                            androidx.compose.animation.scaleIn(
                                initialScale = 0.84f,
                                animationSpec = motion.fastSpatialSpec()
                            )) togetherWith
                            (androidx.compose.animation.fadeOut(motion.fastEffectsSpec()) +
                                androidx.compose.animation.scaleOut(
                                    targetScale = 0.84f,
                                    animationSpec = motion.fastSpatialSpec()
                                ))
                    },
                    label = "minus_to_paid_badge"
                ) { paidOff ->
                    if (paidOff) {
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
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                onAdjustPeriod(-1)
                            },
                            icon = Icons.Default.Remove,
                            contentDescription = stringResource(R.string.ledger_minus_one),
                            style = ExpressiveIconButtonStyle.TONAL,
                            iconSize = 18.dp,
                            modifier = Modifier.testTag("minus_period_${item.id}")
                        )
                    }
                }
                ExpressiveIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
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
