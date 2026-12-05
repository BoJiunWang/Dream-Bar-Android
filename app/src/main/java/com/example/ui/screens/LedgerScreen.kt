package com.example.ui.screens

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
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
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
import com.example.ui.theme.StatusAlmostDoneLight
import com.example.ui.theme.StatusPaidOffLight
import com.example.ui.theme.monoNumericStyle
import com.example.ui.viewmodel.LedgerUiState
import java.text.NumberFormat
import java.util.Locale

/**
 * 檔案層級：UI / 分期帳本清單畫面（LedgerScreen）
 * 套用模式：Stateless List Screen + Fixed-Width Non-Shifting Action Bar
 *
 * 為什麼這樣設計（Why）：
 * 提供搜尋框、銀行篩選晶片、4 段狀態分頁、多欄位排序、全帳本「全部 -1 期」推進，
 * 以及每筆分期行內 -1/+1 期數微調與固定寬度原地刪除確認，確保點擊刪除時版面絕不抖動。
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
            // 標題與快捷操作列（銀行設定 / 全部 -1 期）
            item(key = "ledger_header") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(
                                onClick = onManageBanksClick,
                                modifier = Modifier.testTag("ledger_banks_button")
                            ) {
                                Icon(
                                    Icons.Default.AccountBalance,
                                    contentDescription = stringResource(R.string.bank_summary_manage)
                                )
                            }
                            FilledTonalButton(
                                onClick = onAdvanceAllClick,
                                enabled = uiState.summary.activeCount > 0,
                                modifier = Modifier.testTag("advance_all_button")
                            ) {
                                Icon(
                                    Icons.Default.FastForward,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.ledger_advance_all))
                            }
                        }
                    }

                    // 搜尋框
                    OutlinedTextField(
                        value = uiState.filters.searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text(stringResource(R.string.ledger_search_hint)) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (uiState.filters.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = null)
                                }
                            }
                        },
                        singleLine = true,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ledger_search_input")
                    )

                    // 狀態分頁晶片 + 排序選單
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LedgerStatusFilter.entries.forEach { status ->
                                val labelRes = when (status) {
                                    LedgerStatusFilter.ALL -> R.string.ledger_filter_all
                                    LedgerStatusFilter.ACTIVE -> R.string.ledger_filter_active
                                    LedgerStatusFilter.ALMOST_DONE -> R.string.ledger_filter_almost
                                    LedgerStatusFilter.PAID_OFF -> R.string.ledger_filter_paid
                                }
                                FilterChip(
                                    selected = uiState.filters.statusFilter == status,
                                    onClick = { onStatusFilterChange(status) },
                                    label = { Text(stringResource(labelRes)) },
                                    modifier = Modifier.testTag("status_filter_${status.name.lowercase()}")
                                )
                            }
                        }

                        Box {
                            IconButton(
                                onClick = { sortMenuExpanded = true },
                                modifier = Modifier.testTag("ledger_sort_button")
                            ) {
                                Icon(
                                    Icons.Default.Sort,
                                    contentDescription = stringResource(R.string.ledger_sort_label)
                                )
                            }
                            DropdownMenu(
                                expanded = sortMenuExpanded,
                                onDismissRequest = { sortMenuExpanded = false }
                            ) {
                                LedgerSortOption.entries.forEach { opt ->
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
                                                fontWeight = if (uiState.filters.sortOption == opt) {
                                                    FontWeight.Bold
                                                } else {
                                                    FontWeight.Normal
                                                }
                                            )
                                        },
                                        onClick = {
                                            onSortChange(opt)
                                            sortMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 銀行篩選列
                    if (uiState.availableBanks.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = uiState.filters.selectedBank == null,
                                onClick = { onBankFilterChange(null) },
                                label = { Text(stringResource(R.string.ledger_all_banks)) }
                            )
                            uiState.availableBanks.forEach { bank ->
                                FilterChip(
                                    selected = uiState.filters.selectedBank == bank,
                                    onClick = {
                                        onBankFilterChange(
                                            if (uiState.filters.selectedBank == bank) null else bank
                                        )
                                    },
                                    label = { Text(bank) }
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.filteredInstallments.isEmpty()) {
                item(key = "ledger_empty") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.CreditCard,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(R.string.ledger_empty_title),
                                style = MaterialTheme.typography.titleMedium,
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
                        }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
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
    onConfirmDelete: () -> Unit
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val haptic = LocalHapticFeedback.current

    val accentColor = when {
        item.isPaidOff -> StatusPaidOffLight
        item.isAlmostDone -> StatusAlmostDoneLight
        else -> MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("installment_card_${item.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // 第一列：名稱 + 銀行／分類／帳單日徽章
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
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = item.bankName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = stringResource(item.category.labelRes),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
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
                        style = monoNumericStyle(fontSizeSp = 15f, fontWeight = FontWeight.Bold),
                        color = accentColor
                    )
                    Text(
                        text = stringResource(R.string.ledger_remaining_amount, numFmt.format(item.remainingAmount)),
                        style = monoNumericStyle(fontSizeSp = 12f, fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // 進度條與期數
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LinearProgressIndicator(
                    progress = { item.progressRatio },
                    modifier = Modifier
                        .weight(1f)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = accentColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    strokeCap = StrokeCap.Round
                )
                Text(
                    text = stringResource(R.string.ledger_period_ratio, item.remainingPeriods, item.totalPeriods),
                    style = monoNumericStyle(fontSizeSp = 12f, fontWeight = FontWeight.SemiBold),
                    color = accentColor
                )
            }

            if (item.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 底部控制列：左側 -1/+1 微調，右側固定寬度（184dp）原地切換刪除確認避免版面抖動
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAdjustPeriod(-1)
                        },
                        enabled = item.remainingPeriods > 0,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("minus_period_${item.id}")
                    ) {
                        Icon(
                            Icons.Default.Remove,
                            contentDescription = stringResource(R.string.ledger_minus_one),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onAdjustPeriod(+1)
                        },
                        enabled = item.remainingPeriods < item.totalPeriods,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("plus_period_${item.id}")
                    ) {
                        Icon(
                            Icons.Default.Add,
                            contentDescription = stringResource(R.string.ledger_plus_one),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // 固定寬度操作欄（184.dp），刪除確認按鈕原地切換不抖動
                Box(
                    modifier = Modifier.width(184.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    if (isConfirmingDelete) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = onCancelDelete,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(stringResource(R.string.ledger_cancel))
                            }
                            Button(
                                onClick = onConfirmDelete,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error
                                ),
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
                            IconButton(
                                onClick = onShareCard,
                                modifier = Modifier.testTag("share_card_${item.id}")
                            ) {
                                Icon(
                                    Icons.Default.Share,
                                    contentDescription = stringResource(R.string.ledger_share_card),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = onEdit,
                                modifier = Modifier.testTag("edit_item_${item.id}")
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = stringResource(R.string.ledger_edit)
                                )
                            }
                            IconButton(
                                onClick = onRequestDelete,
                                modifier = Modifier.testTag("delete_item_${item.id}")
                            ) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.ledger_delete),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
