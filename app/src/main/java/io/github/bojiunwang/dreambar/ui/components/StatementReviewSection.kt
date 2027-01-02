package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CharityDonationKind
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets
import io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.ReviewableStatementItem
import io.github.bojiunwang.dreambar.domain.model.StatementAccountBindingMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankMode
import io.github.bojiunwang.dreambar.domain.model.StatementBankResolution
import io.github.bojiunwang.dreambar.domain.model.StatementImportSessionState
import io.github.bojiunwang.dreambar.domain.model.StatementItemDecision
import io.github.bojiunwang.dreambar.domain.model.StatementLineKind
import io.github.bojiunwang.dreambar.domain.model.StatementMatchInfo
import io.github.bojiunwang.dreambar.domain.model.StatementRuleAppliedReason
import io.github.bojiunwang.dreambar.domain.model.StatementSettlementStatus
import io.github.bojiunwang.dreambar.domain.model.StatementTargetDestination
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.util.Locale

/**
 * 檔案層級：UI / AI 帳單辨識結果審核與銀行配置畫面（M3 Expressive）
 * 套用模式：Stateless Composite List + Expandable Inline Editor
 *
 * 為什麼這樣設計（Why）：
 * 1. 將審核畫面由 `StatementImportSheet` 拆分獨立，避免單一檔案過於龐大並聚焦四大審核決策：
 *    新／既有銀行配對建檔、單筆消費預設進「日常小帳」且可改轉分期、既有項目預設「略過」且可改為同步更新或仍要新增、
 *    以及逐筆展開微調金額／日期／分類／期數。
 * 2. 全程複用既有 M3 Expressive 元件（`ExpressiveCard`、`ExpressiveConnectedButtonGroup`、`ExpressiveSelectChipRow`、
 *    `ExpressiveTextField`、`ExpressiveBadge`），確保觸控目標 ≥ 48dp 且深淺色與動態取色完全一致。
 */

private enum class StatementReviewFilter {
    ALL,
    TO_WRITE,
    EXISTING_ONLY
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun StatementReviewContent(
    state: StatementImportSessionState.ReviewReady,
    existingBanks: List<BankSetting>,
    existingAccounts: List<BookkeepingAccount> = emptyList(),
    existingCharities: List<CharityDonation> = emptyList(),
    existingMortgages: List<MortgageLoan> = emptyList(),
    customDailyCategories: List<String>,
    customSubcategories: Map<String, List<String>> = emptyMap(),
    customInstallmentCategories: List<String>,
    allUsedTags: List<String> = emptyList(),
    isEnglish: Boolean,
    onUpdateBankResolution: ((StatementBankResolution) -> StatementBankResolution) -> Unit,
    onSelectCreditCard: ((BookkeepingAccount) -> Unit)? = null,
    onUpdateBillingCycle: (String) -> Unit = {},
    onUpdateSettlementStatus: (StatementSettlementStatus) -> Unit = {},
    onUpdateReviewItem: (String, (ReviewableStatementItem) -> ReviewableStatementItem) -> Unit,
    onSwitchItemDestination: (String, StatementTargetDestination) -> Unit,
    onForgetItemRule: (String) -> Unit = {},
    onConfirmCommit: () -> Unit
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    var activeFilter by rememberSaveable { mutableStateOf(StatementReviewFilter.ALL) }

    val addCount = remember(state.items) {
        state.items.count { it.decision == StatementItemDecision.ADD_NEW }
    }
    val updateCount = remember(state.items) {
        state.items.count { it.decision == StatementItemDecision.UPDATE_EXISTING }
    }
    val skipCount = remember(state.items) {
        state.items.count { it.decision == StatementItemDecision.SKIP }
    }
    val activeTotalAmount = remember(state.items) {
        state.items
            .filter { it.decision != StatementItemDecision.SKIP }
            .sumOf { it.amount }
    }
    val willCreateNewBank = state.bankResolution.mode == StatementBankMode.CREATE_NEW &&
        state.bankResolution.newBankName.trim().isNotEmpty() &&
        existingBanks.none { it.bankName.trim().equals(state.bankResolution.newBankName.trim(), ignoreCase = true) }

    val activeAccounts = remember(existingAccounts, state.bankResolution.effectiveBankName) {
        val active = existingAccounts.filter { it.active }
        val bankCards = AccountBalanceEngine.findMatchingCreditCardAccounts(
            bankName = state.bankResolution.effectiveBankName,
            accounts = active
        )
        val bankCardIds = bankCards.map { it.id }.toSet()
        bankCards + active
            .filterNot { it.id in bankCardIds }
            .sortedWith(
                compareByDescending<BookkeepingAccount> { it.type == BookkeepingAccountType.CREDIT_CARD }
                    .thenBy { it.sortOrder }
            )
    }
    val hasInstallmentItems = remember(state.items) {
        state.items.any {
            it.originalKind == StatementLineKind.INSTALLMENT ||
                it.targetDestination == StatementTargetDestination.INSTALLMENT
        }
    }
    val hasDailyExpenseItems = remember(state.items) {
        state.items.any { it.targetDestination == StatementTargetDestination.DAILY_EXPENSE }
    }
    val showCardBindingSections = hasDailyExpenseItems || hasInstallmentItems
    val willCreateNewCardAccount = showCardBindingSections &&
        state.bankResolution.accountBindingMode == StatementAccountBindingMode.CREATE_NEW_CARD &&
        state.bankResolution.effectiveBankName.isNotBlank() &&
        (addCount + updateCount > 0 || willCreateNewBank) &&
        activeAccounts.none {
            it.type == BookkeepingAccountType.CREDIT_CARD &&
                it.name.trim().equals(state.bankResolution.effectiveNewCardAccountName(isEnglish).trim(), ignoreCase = true)
        }
    val statementBoundAccountLabel = remember(state.bankResolution, activeAccounts, isEnglish) {
        if (state.bankResolution.accountBindingMode == StatementAccountBindingMode.CREATE_NEW_CARD) {
            state.bankResolution.effectiveNewCardAccountName(isEnglish)
        } else {
            activeAccounts.firstOrNull { it.id == state.bankResolution.selectedAccountId }?.name
                ?: state.bankResolution.effectiveNewCardAccountName(isEnglish)
        }
    }

    val invalidDraftCount = remember(state.items) {
        state.items.count { it.decision != StatementItemDecision.SKIP && !it.isDraftValidForCommit }
    }
    val bankNameValid = state.bankResolution.effectiveBankName.isNotBlank()
    val canCommit = bankNameValid &&
        invalidDraftCount == 0 &&
        (addCount + updateCount > 0 || willCreateNewBank || willCreateNewCardAccount)

    val filteredItems = remember(state.items, activeFilter) {
        when (activeFilter) {
            StatementReviewFilter.ALL -> state.items
            StatementReviewFilter.TO_WRITE -> state.items.filter { it.decision != StatementItemDecision.SKIP }
            StatementReviewFilter.EXISTING_ONLY -> state.items.filter { it.isMatchedExisting }
        }
    }

    val dailyCategoryOptions = remember(customDailyCategories) {
        DailyExpenseCategory.entries.map { it.name } + customDailyCategories
    }
    val installmentCategoryOptions = remember(customInstallmentCategories) {
        InstallmentCategory.entries.map { it.name } + customInstallmentCategories
    }

    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .widthIn(max = 840.dp)
                .testTag("statement_review_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // AI 溫馨提醒（若有模糊頁或特殊說明）
            if (state.warnings.isNotEmpty()) {
                item(key = "statement_warnings") {
                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                state.warnings.forEach { warning ->
                                    Text(
                                        text = warning,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1. 發卡／扣款銀行比對與信用卡記帳帳戶綁定卡片
            item(key = "statement_bank_card") {
                StatementBankResolutionCard(
                    resolution = state.bankResolution,
                    statementMonth = state.statementMonth,
                    billingCycle = state.billingCycle,
                    existingBanks = existingBanks,
                    activeAccounts = activeAccounts,
                    showCardAccountBinding = showCardBindingSections,
                    isEnglish = isEnglish,
                    onUpdateBankResolution = onUpdateBankResolution,
                    onSelectCreditCard = onSelectCreditCard,
                    onUpdateBillingCycle = onUpdateBillingCycle
                )
            }

            // 1.5 本期帳單繳款狀態切換卡（僅在含分期或日常刷卡時顯示，純房貸通知單自動隱藏保持清爽）
            if (state.items.isNotEmpty() && showCardBindingSections) {
                item(key = "statement_settlement_card") {
                    StatementSettlementStatusCard(
                        settlementStatus = state.settlementStatus,
                        inferredDueDateIso = state.inferredDueDateIso,
                        isManualOverride = state.isSettlementStatusManual,
                        hasInstallmentItems = hasInstallmentItems,
                        hasDailyExpenseItems = hasDailyExpenseItems,
                        onSelectStatus = onUpdateSettlementStatus
                    )
                }
            }

            // 2. 統計摘要與篩選晶片列
            item(key = "statement_summary_filters") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ExpressiveSurfacePanel(
                        shape = MaterialTheme.shapes.large,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(
                                        R.string.statement_review_counts_fmt,
                                        addCount,
                                        updateCount,
                                        skipCount
                                    ),
                                    style = MaterialTheme.typography.labelLarge.tabular(),
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(
                                        R.string.statement_review_selected_total_fmt,
                                        DailyExpenseEngine.formatSignedTwd(activeTotalAmount)
                                    ),
                                    style = MaterialTheme.typography.bodySmall.tabular(),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            ExpressiveBadge(
                                text = stringResource(R.string.statement_review_total_found_fmt, state.items.size),
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }

                    ExpressiveSelectChipRow(
                        items = StatementReviewFilter.entries,
                        isSelected = { it == activeFilter },
                        labelProvider = { filter ->
                            when (filter) {
                                StatementReviewFilter.ALL ->
                                    stringResource(R.string.statement_filter_all_fmt, state.items.size)
                                StatementReviewFilter.TO_WRITE ->
                                    stringResource(R.string.statement_filter_active_fmt, addCount + updateCount)
                                StatementReviewFilter.EXISTING_ONLY ->
                                    stringResource(
                                        R.string.statement_filter_existing_fmt,
                                        state.items.count { it.isMatchedExisting }
                                    )
                            }
                        },
                        onItemClick = { activeFilter = it },
                        tagProvider = { "statement_filter_${it.name.lowercase()}" }
                    )
                }
            }

            // 3. 逐筆辨識項目審核卡片
            items(filteredItems, key = { it.id }) { item ->
                StatementReviewItemCard(
                    item = item,
                    numFmt = numFmt,
                    isEnglish = isEnglish,
                    dailyCategoryOptions = dailyCategoryOptions,
                    customSubcategories = customSubcategories,
                    installmentCategoryOptions = installmentCategoryOptions,
                    allUsedTags = allUsedTags,
                    activeAccounts = activeAccounts,
                    existingMortgages = existingMortgages,
                    statementBoundAccountLabel = statementBoundAccountLabel,
                    onUpdateItem = { transform -> onUpdateReviewItem(item.id, transform) },
                    onSwitchDestination = { dest -> onSwitchItemDestination(item.id, dest) },
                    onForgetRule = { onForgetItemRule(item.id) }
                )
            }
        }

        // 底部固定確認匯入列（背景滿寬，內部內容與清單同寬置中）
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 840.dp)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!bankNameValid) {
                        Text(
                            text = stringResource(R.string.statement_bank_name_required_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else if (invalidDraftCount > 0) {
                        Text(
                            text = stringResource(R.string.statement_mortgage_incomplete_banner_fmt, invalidDraftCount),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("statement_incomplete_draft_hint")
                        )
                    }
                    ExpressiveButton(
                        onClick = onConfirmCommit,
                        enabled = canCommit,
                        size = ExpressiveButtonSize.MEDIUM,
                        hasStartIcon = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("statement_confirm_import_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(ExpressiveButtonSize.MEDIUM.iconSize())
                        )
                        Spacer(modifier = Modifier.width(ExpressiveButtonSize.MEDIUM.iconSpacing()))
                        val ctaText = when {
                            willCreateNewBank && (addCount + updateCount > 0) ->
                                stringResource(R.string.statement_action_commit_with_new_bank_fmt, addCount + updateCount)
                            willCreateNewBank ->
                                stringResource(R.string.statement_action_commit_bank_only)
                            else ->
                                stringResource(R.string.statement_action_commit_items_fmt, addCount + updateCount)
                        }
                        Text(
                            text = ctaText,
                            maxLines = 2,
                            textAlign = TextAlign.Center,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatementBankResolutionCard(
    resolution: StatementBankResolution,
    statementMonth: String?,
    billingCycle: String?,
    existingBanks: List<BankSetting>,
    activeAccounts: List<BookkeepingAccount>,
    showCardAccountBinding: Boolean = true,
    isEnglish: Boolean,
    onUpdateBankResolution: ((StatementBankResolution) -> StatementBankResolution) -> Unit,
    onSelectCreditCard: ((BookkeepingAccount) -> Unit)? = null,
    onUpdateBillingCycle: (String) -> Unit = {}
) {
    val isNewBankMode = resolution.mode == StatementBankMode.CREATE_NEW
    // 僅列出信用卡帳戶，並將屬於目前發卡銀行的多張信用卡排在最前面
    val creditCardAccounts = remember(activeAccounts, resolution.effectiveBankName) {
        val allCards = activeAccounts.filter { it.type == BookkeepingAccountType.CREDIT_CARD }
        val bankCards = AccountBalanceEngine.findMatchingCreditCardAccounts(
            bankName = resolution.effectiveBankName,
            accounts = allCards
        )
        val bankCardIds = bankCards.map { it.id }.toSet()
        bankCards + allCards.filterNot { it.id in bankCardIds }
    }
    val bankMatchingCards = remember(creditCardAccounts, resolution.effectiveBankName) {
        AccountBalanceEngine.findMatchingCreditCardAccounts(
            bankName = resolution.effectiveBankName,
            accounts = creditCardAccounts
        )
    }

    ExpressiveCard(
        containerColor = if (isNewBankMode) {
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        modifier = Modifier.testTag("statement_bank_resolution_card")
    ) {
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
                    imageVector = Icons.Default.AccountBalance,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = stringResource(
                            if (showCardAccountBinding) {
                                R.string.statement_bank_card_binding_title
                            } else {
                                R.string.statement_bank_section_title
                            }
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (!statementMonth.isNullOrBlank()) {
                        Text(
                            text = stringResource(R.string.statement_cycle_label_fmt, statementMonth),
                            style = MaterialTheme.typography.labelSmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            ExpressiveBadge(
                text = stringResource(
                    if (resolution.matchedExistingBank != null) {
                        R.string.statement_bank_badge_matched
                    } else {
                        R.string.statement_bank_badge_new
                    }
                ),
                containerColor = if (resolution.matchedExistingBank != null) {
                    MaterialTheme.semanticColors.paidOffContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                contentColor = if (resolution.matchedExistingBank != null) {
                    MaterialTheme.semanticColors.onPaidOffContainer
                } else {
                    MaterialTheme.colorScheme.onSecondaryContainer
                },
                modifier = Modifier.testTag("statement_bank_status_badge")
            )
        }

        if (existingBanks.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            ExpressiveConnectedButtonGroup(
                items = listOf(StatementBankMode.USE_EXISTING, StatementBankMode.CREATE_NEW),
                selectedItem = resolution.mode,
                onItemSelected = { nextMode ->
                    onUpdateBankResolution { current ->
                        if (nextMode == StatementBankMode.USE_EXISTING) {
                            val fallback = current.matchedExistingBank
                                ?: existingBanks.firstOrNull { it.bankName == current.selectedExistingBankName }
                                ?: existingBanks.first()
                            current.copy(
                                mode = StatementBankMode.USE_EXISTING,
                                selectedExistingBankName = fallback.bankName,
                                statementClosingDay = fallback.statementClosingDay,
                                paymentDueDay = fallback.paymentDueDay
                            )
                        } else {
                            current.copy(
                                mode = StatementBankMode.CREATE_NEW,
                                newBankName = current.newBankName.ifBlank { current.detectedBankName }
                            )
                        }
                    }
                },
                labelProvider = { mode ->
                    when (mode) {
                        StatementBankMode.USE_EXISTING -> stringResource(R.string.statement_bank_mode_existing)
                        StatementBankMode.CREATE_NEW -> stringResource(R.string.statement_bank_mode_create_new)
                    }
                },
                tagProvider = { mode -> "statement_bank_mode_${mode.name.lowercase()}" },
                onElevatedSurface = true,
                size = ExpressiveButtonSize.EXTRA_SMALL
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (resolution.mode == StatementBankMode.USE_EXISTING && existingBanks.isNotEmpty()) {
            ExpressiveSelectChipRow(
                items = existingBanks,
                isSelected = { it.bankName == resolution.selectedExistingBankName },
                labelProvider = { it.bankName },
                onItemClick = { bank ->
                    onUpdateBankResolution { current ->
                        current.copy(
                            mode = StatementBankMode.USE_EXISTING,
                            selectedExistingBankName = bank.bankName,
                            statementClosingDay = bank.statementClosingDay,
                            paymentDueDay = bank.paymentDueDay
                        )
                    }
                },
                tagProvider = { "statement_existing_bank_${it.id}" }
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(
                    R.string.statement_bank_dates_summary_fmt,
                    resolution.statementClosingDay,
                    resolution.paymentDueDay
                ),
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = stringResource(R.string.statement_bank_create_new_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            ExpressiveTextField(
                value = resolution.newBankName,
                onValueChange = { text ->
                    onUpdateBankResolution { it.copy(newBankName = text.take(60)) }
                },
                label = stringResource(R.string.bank_name_label),
                placeholder = stringResource(R.string.statement_bank_name_placeholder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("statement_new_bank_name_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveDayOfMonthField(
                    day = resolution.statementClosingDay,
                    onDaySelected = { day ->
                        onUpdateBankResolution { it.copy(statementClosingDay = day) }
                    },
                    label = stringResource(R.string.bank_field_closing),
                    fieldTestTag = "statement_new_bank_closing_input",
                    modifier = Modifier.weight(1f)
                )
                ExpressiveDayOfMonthField(
                    day = resolution.paymentDueDay,
                    onDaySelected = { day ->
                        onUpdateBankResolution { it.copy(paymentDueDay = day) }
                    },
                    label = stringResource(R.string.bank_field_due),
                    fieldTestTag = "statement_new_bank_due_input",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 整批歸屬帳單期別與信用卡記帳帳戶綁定區塊：僅當帳單含日常刷卡或分期時顯示，純房貸通知單不強迫綁定信用卡帳戶
        if (showCardAccountBinding) {
            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )

            // 整批統一歸屬帳單期別：以原始帳單月份（或自動推算期別）為基準提供上／本／下期三選一，避免跨結帳日明細分散到前後期
            val effectiveCycleStr = billingCycle
                ?: StatementReconciliationEngine.parseStatementYearMonth(statementMonth)?.toString()
            val anchorCycleYm = remember(statementMonth, billingCycle) {
                StatementReconciliationEngine.parseStatementYearMonth(statementMonth)
                    ?: effectiveCycleStr?.let { StatementReconciliationEngine.parseStatementYearMonth(it) }
                    ?: java.time.YearMonth.now()
            }
            val selectedCycleStr = effectiveCycleStr ?: anchorCycleYm.toString()
            val prevCycleStr = anchorCycleYm.minusMonths(1).toString()
            val currentCycleStr = anchorCycleYm.toString()
            val nextCycleStr = anchorCycleYm.plusMonths(1).toString()

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.statement_billing_cycle_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.testTag("statement_billing_cycle_row")
                ) {
                    ExpressiveSelectChip(
                        label = stringResource(R.string.statement_billing_cycle_prev_fmt, prevCycleStr),
                        selected = selectedCycleStr == prevCycleStr,
                        onClick = { onUpdateBillingCycle(prevCycleStr) },
                        showCheckmark = true,
                        modifier = Modifier.testTag("statement_billing_cycle_prev")
                    )
                    ExpressiveSelectChip(
                        label = stringResource(R.string.statement_billing_cycle_current_fmt, currentCycleStr),
                        selected = selectedCycleStr == currentCycleStr,
                        onClick = { onUpdateBillingCycle(currentCycleStr) },
                        showCheckmark = true,
                        modifier = Modifier.testTag("statement_billing_cycle_current")
                    )
                    ExpressiveSelectChip(
                        label = stringResource(R.string.statement_billing_cycle_next_fmt, nextCycleStr),
                        selected = selectedCycleStr == nextCycleStr,
                        onClick = { onUpdateBillingCycle(nextCycleStr) },
                        showCheckmark = true,
                        modifier = Modifier.testTag("statement_billing_cycle_next")
                    )
                    if (selectedCycleStr != prevCycleStr &&
                        selectedCycleStr != currentCycleStr &&
                        selectedCycleStr != nextCycleStr
                    ) {
                        ExpressiveSelectChip(
                            label = stringResource(R.string.daily_billing_cycle_custom_fmt, selectedCycleStr),
                            selected = true,
                            onClick = { onUpdateBillingCycle(currentCycleStr) },
                            showCheckmark = true,
                            modifier = Modifier.testTag("statement_billing_cycle_custom")
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.statement_billing_cycle_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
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
                        imageVector = Icons.Default.CreditCard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.statement_account_section_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                val isMatchedCard = resolution.matchedAccountId != null &&
                    resolution.accountBindingMode == StatementAccountBindingMode.USE_EXISTING
                ExpressiveBadge(
                    text = stringResource(
                        if (isMatchedCard) {
                            R.string.statement_account_badge_matched
                        } else {
                            R.string.statement_account_badge_new_card
                        }
                    ),
                    containerColor = if (isMatchedCard) {
                        MaterialTheme.semanticColors.paidOffContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                    contentColor = if (isMatchedCard) {
                        MaterialTheme.semanticColors.onPaidOffContainer
                    } else {
                        MaterialTheme.colorScheme.onTertiaryContainer
                    },
                    modifier = Modifier.testTag("statement_account_status_badge")
                )
            }

            if (creditCardAccounts.isNotEmpty() && resolution.effectiveBankName.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                ExpressiveConnectedButtonGroup(
                    items = listOf(
                        StatementAccountBindingMode.USE_EXISTING,
                        StatementAccountBindingMode.CREATE_NEW_CARD
                    ),
                    selectedItem = resolution.accountBindingMode,
                    onItemSelected = { nextMode ->
                        onUpdateBankResolution { current ->
                            if (nextMode == StatementAccountBindingMode.USE_EXISTING) {
                                val fallbackId = current.selectedAccountId
                                    .takeIf { id -> creditCardAccounts.any { it.id == id } }
                                    ?: current.matchedAccountId?.takeIf { id -> creditCardAccounts.any { it.id == id } }
                                    ?: bankMatchingCards.firstOrNull()?.id
                                    ?: creditCardAccounts.first().id
                                current.copy(
                                    accountBindingMode = StatementAccountBindingMode.USE_EXISTING,
                                    selectedAccountId = fallbackId
                                )
                            } else {
                                current.copy(
                                    accountBindingMode = StatementAccountBindingMode.CREATE_NEW_CARD,
                                    newCardAccountName = current.effectiveNewCardAccountName(isEnglish)
                                )
                            }
                        }
                    },
                    labelProvider = { mode ->
                        when (mode) {
                            StatementAccountBindingMode.USE_EXISTING ->
                                stringResource(R.string.statement_account_mode_existing)
                            StatementAccountBindingMode.CREATE_NEW_CARD ->
                                stringResource(R.string.statement_account_mode_create_card)
                        }
                    },
                    tagProvider = { mode -> "statement_account_mode_${mode.name.lowercase()}" },
                    onElevatedSurface = true,
                    size = ExpressiveButtonSize.EXTRA_SMALL
                )
            }

            if (bankMatchingCards.size >= 2) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(
                        R.string.statement_multi_card_hint_fmt,
                        resolution.effectiveBankName,
                        bankMatchingCards.size
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("statement_multi_card_hint")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (resolution.accountBindingMode == StatementAccountBindingMode.USE_EXISTING && creditCardAccounts.isNotEmpty()) {
                ExpressiveSelectChipRow(
                    items = creditCardAccounts,
                    isSelected = { it.id == resolution.selectedAccountId },
                    labelProvider = { acct ->
                        if (acct.linkedBankName.isNotBlank() &&
                            !acct.name.contains(acct.linkedBankName, ignoreCase = true)
                        ) {
                            "${acct.name} · ${acct.linkedBankName}"
                        } else {
                            acct.name
                        }
                    },
                    onItemClick = { acct ->
                        if (onSelectCreditCard != null) {
                            onSelectCreditCard(acct)
                        } else {
                            onUpdateBankResolution { current ->
                                StatementReconciliationEngine.applyCreditCardSelection(
                                    resolution = current,
                                    selectedCard = acct,
                                    existingBanks = existingBanks,
                                    isEnglish = isEnglish
                                )
                            }
                        }
                    },
                    tagProvider = { "statement_bind_acct_${it.id}" }
                )
            } else {
                Text(
                    text = stringResource(R.string.statement_account_create_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                ExpressiveTextField(
                    value = resolution.newCardAccountName,
                    onValueChange = { text ->
                        onUpdateBankResolution { it.copy(newCardAccountName = text.take(40)) }
                    },
                    label = stringResource(R.string.statement_account_new_name_label),
                    placeholder = resolution.effectiveNewCardAccountName(isEnglish)
                        .ifBlank { stringResource(R.string.statement_account_new_name_placeholder) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("statement_new_card_account_input")
                )
            }
        }
    }
}

/**
 * 核對頁頂部的「本期分期扣款狀態」切換卡片：
 * 讓使用者一目了然系統依繳款日推算出的預設判定，並可一鍵在「本期未扣（含本期）」與「本期已扣（扣本期）」之間切換重算所有分期剩餘期數。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatementSettlementStatusCard(
    settlementStatus: StatementSettlementStatus,
    inferredDueDateIso: String?,
    isManualOverride: Boolean,
    hasInstallmentItems: Boolean,
    hasDailyExpenseItems: Boolean,
    onSelectStatus: (StatementSettlementStatus) -> Unit
) {
    val isPending = settlementStatus == StatementSettlementStatus.PENDING_PAYMENT

    ExpressiveCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.testTag("statement_settlement_card")
    ) {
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
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.statement_settlement_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            ExpressiveBadge(
                text = stringResource(
                    if (isManualOverride) {
                        R.string.statement_settlement_badge_manual
                    } else {
                        R.string.statement_settlement_badge_auto
                    }
                ),
                containerColor = if (isPending) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.semanticColors.paidOffContainer
                },
                contentColor = if (isPending) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.semanticColors.onPaidOffContainer
                },
                modifier = Modifier.testTag("statement_settlement_mode_badge")
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        ExpressiveConnectedButtonGroup(
            items = listOf(
                StatementSettlementStatus.PENDING_PAYMENT,
                StatementSettlementStatus.PAID
            ),
            selectedItem = settlementStatus,
            onItemSelected = onSelectStatus,
            labelProvider = { status ->
                when (status) {
                    StatementSettlementStatus.PENDING_PAYMENT ->
                        stringResource(R.string.statement_settlement_option_pending)
                    StatementSettlementStatus.PAID ->
                        stringResource(R.string.statement_settlement_option_paid)
                }
            },
            tagProvider = { status -> "statement_settlement_${status.name.lowercase()}" },
            onElevatedSurface = true,
            size = ExpressiveButtonSize.EXTRA_SMALL
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (hasInstallmentItems) {
            val hintText = when {
                isManualOverride && isPending ->
                    stringResource(R.string.statement_settlement_hint_manual_pending)
                isManualOverride && !isPending ->
                    stringResource(R.string.statement_settlement_hint_manual_paid)
                isPending && !inferredDueDateIso.isNullOrBlank() ->
                    stringResource(R.string.statement_settlement_hint_pending_date_fmt, inferredDueDateIso)
                !isPending && !inferredDueDateIso.isNullOrBlank() ->
                    stringResource(R.string.statement_settlement_hint_paid_date_fmt, inferredDueDateIso)
                else ->
                    stringResource(R.string.statement_settlement_hint_pending_no_date)
            }
            Text(
                text = hintText,
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("statement_settlement_hint")
            )
        }

        if (hasDailyExpenseItems) {
            if (hasInstallmentItems) {
                Spacer(modifier = Modifier.height(4.dp))
            }
            Text(
                text = stringResource(
                    if (isPending) {
                        R.string.statement_settlement_card_pending_hint
                    } else {
                        R.string.statement_settlement_card_paid_hint
                    }
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (isPending) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.semanticColors.paidOff
                },
                modifier = Modifier.testTag("statement_settlement_card_hint")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun StatementReviewItemCard(
    item: ReviewableStatementItem,
    numFmt: NumberFormat,
    isEnglish: Boolean,
    dailyCategoryOptions: List<String>,
    customSubcategories: Map<String, List<String>>,
    installmentCategoryOptions: List<String>,
    allUsedTags: List<String>,
    activeAccounts: List<BookkeepingAccount>,
    existingMortgages: List<MortgageLoan>,
    statementBoundAccountLabel: String,
    onUpdateItem: ((ReviewableStatementItem) -> ReviewableStatementItem) -> Unit,
    onSwitchDestination: (StatementTargetDestination) -> Unit,
    onForgetRule: () -> Unit = {}
) {
    // 若為新建房貸且尚未補齊貸款本金，預設自動展開卡片引導補填，避免使用者找不到必填欄位
    var expanded by rememberSaveable(item.id) {
        mutableStateOf(!item.isDraftValidForCommit)
    }
    LaunchedEffect(item.targetDestination, item.isNewMortgageMode, item.isDraftValidForCommit) {
        if (!item.isDraftValidForCommit && item.decision != StatementItemDecision.SKIP) {
            expanded = true
        }
    }
    val isSkipped = item.decision == StatementItemDecision.SKIP

    val cardColor = when {
        isSkipped -> MaterialTheme.colorScheme.surfaceContainerLowest
        !item.isDraftValidForCommit -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)
        item.decision == StatementItemDecision.UPDATE_EXISTING ->
            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }
    val cardBorder = when {
        isSkipped -> BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        !item.isDraftValidForCommit -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.65f))
        else -> BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    }

    ExpressiveCard(
        containerColor = cardColor,
        border = cardBorder,
        modifier = Modifier
            .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec())
            .testTag("statement_item_card_${item.id}")
    ) {
        // 頂部徽章列＋展開按鈕（使用 FlowRow 避免窄螢幕或大字體時擠壓徽章與展開按鈕）
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                val (destText, destBg, destFg) = when (item.targetDestination) {
                    StatementTargetDestination.INSTALLMENT -> Triple(
                        stringResource(R.string.statement_dest_installment),
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    StatementTargetDestination.DAILY_EXPENSE -> Triple(
                        stringResource(R.string.statement_dest_daily),
                        MaterialTheme.colorScheme.tertiaryContainer,
                        MaterialTheme.colorScheme.onTertiaryContainer
                    )
                    StatementTargetDestination.CHARITY -> Triple(
                        stringResource(R.string.statement_dest_charity),
                        MaterialTheme.semanticColors.almostDoneContainer,
                        MaterialTheme.semanticColors.onAlmostDoneContainer
                    )
                    StatementTargetDestination.MORTGAGE -> Triple(
                        stringResource(R.string.statement_dest_mortgage),
                        MaterialTheme.colorScheme.secondaryContainer,
                        MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
                ExpressiveBadge(
                    text = destText,
                    containerColor = destBg,
                    contentColor = destFg,
                    textStyle = MaterialTheme.typography.labelSmall,
                    horizontalPadding = 8.dp,
                    verticalPadding = 3.dp
                )

                if (item.isRebateOrRefund) {
                    ExpressiveBadge(
                        text = stringResource(R.string.statement_badge_rebate_credit),
                        containerColor = MaterialTheme.semanticColors.paidOffContainer,
                        contentColor = MaterialTheme.semanticColors.onPaidOffContainer,
                        textStyle = MaterialTheme.typography.labelSmall,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp,
                        modifier = Modifier.testTag("statement_item_${item.id}_rebate_badge")
                    )
                }

                val (statusText, statusBg, statusFg) = when {
                    !item.isDraftValidForCommit && !isSkipped -> Triple(
                        stringResource(R.string.statement_badge_needs_info),
                        MaterialTheme.colorScheme.errorContainer,
                        MaterialTheme.colorScheme.onErrorContainer
                    )
                    !item.isMatchedExisting && !isSkipped -> Triple(
                        stringResource(R.string.statement_badge_new),
                        MaterialTheme.semanticColors.paidOffContainer,
                        MaterialTheme.semanticColors.onPaidOffContainer
                    )
                    item.isMatchedExisting && item.decision == StatementItemDecision.SKIP -> Triple(
                        stringResource(R.string.statement_badge_existing_skip),
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    item.isMatchedExisting && item.decision == StatementItemDecision.UPDATE_EXISTING -> Triple(
                        stringResource(R.string.statement_badge_existing_update),
                        MaterialTheme.colorScheme.secondaryContainer,
                        MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    item.isMatchedExisting -> Triple(
                        stringResource(R.string.statement_badge_existing_add),
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    else -> Triple(
                        stringResource(R.string.statement_badge_skipped),
                        MaterialTheme.colorScheme.surfaceVariant,
                        MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ExpressiveBadge(
                    text = statusText,
                    containerColor = statusBg,
                    contentColor = statusFg,
                    textStyle = MaterialTheme.typography.labelSmall,
                    horizontalPadding = 8.dp,
                    verticalPadding = 3.dp
                )

                if (item.appliedRuleId != null) {
                    ExpressiveBadge(
                        text = stringResource(R.string.statement_badge_learned),
                        leadingIcon = Icons.Default.AutoAwesome,
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        textStyle = MaterialTheme.typography.labelSmall,
                        horizontalPadding = 8.dp,
                        verticalPadding = 3.dp,
                        modifier = Modifier.testTag("statement_item_${item.id}_learned_badge")
                    )
                }
            }

            ExpressiveIconButton(
                onClick = { expanded = !expanded },
                icon = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = stringResource(
                    if (expanded) R.string.statement_collapse_edit_cd else R.string.statement_expand_edit_cd
                ),
                style = ExpressiveIconButtonStyle.STANDARD,
                modifier = Modifier.testTag("statement_item_expand_${item.id}")
            )
        }

        // 商戶名稱與金額列
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isSkipped) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val subLine = when (item.targetDestination) {
                    StatementTargetDestination.INSTALLMENT -> {
                        val categoryText = InstallmentCategory.displayLabel(item.installmentCategory, isEnglish)
                        stringResource(
                            R.string.statement_item_inst_subtitle_fmt,
                            item.transactionDate,
                            item.currentPeriod,
                            item.totalPeriods,
                            item.remainingPeriods,
                            categoryText
                        )
                    }

                    StatementTargetDestination.CHARITY -> {
                        val kindText = stringResource(
                            if (item.charityKind == CharityDonationKind.ONE_TIME) {
                                R.string.statement_charity_kind_one_time
                            } else {
                                R.string.statement_charity_kind_recurring
                            }
                        )
                        "${item.transactionDate} · $kindText"
                    }

                    StatementTargetDestination.MORTGAGE -> {
                        val parts = buildList {
                            add(item.transactionDate)
                            if (!item.isNewMortgageMode) {
                                add(stringResource(R.string.statement_mortgage_period_short_fmt, item.mortgagePeriod))
                            } else {
                                add(stringResource(R.string.statement_mortgage_create_new_option))
                            }
                            if (item.mortgageActualPrincipal != null && item.mortgageActualInterest != null) {
                                add(
                                    stringResource(
                                        R.string.statement_mortgage_pi_short_fmt,
                                        numFmt.format(item.mortgageActualPrincipal),
                                        numFmt.format(item.mortgageActualInterest)
                                    )
                                )
                            }
                        }
                        parts.joinToString(" · ")
                    }

                    StatementTargetDestination.DAILY_EXPENSE -> {
                        val base = DailyExpenseCategory.displayLabel(item.dailyCategory, isEnglish)
                        val categoryText = if (item.subcategory.isNotBlank()) "$base / ${item.subcategory}" else base
                        val overrideAcctName = item.accountIdOverride?.let { overrideId ->
                            activeAccounts.firstOrNull { it.id == overrideId }?.name
                        }
                        val tagsPreview = if (item.tags.isNotEmpty()) {
                            " · " + item.tags.take(2).joinToString(" ") { "#$it" }
                        } else ""
                        val acctSuffix = if (!overrideAcctName.isNullOrBlank()) {
                            " · $overrideAcctName"
                        } else ""
                        "${item.transactionDate} · $categoryText$tagsPreview$acctSuffix"
                    }
                }
                Text(
                    text = subLine,
                    style = MaterialTheme.typography.bodySmall.tabular(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.notes.isNotBlank()) {
                    Text(
                        text = item.notes,
                        style = MaterialTheme.typography.labelSmall.tabular(),
                        color = MaterialTheme.semanticColors.paidOff,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = DailyExpenseEngine.formatSignedTwd(item.amount),
                style = MaterialTheme.typography.titleMedium.tabular(),
                fontWeight = FontWeight.Bold,
                color = when {
                    isSkipped -> MaterialTheme.colorScheme.onSurfaceVariant
                    item.isRebateOrRefund -> MaterialTheme.semanticColors.paidOff
                    else -> MaterialTheme.colorScheme.primary
                }
            )
        }

        // 若本筆項目套用了過往帳單記憶規則，顯示來源說明並提供一鍵「忘記」還原為 AI 預設判斷
        if (item.appliedRuleId != null) {
            Spacer(modifier = Modifier.height(8.dp))
            val reasonText = when (item.appliedRuleReason) {
                StatementRuleAppliedReason.LINKED_INSTALLMENT ->
                    stringResource(R.string.statement_learned_reason_linked_installment)
                StatementRuleAppliedReason.LINKED_CHARITY ->
                    stringResource(R.string.statement_learned_reason_linked_charity)
                StatementRuleAppliedReason.LINKED_MORTGAGE ->
                    stringResource(R.string.statement_learned_reason_linked_mortgage)
                StatementRuleAppliedReason.LEARNED_SKIP ->
                    stringResource(R.string.statement_learned_reason_skip)
                StatementRuleAppliedReason.LEARNED_PREFERENCES, null ->
                    stringResource(R.string.statement_learned_reason_preferences)
            }
            ExpressiveSurfacePanel(
                shape = MaterialTheme.shapes.medium,
                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                contentPadding = PaddingValues(start = 10.dp, top = 4.dp, end = 6.dp, bottom = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("statement_item_${item.id}_learned_banner")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = reasonText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                    ExpressiveButton(
                        onClick = onForgetRule,
                        variant = ExpressiveButtonVariant.TEXT,
                        size = ExpressiveButtonSize.EXTRA_SMALL,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("statement_item_${item.id}_forget_rule_btn")
                    ) {
                        Text(
                            text = stringResource(R.string.statement_action_forget_rule),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        // 若比對到既有項目，顯示清楚的對照摘要
        when (val match = item.matchInfo) {
            is StatementMatchInfo.ExistingInstallment -> {
                Spacer(modifier = Modifier.height(8.dp))
                ExpressiveSurfacePanel(
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (item.decision == StatementItemDecision.UPDATE_EXISTING) {
                                stringResource(
                                    R.string.statement_match_inst_diff_fmt,
                                    match.existing.itemName,
                                    match.existing.remainingPeriods,
                                    item.remainingPeriods
                                )
                            } else {
                                stringResource(
                                    R.string.statement_match_inst_found_fmt,
                                    match.existing.itemName,
                                    match.existing.remainingPeriods,
                                    match.existing.totalPeriods
                                )
                            },
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is StatementMatchInfo.ExistingDailyExpense -> {
                Spacer(modifier = Modifier.height(8.dp))
                ExpressiveSurfacePanel(
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = stringResource(
                                R.string.statement_match_daily_found_fmt,
                                match.existing.title,
                                match.existing.expenseDate
                            ),
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            is StatementMatchInfo.ExistingCharity -> {
                Spacer(modifier = Modifier.height(8.dp))
                ExpressiveSurfacePanel(
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.semanticColors.almostDoneContainer.copy(alpha = 0.45f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            tint = MaterialTheme.semanticColors.onAlmostDoneContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (match.amountChanged) {
                                stringResource(
                                    R.string.statement_match_charity_amount_changed_fmt,
                                    match.existing.organizationName,
                                    "NT$${numFmt.format(match.existing.amount)}",
                                    "NT$${numFmt.format(item.amount)}"
                                )
                            } else {
                                stringResource(
                                    R.string.statement_match_charity_found_fmt,
                                    match.existing.organizationName,
                                    "NT$${numFmt.format(match.existing.amount)}"
                                )
                            },
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.semanticColors.onAlmostDoneContainer
                        )
                    }
                }
            }

            is StatementMatchInfo.ExistingMortgage -> {
                Spacer(modifier = Modifier.height(8.dp))
                ExpressiveSurfacePanel(
                    shape = MaterialTheme.shapes.medium,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.48f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Sync,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (match.alreadyRecordedSamePayment) {
                                stringResource(
                                    R.string.statement_match_mortgage_already_recorded_fmt,
                                    match.existing.loanName,
                                    match.matchedPeriod
                                )
                            } else {
                                stringResource(
                                    R.string.statement_match_mortgage_found_fmt,
                                    match.existing.loanName,
                                    match.matchedPeriod,
                                    "NT$${numFmt.format(match.formulaPayment)}"
                                )
                            },
                            style = MaterialTheme.typography.bodySmall.tabular(),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            StatementMatchInfo.NewItem -> Unit
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 處置切換群組（新項目：匯入／略過；既有項目：略過／更新既有／仍要新增）
        val decisionChoices = if (item.isMatchedExisting) {
            listOf(
                StatementItemDecision.SKIP,
                StatementItemDecision.UPDATE_EXISTING,
                StatementItemDecision.ADD_NEW
            )
        } else {
            listOf(
                StatementItemDecision.ADD_NEW,
                StatementItemDecision.SKIP
            )
        }
        ExpressiveConnectedButtonGroup(
            items = decisionChoices,
            selectedItem = item.decision,
            onItemSelected = { nextDecision ->
                onUpdateItem { cur ->
                    val nextTargetLoan = if (
                        cur.targetDestination == StatementTargetDestination.MORTGAGE &&
                        nextDecision == StatementItemDecision.ADD_NEW
                    ) {
                        null
                    } else if (
                        cur.targetDestination == StatementTargetDestination.MORTGAGE &&
                        nextDecision == StatementItemDecision.UPDATE_EXISTING &&
                        cur.mortgageTargetLoanId == null
                    ) {
                        (cur.matchInfo as? StatementMatchInfo.ExistingMortgage)?.existing?.id
                            ?: existingMortgages.firstOrNull()?.id
                    } else {
                        cur.mortgageTargetLoanId
                    }
                    cur.copy(decision = nextDecision, mortgageTargetLoanId = nextTargetLoan)
                }
            },
            labelProvider = { decision ->
                when (decision) {
                    StatementItemDecision.ADD_NEW -> stringResource(
                        if (item.isMatchedExisting) R.string.statement_decision_add_anyway
                        else R.string.statement_decision_import
                    )
                    StatementItemDecision.UPDATE_EXISTING -> stringResource(R.string.statement_decision_update)
                    StatementItemDecision.SKIP -> stringResource(R.string.statement_decision_skip)
                }
            },
            tagProvider = { decision -> "statement_item_${item.id}_decision_${decision.name.lowercase()}" },
            onElevatedSurface = true,
            size = ExpressiveButtonSize.EXTRA_SMALL
        )

        // 只要未略過，正數消費可於四種帳本歸屬間自由切換；負數折抵／回饋固定歸屬日常小帳並顯示說明
        if (item.decision != StatementItemDecision.SKIP) {
            Spacer(modifier = Modifier.height(12.dp))
            if (item.isRebateOrRefund) {
                Text(
                    text = stringResource(R.string.statement_rebate_daily_only_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.semanticColors.paidOff
                )
            } else {
                StatementDestinationSelector(
                    itemId = item.id,
                    selectedDestination = item.targetDestination,
                    onSwitchDestination = onSwitchDestination
                )
            }
        }

        // 展開行內微調表單
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExpressiveTextField(
                    value = item.title,
                    onValueChange = { text -> onUpdateItem { it.copy(title = text.take(120)) } },
                    label = stringResource(R.string.statement_edit_title_label),
                    modifier = Modifier.fillMaxWidth()
                )
                var amountText by remember(item.id) { mutableStateOf(item.amount.toString()) }
                var totalPeriodsText by remember(item.id) { mutableStateOf(item.totalPeriods.toString()) }
                var remainingPeriodsText by remember(item.id) { mutableStateOf(item.remainingPeriods.toString()) }
                LaunchedEffect(item.amount) {
                    if (amountText.toLongOrNull() != item.amount) {
                        amountText = item.amount.toString()
                    }
                }
                LaunchedEffect(item.totalPeriods) {
                    if (totalPeriodsText.toIntOrNull() != item.totalPeriods) {
                        totalPeriodsText = item.totalPeriods.toString()
                    }
                }
                LaunchedEffect(item.remainingPeriods) {
                    if (remainingPeriodsText.toIntOrNull() != item.remainingPeriods) {
                        remainingPeriodsText = item.remainingPeriods.toString()
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val allowSignedDaily = item.targetDestination == StatementTargetDestination.DAILY_EXPENSE
                    ExpressiveTextField(
                        value = amountText,
                        onValueChange = { raw ->
                            val normalizedRaw = raw.replace('−', '-').replace('－', '-')
                            val hasLeadingMinus = allowSignedDaily && normalizedRaw.trimStart().startsWith("-")
                            val digits = normalizedRaw.filter { it.isDigit() }.take(9)
                            val sanitized = if (hasLeadingMinus) "-$digits" else digits
                            amountText = sanitized
                            val parsed = sanitized.toLongOrNull() ?: return@ExpressiveTextField
                            val isValidAmount = if (allowSignedDaily) {
                                parsed != 0L && kotlin.math.abs(parsed) <= DailyExpenseEngine.MAX_AMOUNT
                            } else {
                                parsed > 0L
                            }
                            if (isValidAmount) {
                                onUpdateItem { cur ->
                                    val updatedTotal = if (cur.targetDestination == StatementTargetDestination.INSTALLMENT && cur.totalPeriods > 1) {
                                        parsed * cur.totalPeriods.toLong()
                                    } else {
                                        parsed
                                    }
                                    cur.copy(amount = parsed, totalInstallmentAmount = updatedTotal)
                                }
                            }
                        },
                        label = stringResource(R.string.statement_edit_amount_label),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (allowSignedDaily) KeyboardType.Ascii else KeyboardType.Number
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    val isDateValid = DailyExpenseEngine.parseLocalDate(item.transactionDate) != null
                    ExpressiveTextField(
                        value = item.transactionDate,
                        onValueChange = { text -> onUpdateItem { it.copy(transactionDate = text.take(10)) } },
                        label = stringResource(R.string.statement_edit_date_label),
                        placeholder = "YYYY-MM-DD",
                        isError = !isDateValid,
                        supportingText = if (!isDateValid) {
                            stringResource(R.string.statement_edit_date_invalid_hint)
                        } else null,
                        modifier = Modifier.weight(1f)
                    )
                }

                // 日常小帳支援一鍵切換「正數消費／負數折抵回饋」，避免部分行動鍵盤不顯示負號
                if (item.targetDestination == StatementTargetDestination.DAILY_EXPENSE) {
                    ExpressiveSelectChip(
                        label = stringResource(R.string.daily_entry_rebate_toggle),
                        selected = item.isRebateOrRefund,
                        onClick = {
                            if (item.amount != 0L) {
                                val flipped = -item.amount
                                amountText = flipped.toString()
                                onUpdateItem { cur ->
                                    cur.copy(amount = flipped, totalInstallmentAmount = flipped)
                                }
                            }
                        },
                        modifier = Modifier.testTag("statement_item_${item.id}_rebate_toggle")
                    )
                }

                if (item.targetDestination == StatementTargetDestination.INSTALLMENT) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ExpressiveTextField(
                            value = totalPeriodsText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(3)
                                totalPeriodsText = digits
                                if (digits.isNotEmpty()) {
                                    val total = digits.toIntOrNull()?.coerceIn(1, 360)
                                        ?: return@ExpressiveTextField
                                    onUpdateItem { cur ->
                                        cur.copy(
                                            totalPeriods = total,
                                            remainingPeriods = cur.remainingPeriods.coerceIn(0, total),
                                            totalInstallmentAmount = cur.amount * total.toLong()
                                        )
                                    }
                                }
                            },
                            label = stringResource(R.string.statement_edit_total_periods_label),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        ExpressiveTextField(
                            value = remainingPeriodsText,
                            onValueChange = { raw ->
                                val digits = raw.filter { it.isDigit() }.take(3)
                                remainingPeriodsText = digits
                                if (digits.isNotEmpty()) {
                                    val rem = digits.toIntOrNull() ?: return@ExpressiveTextField
                                    onUpdateItem { cur ->
                                        cur.copy(remainingPeriods = rem.coerceIn(0, cur.totalPeriods))
                                    }
                                }
                            },
                            label = stringResource(R.string.statement_edit_remaining_periods_label),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                when (item.targetDestination) {
                    StatementTargetDestination.CHARITY -> {
                        StatementCharityInlineEditor(
                            item = item,
                            onUpdateItem = onUpdateItem
                        )
                    }

                    StatementTargetDestination.MORTGAGE -> {
                        StatementMortgageInlineEditor(
                            item = item,
                            existingMortgages = existingMortgages,
                            numFmt = numFmt,
                            onUpdateItem = onUpdateItem
                        )
                    }

                    StatementTargetDestination.INSTALLMENT -> {
                        Text(
                            text = stringResource(R.string.statement_edit_category_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ExpressiveSelectChipRow(
                            items = installmentCategoryOptions,
                            isSelected = { InstallmentCategory.isSameCategory(it, item.installmentCategory) },
                            labelProvider = { InstallmentCategory.displayLabel(it, isEnglish) },
                            onItemClick = { cat -> onUpdateItem { it.copy(installmentCategory = cat) } }
                        )
                    }

                    StatementTargetDestination.DAILY_EXPENSE -> {
                        Text(
                            text = stringResource(R.string.statement_edit_category_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ExpressiveSelectChipRow(
                            items = dailyCategoryOptions,
                            isSelected = { DailyExpenseCategory.isSameCategory(it, item.dailyCategory) },
                            labelProvider = { DailyExpenseCategory.displayLabel(it, isEnglish) },
                            onItemClick = { cat ->
                                onUpdateItem { cur ->
                                    val same = DailyExpenseCategory.isSameCategory(cur.dailyCategory, cat)
                                    cur.copy(
                                        dailyCategory = cat,
                                        subcategory = if (same) cur.subcategory else ""
                                    )
                                }
                            }
                        )

                    // 子分類補填晶片列
                    val subcatOptions = remember(item.dailyCategory, customSubcategories, isEnglish) {
                        DailySubcategoryPresets.subcategoriesFor(item.dailyCategory, customSubcategories, isEnglish)
                    }
                    if (subcatOptions.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.statement_edit_subcategory_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        ExpressiveSelectChipRow(
                            items = subcatOptions,
                            isSelected = { item.subcategory.equals(it, ignoreCase = true) },
                            labelProvider = { it },
                            onItemClick = { sub ->
                                onUpdateItem { cur ->
                                    val next = if (cur.subcategory.equals(sub, ignoreCase = true)) "" else sub
                                    cur.copy(subcategory = next)
                                }
                            },
                            tagProvider = { "statement_item_${item.id}_subcat_$it" }
                        )
                    }

                    // 專案／事件 #標籤補填與新增
                    val suggestedTags = remember(allUsedTags, item.tags, isEnglish) {
                        val base = if (isEnglish) DailyTagNormalizer.SUGGESTED_EN else DailyTagNormalizer.SUGGESTED_ZH
                        (item.tags + allUsedTags + base).distinctBy { it.lowercase() }.take(10)
                    }
                    var newTagDraft by remember(item.id) { mutableStateOf("") }
                    Text(
                        text = stringResource(R.string.statement_edit_tags_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        suggestedTags.forEach { tag ->
                            val isSel = item.tags.any { it.equals(tag, ignoreCase = true) }
                            ExpressiveSelectChip(
                                label = "#$tag",
                                selected = isSel,
                                onClick = {
                                    onUpdateItem { cur ->
                                        val nextTags = if (isSel) {
                                            cur.tags.filterNot { it.equals(tag, ignoreCase = true) }
                                        } else {
                                            DailyTagNormalizer.normalizeTags(cur.tags + tag)
                                        }
                                        cur.copy(tags = nextTags)
                                    }
                                },
                                showCheckmark = false,
                                modifier = Modifier.testTag("statement_item_${item.id}_tag_$tag")
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressiveTextField(
                            value = newTagDraft,
                            onValueChange = { newTagDraft = it.take(DailyTagNormalizer.MAX_TAG_LENGTH) },
                            placeholder = stringResource(R.string.quick_entry_add_tag_placeholder),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("statement_item_${item.id}_new_tag_input")
                        )
                        ExpressiveButton(
                            onClick = {
                                val clean = DailyTagNormalizer.normalizeTag(newTagDraft)
                                if (clean.isNotEmpty()) {
                                    onUpdateItem { cur ->
                                        cur.copy(tags = DailyTagNormalizer.normalizeTags(cur.tags + clean))
                                    }
                                    newTagDraft = ""
                                }
                            },
                            variant = ExpressiveButtonVariant.TONAL,
                            size = ExpressiveButtonSize.SMALL,
                            modifier = Modifier.testTag("statement_item_${item.id}_add_tag_btn")
                        ) {
                            Text(stringResource(R.string.action_add))
                        }
                    }

                    // 單筆歸屬記帳帳戶覆寫（預設跟隨帳單卡）
                    if (activeAccounts.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.statement_edit_account_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val accountChoices = remember(activeAccounts) {
                            listOf<String?>(null) + activeAccounts.map { it.id }
                        }
                        val followLabel = stringResource(
                            R.string.statement_edit_account_follow_bill,
                            statementBoundAccountLabel
                        )
                        ExpressiveSelectChipRow(
                            items = accountChoices,
                            isSelected = { it == item.accountIdOverride },
                            labelProvider = { choiceId ->
                                if (choiceId == null) {
                                    followLabel
                                } else {
                                    activeAccounts.firstOrNull { it.id == choiceId }?.name ?: followLabel
                                }
                            },
                            onItemClick = { choiceId ->
                                onUpdateItem { it.copy(accountIdOverride = choiceId) }
                            },
                            tagProvider = { choiceId ->
                                "statement_item_${item.id}_acct_${choiceId ?: "follow"}"
                            }
                        )
                    }
                    }
                }
            }
        }
    }
}

private fun sampleReviewState(): StatementImportSessionState.ReviewReady =
    StatementImportSessionState.ReviewReady(
        fileName = "202605_statement.pdf",
        statementMonth = "2026-05",
        bankResolution = StatementBankResolution(
            detectedBankName = "星展銀行",
            matchedExistingBank = null,
            mode = StatementBankMode.CREATE_NEW,
            selectedExistingBankName = "",
            newBankName = "星展銀行",
            statementClosingDay = 12,
            paymentDueDay = 27
        ),
        items = listOf(
            ReviewableStatementItem(
                id = "preview-1",
                title = "誠品生活",
                amount = 980L,
                transactionDate = "2026-05-10",
                originalKind = StatementLineKind.SINGLE,
                targetDestination = StatementTargetDestination.DAILY_EXPENSE,
                currentPeriod = 1,
                totalPeriods = 1,
                remainingPeriods = 1,
                totalInstallmentAmount = 980L,
                dailyCategory = DailyExpenseCategory.SHOPPING.name,
                installmentCategory = InstallmentCategory.OTHER.name,
                notes = "",
                matchInfo = StatementMatchInfo.NewItem,
                decision = StatementItemDecision.ADD_NEW
            ),
            ReviewableStatementItem(
                id = "preview-2",
                title = "Apple Store 分期",
                amount = 3000L,
                transactionDate = "2026-05-05",
                originalKind = StatementLineKind.INSTALLMENT,
                targetDestination = StatementTargetDestination.INSTALLMENT,
                currentPeriod = 12,
                totalPeriods = 12,
                remainingPeriods = 1,
                totalInstallmentAmount = 36000L,
                dailyCategory = DailyExpenseCategory.OTHER.name,
                installmentCategory = InstallmentCategory.ELECTRONICS.name,
                notes = "",
                matchInfo = StatementMatchInfo.NewItem,
                decision = StatementItemDecision.ADD_NEW,
                appliedRuleId = "rule_preview_2",
                appliedRuleReason = StatementRuleAppliedReason.LINKED_INSTALLMENT
            ),
            ReviewableStatementItem(
                id = "preview-3",
                title = "家扶基金會定期定額",
                amount = 1000L,
                transactionDate = "2026-05-10",
                originalKind = StatementLineKind.CHARITY,
                targetDestination = StatementTargetDestination.CHARITY,
                currentPeriod = 1,
                totalPeriods = 1,
                remainingPeriods = 1,
                totalInstallmentAmount = 1000L,
                dailyCategory = DailyExpenseCategory.OTHER.name,
                installmentCategory = InstallmentCategory.OTHER.name,
                notes = "",
                matchInfo = StatementMatchInfo.NewItem,
                decision = StatementItemDecision.ADD_NEW,
                charityKind = CharityDonationKind.RECURRING,
                charityDeductionDay = 10
            ),
            ReviewableStatementItem(
                id = "preview-4",
                title = "房屋貸款本息扣款",
                amount = 38500L,
                transactionDate = "2026-05-15",
                originalKind = StatementLineKind.MORTGAGE,
                targetDestination = StatementTargetDestination.MORTGAGE,
                currentPeriod = 1,
                totalPeriods = 1,
                remainingPeriods = 1,
                totalInstallmentAmount = 38500L,
                dailyCategory = DailyExpenseCategory.OTHER.name,
                installmentCategory = InstallmentCategory.OTHER.name,
                notes = "",
                matchInfo = StatementMatchInfo.NewItem,
                decision = StatementItemDecision.ADD_NEW,
                mortgageActualPrincipal = 20500L,
                mortgageActualInterest = 18000L,
                mortgageNewLoanPrincipal = 10_000_000L
            )
        ),
        settlementStatus = StatementSettlementStatus.PENDING_PAYMENT,
        inferredDueDateIso = "2026-05-27",
        isSettlementStatusManual = false,
        billingCycle = "2026-05"
    )

private fun sampleReviewAccounts(): List<BookkeepingAccount> = listOf(
    BookkeepingAccount(
        id = "acct-cash",
        name = "Cash",
        type = BookkeepingAccountType.CASH
    ),
    BookkeepingAccount(
        id = "acct-dbs-eco",
        name = "DBS Eco Card",
        type = BookkeepingAccountType.CREDIT_CARD,
        linkedBankName = "星展銀行"
    ),
    BookkeepingAccount(
        id = "acct-dbs-flight",
        name = "DBS Flight Card",
        type = BookkeepingAccountType.CREDIT_CARD,
        linkedBankName = "星展銀行"
    )
)

@Preview(name = "Statement Review (zh-TW)", locale = "zh-rTW", showBackground = true, widthDp = 412)
@Composable
private fun StatementReviewPreviewZh() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        StatementReviewContent(
            state = sampleReviewState().copy(
                bankResolution = sampleReviewState().bankResolution.copy(
                    accountBindingMode = StatementAccountBindingMode.USE_EXISTING,
                    selectedAccountId = "acct-dbs-eco",
                    matchedAccountId = "acct-dbs-eco"
                )
            ),
            existingBanks = listOf(
                BankSetting(id = "b-dbs", bankName = "星展銀行", statementClosingDay = 12, paymentDueDay = 27)
            ),
            existingAccounts = sampleReviewAccounts(),
            customDailyCategories = emptyList(),
            customInstallmentCategories = emptyList(),
            isEnglish = false,
            onUpdateBankResolution = {},
            onUpdateSettlementStatus = {},
            onUpdateReviewItem = { _, _ -> },
            onSwitchItemDestination = { _, _ -> },
            onConfirmCommit = {}
        )
    }
}

@Preview(name = "Statement Review (en)", locale = "en", showBackground = true, widthDp = 412)
@Composable
private fun StatementReviewPreviewEn() {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        StatementReviewContent(
            state = sampleReviewState().copy(
                bankResolution = sampleReviewState().bankResolution.copy(
                    detectedBankName = "DBS Bank",
                    selectedExistingBankName = "DBS Bank",
                    newBankName = "DBS Bank",
                    accountBindingMode = StatementAccountBindingMode.USE_EXISTING,
                    selectedAccountId = "acct-dbs-eco",
                    matchedAccountId = "acct-dbs-eco"
                )
            ),
            existingBanks = listOf(
                BankSetting(id = "b-dbs", bankName = "DBS Bank", statementClosingDay = 12, paymentDueDay = 27)
            ),
            existingAccounts = listOf(
                BookkeepingAccount(
                    id = "acct-cash",
                    name = "Cash",
                    type = BookkeepingAccountType.CASH
                ),
                BookkeepingAccount(
                    id = "acct-dbs-eco",
                    name = "DBS Eco Card",
                    type = BookkeepingAccountType.CREDIT_CARD,
                    linkedBankName = "DBS Bank"
                ),
                BookkeepingAccount(
                    id = "acct-dbs-flight",
                    name = "DBS Flight Card",
                    type = BookkeepingAccountType.CREDIT_CARD,
                    linkedBankName = "DBS Bank"
                )
            ),
            customDailyCategories = emptyList(),
            customInstallmentCategories = emptyList(),
            isEnglish = true,
            onUpdateBankResolution = {},
            onUpdateSettlementStatus = {},
            onUpdateReviewItem = { _, _ -> },
            onSwitchItemDestination = { _, _ -> },
            onConfirmCommit = {}
        )
    }
}
