package io.github.bojiunwang.dreamprogress.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreamprogress.R
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentCategory
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentItem
import io.github.bojiunwang.dreamprogress.domain.model.LedgerSortOption
import io.github.bojiunwang.dreamprogress.domain.model.LedgerStatusFilter
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveBadge
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveButton
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveButtonSize
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveButtonVariant
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveCard
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveConnectedButtonGroup
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveIconButton
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveIconButtonStyle
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveInlineDeleteAction
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveLinearProgressBar
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveSearchBar
import io.github.bojiunwang.dreamprogress.ui.theme.StatusAlmostDoneLight
import io.github.bojiunwang.dreamprogress.ui.theme.StatusPaidOffLight
import io.github.bojiunwang.dreamprogress.ui.theme.monoNumericStyle
import io.github.bojiunwang.dreamprogress.ui.theme.motionScheme
import io.github.bojiunwang.dreamprogress.ui.viewmodel.LedgerUiState
import java.text.NumberFormat
import java.util.Locale

/**
 * 檔案層級：UI / 分期帳本清單畫面（LedgerScreen - M3 Expressive 版本）
 * 套用模式：Stateless List Screen + M3 Expressive Split Button & Connected Button Group
 *
 * 為什麼這樣設計（Why）：
 * - 頂部操作列導入官方 M3 Expressive SplitButton（主動作「全部 -1 期」+ 旋轉箭頭展開排序選單）
 *   與獨立形變「銀行設定」按鈕，兼顧高頻推進、排序與銀行管理。
 * - 狀態篩選與銀行篩選升級為 Connected Button Group（選中時以彈簧 morph 為完整膠囊）。
 * - 每筆分期卡片採 Tonal Surface 分層、端點停駐進度條、圓形形變微調按鈕與固定寬度原地確認刪除。
 */
@Composable
fun LedgerScreen(
    uiState: LedgerUiState,
    isEnglish: Boolean,
    onSearchChange: (String) -> Unit,
    onBankFilterChange: (String?) -> Unit,
    onStatusFilterChange: (LedgerStatusFilter) -> Unit,
    onSortChange: (LedgerSortOption) -> Unit,
    onAdvanceAllClick: () -> Unit,
    onManageBanksClick: () -> Unit,
    onAdjustPeriod: (InstallmentItem, Int) -> Unit,
    onEditItem: (InstallmentItem) -> Unit,
    onShareItemCard: (InstallmentItem) -> Unit,
    onDeleteItem: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    val allBanksLabel = stringResource(R.string.ledger_all_banks)
    val bankFilterOptions = remember(uiState.availableBanks, allBanksLabel) {
        listOf<String?>(null) + uiState.availableBanks
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 獨立頁面標題 + 寬敞單行 M3 Expressive 操作列（全部 -1 期、銀行設定、排序）
            item(key = "ledger_header") {
                val sortArrowRotation by animateFloatAsState(
                    targetValue = if (sortMenuExpanded) 180f else 0f,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "ledger_sort_arrow"
                )
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = stringResource(R.string.ledger_title),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 僅在仍有「分期中」項目時顯示「全部 -1 期」，無資料或全數繳清時自動隱藏
                        AnimatedVisibility(
                            visible = uiState.summary.activeCount > 0,
                            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                expandHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()),
                            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                shrinkHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec())
                        ) {
                            ExpressiveButton(
                                onClick = onAdvanceAllClick,
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("advance_all_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FastForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.ledger_advance_all),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        ExpressiveButton(
                            onClick = onManageBanksClick,
                            variant = ExpressiveButtonVariant.OUTLINED,
                            size = ExpressiveButtonSize.SMALL,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("ledger_banks_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountBalance,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.bank_settings_short),
                                maxLines = 1,
                                softWrap = false
                            )
                        }

                        AnimatedVisibility(
                            visible = uiState.installments.isNotEmpty(),
                            enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                expandHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()),
                            exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                                shrinkHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec())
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
                                    contentPadding = PaddingValues(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                                    modifier = Modifier.testTag("ledger_sort_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Sort,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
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

                                DropdownMenu(
                                    expanded = sortMenuExpanded,
                                    onDismissRequest = { sortMenuExpanded = false },
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.ledger_sort_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                                    )
                                    HorizontalDivider()
                                    LedgerSortOption.entries.forEach { opt ->
                                        val isCurrent = uiState.filters.sortOption == opt
                                        val labelRes = when (opt) {
                                            LedgerSortOption.REMAINING_ASC -> R.string.sort_remaining_asc
                                            LedgerSortOption.REMAINING_DESC -> R.string.sort_remaining_desc
                                            LedgerSortOption.MONTHLY_DESC -> R.string.sort_monthly_desc
                                            LedgerSortOption.BILLING_DAY_ASC -> R.string.sort_billing_day
                                            LedgerSortOption.PURCHASE_DATE_DESC -> R.string.sort_purchase_desc
                                        }
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = stringResource(labelRes),
                                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                    color = if (isCurrent) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurface
                                                    }
                                                )
                                            },
                                            trailingIcon = if (isCurrent) {
                                                {
                                                    Icon(
                                                        Icons.Default.Check,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            } else null,
                                            onClick = {
                                                onSortChange(opt)
                                                sortMenuExpanded = false
                                            }
                                        )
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

                    // M3 Expressive Connected Button Group：銀行篩選列
                    if (uiState.availableBanks.isNotEmpty()) {
                        ExpressiveConnectedButtonGroup(
                            items = bankFilterOptions,
                            selectedItem = uiState.filters.selectedBank,
                            onItemSelected = { bank ->
                                onBankFilterChange(
                                    if (bank != null && uiState.filters.selectedBank == bank) null else bank
                                )
                            },
                            labelProvider = { bank -> bank ?: allBanksLabel },
                            equalWeights = false,
                            showCheckmarkWhenSelected = true
                        )
                    }
                }
            }

            if (uiState.filteredInstallments.isEmpty()) {
                item(key = "ledger_empty") {
                    ExpressiveCard(
                        modifier = Modifier.padding(vertical = 20.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentPadding = PaddingValues(32.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CreditCard,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = stringResource(R.string.ledger_empty_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.ledger_empty_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(
                    items = uiState.filteredInstallments,
                    key = { it.id }
                ) { item ->
                    InstallmentItemCard(
                        item = item,
                        isEnglish = isEnglish,
                        isConfirmingDelete = pendingDeleteId == item.id,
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

            item { Spacer(modifier = Modifier.height(88.dp)) }
        }
    }
}

@Composable
private fun InstallmentItemCard(
    item: InstallmentItem,
    isEnglish: Boolean,
    isConfirmingDelete: Boolean,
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

    val accentColor = when {
        item.isPaidOff -> StatusPaidOffLight
        item.isAlmostDone -> StatusAlmostDoneLight
        else -> MaterialTheme.colorScheme.primary
    }

    ExpressiveCard(
        modifier = modifier.testTag("installment_card_${item.id}"),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(18.dp)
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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExpressiveBadge(
                        text = item.bankName,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        horizontalPadding = 9.dp,
                        verticalPadding = 3.dp
                    )
                    ExpressiveBadge(
                        text = InstallmentCategory.displayLabel(item.category, isEnglish),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        horizontalPadding = 9.dp,
                        verticalPadding = 3.dp
                    )
                    Text(
                        text = stringResource(R.string.ledger_billing_day_badge, item.billingDay),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (item.hasDistinctFirstPeriod || item.hasInterest) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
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

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.ledger_per_month, numFmt.format(item.currentPeriodAmount)),
                    style = monoNumericStyle(fontSizeSp = 16f, fontWeight = FontWeight.ExtraBold),
                    color = accentColor
                )
                Text(
                    text = stringResource(R.string.ledger_remaining_amount, numFmt.format(item.remainingAmount)),
                    style = monoNumericStyle(fontSizeSp = 12f, fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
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
                height = 10.dp,
                modifier = Modifier.weight(1f)
            )
            ExpressiveBadge(
                text = stringResource(R.string.ledger_period_ratio, item.remainingPeriods, item.totalPeriods),
                containerColor = accentColor.copy(alpha = 0.14f),
                contentColor = accentColor,
                textStyle = monoNumericStyle(fontSizeSp = 12f, fontWeight = FontWeight.Bold),
                horizontalPadding = 9.dp,
                verticalPadding = 3.dp
            )
        }

        if (item.notes.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.notes,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        // 底部控制列：左側形變微調按鈕 (-1/+1)，右側固定寬度 184dp 原地刪除確認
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
                        containerColor = StatusPaidOffLight.copy(alpha = 0.16f),
                        contentColor = StatusPaidOffLight,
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
                        visualSize = 40.dp,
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
                    visualSize = 40.dp,
                    iconSize = 18.dp,
                    modifier = Modifier.testTag("plus_period_${item.id}")
                )
            }

            // 固定寬度操作欄（184.dp），共用 M3 Expressive 原地刪除確認元件
            Box(
                modifier = Modifier.width(184.dp),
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
                            visualSize = 38.dp,
                            iconSize = 19.dp,
                            modifier = Modifier.testTag("share_card_${item.id}")
                        )
                        ExpressiveIconButton(
                            onClick = onEdit,
                            icon = Icons.Default.Edit,
                            contentDescription = stringResource(R.string.ledger_edit),
                            style = ExpressiveIconButtonStyle.STANDARD,
                            visualSize = 38.dp,
                            iconSize = 19.dp,
                            modifier = Modifier.testTag("edit_item_${item.id}")
                        )
                    }
                )
            }
        }
    }
}
