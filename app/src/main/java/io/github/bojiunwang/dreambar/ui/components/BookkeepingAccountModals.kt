package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.util.Locale
import java.util.UUID

/**
 * 檔案層級：UI / 多帳戶管理、各分類月預算與子分類管理互動彈窗
 * 套用模式：Stateless Dialog Content + State Hoisting + M3 Expressive Dialog Surface
 * 原生 API：Jetpack Compose Dialog、ExpressiveDialogSurface、ExpressiveSwitchRow
 *
 * 為什麼這樣設計（Why）：
 * 將進階設定彈窗（帳戶表單、各分類安心額度設定、主分類子分類管理）集中模組化並抽離無 Window 包裝之
 * `internal fun *Content(...)`，讓獨立記帳主頁維持精簡、表單具備固定捲動區與 IME 安全內距，
 * 且可直接透過 `android preview render` 輸出中英雙語 PNG 預覽圖（避免 Dialog 黑圖問題）。
 * 若將 UI 與 Dialog 強耦合，除了無法免模擬器預覽，也會讓設定邏輯散落於主頁難以維護。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun BookkeepingAccountFormDialog(
    initialAccount: BookkeepingAccount?,
    existingBanks: List<String>,
    canDelete: Boolean,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onSave: (BookkeepingAccount, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    initialPrefillType: BookkeepingAccountType? = null,
    initialPrefillBankName: String = ""
) {
    var isDirty by remember { mutableStateOf(false) }

    ExpressiveAdaptiveFormSheet(
        onDismiss = onDismiss,
        isDirty = isDirty,
        sheetTestTag = "bookkeeping_account_form_dialog",
        sheetHeightFraction = 0.84f,
        wideDialogHeight = 600.dp
    ) { requestDismiss ->
        BookkeepingAccountFormContent(
            initialAccount = initialAccount,
            existingBanks = existingBanks,
            canDelete = canDelete,
            isEnglish = isEnglish,
            onDismiss = requestDismiss,
            onSave = onSave,
            onDelete = onDelete,
            initialPrefillType = initialPrefillType,
            initialPrefillBankName = initialPrefillBankName,
            embeddedInSheet = true,
            onDirtyChange = { isDirty = it }
        )
    }
}

/** 帳戶表單內層內容（供正式 [ExpressiveAdaptiveFormSheet] 與無模擬器 `@Preview` 共用）。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun BookkeepingAccountFormContent(
    initialAccount: BookkeepingAccount?,
    existingBanks: List<String>,
    canDelete: Boolean,
    isEnglish: Boolean,
    onDismiss: () -> Unit,
    onSave: (BookkeepingAccount, Boolean) -> Unit,
    onDelete: (String) -> Unit,
    initialPrefillType: BookkeepingAccountType? = null,
    initialPrefillBankName: String = "",
    embeddedInSheet: Boolean = false,
    onDirtyChange: (Boolean) -> Unit = {}
) {
    val isNew = initialAccount == null
    val initialType = initialAccount?.type ?: initialPrefillType ?: BookkeepingAccountType.BANK
    val initialBalanceStr = initialAccount?.initialBalance?.takeIf { it != 0L }?.toString().orEmpty()
    val initialBank = initialAccount?.linkedBankName ?: initialPrefillBankName.trim()
    val initialIncludeNetWorth = initialAccount?.includeInNetWorth ?: true

    var name by remember(initialAccount) { mutableStateOf(initialAccount?.name.orEmpty()) }
    var type by remember(initialAccount, initialPrefillType) { mutableStateOf(initialType) }
    var initialBalanceText by remember(initialAccount) { mutableStateOf(initialBalanceStr) }
    var linkedBankName by remember(initialAccount, initialPrefillBankName) { mutableStateOf(initialBank) }
    var includeInNetWorth by remember(initialAccount) { mutableStateOf(initialIncludeNetWorth) }
    var confirmDelete by remember { mutableStateOf(false) }

    val isDirty = name != initialAccount?.name.orEmpty() ||
        type != initialType ||
        initialBalanceText != initialBalanceStr ||
        linkedBankName != initialBank ||
        includeInNetWorth != initialIncludeNetWorth
    LaunchedEffect(isDirty) {
        onDirtyChange(isDirty)
    }

    val parsedBalance = initialBalanceText.trim().toLongOrNull() ?: 0L
    val canSave = name.trim().isNotEmpty()

    val body: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit = {
        ExpressiveModalHeader(
            title = stringResource(
                if (isNew) R.string.account_form_title_new else R.string.account_form_title_edit
            ),
            icon = Icons.Default.AccountBalanceWallet,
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
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            },
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
                ExpressiveTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = stringResource(R.string.account_form_name_label),
                    placeholder = stringResource(R.string.account_form_name_placeholder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_form_name_input")
                )

                Text(
                    text = stringResource(R.string.account_form_type_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BookkeepingAccountType.entries.forEach { t ->
                        ExpressiveSelectChip(
                            label = stringResource(t.labelRes),
                            selected = type == t,
                            onClick = { type = t },
                            modifier = Modifier.testTag("account_type_${t.name.lowercase()}")
                        )
                    }
                }

                ExpressiveTextField(
                    value = initialBalanceText,
                    onValueChange = { raw ->
                        val cleaned = buildString {
                            raw.forEachIndexed { idx, ch ->
                                if (ch.isDigit() || (ch == '-' && idx == 0 && !type.isLiability)) append(ch)
                            }
                        }.take(11)
                        initialBalanceText = cleaned
                    },
                    label = stringResource(
                        if (type.isLiability) R.string.account_form_initial_debt else R.string.account_form_initial_balance
                    ),
                    placeholder = "0",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("account_form_balance_input")
                )

                val supportsLinkedBank = type == BookkeepingAccountType.CREDIT_CARD ||
                    type == BookkeepingAccountType.BANK ||
                    type == BookkeepingAccountType.E_WALLET
                if (supportsLinkedBank) {
                    val quickBankOptions = remember(existingBanks) {
                        (existingBanks + AccountBalanceEngine.DEFAULT_TW_BANKS)
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .distinctBy { StatementReconciliationEngine.normalizeBankKey(it).ifBlank { it.lowercase() } }
                            .take(8)
                    }
                    ExpressiveTextField(
                        value = linkedBankName,
                        onValueChange = { linkedBankName = it.take(60) },
                        label = stringResource(
                            if (type == BookkeepingAccountType.E_WALLET) {
                                R.string.account_form_linked_bank_ewallet
                            } else {
                                R.string.account_form_linked_bank
                            }
                        ),
                        placeholder = quickBankOptions.firstOrNull().orEmpty(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("account_form_linked_bank_input")
                    )
                    if (quickBankOptions.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            quickBankOptions.forEach { bank ->
                                ExpressiveSelectChip(
                                    label = bank,
                                    selected = linkedBankName.isNotBlank() &&
                                        StatementReconciliationEngine.isSameBank(linkedBankName, bank),
                                    onClick = { linkedBankName = bank },
                                    showCheckmark = false,
                                    modifier = Modifier.testTag("account_form_bank_chip_$bank")
                                )
                            }
                        }
                    }
                }

                ExpressiveSwitchRow(
                    title = stringResource(R.string.account_form_include_net_worth),
                    subtitle = stringResource(R.string.account_form_include_net_worth_sub),
                    checked = includeInNetWorth,
                    onCheckedChange = { includeInNetWorth = it }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canDelete && initialAccount != null) {
                    ExpressiveInlineDeleteAction(
                        isConfirming = confirmDelete,
                        onRequestDelete = { confirmDelete = true },
                        onCancelDelete = { confirmDelete = false },
                        onConfirmDelete = {
                            onDelete(initialAccount.id)
                            onDismiss()
                        },
                        deleteButtonTag = "account_delete_btn",
                        confirmButtonTag = "account_delete_confirm_btn"
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExpressiveButton(
                        onClick = onDismiss,
                        variant = ExpressiveButtonVariant.TEXT
                    ) { Text(stringResource(R.string.action_cancel)) }
                    ExpressiveButton(
                        onClick = {
                            val now = System.currentTimeMillis()
                            val account = BookkeepingAccount(
                                id = initialAccount?.id ?: "acct_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                                name = name.trim(),
                                type = type,
                                initialBalance = parsedBalance,
                                linkedBankName = if (
                                    type == BookkeepingAccountType.CREDIT_CARD ||
                                    type == BookkeepingAccountType.BANK ||
                                    type == BookkeepingAccountType.E_WALLET
                                ) {
                                    linkedBankName.trim()
                                } else {
                                    ""
                                },
                                includeInNetWorth = includeInNetWorth,
                                active = true,
                                sortOrder = initialAccount?.sortOrder ?: 10,
                                createdAt = initialAccount?.createdAt ?: now,
                                updatedAt = now
                            )
                            onSave(account, isNew)
                            onDismiss()
                        },
                        enabled = canSave,
                        modifier = Modifier.testTag("account_form_save_btn")
                    ) { Text(stringResource(R.string.action_save)) }
                }
            }
    }

    if (embeddedInSheet) {
        Column(modifier = Modifier.fillMaxWidth()) {
            body()
        }
    } else {
        ExpressiveDialogSurface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .imePadding()
                .testTag("bookkeeping_account_form_dialog"),
            contentPadding = PaddingValues(20.dp)
        ) {
            body()
        }
    }
}

/**
 * 各分類獨立安心額度設定彈窗：並列顯示當月實際已花金額與自訂每月安心額度，留空即維持自由節奏。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun CategoryBudgetsDialog(
    categories: List<String>,
    currentBudgets: Map<String, Long>,
    spentByCategory: Map<String, Long>,
    isEnglish: Boolean,
    onSetCategoryBudget: (category: String, amount: Long?) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        CategoryBudgetsContent(
            categories = categories,
            currentBudgets = currentBudgets,
            spentByCategory = spentByCategory,
            isEnglish = isEnglish,
            onSetCategoryBudget = onSetCategoryBudget,
            onDismiss = onDismiss
        )
    }
}

/** 各分類安心額度設定內層內容（供正式 Dialog 與無模擬器 `@Preview` 共用）。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CategoryBudgetsContent(
    categories: List<String>,
    currentBudgets: Map<String, Long>,
    spentByCategory: Map<String, Long>,
    isEnglish: Boolean,
    onSetCategoryBudget: (category: String, amount: Long?) -> Unit,
    onDismiss: () -> Unit
) {
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val draftMap = remember(categories, currentBudgets) {
        mutableStateMapOf<String, String>().apply {
            categories.forEach { cat ->
                val key = DailyExpenseCategory.normalizeForStorage(cat)
                put(key, currentBudgets[key]?.takeIf { it > 0L }?.toString().orEmpty())
            }
        }
    }

    ExpressiveDialogSurface(
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .imePadding()
            .testTag("category_budgets_dialog"),
            contentPadding = PaddingValues(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.Savings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.cat_budgets_dialog_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.cat_budgets_dialog_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                ExpressiveIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    style = ExpressiveIconButtonStyle.STANDARD
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                categories.forEach { cat ->
                    val key = DailyExpenseCategory.normalizeForStorage(cat)
                    val spent = spentByCategory[key] ?: 0L
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = dailyCategoryIcon(key),
                            contentDescription = null,
                            tint = dailyCategoryAccentColor(key),
                            modifier = Modifier.size(22.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = dailyCategoryDisplayLabel(key, isEnglish),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.cat_budgets_spent_fmt, numFmt.format(spent)),
                                style = MaterialTheme.typography.bodySmall.tabular(),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        ExpressiveTextField(
                            value = draftMap[key].orEmpty(),
                            onValueChange = { raw ->
                                draftMap[key] = raw.filter { it.isDigit() }.take(8)
                            },
                            placeholder = stringResource(R.string.cat_budgets_limit_placeholder),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .width(126.dp)
                                .testTag("cat_budget_input_$key")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveButton(
                    onClick = onDismiss,
                    variant = ExpressiveButtonVariant.TEXT
                ) { Text(stringResource(R.string.action_cancel)) }
                Spacer(modifier = Modifier.width(8.dp))
                ExpressiveButton(
                    onClick = {
                        draftMap.forEach { (catKey, text) ->
                            val parsed = text.toLongOrNull()?.takeIf { it in 1L..DailyExpenseEngine.MAX_AMOUNT }
                            onSetCategoryBudget(catKey, parsed)
                        }
                        onDismiss()
                    },
                    modifier = Modifier.testTag("cat_budgets_save_btn")
                ) { Text(stringResource(R.string.action_save)) }
            }
        }
}

/**
 * 主分類與子分類管理彈窗：檢視各主分類內建預設子分類，並自由新增或刪除自訂子分類。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun SubcategoryManagerDialog(
    categories: List<String>,
    customSubcategories: Map<String, List<String>>,
    isEnglish: Boolean,
    onAddCustomSubcategory: (String, String) -> Unit,
    onRemoveCustomSubcategory: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = rememberExpressiveDialogProperties(usePlatformDefaultWidth = false)
    ) {
        SubcategoryManagerContent(
            categories = categories,
            customSubcategories = customSubcategories,
            isEnglish = isEnglish,
            onAddCustomSubcategory = onAddCustomSubcategory,
            onRemoveCustomSubcategory = onRemoveCustomSubcategory,
            onDismiss = onDismiss
        )
    }
}

/** 主分類與子分類管理內層內容（供正式 Dialog 與無模擬器 `@Preview` 共用）。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun SubcategoryManagerContent(
    categories: List<String>,
    customSubcategories: Map<String, List<String>>,
    isEnglish: Boolean,
    onAddCustomSubcategory: (String, String) -> Unit,
    onRemoveCustomSubcategory: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedCat by remember(categories) {
        mutableStateOf(categories.firstOrNull() ?: DailyExpenseCategory.FOOD.name)
    }
    var newSubInput by remember { mutableStateOf("") }
    val normalizedKey = DailyExpenseCategory.normalizeForStorage(selectedCat)
    val builtInSubs = remember(normalizedKey, isEnglish) {
        DailySubcategoryPresets.presetsFor(normalizedKey, isEnglish)
    }
    val customSubs = customSubcategories[normalizedKey].orEmpty()

    ExpressiveDialogSurface(
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .imePadding()
                .testTag("subcategory_manager_dialog"),
            contentPadding = PaddingValues(20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.Category,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.subcat_manager_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.subcat_manager_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                ExpressiveIconButton(
                    onClick = onDismiss,
                    icon = Icons.Default.Close,
                    contentDescription = stringResource(R.string.action_close),
                    style = ExpressiveIconButtonStyle.STANDARD
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            ExpressiveSelectChipRow(
                items = categories,
                isSelected = { DailyExpenseCategory.isSameCategory(it, selectedCat) },
                labelProvider = { dailyCategoryDisplayLabel(it, isEnglish) },
                onItemClick = { selectedCat = it }
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveTextField(
                    value = newSubInput,
                    onValueChange = { newSubInput = it.take(DailySubcategoryPresets.MAX_SUBCATEGORY_LENGTH) },
                    placeholder = stringResource(R.string.quick_entry_add_subcategory_placeholder),
                    modifier = Modifier.weight(1f)
                )
                ExpressiveButton(
                    onClick = {
                        val clean = DailySubcategoryPresets.normalizeSubcategory(newSubInput)
                        if (clean.isNotEmpty()) {
                            onAddCustomSubcategory(normalizedKey, clean)
                            newSubInput = ""
                        }
                    },
                    variant = ExpressiveButtonVariant.TONAL
                ) { Text(stringResource(R.string.action_add)) }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = stringResource(R.string.subcat_manager_custom),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (customSubs.isEmpty()) {
                    Text(
                        text = stringResource(R.string.subcat_manager_custom_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    customSubs.forEach { sub ->
                        ExpressiveListRow(
                            headline = {
                                Text(
                                    text = sub,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            },
                            trailing = {
                                ExpressiveIconButton(
                                    onClick = { onRemoveCustomSubcategory(normalizedKey, sub) },
                                    icon = Icons.Default.Delete,
                                    contentDescription = stringResource(R.string.action_delete),
                                    style = ExpressiveIconButtonStyle.DANGER_TONAL,
                                    iconSize = 18.dp
                                )
                            }
                        )
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Text(
                    text = stringResource(R.string.subcat_manager_builtin),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    builtInSubs.forEach { sub ->
                        ExpressiveBadge(
                            text = sub,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
}

@Preview(name = "AccountForm EN", locale = "en", showBackground = true, widthDp = 412)
@Composable
private fun BookkeepingAccountFormPreviewEn() {
    InstallmentLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            BookkeepingAccountFormContent(
                initialAccount = null,
                existingBanks = listOf("E.SUN Bank", "Taishin Bank"),
                canDelete = false,
                isEnglish = true,
                onDismiss = {},
                onSave = { _, _ -> },
                onDelete = {}
            )
        }
    }
}

@Preview(name = "AccountForm ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 412)
@Composable
private fun BookkeepingAccountFormPreviewZh() {
    InstallmentLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            BookkeepingAccountFormContent(
                initialAccount = null,
                existingBanks = listOf("玉山銀行", "台新銀行"),
                canDelete = false,
                isEnglish = false,
                onDismiss = {},
                onSave = { _, _ -> },
                onDelete = {}
            )
        }
    }
}

@Preview(name = "CategoryBudgets EN", locale = "en", showBackground = true, widthDp = 412)
@Composable
private fun CategoryBudgetsPreviewEn() {
    InstallmentLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            CategoryBudgetsContent(
                categories = listOf(DailyExpenseCategory.FOOD.name, DailyExpenseCategory.SHOPPING.name),
                currentBudgets = mapOf(DailyExpenseCategory.FOOD.name to 8000L),
                spentByCategory = mapOf(DailyExpenseCategory.FOOD.name to 5200L, DailyExpenseCategory.SHOPPING.name to 1500L),
                isEnglish = true,
                onSetCategoryBudget = { _, _ -> },
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "CategoryBudgets ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 412)
@Composable
private fun CategoryBudgetsPreviewZh() {
    InstallmentLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            CategoryBudgetsContent(
                categories = listOf(DailyExpenseCategory.FOOD.name, DailyExpenseCategory.SHOPPING.name),
                currentBudgets = mapOf(DailyExpenseCategory.FOOD.name to 8000L),
                spentByCategory = mapOf(DailyExpenseCategory.FOOD.name to 5200L, DailyExpenseCategory.SHOPPING.name to 1500L),
                isEnglish = false,
                onSetCategoryBudget = { _, _ -> },
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "SubcategoryManager EN", locale = "en", showBackground = true, widthDp = 412)
@Composable
private fun SubcategoryManagerPreviewEn() {
    InstallmentLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            SubcategoryManagerContent(
                categories = listOf(DailyExpenseCategory.FOOD.name, DailyExpenseCategory.TRANSPORT.name),
                customSubcategories = mapOf(DailyExpenseCategory.FOOD.name to listOf("Bubble Tea")),
                isEnglish = true,
                onAddCustomSubcategory = { _, _ -> },
                onRemoveCustomSubcategory = { _, _ -> },
                onDismiss = {}
            )
        }
    }
}

@Preview(name = "SubcategoryManager ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 412)
@Composable
private fun SubcategoryManagerPreviewZh() {
    InstallmentLedgerTheme {
        Surface(color = MaterialTheme.colorScheme.scrim.copy(alpha = 0.28f)) {
            SubcategoryManagerContent(
                categories = listOf(DailyExpenseCategory.FOOD.name, DailyExpenseCategory.TRANSPORT.name),
                customSubcategories = mapOf(DailyExpenseCategory.FOOD.name to listOf("手搖飲")),
                isEnglish = false,
                onAddCustomSubcategory = { _, _ -> },
                onRemoveCustomSubcategory = { _, _ -> },
                onDismiss = {}
            )
        }
    }
}
