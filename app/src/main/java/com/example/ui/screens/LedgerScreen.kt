package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.InstallmentItem
import com.example.domain.model.LedgerSortOption
import com.example.domain.model.LedgerStatusFilter
import com.example.ui.components.ExpressiveButton
import com.example.ui.components.ExpressiveButtonSize
import com.example.ui.components.ExpressiveButtonVariant
import com.example.ui.components.ExpressiveCard
import com.example.ui.components.ExpressiveConnectedButtonGroup
import com.example.ui.components.ExpressiveIconButton
import com.example.ui.components.ExpressiveIconButtonStyle
import com.example.ui.components.ExpressiveLinearProgressBar
import com.example.ui.components.ExpressiveSplitButton
import com.example.ui.theme.StatusAlmostDoneLight
import com.example.ui.theme.StatusPaidOffLight
import com.example.ui.theme.monoNumericStyle
import com.example.ui.viewmodel.LedgerUiState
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
            // 標題 + M3 Expressive SplitButton（全部 -1 期 + 排序選單）+ 銀行設定按鈕
            item(key = "ledger_header") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.ledger_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExpressiveButton(
                                onClick = onManageBanksClick,
                                variant = ExpressiveButtonVariant.OUTLINED,
                                size = ExpressiveButtonSize.SMALL,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("ledger_banks_button")
                            ) {
                                Icon(
                                    Icons.Default.AccountBalance,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.bank_settings_short))
                            }

                            ExpressiveSplitButton(
                                primaryLabel = stringResource(R.string.ledger_advance_all),
                                primaryIcon = Icons.Default.FastForward,
                                onPrimaryClick = onAdvanceAllClick,
                                primaryEnabled = uiState.summary.activeCount > 0,
                                expanded = sortMenuExpanded,
                                onToggleMenu = { sortMenuExpanded = !sortMenuExpanded },
                                menuContentDescription = stringResource(R.string.ledger_sort_label),
                                primaryTag = "advance_all_button",
                                trailingTag = "ledger_sort_button"
                            ) {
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

                    // M3 Expressive 膠囊搜尋列（Tonal 實心填色，無硬邊框）
                    OutlinedTextField(
                        value = uiState.filters.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text(stringResource(R.string.ledger_search_hint)) },
                        leadingIcon = {
                            Icon(
                                Icons.Default.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        },
                        trailingIcon = {
                            if (uiState.filters.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = null)
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(28.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ledger_search_input")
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
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = item.bankName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = stringResource(item.category.labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.ledger_billing_day_badge, item.billingDay),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = stringResource(R.string.ledger_per_month, numFmt.format(item.amountPerPeriod)),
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
            Surface(
                shape = RoundedCornerShape(50),
                color = accentColor.copy(alpha = 0.14f)
            ) {
                Text(
                    text = stringResource(R.string.ledger_period_ratio, item.remainingPeriods, item.totalPeriods),
                    style = monoNumericStyle(fontSizeSp = 12f, fontWeight = FontWeight.Bold),
                    color = accentColor,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                )
            }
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
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAdjustPeriod(-1)
                    },
                    icon = Icons.Default.Remove,
                    contentDescription = stringResource(R.string.ledger_minus_one),
                    style = ExpressiveIconButtonStyle.TONAL,
                    enabled = item.remainingPeriods > 0,
                    visualSize = 40.dp,
                    iconSize = 18.dp,
                    modifier = Modifier.testTag("minus_period_${item.id}")
                )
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

            // 固定寬度操作欄（184.dp），原地滑順切換刪除確認絕不抖動
            Box(
                modifier = Modifier.width(184.dp),
                contentAlignment = Alignment.CenterEnd
            ) {
                AnimatedContent(
                    targetState = isConfirmingDelete,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "ledger_delete_swap_${item.id}"
                ) { confirming ->
                    if (confirming) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExpressiveButton(
                                onClick = onCancelDelete,
                                variant = ExpressiveButtonVariant.TEXT,
                                size = ExpressiveButtonSize.SMALL,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(stringResource(R.string.ledger_cancel))
                            }
                            ExpressiveButton(
                                onClick = onConfirmDelete,
                                variant = ExpressiveButtonVariant.DANGER,
                                size = ExpressiveButtonSize.SMALL,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("confirm_delete_${item.id}")
                            ) {
                                Text(stringResource(R.string.ledger_delete_confirm))
                            }
                        }
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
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
                            ExpressiveIconButton(
                                onClick = onRequestDelete,
                                icon = Icons.Default.Delete,
                                contentDescription = stringResource(R.string.ledger_delete),
                                style = ExpressiveIconButtonStyle.DANGER_TONAL,
                                visualSize = 38.dp,
                                iconSize = 19.dp,
                                modifier = Modifier.testTag("delete_item_${item.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}
