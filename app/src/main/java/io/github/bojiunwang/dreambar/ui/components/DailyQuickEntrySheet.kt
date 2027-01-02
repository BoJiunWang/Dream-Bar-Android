package io.github.bojiunwang.dreambar.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.domain.engine.DailyExpenseEngine
import io.github.bojiunwang.dreambar.domain.engine.QuickCalculatorEngine
import io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
import io.github.bojiunwang.dreambar.domain.engine.TaiwanInvoiceData
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccountType
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.DailyExpenseCategory
import io.github.bojiunwang.dreambar.domain.model.DailyPaymentMethod
import io.github.bojiunwang.dreambar.domain.model.DailyQuickEntryMode
import io.github.bojiunwang.dreambar.domain.model.DailyQuickTemplate
import io.github.bojiunwang.dreambar.domain.model.DailySubcategoryPresets
import io.github.bojiunwang.dreambar.domain.model.DailyTagNormalizer
import io.github.bojiunwang.dreambar.domain.model.IncomeCategory
import io.github.bojiunwang.dreambar.domain.model.IncomeKind
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.TransferDirection
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

/**
 * 檔案層級：UI / 主流 3 秒快速記帳計算機面板（共用 ExpressiveAdaptiveFormSheet）
 * 套用模式：Stateless Content + ExpressiveAdaptiveFormSheet Wrapper + State Hoisting
 * 原生 API：Material 3 ModalBottomSheet（經由 ExpressiveAdaptiveFormSheet 統一封裝）、
 *           M3 Expressive Connected Button Group、M3 Expressive FilterChip、Material 3 DatePickerDialog
 *
 * 為什麼這樣設計（Why）：
 * 1. 上半部採「支出／收入／轉帳」三合一 + 單列橫滑彩色圖示分類晶片（避免多列網格佔用首屏篇幅）+
 *    緊接分類正下方的品項輸入框與歷史常用建議，再承接帳戶、銀行、日期、信用卡進階選項與全模式備註欄，
 *    讓使用者開啟快記頁後無須捲動即可順暢完成「選分類 → 填品項 → 輸金額存檔」。
 * 2. 下半部停駐預設收合的四則計算機金額條與「再記一筆／完成儲存」，點擊金額條才展開鍵盤並與系統軟鍵盤互斥；
 *    並透過 `ExpressiveAdaptiveFormSheet` 啟用 `isDirty` 兩段式防誤關保護（`DiscardFormChangesDialog`），
 *    自動帶入上次使用帳戶（[lastAccountId]）、支援歷史品項建議與掃描台灣電子發票 QR Code 自動回填。
 */
private const val UNLINKED_CREDIT_CARD_SENTINEL = "__unlinked_credit_card__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DailyQuickEntrySheet(
    initialMode: DailyQuickEntryMode,
    initialDateIso: String,
    editingExpense: DailyExpense?,
    editingTransfer: AccountTransfer?,
    editingIncome: IncomeRecord? = null,
    initialTransferDirection: TransferDirection = TransferDirection.INTERNAL,
    prefilledInvoice: TaiwanInvoiceData?,
    prefilledTransferToAccountId: String? = null,
    prefilledTransferAmount: Long? = null,
    prefilledNotes: String? = null,
    accounts: List<BookkeepingAccount>,
    accountBalances: Map<String, Long>,
    lastAccountId: String,
    customExpenseCategories: List<String>,
    customSubcategories: Map<String, List<String>>,
    customIncomeCategories: List<String>,
    @Suppress("UNUSED_PARAMETER")
    quickTemplates: List<DailyQuickTemplate> = emptyList(),
    recentItemSuggestionsByCategory: Map<String, List<String>>,
    allUsedTags: List<String>,
    existingBanks: List<String> = emptyList(),
    bankSettings: List<io.github.bojiunwang.dreambar.domain.model.BankSetting> = emptyList(),
    isEnglish: Boolean,
    onScanInvoiceClick: () -> Unit,
    onAddCustomSubcategory: (String, String) -> Unit,
    onSaveExpense: (expense: DailyExpense, isNew: Boolean, continueAdding: Boolean) -> Unit,
    onSaveIncome: (record: IncomeRecord, isNew: Boolean, continueAdding: Boolean) -> Unit,
    onSaveTransfer: (transfer: AccountTransfer, isNew: Boolean, continueAdding: Boolean) -> Unit,
    onDeleteExpense: ((DailyExpense) -> Unit)? = null,
    onDeleteTransfer: ((AccountTransfer) -> Unit)? = null,
    onDeleteIncome: ((IncomeRecord) -> Unit)? = null,
    onQuickCreateCreditCard: ((bankName: String) -> Unit)? = null,
    editingFixedIncomeCycle: String? = null,
    defaultFixedIncomeDay: Int? = null,
    onDismiss: () -> Unit
) {
    var isDirty by remember(
        editingExpense,
        editingTransfer,
        editingIncome,
        prefilledInvoice,
        prefilledTransferAmount,
        prefilledNotes
    ) {
        mutableStateOf(false)
    }
    // 統一採用全站共用 ExpressiveAdaptiveFormSheet：保留頂部狀態列與螢幕挖孔安全距離，
    // 底部由 DailyQuickCalculatorKeypad 的 navigationBarsPadding() 與軟鍵盤列的 imePadding() 自理；
    // 一旦有輸入內容即鎖定下滑手勢，按返回／關閉則跳出放棄確認對話框。
    ExpressiveAdaptiveFormSheet(
        onDismiss = onDismiss,
        isDirty = isDirty,
        sheetTestTag = "daily_quick_entry_sheet",
        fullBleedContent = true,
        showDragHandle = false,
        wideDialogHeight = 680.dp,
        contentWindowInsets = {
            WindowInsets.statusBars
                .union(WindowInsets.displayCutout)
                .only(WindowInsetsSides.Top)
        }
    ) { requestDismiss ->
        DailyQuickEntryContent(
            initialMode = initialMode,
            initialDateIso = initialDateIso,
            editingExpense = editingExpense,
            editingTransfer = editingTransfer,
            editingIncome = editingIncome,
            initialTransferDirection = initialTransferDirection,
            prefilledInvoice = prefilledInvoice,
            prefilledTransferToAccountId = prefilledTransferToAccountId,
            prefilledTransferAmount = prefilledTransferAmount,
            prefilledNotes = prefilledNotes,
            accounts = accounts,
            accountBalances = accountBalances,
            lastAccountId = lastAccountId,
            customExpenseCategories = customExpenseCategories,
            customSubcategories = customSubcategories,
            customIncomeCategories = customIncomeCategories,
            quickTemplates = quickTemplates,
            recentItemSuggestionsByCategory = recentItemSuggestionsByCategory,
            allUsedTags = allUsedTags,
            existingBanks = existingBanks,
            bankSettings = bankSettings,
            isEnglish = isEnglish,
            onScanInvoiceClick = onScanInvoiceClick,
            onAddCustomSubcategory = onAddCustomSubcategory,
            onSaveExpense = onSaveExpense,
            onSaveIncome = onSaveIncome,
            onSaveTransfer = onSaveTransfer,
            onDeleteExpense = onDeleteExpense,
            onDeleteTransfer = onDeleteTransfer,
            onDeleteIncome = onDeleteIncome,
            onQuickCreateCreditCard = onQuickCreateCreditCard,
            editingFixedIncomeCycle = editingFixedIncomeCycle,
            defaultFixedIncomeDay = defaultFixedIncomeDay,
            onDirtyChange = { isDirty = it },
            onDismiss = requestDismiss
        )
    }
}

@OptIn(
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
    ExperimentalLayoutApi::class
)
@Composable
internal fun DailyQuickEntryContent(
    initialMode: DailyQuickEntryMode,
    initialDateIso: String,
    editingExpense: DailyExpense?,
    editingTransfer: AccountTransfer?,
    editingIncome: IncomeRecord? = null,
    initialTransferDirection: TransferDirection = TransferDirection.INTERNAL,
    prefilledInvoice: TaiwanInvoiceData?,
    prefilledTransferToAccountId: String? = null,
    prefilledTransferAmount: Long? = null,
    prefilledNotes: String? = null,
    accounts: List<BookkeepingAccount>,
    accountBalances: Map<String, Long>,
    lastAccountId: String,
    customExpenseCategories: List<String>,
    customSubcategories: Map<String, List<String>>,
    customIncomeCategories: List<String>,
    @Suppress("UNUSED_PARAMETER")
    quickTemplates: List<DailyQuickTemplate> = emptyList(),
    recentItemSuggestionsByCategory: Map<String, List<String>>,
    allUsedTags: List<String>,
    existingBanks: List<String> = emptyList(),
    bankSettings: List<io.github.bojiunwang.dreambar.domain.model.BankSetting> = emptyList(),
    isEnglish: Boolean,
    onScanInvoiceClick: () -> Unit,
    onAddCustomSubcategory: (String, String) -> Unit,
    onSaveExpense: (expense: DailyExpense, isNew: Boolean, continueAdding: Boolean) -> Unit,
    onSaveIncome: (record: IncomeRecord, isNew: Boolean, continueAdding: Boolean) -> Unit,
    onSaveTransfer: (transfer: AccountTransfer, isNew: Boolean, continueAdding: Boolean) -> Unit,
    onDeleteExpense: ((DailyExpense) -> Unit)? = null,
    onDeleteTransfer: ((AccountTransfer) -> Unit)? = null,
    onDeleteIncome: ((IncomeRecord) -> Unit)? = null,
    onQuickCreateCreditCard: ((bankName: String) -> Unit)? = null,
    editingFixedIncomeCycle: String? = null,
    defaultFixedIncomeDay: Int? = null,
    onDirtyChange: ((Boolean) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }
    val todayStr = remember { DailyExpenseEngine.todayIsoString() }
    val yesterdayStr = remember { LocalDate.now().minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE) }
    val activeAccounts = remember(accounts) {
        accounts.filter { it.active }.ifEmpty { AccountBalanceEngine.defaultStarterAccounts(isEnglish) }
    }
    val defaultAccountId = remember(activeAccounts, lastAccountId) {
        activeAccounts.firstOrNull { it.id == lastAccountId }?.id
            ?: activeAccounts.first().id
    }

    val isEditingExpense = editingExpense != null
    val isEditingTransfer = editingTransfer != null
    val isEditingIncome = editingIncome != null
    val isEditing = isEditingExpense || isEditingTransfer || isEditingIncome

    val externalEligibleAccounts = remember(activeAccounts) {
        activeAccounts.filter {
            it.type == BookkeepingAccountType.BANK || it.type == BookkeepingAccountType.E_WALLET
        }
    }

    var mode by remember(editingExpense, editingTransfer, editingIncome, initialMode) {
        mutableStateOf(
            when {
                editingExpense != null -> DailyQuickEntryMode.EXPENSE
                editingTransfer != null -> DailyQuickEntryMode.TRANSFER
                editingIncome != null -> DailyQuickEntryMode.INCOME
                else -> initialMode
            }
        )
    }
    var transferDirection by remember(editingTransfer, initialMode, initialTransferDirection, prefilledTransferToAccountId) {
        mutableStateOf(initialTransferDirection)
    }
    val hasGenericUnlinkedCard = remember(activeAccounts) {
        activeAccounts.any { it.type == BookkeepingAccountType.CREDIT_CARD && it.linkedBankName.isBlank() }
    }
    // 偵測舊版跨行錯配（例：台新消費指到中信信用卡），編輯時自動解除錯配並提示使用者
    val wasLegacyBankMismatch = remember(editingExpense, activeAccounts) {
        if (editingExpense == null) {
            false
        } else {
            val rawAcct = activeAccounts.firstOrNull { it.id == editingExpense.accountId }
            AccountBalanceEngine.isBankMismatchedCreditCard(editingExpense.bankName, rawAcct)
        }
    }
    // 若編輯既有正數消費的備註含「原額 · 折抵」且淨額相符，自動還原原額與折抵金額
    val initialParsedItemRebate = remember(editingExpense) {
        if (editingExpense != null && editingExpense.amount > 0L) {
            DailyExpenseEngine.parseItemRebateNote(editingExpense.notes)?.takeIf { (orig, reb) ->
                orig - reb == editingExpense.amount
            }
        } else {
            null
        }
    }

    var isRebateCredit by remember(editingExpense) {
        mutableStateOf(editingExpense?.isRebateOrRefund == true)
    }
    var itemRebateText by remember(editingExpense, initialParsedItemRebate) {
        mutableStateOf(initialParsedItemRebate?.second?.toString().orEmpty())
    }
    var showItemRebateInput by remember(editingExpense, initialParsedItemRebate) {
        mutableStateOf(initialParsedItemRebate != null)
    }
    var calcState by remember(editingExpense, editingTransfer, editingIncome, prefilledTransferAmount, initialParsedItemRebate) {
        mutableStateOf(
            when {
                editingExpense != null -> QuickCalculatorEngine.fromAmount(
                    initialParsedItemRebate?.first ?: kotlin.math.abs(editingExpense.amount)
                )
                editingTransfer != null -> QuickCalculatorEngine.fromAmount(editingTransfer.amount)
                editingIncome != null -> QuickCalculatorEngine.fromAmount(editingIncome.amount)
                prefilledTransferAmount != null && prefilledTransferAmount > 0L ->
                    QuickCalculatorEngine.fromAmount(prefilledTransferAmount)
                else -> QuickCalculatorEngine.clear()
            }
        )
    }
    var entryDate by remember(editingExpense, editingTransfer, editingIncome, initialDateIso) {
        mutableStateOf(
            editingExpense?.expenseDate
                ?: editingTransfer?.transferDate
                ?: editingIncome?.receivedDate
                ?: initialDateIso.ifBlank { todayStr }
        )
    }
    var selectedCategory by remember(editingExpense) {
        mutableStateOf(editingExpense?.category ?: DailyExpenseCategory.FOOD.name)
    }
    var selectedSubcategory by remember(editingExpense) {
        mutableStateOf(editingExpense?.subcategory.orEmpty())
    }
    var selectedAccountId by remember(editingExpense, editingIncome, defaultAccountId, activeAccounts) {
        mutableStateOf(
            when {
                editingExpense != null &&
                    editingExpense.paymentMethod == DailyPaymentMethod.CREDIT_CARD &&
                    editingExpense.bankName.isNotBlank() -> {
                    val rawAcct = activeAccounts.firstOrNull { it.id == editingExpense.accountId }
                    when {
                        rawAcct != null && !AccountBalanceEngine.isBankMismatchedCreditCard(editingExpense.bankName, rawAcct) ->
                            rawAcct.id
                        else -> AccountBalanceEngine.findMatchingCreditCardAccount(editingExpense.bankName, activeAccounts)?.id
                            ?: activeAccounts.firstOrNull {
                                it.type == BookkeepingAccountType.CREDIT_CARD && it.linkedBankName.isBlank()
                            }?.id
                            ?: UNLINKED_CREDIT_CARD_SENTINEL
                    }
                }
                else -> editingExpense?.accountId?.takeIf { id -> activeAccounts.any { it.id == id } }
                    ?: editingIncome?.accountId?.takeIf { id -> activeAccounts.any { it.id == id } }
                    ?: defaultAccountId
            }
        )
    }
    var selectedBankName by remember(editingExpense, defaultAccountId, activeAccounts) {
        val initialAcctId = if (
            editingExpense != null &&
            editingExpense.paymentMethod == DailyPaymentMethod.CREDIT_CARD &&
            editingExpense.bankName.isNotBlank()
        ) {
            val rawAcct = activeAccounts.firstOrNull { it.id == editingExpense.accountId }
            when {
                rawAcct != null && !AccountBalanceEngine.isBankMismatchedCreditCard(editingExpense.bankName, rawAcct) ->
                    rawAcct.id
                else -> AccountBalanceEngine.findMatchingCreditCardAccount(editingExpense.bankName, activeAccounts)?.id
                    ?: activeAccounts.firstOrNull {
                        it.type == BookkeepingAccountType.CREDIT_CARD && it.linkedBankName.isBlank()
                    }?.id
                    ?: UNLINKED_CREDIT_CARD_SENTINEL
            }
        } else {
            editingExpense?.accountId?.takeIf { id -> activeAccounts.any { it.id == id } }
                ?: editingIncome?.accountId?.takeIf { id -> activeAccounts.any { it.id == id } }
                ?: defaultAccountId
        }
        val initialAcct = if (initialAcctId == UNLINKED_CREDIT_CARD_SENTINEL) {
            null
        } else {
            activeAccounts.firstOrNull { it.id == initialAcctId }
        }
        mutableStateOf(
            editingExpense?.bankName?.trim()?.takeIf { it.isNotEmpty() }
                ?: initialAcct?.linkedBankName?.trim().orEmpty()
        )
    }
    // 當使用者在「刷卡（其他銀行）」狀態剛一鍵建立新卡後，activeAccounts 更新時自動綁定至新卡
    LaunchedEffect(activeAccounts, selectedAccountId, selectedBankName) {
        if (selectedAccountId == UNLINKED_CREDIT_CARD_SENTINEL && selectedBankName.isNotBlank()) {
            val matched = AccountBalanceEngine.findMatchingCreditCardAccount(selectedBankName, activeAccounts)
            if (matched != null) {
                selectedAccountId = matched.id
            }
        }
    }
    var cardBillSettled by remember(editingExpense) {
        mutableStateOf(editingExpense?.cardBillSettled ?: false)
    }
    var selectedBillingCycle by remember(editingExpense) {
        mutableStateOf(editingExpense?.billingCycle)
    }
    var selectedIncomeCategory by remember(editingIncome) {
        mutableStateOf(editingIncome?.category ?: IncomeCategory.BONUS.name)
    }
    val validPrefilledToId = prefilledTransferToAccountId?.takeIf { id -> activeAccounts.any { it.id == id } }
    var fromAccountId by remember(editingTransfer, activeAccounts, validPrefilledToId) {
        mutableStateOf(
            editingTransfer?.fromAccountId?.takeIf { id -> activeAccounts.any { it.id == id } }
                ?: activeAccounts.firstOrNull { it.type == BookkeepingAccountType.BANK && it.id != validPrefilledToId }?.id
                ?: activeAccounts.firstOrNull { !it.type.isLiability && it.id != validPrefilledToId }?.id
                ?: activeAccounts.firstOrNull { it.id != validPrefilledToId }?.id
                ?: activeAccounts.first().id
        )
    }
    var toAccountId by remember(editingTransfer, activeAccounts, validPrefilledToId) {
        mutableStateOf(
            editingTransfer?.toAccountId?.takeIf { id -> activeAccounts.any { it.id == id } }
                ?: validPrefilledToId
                ?: activeAccounts.firstOrNull { it.id != fromAccountId }?.id
                ?: activeAccounts.first().id
        )
    }
    var transferFeeText by remember(editingTransfer, editingExpense) {
        mutableStateOf(
            editingTransfer?.fee?.takeIf { it > 0L }?.toString()
                ?: editingExpense?.safeTransferFee?.takeIf { it > 0L }?.toString()
                ?: ""
        )
    }
    var counterpartyName by remember(editingExpense, editingIncome) {
        mutableStateOf(editingExpense?.counterpartyName ?: editingIncome?.counterpartyName.orEmpty())
    }
    var counterpartyBank by remember(editingExpense, editingIncome) {
        mutableStateOf(editingExpense?.counterpartyBank ?: editingIncome?.counterpartyBank.orEmpty())
    }
    var showExternalDetails by remember(editingExpense, editingIncome) {
        mutableStateOf(
            editingExpense?.hasExternalTransferInfo == true ||
                editingIncome?.hasExternalTransferInfo == true
        )
    }
    var title by remember(editingExpense, editingIncome) {
        mutableStateOf(editingExpense?.title ?: editingIncome?.title.orEmpty())
    }
    var notes by remember(editingExpense, editingTransfer, editingIncome, prefilledNotes, initialParsedItemRebate) {
        mutableStateOf(
            when {
                editingExpense != null && initialParsedItemRebate != null ->
                    DailyExpenseEngine.stripItemRebateNote(editingExpense.notes)
                editingExpense != null -> editingExpense.notes
                editingTransfer != null -> editingTransfer.notes
                editingIncome != null -> editingIncome.notes
                else -> prefilledNotes.orEmpty()
            }
        )
    }
    var selectedTags by remember(editingExpense, editingTransfer) {
        mutableStateOf(editingExpense?.tags ?: editingTransfer?.tags ?: emptyList())
    }
    var invoiceNumber by remember(editingExpense) {
        mutableStateOf(editingExpense?.invoiceNumber.orEmpty())
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showAddSubcatInput by remember { mutableStateOf(false) }
    var newSubcatText by remember { mutableStateOf("") }
    var showTagPanel by remember { mutableStateOf(selectedTags.isNotEmpty()) }
    var newTagText by remember { mutableStateOf("") }
    // 計算機鍵盤預設收合：把視域留給上方表單，點擊金額條展開或與系統軟鍵盤互斥收合
    var isKeypadExpanded by remember { mutableStateOf(false) }
    // 「再記一筆」成功存檔後遞增，讓保留的分類／帳戶成為新一筆的乾淨基準，不會在未輸入下一筆前誤判為有未儲存異動
    var dirtyBaselineVersion by remember { mutableIntStateOf(0) }

    // 掃描發票成功回填
    LaunchedEffect(prefilledInvoice) {
        if (prefilledInvoice != null) {
            mode = DailyQuickEntryMode.EXPENSE
            calcState = QuickCalculatorEngine.fromAmount(prefilledInvoice.totalAmount)
            entryDate = prefilledInvoice.dateIso
            invoiceNumber = prefilledInvoice.invoiceNumber
            title = prefilledInvoice.suggestedTitle(isEnglish)
            val suggestedNotes = prefilledInvoice.suggestedNotes(isEnglish)
            if (suggestedNotes.isNotBlank()) {
                notes = suggestedNotes
            }
        }
    }

    val initialCalcAmount = remember(
        editingExpense,
        editingTransfer,
        editingIncome,
        prefilledTransferAmount,
        initialParsedItemRebate,
        dirtyBaselineVersion
    ) {
        if (dirtyBaselineVersion > 0) {
            0L
        } else {
            when {
                editingExpense != null -> initialParsedItemRebate?.first ?: kotlin.math.abs(editingExpense.amount)
                editingTransfer != null -> editingTransfer.amount
                editingIncome != null -> editingIncome.amount
                prefilledTransferAmount != null && prefilledTransferAmount > 0L -> prefilledTransferAmount
                else -> 0L
            }
        }
    }
    val initialTitleSnapshot = remember(editingExpense, editingIncome, dirtyBaselineVersion) { title }
    val initialNotesSnapshot = remember(
        editingExpense,
        editingTransfer,
        editingIncome,
        prefilledNotes,
        initialParsedItemRebate,
        dirtyBaselineVersion
    ) { notes }
    val initialDateSnapshot = remember(editingExpense, editingTransfer, editingIncome, initialDateIso, dirtyBaselineVersion) {
        entryDate
    }
    val initialCategorySnapshot = remember(editingExpense, dirtyBaselineVersion) { selectedCategory }
    val initialSubcategorySnapshot = remember(editingExpense, dirtyBaselineVersion) { selectedSubcategory }
    val initialIncomeCategorySnapshot = remember(editingIncome, dirtyBaselineVersion) { selectedIncomeCategory }
    val initialAccountSnapshot = remember(editingExpense, editingIncome, defaultAccountId, activeAccounts, dirtyBaselineVersion) {
        selectedAccountId
    }
    val initialBankSnapshot = remember(editingExpense, defaultAccountId, activeAccounts, dirtyBaselineVersion) {
        selectedBankName
    }
    val initialFromAccountSnapshot = remember(editingTransfer, activeAccounts, validPrefilledToId, dirtyBaselineVersion) {
        fromAccountId
    }
    val initialToAccountSnapshot = remember(editingTransfer, activeAccounts, validPrefilledToId, dirtyBaselineVersion) {
        toAccountId
    }
    val initialTagsSnapshot = remember(editingExpense, editingTransfer, dirtyBaselineVersion) { selectedTags }
    val initialRebateTextSnapshot = remember(editingExpense, initialParsedItemRebate, dirtyBaselineVersion) { itemRebateText }
    val initialTransferFeeSnapshot = remember(editingTransfer, editingExpense, dirtyBaselineVersion) { transferFeeText }
    val initialCounterpartyNameSnapshot = remember(editingExpense, editingIncome, dirtyBaselineVersion) { counterpartyName }
    val initialCounterpartyBankSnapshot = remember(editingExpense, editingIncome, dirtyBaselineVersion) { counterpartyBank }
    val initialInvoiceSnapshot = remember(editingExpense, dirtyBaselineVersion) { invoiceNumber }
    val initialRebateCreditSnapshot = remember(editingExpense, dirtyBaselineVersion) { isRebateCredit }
    val initialCardBillSettledSnapshot = remember(editingExpense, dirtyBaselineVersion) { cardBillSettled }
    val initialBillingCycleSnapshot = remember(editingExpense, dirtyBaselineVersion) { selectedBillingCycle }

    val isDirty = (calcState.evaluatedAmount != initialCalcAmount) ||
        (!isEditing && (prefilledTransferAmount == null || dirtyBaselineVersion > 0) && calcState != QuickCalculatorEngine.clear()) ||
        title != initialTitleSnapshot ||
        notes != initialNotesSnapshot ||
        entryDate != initialDateSnapshot ||
        selectedCategory != initialCategorySnapshot ||
        selectedSubcategory != initialSubcategorySnapshot ||
        selectedIncomeCategory != initialIncomeCategorySnapshot ||
        selectedAccountId != initialAccountSnapshot ||
        selectedBankName != initialBankSnapshot ||
        fromAccountId != initialFromAccountSnapshot ||
        toAccountId != initialToAccountSnapshot ||
        selectedTags != initialTagsSnapshot ||
        itemRebateText != initialRebateTextSnapshot ||
        transferFeeText != initialTransferFeeSnapshot ||
        counterpartyName != initialCounterpartyNameSnapshot ||
        counterpartyBank != initialCounterpartyBankSnapshot ||
        invoiceNumber != initialInvoiceSnapshot ||
        isRebateCredit != initialRebateCreditSnapshot ||
        cardBillSettled != initialCardBillSettledSnapshot ||
        selectedBillingCycle != initialBillingCycleSnapshot

    LaunchedEffect(isDirty) {
        onDirtyChange?.invoke(isDirty)
    }

    val allExpenseCategories = remember(customExpenseCategories) {
        DailyExpenseCategory.entries.map { it.name } + customExpenseCategories
    }
    val allIncomeCategories = remember(customIncomeCategories) {
        IncomeCategory.entries.map { it.name } + customIncomeCategories
    }
    val subcategories = remember(selectedCategory, customSubcategories, isEnglish) {
        DailySubcategoryPresets.subcategoriesFor(selectedCategory, customSubcategories, isEnglish)
    }
    val suggestedTags = remember(allUsedTags, isEnglish) {
        val base = if (isEnglish) DailyTagNormalizer.SUGGESTED_EN else DailyTagNormalizer.SUGGESTED_ZH
        (allUsedTags + base).distinctBy { it.lowercase() }.take(10)
    }
    val categorySuggestions = remember(selectedCategory, recentItemSuggestionsByCategory) {
        recentItemSuggestionsByCategory[DailyExpenseCategory.normalizeForStorage(selectedCategory)].orEmpty()
    }

    val autoOutTitleTemplate = stringResource(R.string.external_transfer_out_auto_title_fmt, "%s")
    val autoInTitleTemplate = stringResource(R.string.external_transfer_in_auto_title_fmt, "%s")
    val fallbackExpenseTitle = dailyCategoryDisplayLabel(selectedCategory, isEnglish)
    val fallbackIncomeTitle = IncomeCategory.displayLabel(selectedIncomeCategory, isEnglish)
    val isExternalTransferOut = mode == DailyQuickEntryMode.TRANSFER &&
        !isEditing &&
        transferDirection == TransferDirection.EXTERNAL_OUT
    val isExternalTransferIn = mode == DailyQuickEntryMode.TRANSFER &&
        !isEditing &&
        transferDirection == TransferDirection.EXTERNAL_IN
    val transferSameAccount = mode == DailyQuickEntryMode.TRANSFER &&
        (isEditingTransfer || transferDirection == TransferDirection.INTERNAL) &&
        fromAccountId == toAccountId
    val parsedItemRebate = itemRebateText.filter { it.isDigit() }.toLongOrNull() ?: 0L
    val isItemRebateInvalid = mode == DailyQuickEntryMode.EXPENSE &&
        !isRebateCredit &&
        parsedItemRebate > 0L &&
        calcState.evaluatedAmount > 0L &&
        parsedItemRebate >= calcState.evaluatedAmount
    val missingEligibleExternalAccount = (isExternalTransferOut || isExternalTransferIn) &&
        externalEligibleAccounts.isEmpty()
    val canSave = calcState.isReadyToSave &&
        !transferSameAccount &&
        !missingEligibleExternalAccount &&
        !isItemRebateInvalid

    val accentColor = when (mode) {
        DailyQuickEntryMode.EXPENSE -> if (isRebateCredit) {
            MaterialTheme.semanticColors.paidOff
        } else {
            MaterialTheme.colorScheme.primary
        }
        DailyQuickEntryMode.INCOME -> MaterialTheme.semanticColors.paidOff
        DailyQuickEntryMode.TRANSFER -> when {
            isExternalTransferOut -> MaterialTheme.colorScheme.primary
            isExternalTransferIn -> MaterialTheme.semanticColors.paidOff
            else -> MaterialTheme.colorScheme.tertiary
        }
    }

    fun buildExpenseFromForm(
        useAccountPool: List<BookkeepingAccount>,
        overridePaymentMethod: DailyPaymentMethod? = null,
        signedPositiveOnly: Boolean = false
    ): DailyExpense? {
        val isUnlinkedCard = overridePaymentMethod == null &&
            mode == DailyQuickEntryMode.EXPENSE &&
            selectedAccountId == UNLINKED_CREDIT_CARD_SENTINEL
        val acct = if (isUnlinkedCard) {
            null
        } else {
            useAccountPool.firstOrNull { it.id == selectedAccountId }
                ?: useAccountPool.firstOrNull()
                ?: return null
        }
        val paymentMethod = overridePaymentMethod
            ?: if (isUnlinkedCard) DailyPaymentMethod.CREDIT_CARD else acct!!.type.toDefaultPaymentMethod()
        val isLockedBankCard = paymentMethod == DailyPaymentMethod.CREDIT_CARD &&
            acct != null &&
            acct.linkedBankName.isNotBlank()
        val bankName = when {
            isLockedBankCard -> acct.linkedBankName.trim()
            paymentMethod.supportsBankAssociation() ->
                selectedBankName.trim().ifBlank { acct?.linkedBankName?.trim().orEmpty() }
            else -> ""
        }
        val cleanCounterparty = if (paymentMethod.supportsExternalTransfer()) {
            counterpartyName.trim().take(60)
        } else {
            ""
        }
        val cleanCounterpartyBank = if (paymentMethod.supportsExternalTransfer()) {
            counterpartyBank.trim().take(60)
        } else {
            ""
        }
        val autoCounterpartyTitle = cleanCounterparty.takeIf { it.isNotEmpty() }
            ?.let { autoOutTitleTemplate.replace("%s", it) }
        val finalTitle = title.trim().ifBlank {
            autoCounterpartyTitle ?: selectedSubcategory.ifBlank { fallbackExpenseTitle }
        }
        val committed = QuickCalculatorEngine.evaluateAndCommit(calcState)
        val rawAmount = committed.evaluatedAmount
        val applyItemRebate = !signedPositiveOnly && !isRebateCredit && parsedItemRebate > 0L
        if (applyItemRebate && parsedItemRebate >= rawAmount) return null
        val signedAmount = when {
            !signedPositiveOnly && isRebateCredit -> -rawAmount
            applyItemRebate -> rawAmount - parsedItemRebate
            else -> rawAmount
        }
        val finalNotes = if (applyItemRebate) {
            DailyExpenseEngine.mergeItemRebateIntoNotes(
                existingNotes = notes.trim(),
                originalAmount = rawAmount,
                rebateAmount = parsedItemRebate,
                isEnglish = isEnglish
            )
        } else {
            DailyExpenseEngine.stripItemRebateNote(notes.trim())
        }
        val parsedFee = transferFeeText.filter { it.isDigit() }.toLongOrNull() ?: 0L
        val safeFee = if (signedAmount > 0L && paymentMethod.supportsExternalTransfer()) {
            parsedFee.coerceIn(0L, 1_000_000L)
        } else {
            0L
        }
        return DailyExpense(
            id = editingExpense?.id ?: "dexp_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            title = finalTitle,
            amount = signedAmount,
            category = selectedCategory,
            subcategory = selectedSubcategory,
            paymentMethod = paymentMethod,
            bankName = bankName,
            accountId = if (isUnlinkedCard) "" else acct!!.id,
            tags = selectedTags,
            invoiceNumber = invoiceNumber,
            expenseDate = entryDate,
            notes = finalNotes,
            cardBillSettled = paymentMethod == DailyPaymentMethod.CREDIT_CARD && cardBillSettled,
            billingCycle = if (paymentMethod == DailyPaymentMethod.CREDIT_CARD) {
                selectedBillingCycle
            } else {
                null
            },
            transferFee = safeFee,
            counterpartyName = cleanCounterparty,
            counterpartyBank = cleanCounterpartyBank,
            recurringTemplateId = editingExpense?.recurringTemplateId,
            generatedCycle = editingExpense?.generatedCycle,
            createdAt = editingExpense?.createdAt ?: System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }

    fun buildIncomeFromForm(useAccountPool: List<BookkeepingAccount>): IncomeRecord? {
        val acct = useAccountPool.firstOrNull { it.id == selectedAccountId }
            ?: useAccountPool.firstOrNull()
        val supportsExternal = acct == null ||
            acct.type == BookkeepingAccountType.BANK ||
            acct.type == BookkeepingAccountType.E_WALLET
        val cleanCounterparty = if (supportsExternal || editingIncome?.hasExternalTransferInfo == true) {
            counterpartyName.trim().take(60)
        } else {
            ""
        }
        val cleanCounterpartyBank = if (supportsExternal || editingIncome?.hasExternalTransferInfo == true) {
            counterpartyBank.trim().take(60)
        } else {
            ""
        }
        val autoCounterpartyTitle = cleanCounterparty.takeIf { it.isNotEmpty() }
            ?.let { autoInTitleTemplate.replace("%s", it) }
        val finalTitle = title.trim().ifBlank { autoCounterpartyTitle ?: fallbackIncomeTitle }
        val committed = QuickCalculatorEngine.evaluateAndCommit(calcState)
        return IncomeRecord(
            id = editingIncome?.id ?: "inc_${UUID.randomUUID().toString().replace("-", "").take(12)}",
            title = finalTitle,
            category = selectedIncomeCategory,
            kind = editingIncome?.kind ?: IncomeKind.ONE_TIME_BONUS,
            amount = committed.evaluatedAmount,
            receivedDate = entryDate,
            active = editingIncome?.active ?: true,
            accountId = acct?.id ?: selectedAccountId,
            notes = notes.trim(),
            counterpartyName = cleanCounterparty,
            counterpartyBank = cleanCounterpartyBank,
            createdAt = editingIncome?.createdAt ?: System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
    }

    fun submit(continueAdding: Boolean) {
        val committed = QuickCalculatorEngine.evaluateAndCommit(calcState)
        if (!committed.isReadyToSave) {
            calcState = committed
            return
        }
        val finalAmount = committed.evaluatedAmount
        when (mode) {
            DailyQuickEntryMode.EXPENSE -> {
                val expense = buildExpenseFromForm(useAccountPool = activeAccounts) ?: return
                onSaveExpense(expense, !isEditingExpense, continueAdding)
            }
            DailyQuickEntryMode.INCOME -> {
                val record = buildIncomeFromForm(useAccountPool = activeAccounts) ?: return
                onSaveIncome(record, !isEditingIncome, continueAdding)
            }
            DailyQuickEntryMode.TRANSFER -> {
                when {
                    isExternalTransferOut -> {
                        if (externalEligibleAccounts.isEmpty()) return
                        val acct = externalEligibleAccounts.firstOrNull { it.id == selectedAccountId }
                            ?: externalEligibleAccounts.first()
                        val paymentMethod = if (acct.type == BookkeepingAccountType.E_WALLET) {
                            DailyPaymentMethod.MOBILE_PAY
                        } else {
                            DailyPaymentMethod.BANK_TRANSFER
                        }
                        val expense = buildExpenseFromForm(
                            useAccountPool = externalEligibleAccounts,
                            overridePaymentMethod = paymentMethod,
                            signedPositiveOnly = true
                        ) ?: return
                        onSaveExpense(expense, true, continueAdding)
                    }
                    isExternalTransferIn -> {
                        if (externalEligibleAccounts.isEmpty()) return
                        val record = buildIncomeFromForm(useAccountPool = externalEligibleAccounts) ?: return
                        onSaveIncome(record, true, continueAdding)
                    }
                    else -> {
                        if (fromAccountId == toAccountId) return
                        val parsedFee = transferFeeText.filter { it.isDigit() }.toLongOrNull() ?: 0L
                        val transfer = AccountTransfer(
                            id = editingTransfer?.id ?: "xfer_${UUID.randomUUID().toString().replace("-", "").take(12)}",
                            fromAccountId = fromAccountId,
                            toAccountId = toAccountId,
                            amount = finalAmount,
                            fee = parsedFee,
                            transferDate = entryDate,
                            tags = selectedTags,
                            notes = notes.trim(),
                            createdAt = editingTransfer?.createdAt ?: System.currentTimeMillis(),
                            updatedAt = System.currentTimeMillis()
                        )
                        onSaveTransfer(transfer, !isEditingTransfer, continueAdding)
                    }
                }
            }
        }
        if (continueAdding) {
            calcState = QuickCalculatorEngine.clear()
            isRebateCredit = false
            itemRebateText = ""
            showItemRebateInput = false
            title = ""
            notes = ""
            invoiceNumber = ""
            transferFeeText = ""
            counterpartyName = ""
            counterpartyBank = ""
            showExternalDetails = false
            cardBillSettled = false
            dirtyBaselineVersion += 1
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. 頂部工具列（掃發票／編輯刪除／關閉）+ 下方滿寬三模式切換列，確保 360dp 英文零截斷
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isEditing && (
                            (editingExpense != null && onDeleteExpense != null) ||
                                (editingTransfer != null && onDeleteTransfer != null) ||
                                (editingIncome != null && onDeleteIncome != null)
                            )
                    ) {
                        ExpressiveIconButton(
                            onClick = { showDeleteConfirm = true },
                            icon = Icons.Default.Delete,
                            contentDescription = stringResource(R.string.bookkeeping_swipe_delete_cd),
                            style = ExpressiveIconButtonStyle.DANGER_TONAL,
                            modifier = Modifier.testTag("quick_entry_delete_btn")
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (mode == DailyQuickEntryMode.EXPENSE && !isEditing) {
                        ExpressiveIconButton(
                            onClick = onScanInvoiceClick,
                            icon = Icons.Default.QrCodeScanner,
                            contentDescription = stringResource(R.string.quick_entry_scan_invoice_cd),
                            style = ExpressiveIconButtonStyle.TONAL,
                            modifier = Modifier.testTag("quick_entry_scan_invoice_btn")
                        )
                    }
                    ExpressiveIconButton(
                        onClick = onDismiss,
                        icon = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        style = ExpressiveIconButtonStyle.STANDARD,
                        modifier = Modifier.testTag("quick_entry_close_btn")
                    )
                }
            }
            ExpressiveConnectedButtonGroup(
                items = if (isEditing) listOf(mode) else DailyQuickEntryMode.entries,
                selectedItem = mode,
                onItemSelected = { next ->
                    mode = next
                    if (next == DailyQuickEntryMode.TRANSFER && fromAccountId == toAccountId && activeAccounts.size >= 2) {
                        toAccountId = activeAccounts.first { it.id != fromAccountId }.id
                    }
                },
                labelProvider = { m ->
                    when (m) {
                        DailyQuickEntryMode.EXPENSE -> stringResource(R.string.quick_entry_mode_expense)
                        DailyQuickEntryMode.INCOME -> stringResource(R.string.quick_entry_mode_income)
                        DailyQuickEntryMode.TRANSFER -> stringResource(R.string.quick_entry_mode_transfer)
                    }
                },
                tagProvider = { "quick_mode_${it.name.lowercase()}" },
                size = ExpressiveButtonSize.EXTRA_SMALL,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // 2. 中間可捲動設定與分類選取區（最大高度讓鍵盤永遠穩固停駐於底部）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            val modeFadeSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
            AnimatedContent(
                targetState = mode,
                transitionSpec = {
                    fadeIn(modeFadeSpec) togetherWith fadeOut(modeFadeSpec)
                },
                label = "quick_entry_mode_body"
            ) { activeMode ->
                when (activeMode) {
                    DailyQuickEntryMode.EXPENSE -> {
                        val expenseCategoryScrollState = rememberScrollState()
                        val expenseCategoryChipOffsets = remember { mutableStateMapOf<String, Int>() }
                        // 編輯既有紀錄或掃描發票自動帶入後段分類時，平滑將選中分類捲入視口
                        LaunchedEffect(selectedCategory, expenseCategoryChipOffsets[selectedCategory]) {
                            val offsetX = expenseCategoryChipOffsets[selectedCategory]
                            if (offsetX != null && offsetX > 0) {
                                expenseCategoryScrollState.animateScrollTo((offsetX - 24).coerceAtLeast(0))
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // 單列橫滑彩色圖示主分類晶片：複用 ExpressiveSelectChip 保留各分類色彩與圖示辨識度，只佔 1 行高度
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(expenseCategoryScrollState)
                                    .testTag("quick_entry_expense_category_row"),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                allExpenseCategories.forEach { catKey ->
                                    val isSel = DailyExpenseCategory.isSameCategory(selectedCategory, catKey)
                                    val catColor = dailyCategoryAccentColor(catKey)
                                    // 以線性 WCAG luminance 決定深淺字色，確保 Dusty Berry 等中深色標籤達 AA 對比
                                    val selectedContentColor = if (catColor.luminance() > 0.35f) {
                                        Color(0xFF181C20)
                                    } else {
                                        Color.White
                                    }
                                    ExpressiveSelectChip(
                                        label = dailyCategoryDisplayLabel(catKey, isEnglish),
                                        selected = isSel,
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            if (!isSel) {
                                                selectedCategory = catKey
                                                selectedSubcategory = ""
                                            }
                                        },
                                        showCheckmark = false,
                                        leadingIcon = dailyCategoryIcon(catKey),
                                        leadingIconTint = catColor,
                                        selectedContainerColor = catColor,
                                        selectedContentColor = selectedContentColor,
                                        modifier = Modifier
                                            .onGloballyPositioned { coords ->
                                                expenseCategoryChipOffsets[catKey] = coords.positionInParent().x.toInt()
                                            }
                                            .testTag("quick_cat_$catKey")
                                    )
                                }
                            }

                            // 子分類橫向快選列 + 行內自訂子分類
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                subcategories.forEach { sub ->
                                    ExpressiveSelectChip(
                                        label = sub,
                                        selected = selectedSubcategory.equals(sub, ignoreCase = true),
                                        onClick = {
                                            selectedSubcategory = if (selectedSubcategory.equals(sub, ignoreCase = true)) "" else sub
                                        },
                                        showCheckmark = false,
                                        modifier = Modifier.testTag("quick_subcat_$sub")
                                    )
                                }
                                ExpressiveSelectChip(
                                    label = stringResource(R.string.quick_entry_add_subcategory),
                                    selected = showAddSubcatInput,
                                    onClick = { showAddSubcatInput = !showAddSubcatInput },
                                    showCheckmark = false,
                                    modifier = Modifier.testTag("quick_add_subcat_btn")
                                )
                            }

                            AnimatedVisibility(visible = showAddSubcatInput) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    ExpressiveTextField(
                                        value = newSubcatText,
                                        onValueChange = { newSubcatText = it.take(DailySubcategoryPresets.MAX_SUBCATEGORY_LENGTH) },
                                        placeholder = stringResource(R.string.quick_entry_add_subcategory_placeholder),
                                        modifier = Modifier.weight(1f)
                                    )
                                    ExpressiveButton(
                                        onClick = {
                                            val clean = DailySubcategoryPresets.normalizeSubcategory(newSubcatText)
                                            if (clean.isNotEmpty()) {
                                                onAddCustomSubcategory(selectedCategory, clean)
                                                selectedSubcategory = clean
                                                newSubcatText = ""
                                                showAddSubcatInput = false
                                            }
                                        },
                                        variant = ExpressiveButtonVariant.TONAL,
                                        size = ExpressiveButtonSize.SMALL
                                    ) {
                                        Text(stringResource(R.string.action_save))
                                    }
                                }
                            }

                            // 品項輸入框與歷史常用建議緊接分類正下方，選完分類立即可填寫或一鍵點選歷史品項
                            ExpressiveTextField(
                                value = title,
                                onValueChange = { title = it.take(120) },
                                placeholder = stringResource(R.string.quick_entry_title_placeholder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_entry_title_input")
                            )
                            if (categorySuggestions.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .testTag("quick_entry_suggestions_row"),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.quick_entry_suggestions_label),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    categorySuggestions.take(6).forEach { suggestion ->
                                        ExpressiveBadge(
                                            text = suggestion,
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            contentColor = MaterialTheme.colorScheme.onSurface,
                                            onClick = { title = suggestion }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    DailyQuickEntryMode.INCOME -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .testTag("quick_entry_income_category_row"),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.quick_entry_category_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                allIncomeCategories.forEach { catKey ->
                                    ExpressiveSelectChip(
                                        label = IncomeCategory.displayLabel(catKey, isEnglish),
                                        selected = IncomeCategory.isSameCategory(selectedIncomeCategory, catKey),
                                        onClick = { selectedIncomeCategory = catKey },
                                        modifier = Modifier.testTag("quick_inc_cat_$catKey")
                                    )
                                }
                            }

                            // 收入模式同步讓品項名稱輸入框緊接在分類列正下方
                            ExpressiveTextField(
                                value = title,
                                onValueChange = { title = it.take(120) },
                                placeholder = stringResource(R.string.quick_entry_title_placeholder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_entry_title_input")
                            )
                        }
                    }

                    DailyQuickEntryMode.TRANSFER -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (!isEditingTransfer) {
                                ExpressiveConnectedButtonGroup(
                                    items = TransferDirection.entries,
                                    selectedItem = transferDirection,
                                    onItemSelected = { dir ->
                                        transferDirection = dir
                                        if (dir != TransferDirection.INTERNAL &&
                                            externalEligibleAccounts.none { it.id == selectedAccountId }
                                        ) {
                                            externalEligibleAccounts.firstOrNull()?.let { first ->
                                                selectedAccountId = first.id
                                                selectedBankName = first.linkedBankName.trim()
                                            }
                                        }
                                    },
                                    labelProvider = { dir ->
                                        when (dir) {
                                            TransferDirection.INTERNAL -> stringResource(R.string.transfer_dir_internal)
                                            TransferDirection.EXTERNAL_OUT -> stringResource(R.string.transfer_dir_external_out)
                                            TransferDirection.EXTERNAL_IN -> stringResource(R.string.transfer_dir_external_in)
                                        }
                                    },
                                    tagProvider = { "transfer_dir_${it.name.lowercase()}" },
                                    size = ExpressiveButtonSize.EXTRA_SMALL,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = stringResource(
                                        when (transferDirection) {
                                            TransferDirection.INTERNAL -> R.string.transfer_dir_internal_hint
                                            TransferDirection.EXTERNAL_OUT -> R.string.transfer_dir_external_out_hint
                                            TransferDirection.EXTERNAL_IN -> R.string.transfer_dir_external_in_hint
                                        }
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            if (isEditingTransfer || transferDirection == TransferDirection.INTERNAL) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TransferAccountBox(
                                        label = stringResource(R.string.quick_entry_from_account),
                                        accounts = activeAccounts,
                                        selectedId = fromAccountId,
                                        balances = accountBalances,
                                        numFmt = numFmt,
                                        onSelect = { fromAccountId = it },
                                        modifier = Modifier.weight(1f)
                                    )
                                    ExpressiveIconButton(
                                        onClick = {
                                            val tmp = fromAccountId
                                            fromAccountId = toAccountId
                                            toAccountId = tmp
                                        },
                                        icon = Icons.Default.SwapHoriz,
                                        contentDescription = stringResource(R.string.quick_entry_swap_accounts_cd),
                                        style = ExpressiveIconButtonStyle.TONAL,
                                        modifier = Modifier.testTag("quick_transfer_swap_btn")
                                    )
                                    TransferAccountBox(
                                        label = stringResource(R.string.quick_entry_to_account),
                                        accounts = activeAccounts,
                                        selectedId = toAccountId,
                                        balances = accountBalances,
                                        numFmt = numFmt,
                                        onSelect = { toAccountId = it },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (transferSameAccount) {
                                    Text(
                                        text = stringResource(R.string.quick_entry_transfer_same_error),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                                // 內部轉帳手續費快捷列
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.quick_entry_transfer_fee),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    listOf("0", "15", "30").forEach { presetFee ->
                                        val isSel = (transferFeeText.ifBlank { "0" }) == presetFee
                                        ExpressiveSelectChip(
                                            label = "$$presetFee",
                                            selected = isSel,
                                            onClick = { transferFeeText = if (presetFee == "0") "" else presetFee },
                                            showCheckmark = false
                                        )
                                    }
                                    ExpressiveTextField(
                                        value = transferFeeText,
                                        onValueChange = { transferFeeText = it.filter { c -> c.isDigit() }.take(6) },
                                        placeholder = "0",
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            } else {
                                // 對外轉出／他人轉入：僅允許 BANK / E_WALLET 帳戶
                                if (externalEligibleAccounts.isEmpty()) {
                                    ExpressiveSurfacePanel(
                                        containerColor = MaterialTheme.colorScheme.errorContainer,
                                        shape = MaterialTheme.shapes.medium,
                                        contentPadding = PaddingValues(10.dp),
                                        modifier = Modifier.testTag("external_transfer_no_eligible_warning")
                                    ) {
                                        Text(
                                            text = stringResource(R.string.external_transfer_no_eligible_account),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (isExternalTransferIn) {
                                                    R.string.quick_entry_deposit_account_label
                                                } else {
                                                    R.string.quick_entry_from_account
                                                }
                                            ),
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        externalEligibleAccounts.forEach { acct ->
                                            ExpressiveSelectChip(
                                                label = acct.name,
                                                selected = selectedAccountId == acct.id,
                                                onClick = {
                                                    selectedAccountId = acct.id
                                                    selectedBankName = acct.linkedBankName.trim()
                                                },
                                                modifier = Modifier.testTag("ext_acct_${acct.id}")
                                            )
                                        }
                                    }
                                }

                                // 單列橫向捲動分類列（搭配前置「分類」標籤），比照上方帳戶列，避免 9 個分類佔據 3 行篇幅
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.quick_entry_category_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isExternalTransferOut) {
                                        allExpenseCategories.forEach { catKey ->
                                            ExpressiveSelectChip(
                                                label = dailyCategoryDisplayLabel(catKey, isEnglish),
                                                selected = DailyExpenseCategory.isSameCategory(selectedCategory, catKey),
                                                onClick = { selectedCategory = catKey },
                                                showCheckmark = true,
                                                modifier = Modifier.testTag("ext_exp_cat_$catKey")
                                            )
                                        }
                                    } else {
                                        allIncomeCategories.forEach { catKey ->
                                            ExpressiveSelectChip(
                                                label = IncomeCategory.displayLabel(catKey, isEnglish),
                                                selected = IncomeCategory.isSameCategory(selectedIncomeCategory, catKey),
                                                onClick = { selectedIncomeCategory = catKey },
                                                showCheckmark = true,
                                                modifier = Modifier.testTag("ext_inc_cat_$catKey")
                                            )
                                        }
                                    }
                                }

                                ExpressiveTextField(
                                    value = title,
                                    onValueChange = { title = it.take(120) },
                                    placeholder = stringResource(R.string.quick_entry_title_placeholder),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("external_transfer_title_input")
                                )

                                ExternalTransferDetailsSection(
                                    isInbound = isExternalTransferIn,
                                    counterpartyName = counterpartyName,
                                    onCounterpartyNameChange = { counterpartyName = it.take(60) },
                                    counterpartyBank = counterpartyBank,
                                    onCounterpartyBankChange = { counterpartyBank = it.take(60) },
                                    transferFeeText = transferFeeText,
                                    onTransferFeeChange = { transferFeeText = it.filter { c -> c.isDigit() }.take(6) },
                                    showFee = isExternalTransferOut
                                )
                            }
                        }
                    }
                }
            }

            // 3. 緊湊設定列：帳戶選擇（支出/收入）、日期、#標籤、發票徽章
            ExpressiveSurfacePanel(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                contentPadding = PaddingValues(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (mode != DailyQuickEntryMode.TRANSFER) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .testTag("quick_entry_account_row"),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(
                                    if (mode == DailyQuickEntryMode.INCOME) {
                                        R.string.quick_entry_deposit_account_label
                                    } else {
                                        R.string.quick_entry_account_label
                                    }
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            activeAccounts.forEach { acct ->
                                ExpressiveSelectChip(
                                    label = acct.name,
                                    selected = selectedAccountId == acct.id,
                                    onClick = {
                                        selectedAccountId = acct.id
                                        selectedBankName = acct.linkedBankName.trim()
                                        if (!isEditingExpense) {
                                            selectedBillingCycle = null
                                        }
                                    },
                                    modifier = Modifier.testTag("quick_acct_${acct.id}")
                                )
                            }
                            if (mode == DailyQuickEntryMode.EXPENSE && !hasGenericUnlinkedCard) {
                                ExpressiveSelectChip(
                                    label = stringResource(R.string.quick_entry_unlinked_card_option),
                                    selected = selectedAccountId == UNLINKED_CREDIT_CARD_SENTINEL,
                                    onClick = {
                                        val prevAcct = activeAccounts.firstOrNull { it.id == selectedAccountId }
                                        selectedAccountId = UNLINKED_CREDIT_CARD_SENTINEL
                                        if (prevAcct?.type == BookkeepingAccountType.CREDIT_CARD &&
                                            prevAcct.linkedBankName.isNotBlank()
                                        ) {
                                            selectedBankName = ""
                                        }
                                        if (!isEditingExpense) {
                                            selectedBillingCycle = null
                                        }
                                    },
                                    modifier = Modifier.testTag("quick_acct_unlinked_card")
                                )
                            }
                        }

                        val isUnlinkedCreditCardSelected = mode == DailyQuickEntryMode.EXPENSE &&
                            selectedAccountId == UNLINKED_CREDIT_CARD_SENTINEL
                        val selectedAccount = if (isUnlinkedCreditCardSelected) {
                            null
                        } else {
                            activeAccounts.firstOrNull { it.id == selectedAccountId }
                        }
                        val isLockedBankCard = mode == DailyQuickEntryMode.EXPENSE &&
                            selectedAccount?.type == BookkeepingAccountType.CREDIT_CARD &&
                            selectedAccount.linkedBankName.isNotBlank()

                        // 已綁定銀行的信用卡：直接鎖定發卡銀行，避免跨行錯配
                        if (isLockedBankCard) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_entry_bank_row"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.quick_entry_bank_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                ExpressiveBadge(
                                    text = selectedAccount.linkedBankName.trim(),
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.testTag("quick_entry_bank_locked_badge")
                                )
                                Text(
                                    text = stringResource(R.string.quick_entry_bank_locked_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // 未關聯信用卡（或舊資料解除跨行錯配）：顯示柔和提示與一鍵建立新卡入口
                        if (isUnlinkedCreditCardSelected) {
                            ExpressiveSurfacePanel(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                shape = MaterialTheme.shapes.medium,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_entry_unlinked_card_banner")
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = when {
                                            selectedBankName.isNotBlank() && wasLegacyBankMismatch ->
                                                stringResource(
                                                    R.string.quick_entry_unlinked_card_mismatch_banner,
                                                    selectedBankName.trim()
                                                )
                                            selectedBankName.isNotBlank() ->
                                                stringResource(
                                                    R.string.quick_entry_unlinked_card_banner_with_bank,
                                                    selectedBankName.trim()
                                                )
                                            else -> stringResource(R.string.quick_entry_unlinked_card_no_bank_hint)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    if (selectedBankName.isNotBlank() && onQuickCreateCreditCard != null) {
                                        val suggestedCardName = StatementReconciliationEngine
                                            .suggestCardAccountName(selectedBankName.trim(), isEnglish)
                                        ExpressiveButton(
                                            onClick = { onQuickCreateCreditCard(selectedBankName.trim()) },
                                            variant = ExpressiveButtonVariant.TONAL,
                                            size = ExpressiveButtonSize.EXTRA_SMALL,
                                            hasStartIcon = true,
                                            modifier = Modifier.testTag("quick_entry_create_card_btn")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = stringResource(
                                                    R.string.quick_entry_create_card_action_fmt,
                                                    suggestedCardName
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // 若選定未關聯信用卡、通用未綁銀行信用卡、行動支付或銀行活存帳戶記支出，顯示「關聯銀行」快選列
                        val showBankQuickPick = mode == DailyQuickEntryMode.EXPENSE && !isLockedBankCard && (
                            isUnlinkedCreditCardSelected ||
                                selectedAccount?.type == BookkeepingAccountType.CREDIT_CARD ||
                                selectedAccount?.type == BookkeepingAccountType.E_WALLET ||
                                selectedAccount?.type == BookkeepingAccountType.BANK
                            )
                        if (showBankQuickPick) {
                            val defaultAccountBank = selectedAccount?.linkedBankName?.trim().orEmpty()
                            val editingInitialBank = editingExpense?.bankName?.trim().orEmpty()
                            // 維持快選銀行順序固定：僅依帳戶預設銀行、編輯原始銀行、既有銀行與常見清單排列，
                            // 點擊切換銀行時不會把該晶片移至第一位，原地顯示勾號與選中樣式。
                            val quickBankOptions = remember(existingBanks, editingInitialBank, selectedAccount) {
                                (
                                    listOfNotNull(
                                        defaultAccountBank.takeIf { it.isNotBlank() },
                                        editingInitialBank.takeIf { it.isNotBlank() }
                                    ) +
                                        existingBanks +
                                        AccountBalanceEngine.DEFAULT_TW_BANKS
                                    )
                                    .map { it.trim() }
                                    .filter { it.isNotEmpty() }
                                    .distinctBy {
                                        StatementReconciliationEngine
                                            .normalizeBankKey(it)
                                            .ifBlank { it.lowercase() }
                                    }
                                    .take(10)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .testTag("quick_entry_bank_row"),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.quick_entry_bank_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                quickBankOptions.forEach { bank ->
                                    val isSel = selectedBankName.isNotBlank() &&
                                        StatementReconciliationEngine.isSameBank(selectedBankName, bank)
                                    ExpressiveSelectChip(
                                        label = bank,
                                        selected = isSel,
                                        onClick = {
                                            if (isUnlinkedCreditCardSelected && !isSel) {
                                                // 若點選的銀行已有對應信用卡帳戶，自動切換過去並鎖定銀行，避免同銀行重複未關聯
                                                val matchedCard = AccountBalanceEngine
                                                    .findMatchingCreditCardAccount(bank, activeAccounts)
                                                if (matchedCard != null) {
                                                    selectedAccountId = matchedCard.id
                                                    selectedBankName = matchedCard.linkedBankName.trim().ifBlank { bank }
                                                    return@ExpressiveSelectChip
                                                }
                                            }
                                            // 若帳戶有預設銀行，點已選晶片退回預設銀行；無預設才清空，避免 UI 與儲存邏輯不一致
                                            selectedBankName = if (isSel) defaultAccountBank else bank
                                        },
                                        showCheckmark = true,
                                        modifier = Modifier.testTag("quick_bank_$bank")
                                    )
                                }
                            }
                        }

                        // 若選定信用卡帳戶（或未關聯刷卡）記支出，支援調整歸屬帳單期別與已繳清開關
                        if (mode == DailyQuickEntryMode.EXPENSE && (
                                selectedAccount?.type == BookkeepingAccountType.CREDIT_CARD ||
                                    isUnlinkedCreditCardSelected
                                )
                        ) {
                            val effectiveBankForCycle = selectedBankName.trim()
                                .ifBlank { selectedAccount?.linkedBankName?.trim().orEmpty() }
                            val matchedBankSetting = remember(effectiveBankForCycle, bankSettings) {
                                if (effectiveBankForCycle.isBlank()) {
                                    null
                                } else {
                                    io.github.bojiunwang.dreambar.domain.engine.StatementReconciliationEngine
                                        .matchExistingBank(effectiveBankForCycle, bankSettings)
                                }
                            }
                            val parsedEntryDate = remember(entryDate) {
                                DailyExpenseEngine.parseLocalDate(entryDate) ?: LocalDate.now()
                            }
                            val autoCycleYm = remember(matchedBankSetting, parsedEntryDate) {
                                if (matchedBankSetting != null) {
                                    io.github.bojiunwang.dreambar.domain.engine.FinancialSummaryCalculator
                                        .resolveBillingCycleForExpenseDate(
                                            closingDay = matchedBankSetting.statementClosingDay,
                                            paymentDueDay = matchedBankSetting.paymentDueDay,
                                            expenseDate = parsedEntryDate
                                        ).closingYearMonth
                                } else {
                                    java.time.YearMonth.from(parsedEntryDate)
                                }
                            }
                            val autoCycleStr = autoCycleYm.toString()
                            val nextCycleStr = autoCycleYm.plusMonths(1).toString()
                            val prevCycleStr = autoCycleYm.minusMonths(1).toString()

                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .testTag("quick_entry_billing_cycle_row"),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.daily_billing_cycle_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    ExpressiveSelectChip(
                                        label = stringResource(R.string.daily_billing_cycle_auto_fmt, autoCycleStr),
                                        selected = selectedBillingCycle.isNullOrBlank() || selectedBillingCycle == autoCycleStr,
                                        onClick = { selectedBillingCycle = null },
                                        showCheckmark = true,
                                        modifier = Modifier.testTag("quick_billing_cycle_auto")
                                    )
                                    ExpressiveSelectChip(
                                        label = stringResource(R.string.daily_billing_cycle_next_fmt, nextCycleStr),
                                        selected = selectedBillingCycle == nextCycleStr,
                                        onClick = {
                                            selectedBillingCycle = if (selectedBillingCycle == nextCycleStr) null else nextCycleStr
                                        },
                                        showCheckmark = true,
                                        modifier = Modifier.testTag("quick_billing_cycle_next")
                                    )
                                    ExpressiveSelectChip(
                                        label = stringResource(R.string.daily_billing_cycle_prev_fmt, prevCycleStr),
                                        selected = selectedBillingCycle == prevCycleStr,
                                        onClick = {
                                            selectedBillingCycle = if (selectedBillingCycle == prevCycleStr) null else prevCycleStr
                                        },
                                        showCheckmark = true,
                                        modifier = Modifier.testTag("quick_billing_cycle_prev")
                                    )
                                    val customCycle = selectedBillingCycle?.takeIf {
                                        it.isNotBlank() && it != autoCycleStr && it != nextCycleStr && it != prevCycleStr
                                    }
                                    if (customCycle != null) {
                                        ExpressiveSelectChip(
                                            label = stringResource(R.string.daily_billing_cycle_custom_fmt, customCycle),
                                            selected = true,
                                            onClick = { selectedBillingCycle = null },
                                            showCheckmark = true,
                                            modifier = Modifier.testTag("quick_billing_cycle_custom")
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.daily_billing_cycle_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            ExpressiveSwitchRow(
                                title = stringResource(R.string.quick_entry_card_bill_settled),
                                subtitle = stringResource(R.string.quick_entry_card_bill_settled_sub),
                                checked = cardBillSettled,
                                onCheckedChange = { cardBillSettled = it },
                                switchModifier = Modifier.testTag("quick_entry_card_bill_settled_switch"),
                                modifier = Modifier.testTag("quick_entry_card_bill_settled_row")
                            )
                        }

                        // 在支出／收入模式且選定活存或行動支付時，提供可折疊的對外轉帳對象／手續費區塊
                        val supportsExternalToggle = selectedAccount?.type == BookkeepingAccountType.BANK ||
                            selectedAccount?.type == BookkeepingAccountType.E_WALLET
                        if (supportsExternalToggle) {
                            ExpressiveSelectChip(
                                label = stringResource(
                                    if (mode == DailyQuickEntryMode.INCOME) {
                                        R.string.external_transfer_in_toggle
                                    } else {
                                        R.string.external_transfer_toggle
                                    }
                                ),
                                selected = showExternalDetails,
                                onClick = { showExternalDetails = !showExternalDetails },
                                showCheckmark = true,
                                modifier = Modifier.testTag("quick_entry_external_toggle")
                            )
                            AnimatedVisibility(visible = showExternalDetails) {
                                ExternalTransferDetailsSection(
                                    isInbound = mode == DailyQuickEntryMode.INCOME,
                                    counterpartyName = counterpartyName,
                                    onCounterpartyNameChange = { counterpartyName = it.take(60) },
                                    counterpartyBank = counterpartyBank,
                                    onCounterpartyBankChange = { counterpartyBank = it.take(60) },
                                    transferFeeText = transferFeeText,
                                    onTransferFeeChange = { transferFeeText = it.filter { c -> c.isDigit() }.take(6) },
                                    showFee = mode == DailyQuickEntryMode.EXPENSE && !isRebateCredit
                                )
                            }
                        }
                        // 顯眼獨立折抵區塊：整筆負數折抵／退款開關 + 正數消費「本筆折抵金額」輸入
                        if (mode == DailyQuickEntryMode.EXPENSE) {
                            ExpressiveSwitchRow(
                                title = stringResource(R.string.daily_entry_rebate_toggle),
                                subtitle = stringResource(R.string.daily_entry_rebate_switch_sub),
                                checked = isRebateCredit,
                                onCheckedChange = { checked ->
                                    isRebateCredit = checked
                                    if (checked) {
                                        itemRebateText = ""
                                        showItemRebateInput = false
                                    }
                                },
                                switchModifier = Modifier.testTag("quick_entry_rebate_toggle"),
                                modifier = Modifier.testTag("quick_entry_rebate_row")
                            )
                            if (!isRebateCredit) {
                                ExpressiveSelectChip(
                                    label = if (parsedItemRebate > 0L) {
                                        stringResource(
                                            R.string.quick_entry_item_rebate_active_fmt,
                                            numFmt.format(parsedItemRebate)
                                        )
                                    } else {
                                        stringResource(R.string.quick_entry_item_rebate_toggle)
                                    },
                                    selected = showItemRebateInput || parsedItemRebate > 0L,
                                    onClick = { showItemRebateInput = !showItemRebateInput },
                                    showCheckmark = true,
                                    modifier = Modifier.testTag("quick_entry_item_rebate_toggle")
                                )
                                AnimatedVisibility(visible = showItemRebateInput) {
                                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        ExpressiveTextField(
                                            value = itemRebateText,
                                            onValueChange = { raw ->
                                                itemRebateText = raw.filter { it.isDigit() }.take(9)
                                            },
                                            label = stringResource(R.string.quick_entry_item_rebate_input_label),
                                            placeholder = "0",
                                            leadingIcon = {
                                                Text(
                                                    text = stringResource(R.string.daily_entry_rebate_amount_prefix),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.semanticColors.paidOff
                                                )
                                            },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            isError = isItemRebateInvalid,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("quick_entry_item_rebate_input")
                                        )
                                        if (parsedItemRebate > 0L && calcState.evaluatedAmount > 0L) {
                                            if (isItemRebateInvalid) {
                                                Text(
                                                    text = stringResource(R.string.quick_entry_item_rebate_invalid_hint),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.testTag("quick_entry_item_rebate_error")
                                                )
                                            } else {
                                                val netAmount = calcState.evaluatedAmount - parsedItemRebate
                                                Text(
                                                    text = stringResource(
                                                        R.string.quick_entry_item_rebate_preview_fmt,
                                                        numFmt.format(calcState.evaluatedAmount),
                                                        numFmt.format(parsedItemRebate),
                                                        numFmt.format(netAmount)
                                                    ),
                                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                                    color = MaterialTheme.semanticColors.paidOff,
                                                    modifier = Modifier.testTag("quick_entry_item_rebate_preview")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (mode == DailyQuickEntryMode.INCOME &&
                        editingIncome?.isFixedMonthly == true &&
                        !editingFixedIncomeCycle.isNullOrBlank()
                    ) {
                        val cycleYm = DailyExpenseEngine.parseYearMonth(editingFixedIncomeCycle)
                        val baseDay = (defaultFixedIncomeDay
                            ?: DailyExpenseEngine.parseLocalDate(editingIncome.receivedDate)?.dayOfMonth
                            ?: 1).coerceIn(1, 31)
                        val defaultDateIso = cycleYm?.let {
                            DailyExpenseEngine.effectiveDayDate(it, baseDay).toString()
                        }
                        ExpressiveSurfacePanel(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            shape = MaterialTheme.shapes.medium,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_entry_fixed_income_date_banner")
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = stringResource(
                                        R.string.quick_entry_fixed_income_date_banner_fmt,
                                        editingFixedIncomeCycle,
                                        baseDay
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                if (defaultDateIso != null && entryDate != defaultDateIso) {
                                    ExpressiveButton(
                                        onClick = { entryDate = defaultDateIso },
                                        variant = ExpressiveButtonVariant.TONAL,
                                        size = ExpressiveButtonSize.EXTRA_SMALL,
                                        modifier = Modifier.testTag("quick_entry_reset_fixed_date_btn")
                                    ) {
                                        Text(
                                            text = stringResource(
                                                R.string.quick_entry_reset_fixed_date_fmt,
                                                defaultDateIso
                                            ),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 日期快選 + #標籤開關 + 發票號碼徽章
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ExpressiveSelectChip(
                            label = stringResource(R.string.daily_date_today),
                            selected = entryDate == todayStr,
                            onClick = { entryDate = todayStr },
                            showCheckmark = false
                        )
                        ExpressiveSelectChip(
                            label = stringResource(R.string.daily_date_yesterday),
                            selected = entryDate == yesterdayStr,
                            onClick = { entryDate = yesterdayStr },
                            showCheckmark = false
                        )
                        ExpressiveBadge(
                            text = entryDate,
                            leadingIcon = Icons.Default.CalendarMonth,
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            onClick = { showDatePicker = true },
                            modifier = Modifier.testTag("quick_entry_date_btn")
                        )
                        if (mode != DailyQuickEntryMode.INCOME) {
                            ExpressiveBadge(
                                text = if (selectedTags.isEmpty()) {
                                    stringResource(R.string.quick_entry_tags_label)
                                } else {
                                    selectedTags.first() + if (selectedTags.size > 1) " +${selectedTags.size - 1}" else ""
                                },
                                leadingIcon = Icons.Default.Tag,
                                containerColor = if (selectedTags.isNotEmpty()) {
                                    MaterialTheme.colorScheme.tertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                contentColor = if (selectedTags.isNotEmpty()) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                onClick = { showTagPanel = !showTagPanel },
                                modifier = Modifier.testTag("quick_entry_tag_toggle")
                            )
                        }
                        if (invoiceNumber.isNotBlank() && mode == DailyQuickEntryMode.EXPENSE) {
                            ExpressiveBadge(
                                text = stringResource(R.string.bookkeeping_invoice_badge_fmt, invoiceNumber),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }

                    // 展開 #標籤選取與新增列
                    AnimatedVisibility(visible = showTagPanel && mode != DailyQuickEntryMode.INCOME) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                suggestedTags.forEach { tag ->
                                    val isSel = selectedTags.any { it.equals(tag, ignoreCase = true) }
                                    ExpressiveSelectChip(
                                        label = "#$tag",
                                        selected = isSel,
                                        onClick = {
                                            selectedTags = if (isSel) {
                                                selectedTags.filterNot { it.equals(tag, ignoreCase = true) }
                                            } else {
                                                DailyTagNormalizer.normalizeTags(selectedTags + tag)
                                            }
                                        },
                                        showCheckmark = false
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExpressiveTextField(
                                    value = newTagText,
                                    onValueChange = { newTagText = it.take(DailyTagNormalizer.MAX_TAG_LENGTH) },
                                    placeholder = stringResource(R.string.quick_entry_add_tag_placeholder),
                                    modifier = Modifier.weight(1f)
                                )
                                ExpressiveButton(
                                    onClick = {
                                        val clean = DailyTagNormalizer.normalizeTag(newTagText)
                                        if (clean.isNotEmpty()) {
                                            selectedTags = DailyTagNormalizer.normalizeTags(selectedTags + clean)
                                            newTagText = ""
                                        }
                                    },
                                    variant = ExpressiveButtonVariant.TONAL,
                                    size = ExpressiveButtonSize.SMALL
                                ) {
                                    Text(stringResource(R.string.action_add))
                                }
                            }
                        }
                    }

                    // 全模式備註輸入框（支出／收入／轉帳統一置於表單下方，支出模式會自動保留單筆折抵摘要）
                    ExpressiveTextField(
                        value = notes,
                        onValueChange = { notes = it.take(500) },
                        label = stringResource(R.string.quick_entry_notes_placeholder),
                        placeholder = stringResource(R.string.quick_entry_notes_hint),
                        singleLine = false,
                        minLines = 1,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_entry_notes_input")
                    )
                }
            }
        }

        // 4. 固定停駐於底部的預設收合計算機金額條；與系統軟鍵盤互斥，避免擠壓輸入框
        val imeVisible = WindowInsets.isImeVisible
        val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
        LaunchedEffect(imeVisible) {
            if (imeVisible) {
                isKeypadExpanded = false
            }
        }
        if (!imeVisible) {
            DailyQuickCalculatorKeypad(
                state = calcState,
                accentColor = accentColor,
                canSave = canSave,
                showSaveAndContinue = !isEditing,
                expanded = isKeypadExpanded,
                onToggleExpanded = { isKeypadExpanded = !isKeypadExpanded },
                onDigit = { calcState = QuickCalculatorEngine.appendDigits(calcState, it) },
                onOperator = { calcState = QuickCalculatorEngine.appendOperator(calcState, it) },
                onBackspace = { calcState = QuickCalculatorEngine.backspace(calcState) },
                onClear = { calcState = QuickCalculatorEngine.clear() },
                onEvaluate = { calcState = QuickCalculatorEngine.evaluateAndCommit(calcState) },
                onSaveAndContinue = { submit(continueAdding = true) },
                onSaveDone = { submit(continueAdding = false) },
                amountPrefix = if (mode == DailyQuickEntryMode.EXPENSE && isRebateCredit) {
                    stringResource(R.string.daily_entry_rebate_amount_prefix)
                } else {
                    "NT$"
                }
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .imePadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExpressiveButton(
                    onClick = {
                        focusManager.clearFocus()
                        isKeypadExpanded = true
                    },
                    variant = ExpressiveButtonVariant.TONAL,
                    size = ExpressiveButtonSize.SMALL,
                    modifier = Modifier.testTag("quick_entry_show_keypad_btn")
                ) {
                    Text(stringResource(R.string.quick_entry_show_keypad))
                }
                ExpressiveButton(
                    onClick = { submit(continueAdding = false) },
                    enabled = canSave,
                    variant = ExpressiveButtonVariant.FILLED,
                    size = ExpressiveButtonSize.SMALL
                ) {
                    Text(stringResource(R.string.quick_entry_save_done))
                }
            }
        }
    }

    if (showDeleteConfirm) {
        ExpressiveConfirmDialog(
            title = stringResource(R.string.bookkeeping_swipe_delete_cd),
            message = stringResource(R.string.quick_entry_delete_confirm_message),
            confirmText = stringResource(R.string.action_remove),
            cancelText = stringResource(R.string.ledger_cancel),
            isDestructive = true,
            dialogTestTag = "quick_entry_delete_confirm_dialog",
            confirmTestTag = "quick_entry_delete_confirm_btn",
            cancelTestTag = "quick_entry_delete_cancel_btn",
            onDismiss = { showDeleteConfirm = false },
            onConfirm = {
                showDeleteConfirm = false
                when {
                    editingExpense != null -> onDeleteExpense?.invoke(editingExpense)
                    editingTransfer != null -> onDeleteTransfer?.invoke(editingTransfer)
                    editingIncome != null -> onDeleteIncome?.invoke(editingIncome)
                }
            }
        )
    }

    if (showDatePicker) {
        val initialMillis = remember(entryDate) {
            (DailyExpenseEngine.parseLocalDate(entryDate) ?: LocalDate.now())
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
                            entryDate = picked.format(DateTimeFormatter.ISO_LOCAL_DATE)
                        }
                        showDatePicker = false
                    },
                    variant = ExpressiveButtonVariant.TEXT
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                ExpressiveButton(
                    onClick = { showDatePicker = false },
                    variant = ExpressiveButtonVariant.TEXT
                ) { Text(stringResource(R.string.action_cancel)) }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

/**
 * 可複用的對外轉帳對象、對方銀行與跨行手續費填寫區塊（全部選填）。
 * 支出／轉出模式顯示「收款對象／對方銀行／手續費」；收入／轉入模式顯示「匯款來源／來源銀行」。
 */
@Composable
private fun ExternalTransferDetailsSection(
    isInbound: Boolean,
    counterpartyName: String,
    onCounterpartyNameChange: (String) -> Unit,
    counterpartyBank: String,
    onCounterpartyBankChange: (String) -> Unit,
    transferFeeText: String,
    onTransferFeeChange: (String) -> Unit,
    showFee: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("external_transfer_details_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ExpressiveTextField(
            value = counterpartyName,
            onValueChange = onCounterpartyNameChange,
            label = stringResource(
                if (isInbound) R.string.external_transfer_sender_name else R.string.external_transfer_recipient_name
            ),
            placeholder = stringResource(
                if (isInbound) {
                    R.string.external_transfer_sender_name_placeholder
                } else {
                    R.string.external_transfer_recipient_name_placeholder
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("external_counterparty_name_input")
        )
        ExpressiveTextField(
            value = counterpartyBank,
            onValueChange = onCounterpartyBankChange,
            label = stringResource(
                if (isInbound) R.string.external_transfer_sender_bank else R.string.external_transfer_recipient_bank
            ),
            placeholder = stringResource(
                if (isInbound) {
                    R.string.external_transfer_sender_bank_placeholder
                } else {
                    R.string.external_transfer_recipient_bank_placeholder
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("external_counterparty_bank_input")
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AccountBalanceEngine.DEFAULT_TW_BANKS.take(8).forEach { bank ->
                ExpressiveSelectChip(
                    label = bank,
                    selected = counterpartyBank.trim().equals(bank, ignoreCase = true),
                    onClick = {
                        onCounterpartyBankChange(
                            if (counterpartyBank.trim().equals(bank, ignoreCase = true)) "" else bank
                        )
                    },
                    showCheckmark = false
                )
            }
        }
        if (showFee) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(R.string.quick_entry_transfer_fee),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                listOf("0", "15", "30").forEach { presetFee ->
                    val isSel = (transferFeeText.ifBlank { "0" }) == presetFee
                    ExpressiveSelectChip(
                        label = "$$presetFee",
                        selected = isSel,
                        onClick = { onTransferFeeChange(if (presetFee == "0") "" else presetFee) },
                        showCheckmark = false
                    )
                }
                ExpressiveTextField(
                    value = transferFeeText,
                    onValueChange = onTransferFeeChange,
                    placeholder = "0",
                    modifier = Modifier
                        .weight(1f)
                        .testTag("external_transfer_fee_input")
                )
            }
        }
    }
}

@Composable
private fun TransferAccountBox(
    label: String,
    accounts: List<BookkeepingAccount>,
    selectedId: String,
    balances: Map<String, Long>,
    numFmt: NumberFormat,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val selected = accounts.firstOrNull { it.id == selectedId } ?: accounts.first()
    val balance = balances[selected.id] ?: selected.initialBalance
    ExpressiveSurfacePanel(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        contentPadding = PaddingValues(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            accounts.forEach { acct ->
                ExpressiveSelectChip(
                    label = acct.name,
                    selected = acct.id == selected.id,
                    onClick = { onSelect(acct.id) },
                    showCheckmark = false
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = "NT$${numFmt.format(balance)}",
            style = MaterialTheme.typography.labelMedium.tabular(),
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Preview(name = "QuickEntry EN", locale = "en", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickEntryPreviewEn() {
    InstallmentLedgerTheme {
        val sampleAccounts = listOf(
            BookkeepingAccount(
                id = "acct-card",
                name = "CUBE Card",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "Cathay United"
            ),
            BookkeepingAccount(
                id = "acct-cash",
                name = "Cash",
                type = BookkeepingAccountType.CASH
            )
        )
        DailyQuickEntryContent(
            initialMode = DailyQuickEntryMode.EXPENSE,
            initialDateIso = "2026-12-27",
            editingExpense = null,
            editingTransfer = null,
            prefilledInvoice = null,
            accounts = sampleAccounts,
            accountBalances = emptyMap(),
            lastAccountId = "acct-card",
            customExpenseCategories = emptyList(),
            customSubcategories = emptyMap(),
            customIncomeCategories = emptyList(),
            recentItemSuggestionsByCategory = mapOf(
                DailyExpenseCategory.FOOD.name to listOf("Ramen", "Coffee", "Bento")
            ),
            allUsedTags = listOf("Travel", "Reimburse"),
            existingBanks = listOf("Cathay United", "E.SUN Bank", "CTBC Bank"),
            bankSettings = listOf(
                io.github.bojiunwang.dreambar.domain.model.BankSetting(
                    id = "b-cathay",
                    bankName = "Cathay United",
                    statementClosingDay = 21,
                    paymentDueDay = 6
                )
            ),
            isEnglish = true,
            onScanInvoiceClick = {},
            onAddCustomSubcategory = { _, _ -> },
            onSaveExpense = { _, _, _ -> },
            onSaveIncome = { _, _, _ -> },
            onSaveTransfer = { _, _, _ -> },
            onDismiss = {}
        )
    }
}

@Preview(name = "QuickEntry ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickEntryPreviewZh() {
    InstallmentLedgerTheme {
        val sampleAccounts = listOf(
            BookkeepingAccount(
                id = "acct-card",
                name = "U Bear 卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "玉山銀行"
            ),
            BookkeepingAccount(
                id = "acct-cash",
                name = "現金",
                type = BookkeepingAccountType.CASH
            )
        )
        DailyQuickEntryContent(
            initialMode = DailyQuickEntryMode.EXPENSE,
            initialDateIso = "2026-12-27",
            editingExpense = null,
            editingTransfer = null,
            prefilledInvoice = null,
            accounts = sampleAccounts,
            accountBalances = emptyMap(),
            lastAccountId = "acct-card",
            customExpenseCategories = emptyList(),
            customSubcategories = emptyMap(),
            customIncomeCategories = emptyList(),
            recentItemSuggestionsByCategory = mapOf(
                DailyExpenseCategory.FOOD.name to listOf("燒肉時光", "麥當勞", "星巴克")
            ),
            allUsedTags = listOf("旅遊", "公司報帳"),
            existingBanks = listOf("國泰世華", "玉山銀行", "中國信託"),
            bankSettings = listOf(
                io.github.bojiunwang.dreambar.domain.model.BankSetting(
                    id = "b-esun",
                    bankName = "玉山銀行",
                    statementClosingDay = 21,
                    paymentDueDay = 6
                )
            ),
            isEnglish = false,
            onScanInvoiceClick = {},
            onAddCustomSubcategory = { _, _ -> },
            onSaveExpense = { _, _, _ -> },
            onSaveIncome = { _, _, _ -> },
            onSaveTransfer = { _, _, _ -> },
            onDismiss = {}
        )
    }
}

@Preview(name = "ExternalTransfer ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickEntryExternalTransferPreviewZh() {
    InstallmentLedgerTheme {
        val sampleAccounts = listOf(
            BookkeepingAccount(
                id = "acct-bank",
                name = "玉山活存",
                type = BookkeepingAccountType.BANK,
                linkedBankName = "玉山銀行"
            ),
            BookkeepingAccount(
                id = "acct-wallet",
                name = "LINE Pay",
                type = BookkeepingAccountType.E_WALLET,
                linkedBankName = "台新銀行"
            )
        )
        DailyQuickEntryContent(
            initialMode = DailyQuickEntryMode.TRANSFER,
            initialDateIso = "2026-12-30",
            editingExpense = null,
            editingTransfer = null,
            initialTransferDirection = TransferDirection.EXTERNAL_OUT,
            prefilledInvoice = null,
            accounts = sampleAccounts,
            accountBalances = mapOf("acct-bank" to 52_000L, "acct-wallet" to 1_200L),
            lastAccountId = "acct-bank",
            customExpenseCategories = emptyList(),
            customSubcategories = emptyMap(),
            customIncomeCategories = emptyList(),
            recentItemSuggestionsByCategory = emptyMap(),
            allUsedTags = emptyList(),
            existingBanks = listOf("國泰世華", "玉山銀行", "台新銀行"),
            isEnglish = false,
            onScanInvoiceClick = {},
            onAddCustomSubcategory = { _, _ -> },
            onSaveExpense = { _, _, _ -> },
            onSaveIncome = { _, _, _ -> },
            onSaveTransfer = { _, _, _ -> },
            onDismiss = {}
        )
    }
}

@Preview(name = "ExternalTransfer EN", locale = "en", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickEntryExternalTransferPreviewEn() {
    InstallmentLedgerTheme {
        val sampleAccounts = listOf(
            BookkeepingAccount(
                id = "acct-bank",
                name = "E.SUN Bank",
                type = BookkeepingAccountType.BANK,
                linkedBankName = "E.SUN Bank"
            ),
            BookkeepingAccount(
                id = "acct-wallet",
                name = "LINE Pay",
                type = BookkeepingAccountType.E_WALLET,
                linkedBankName = "Taishin Bank"
            )
        )
        DailyQuickEntryContent(
            initialMode = DailyQuickEntryMode.TRANSFER,
            initialDateIso = "2026-12-30",
            editingExpense = null,
            editingTransfer = null,
            initialTransferDirection = TransferDirection.EXTERNAL_OUT,
            prefilledInvoice = null,
            accounts = sampleAccounts,
            accountBalances = mapOf("acct-bank" to 52_000L, "acct-wallet" to 1_200L),
            lastAccountId = "acct-bank",
            customExpenseCategories = emptyList(),
            customSubcategories = emptyMap(),
            customIncomeCategories = emptyList(),
            recentItemSuggestionsByCategory = emptyMap(),
            allUsedTags = emptyList(),
            existingBanks = listOf("Cathay United", "E.SUN Bank", "Taishin Bank"),
            isEnglish = true,
            onScanInvoiceClick = {},
            onAddCustomSubcategory = { _, _ -> },
            onSaveExpense = { _, _, _ -> },
            onSaveIncome = { _, _, _ -> },
            onSaveTransfer = { _, _, _ -> },
            onDismiss = {}
        )
    }
}

@Preview(name = "QuickEntry LockedCard Rebate ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickEntryLockedCardRebatePreviewZh() {
    InstallmentLedgerTheme {
        val sampleAccounts = listOf(
            BookkeepingAccount(
                id = "acct-cash",
                name = "現金錢包",
                type = BookkeepingAccountType.CASH
            ),
            BookkeepingAccount(
                id = "acct-ctbc",
                name = "中信信用卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "中國信託"
            )
        )
        val editing = DailyExpense(
            id = "prev-rebate-1",
            title = "咖啡",
            amount = 35L,
            category = "FOOD",
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "中國信託",
            accountId = "acct-ctbc",
            expenseDate = "2026-12-10",
            notes = "原額 NT$45 · 折抵 -NT$10"
        )
        DailyQuickEntryContent(
            initialMode = DailyQuickEntryMode.EXPENSE,
            initialDateIso = "2026-12-10",
            editingExpense = editing,
            editingTransfer = null,
            prefilledInvoice = null,
            accounts = sampleAccounts,
            accountBalances = emptyMap(),
            lastAccountId = "acct-ctbc",
            customExpenseCategories = emptyList(),
            customSubcategories = emptyMap(),
            customIncomeCategories = emptyList(),
            recentItemSuggestionsByCategory = emptyMap(),
            allUsedTags = emptyList(),
            existingBanks = listOf("中國信託", "台新銀行"),
            isEnglish = false,
            onScanInvoiceClick = {},
            onAddCustomSubcategory = { _, _ -> },
            onSaveExpense = { _, _, _ -> },
            onSaveIncome = { _, _, _ -> },
            onSaveTransfer = { _, _, _ -> },
            onQuickCreateCreditCard = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "QuickEntry Mismatch Unlinked EN", locale = "en", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickEntryMismatchUnlinkedPreviewEn() {
    InstallmentLedgerTheme {
        val sampleAccounts = listOf(
            BookkeepingAccount(
                id = "acct-cash",
                name = "Cash Wallet",
                type = BookkeepingAccountType.CASH
            ),
            BookkeepingAccount(
                id = "acct-ctbc",
                name = "CTBC Card",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "CTBC Bank"
            )
        )
        val editing = DailyExpense(
            id = "prev-mismatch-1",
            title = "Metro Ride",
            amount = 45L,
            category = "TRANSPORT",
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "Taishin Bank",
            accountId = "acct-ctbc",
            expenseDate = "2026-12-10"
        )
        DailyQuickEntryContent(
            initialMode = DailyQuickEntryMode.EXPENSE,
            initialDateIso = "2026-12-10",
            editingExpense = editing,
            editingTransfer = null,
            prefilledInvoice = null,
            accounts = sampleAccounts,
            accountBalances = emptyMap(),
            lastAccountId = "acct-ctbc",
            customExpenseCategories = emptyList(),
            customSubcategories = emptyMap(),
            customIncomeCategories = emptyList(),
            recentItemSuggestionsByCategory = emptyMap(),
            allUsedTags = emptyList(),
            existingBanks = listOf("CTBC Bank", "Taishin Bank"),
            isEnglish = true,
            onScanInvoiceClick = {},
            onAddCustomSubcategory = { _, _ -> },
            onSaveExpense = { _, _, _ -> },
            onSaveIncome = { _, _, _ -> },
            onSaveTransfer = { _, _, _ -> },
            onQuickCreateCreditCard = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "QuickEntry Mismatch Unlinked ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickEntryMismatchUnlinkedPreviewZh() {
    InstallmentLedgerTheme {
        val sampleAccounts = listOf(
            BookkeepingAccount(
                id = "acct-cash",
                name = "現金錢包",
                type = BookkeepingAccountType.CASH
            ),
            BookkeepingAccount(
                id = "acct-ctbc",
                name = "中信信用卡",
                type = BookkeepingAccountType.CREDIT_CARD,
                linkedBankName = "中國信託"
            )
        )
        val editing = DailyExpense(
            id = "prev-mismatch-2",
            title = "臺北大眾捷運",
            amount = 45L,
            category = "TRANSPORT",
            paymentMethod = DailyPaymentMethod.CREDIT_CARD,
            bankName = "台新銀行",
            accountId = "acct-ctbc",
            expenseDate = "2026-12-10"
        )
        DailyQuickEntryContent(
            initialMode = DailyQuickEntryMode.EXPENSE,
            initialDateIso = "2026-12-10",
            editingExpense = editing,
            editingTransfer = null,
            prefilledInvoice = null,
            accounts = sampleAccounts,
            accountBalances = emptyMap(),
            lastAccountId = "acct-ctbc",
            customExpenseCategories = emptyList(),
            customSubcategories = emptyMap(),
            customIncomeCategories = emptyList(),
            recentItemSuggestionsByCategory = emptyMap(),
            allUsedTags = emptyList(),
            existingBanks = listOf("中國信託", "台新銀行"),
            isEnglish = false,
            onScanInvoiceClick = {},
            onAddCustomSubcategory = { _, _ -> },
            onSaveExpense = { _, _, _ -> },
            onSaveIncome = { _, _, _ -> },
            onSaveTransfer = { _, _, _ -> },
            onQuickCreateCreditCard = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "QuickEntry FixedIncome Override ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickEntryFixedIncomePreviewZh() {
    InstallmentLedgerTheme {
        val sampleAccounts = listOf(
            BookkeepingAccount(
                id = "acct-bank",
                name = "薪轉活存",
                type = BookkeepingAccountType.BANK,
                linkedBankName = "中國信託"
            )
        )
        val editing = IncomeRecord(
            id = "prev-fixed-1",
            title = "本業薪資",
            category = IncomeCategory.SALARY.name,
            kind = IncomeKind.FIXED_MONTHLY,
            amount = 65_000L,
            receivedDate = "2026-12-04"
        )
        DailyQuickEntryContent(
            initialMode = DailyQuickEntryMode.INCOME,
            initialDateIso = "2026-12-04",
            editingExpense = null,
            editingTransfer = null,
            editingIncome = editing,
            editingFixedIncomeCycle = "2026-12",
            defaultFixedIncomeDay = 5,
            prefilledInvoice = null,
            accounts = sampleAccounts,
            accountBalances = emptyMap(),
            lastAccountId = "acct-bank",
            customExpenseCategories = emptyList(),
            customSubcategories = emptyMap(),
            customIncomeCategories = emptyList(),
            recentItemSuggestionsByCategory = emptyMap(),
            allUsedTags = emptyList(),
            existingBanks = listOf("中國信託", "台新銀行"),
            isEnglish = false,
            onScanInvoiceClick = {},
            onAddCustomSubcategory = { _, _ -> },
            onSaveExpense = { _, _, _ -> },
            onSaveIncome = { _, _, _ -> },
            onSaveTransfer = { _, _, _ -> },
            onDismiss = {}
        )
    }
}

@Preview(name = "QuickEntry Income ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickEntryIncomePreviewZh() {
    InstallmentLedgerTheme {
        val sampleAccounts = listOf(
            BookkeepingAccount(
                id = "acct-bank",
                name = "薪轉活存",
                type = BookkeepingAccountType.BANK,
                linkedBankName = "中國信託"
            ),
            BookkeepingAccount(
                id = "acct-cash",
                name = "現金",
                type = BookkeepingAccountType.CASH
            )
        )
        DailyQuickEntryContent(
            initialMode = DailyQuickEntryMode.INCOME,
            initialDateIso = "2026-12-27",
            editingExpense = null,
            editingTransfer = null,
            prefilledInvoice = null,
            accounts = sampleAccounts,
            accountBalances = emptyMap(),
            lastAccountId = "acct-bank",
            customExpenseCategories = emptyList(),
            customSubcategories = emptyMap(),
            customIncomeCategories = emptyList(),
            recentItemSuggestionsByCategory = emptyMap(),
            allUsedTags = emptyList(),
            existingBanks = listOf("中國信託", "台新銀行"),
            isEnglish = false,
            onScanInvoiceClick = {},
            onAddCustomSubcategory = { _, _ -> },
            onSaveExpense = { _, _, _ -> },
            onSaveIncome = { _, _, _ -> },
            onSaveTransfer = { _, _, _ -> },
            onDismiss = {}
        )
    }
}

@Preview(name = "QuickEntry Income EN", locale = "en", showBackground = true, widthDp = 360)
@Composable
private fun DailyQuickEntryIncomePreviewEn() {
    InstallmentLedgerTheme {
        val sampleAccounts = listOf(
            BookkeepingAccount(
                id = "acct-bank",
                name = "Checking",
                type = BookkeepingAccountType.BANK,
                linkedBankName = "CTBC Bank"
            ),
            BookkeepingAccount(
                id = "acct-cash",
                name = "Cash",
                type = BookkeepingAccountType.CASH
            )
        )
        DailyQuickEntryContent(
            initialMode = DailyQuickEntryMode.INCOME,
            initialDateIso = "2026-12-27",
            editingExpense = null,
            editingTransfer = null,
            prefilledInvoice = null,
            accounts = sampleAccounts,
            accountBalances = emptyMap(),
            lastAccountId = "acct-bank",
            customExpenseCategories = emptyList(),
            customSubcategories = emptyMap(),
            customIncomeCategories = emptyList(),
            recentItemSuggestionsByCategory = emptyMap(),
            allUsedTags = emptyList(),
            existingBanks = listOf("CTBC Bank", "Taishin Bank"),
            isEnglish = true,
            onScanInvoiceClick = {},
            onAddCustomSubcategory = { _, _ -> },
            onSaveExpense = { _, _, _ -> },
            onSaveIncome = { _, _, _ -> },
            onSaveTransfer = { _, _, _ -> },
            onDismiss = {}
        )
    }
}
