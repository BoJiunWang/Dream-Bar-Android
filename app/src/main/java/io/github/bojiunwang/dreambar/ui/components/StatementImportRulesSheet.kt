package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.StatementImportRule
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLinkedRecordType
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular

/**
 * 檔案層級：UI / AI 帳單記憶規則管理底部彈窗（StatementImportRulesSheet - M3 Expressive）
 * 套用模式：Stateless Modal Sheet + Search & Filter Composite + Two-Step Destructive Confirmation
 * 原生 API：Material 3 ModalBottomSheet、AlertDialog、navigationBarsPadding
 *
 * 為什麼這樣設計（Why）：
 * 1. 將過往帳單分析學習到的規則（歸屬帳本、改名、分類／子分類／標籤、綁定既有分期／愛心／房貸或略過偏好）
 *    集中呈現於可搜尋與篩選的管理面板，讓使用者隨時掌握並精準忘記單筆或重置全部記憶。
 * 2. 內嵌「AI 帳單記憶規則雲端同步」獨立開關，未登入時清楚引導僅存本機，登入後由使用者自主決定是否上雲。
 */
private enum class StatementRuleFilter {
    ALL,
    DAILY,
    INSTALLMENT,
    CHARITY,
    MORTGAGE,
    SKIPPED
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StatementImportRulesSheet(
    rules: List<StatementImportRule>,
    isSignedIn: Boolean,
    rulesCloudSyncEnabled: Boolean,
    isEnglish: Boolean,
    onToggleRulesCloudSync: (Boolean) -> Unit,
    onDeleteRule: (String) -> Unit,
    onClearAllRules: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberCompatModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { true }
    )
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentWindowInsets = { WindowInsets(0) },
        modifier = Modifier.testTag("statement_rules_manager_sheet")
    ) {
        StatementImportRulesSheetContent(
            rules = rules,
            isSignedIn = isSignedIn,
            rulesCloudSyncEnabled = rulesCloudSyncEnabled,
            isEnglish = isEnglish,
            onToggleRulesCloudSync = onToggleRulesCloudSync,
            onDeleteRule = onDeleteRule,
            onClearAllRules = onClearAllRules,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun StatementImportRulesSheetContent(
    rules: List<StatementImportRule>,
    isSignedIn: Boolean,
    rulesCloudSyncEnabled: Boolean,
    isEnglish: Boolean,
    onToggleRulesCloudSync: (Boolean) -> Unit,
    onDeleteRule: (String) -> Unit,
    onClearAllRules: () -> Unit,
    onDismiss: () -> Unit
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var activeFilter by rememberSaveable { mutableStateOf(StatementRuleFilter.ALL) }
    var showClearAllConfirm by remember { mutableStateOf(false) }

    val filteredRules = remember(rules, searchQuery, activeFilter, isEnglish) {
        val q = searchQuery.trim().lowercase()
        rules.filter { rule ->
            val matchesFilter = when (activeFilter) {
                StatementRuleFilter.ALL -> true
                StatementRuleFilter.DAILY ->
                    rule.preferredDecision != StatementItemDecision.SKIP &&
                        rule.targetDestination == StatementTargetDestination.DAILY_EXPENSE
                StatementRuleFilter.INSTALLMENT ->
                    rule.preferredDecision != StatementItemDecision.SKIP &&
                        rule.targetDestination == StatementTargetDestination.INSTALLMENT
                StatementRuleFilter.CHARITY ->
                    rule.preferredDecision != StatementItemDecision.SKIP &&
                        rule.targetDestination == StatementTargetDestination.CHARITY
                StatementRuleFilter.MORTGAGE ->
                    rule.preferredDecision != StatementItemDecision.SKIP &&
                        rule.targetDestination == StatementTargetDestination.MORTGAGE
                StatementRuleFilter.SKIPPED ->
                    rule.preferredDecision == StatementItemDecision.SKIP
            }
            val dailyLabel = DailyExpenseCategory.displayLabel(rule.dailyCategory, isEnglish).lowercase()
            val instLabel = InstallmentCategory.displayLabel(rule.installmentCategory, isEnglish).lowercase()
            val matchesQuery = q.isEmpty() ||
                rule.sampleMerchantName.lowercase().contains(q) ||
                rule.merchantKey.lowercase().contains(q) ||
                rule.customTitle.lowercase().contains(q) ||
                rule.bankKey.lowercase().contains(q) ||
                rule.dailyCategory.lowercase().contains(q) ||
                dailyLabel.contains(q) ||
                rule.subcategory.lowercase().contains(q) ||
                rule.installmentCategory.lowercase().contains(q) ||
                instLabel.contains(q) ||
                rule.tags.any { it.lowercase().contains(q) }
            matchesFilter && matchesQuery
        }
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 標題列與數量徽章
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Text(
                        text = stringResource(R.string.statement_rules_manager_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        // 讓標題文字依空間收縮省略，避免長英文標題把右側數量徽章擠出畫面
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    ExpressiveBadge(
                        text = stringResource(R.string.statement_rules_count_badge_fmt, rules.size),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp,
                        modifier = Modifier.testTag("statement_rules_count_badge")
                    )
                }
                ExpressiveIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    style = ExpressiveIconButtonStyle.STANDARD,
                    modifier = Modifier.testTag("statement_rules_close_btn")
                )
            }

            // 獨立「AI 帳單記憶規則雲端同步」開關（未登入時以純說明呈現僅存本機）
            if (isSignedIn) {
                ExpressiveSwitchRow(
                    title = stringResource(R.string.statement_rules_sync_switch_title),
                    subtitle = stringResource(
                        if (rulesCloudSyncEnabled) {
                            R.string.statement_rules_sync_switch_on_desc
                        } else {
                            R.string.statement_rules_sync_switch_off_desc
                        }
                    ),
                    checked = rulesCloudSyncEnabled,
                    onCheckedChange = onToggleRulesCloudSync,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("statement_rules_sheet_sync_switch")
                )
            } else {
                ExpressiveSurfacePanel(
                    shape = MaterialTheme.shapes.large,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.statement_rules_sync_guest_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 搜尋欄與分類篩選晶片（複用 ExpressiveSearchBar 共用膠囊搜尋元件）
            if (rules.isNotEmpty()) {
                ExpressiveSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it.take(60) },
                    placeholder = stringResource(R.string.statement_rules_search_hint),
                    clearContentDescription = stringResource(R.string.action_clear),
                    modifier = Modifier.testTag("statement_rules_search_input")
                )

                ExpressiveSelectChipRow(
                    items = StatementRuleFilter.entries,
                    isSelected = { it == activeFilter },
                    labelProvider = { filter ->
                        when (filter) {
                            StatementRuleFilter.ALL -> stringResource(R.string.statement_rules_filter_all)
                            StatementRuleFilter.DAILY -> stringResource(R.string.statement_dest_daily)
                            StatementRuleFilter.INSTALLMENT -> stringResource(R.string.statement_dest_installment)
                            StatementRuleFilter.CHARITY -> stringResource(R.string.statement_dest_charity)
                            StatementRuleFilter.MORTGAGE -> stringResource(R.string.statement_dest_mortgage)
                            StatementRuleFilter.SKIPPED -> stringResource(R.string.statement_rules_filter_skipped)
                        }
                    },
                    onItemClick = { activeFilter = it },
                    tagProvider = { "statement_rules_filter_${it.name.lowercase()}" }
                )
            }

            // 記憶清單或空狀態
            if (rules.isEmpty()) {
                ExpressiveSurfacePanel(
                    shape = MaterialTheme.shapes.extraLarge,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("statement_rules_empty_state")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = stringResource(R.string.statement_rules_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.statement_rules_empty_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (filteredRules.isEmpty()) {
                ExpressiveSurfacePanel(
                    shape = MaterialTheme.shapes.large,
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.statement_rules_no_match),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .testTag("statement_rules_list"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredRules, key = { it.id }) { rule ->
                        StatementImportRuleCard(
                            rule = rule,
                            isEnglish = isEnglish,
                            onDelete = { onDeleteRule(rule.id) }
                        )
                    }
                }
            }

            // 全部清除危險操作（兩段式確認）
            if (rules.isNotEmpty()) {
                ExpressiveButton(
                    onClick = { showClearAllConfirm = true },
                    variant = ExpressiveButtonVariant.OUTLINED,
                    size = ExpressiveButtonSize.SMALL,
                    hasStartIcon = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("statement_rules_clear_all_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.statement_rules_clear_all_btn))
                }
            }
        }
    }

    if (showClearAllConfirm) {
        AlertDialog(
            properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = true),
            onDismissRequest = { showClearAllConfirm = false },
            title = { Text(stringResource(R.string.statement_rules_clear_confirm_title)) },
            text = {
                Text(stringResource(R.string.statement_rules_clear_confirm_desc, rules.size))
            },
            confirmButton = {
                ExpressiveButton(
                    onClick = {
                        showClearAllConfirm = false
                        onClearAllRules()
                    },
                    variant = ExpressiveButtonVariant.DANGER,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier.testTag("statement_rules_clear_confirm_btn")
                ) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
            dismissButton = {
                ExpressiveButton(
                    onClick = { showClearAllConfirm = false },
                    variant = ExpressiveButtonVariant.TEXT,
                    size = ExpressiveButtonSize.SMALL
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StatementImportRuleCard(
    rule: StatementImportRule,
    isEnglish: Boolean,
    onDelete: () -> Unit
) {
    val isSkippedRule = rule.preferredDecision == StatementItemDecision.SKIP
    val (destText, destBg, destFg) = when {
        isSkippedRule -> Triple(
            stringResource(R.string.statement_rules_filter_skipped),
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
        rule.targetDestination == StatementTargetDestination.INSTALLMENT -> Triple(
            stringResource(R.string.statement_dest_installment),
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )
        rule.targetDestination == StatementTargetDestination.DAILY_EXPENSE -> Triple(
            stringResource(R.string.statement_dest_daily),
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
        rule.targetDestination == StatementTargetDestination.CHARITY -> Triple(
            stringResource(R.string.statement_dest_charity),
            MaterialTheme.semanticColors.almostDoneContainer,
            MaterialTheme.semanticColors.onAlmostDoneContainer
        )
        else -> Triple(
            stringResource(R.string.statement_dest_mortgage),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer
        )
    }

    ExpressiveCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.testTag("statement_rule_card_${rule.id}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ExpressiveBadge(
                        text = destText,
                        containerColor = destBg,
                        contentColor = destFg,
                        textStyle = MaterialTheme.typography.labelSmall,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp
                    )
                    if (rule.bankKey.isNotBlank()) {
                        ExpressiveBadge(
                            text = rule.bankKey,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            textStyle = MaterialTheme.typography.labelSmall,
                            horizontalPadding = 8.dp,
                            verticalPadding = 3.dp
                        )
                    }
                    if (rule.linkedRecordType != StatementLinkedRecordType.NONE && !rule.linkedRecordId.isNullOrBlank()) {
                        ExpressiveBadge(
                            text = stringResource(R.string.statement_rules_linked_badge),
                            leadingIcon = Icons.Default.Link,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            textStyle = MaterialTheme.typography.labelSmall,
                            horizontalPadding = 8.dp,
                            verticalPadding = 3.dp
                        )
                    }
                }

                val displayTitle = buildString {
                    append(rule.sampleMerchantName.ifBlank { rule.merchantKey })
                    if (rule.customTitle.isNotBlank() && rule.customTitle != rule.sampleMerchantName) {
                        append(" → ")
                        append(rule.customTitle)
                    }
                }
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                val detailParts = buildList {
                    when (rule.targetDestination) {
                        StatementTargetDestination.DAILY_EXPENSE -> {
                            if (rule.dailyCategory.isNotBlank()) {
                                val base = DailyExpenseCategory.displayLabel(rule.dailyCategory, isEnglish)
                                val sub = rule.subcategory.takeIf { it.isNotBlank() }
                                add(if (sub != null) "$base / $sub" else base)
                            }
                        }
                        StatementTargetDestination.INSTALLMENT -> {
                            if (rule.installmentCategory.isNotBlank()) {
                                add(InstallmentCategory.displayLabel(rule.installmentCategory, isEnglish))
                            }
                            rule.signatureTotalPeriods?.let { periods ->
                                add(stringResource(R.string.statement_rules_periods_fmt, periods))
                            }
                        }
                        else -> Unit
                    }
                    if (rule.tags.isNotEmpty()) {
                        add(rule.tags.take(3).joinToString(" ") { "#$it" })
                    }
                    add(stringResource(R.string.statement_rules_hit_count_fmt, rule.hitCount))
                }
                Text(
                    text = detailParts.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            ExpressiveIconButton(
                onClick = onDelete,
                icon = Icons.Default.DeleteOutline,
                contentDescription = stringResource(R.string.statement_rules_delete_cd),
                style = ExpressiveIconButtonStyle.STANDARD,
                modifier = Modifier.testTag("statement_rule_delete_${rule.id}")
            )
        }
    }
}

private fun sampleStatementImportRules(): List<StatementImportRule> = listOf(
    StatementImportRule(
        id = "rule_demo_1",
        merchantKey = "pchome|12",
        sampleMerchantName = "PChome 線上購物 (01/12)",
        bankKey = "國泰世華",
        targetDestination = StatementTargetDestination.INSTALLMENT,
        preferredDecision = StatementItemDecision.UPDATE_EXISTING,
        customTitle = "MacBook Air M4",
        installmentCategory = InstallmentCategory.ELECTRONICS.name,
        linkedRecordType = StatementLinkedRecordType.INSTALLMENT,
        linkedRecordId = "inst-1",
        signatureTotalPeriods = 12,
        signatureAmountPerPeriod = 3_000L,
        hitCount = 3
    ),
    StatementImportRule(
        id = "rule_demo_2",
        merchantKey = "netflix",
        sampleMerchantName = "NETFLIX.COM",
        bankKey = "玉山銀行",
        targetDestination = StatementTargetDestination.DAILY_EXPENSE,
        preferredDecision = StatementItemDecision.ADD_NEW,
        customTitle = "Netflix 家庭方案",
        dailyCategory = DailyExpenseCategory.ENTERTAINMENT.name,
        tags = listOf("訂閱"),
        hitCount = 5
    )
)

@Preview(name = "Statement Rules Sheet (zh-TW)", locale = "zh-rTW", showBackground = true)
@Composable
private fun StatementImportRulesSheetPreviewZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        StatementImportRulesSheetContent(
            rules = sampleStatementImportRules(),
            isSignedIn = true,
            rulesCloudSyncEnabled = false,
            isEnglish = false,
            onToggleRulesCloudSync = {},
            onDeleteRule = {},
            onClearAllRules = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "Statement Rules Sheet (en)", locale = "en", showBackground = true)
@Composable
private fun StatementImportRulesSheetPreviewEn() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        StatementImportRulesSheetContent(
            rules = sampleStatementImportRules(),
            isSignedIn = true,
            rulesCloudSyncEnabled = false,
            isEnglish = true,
            onToggleRulesCloudSync = {},
            onDeleteRule = {},
            onClearAllRules = {},
            onDismiss = {}
        )
    }
}
