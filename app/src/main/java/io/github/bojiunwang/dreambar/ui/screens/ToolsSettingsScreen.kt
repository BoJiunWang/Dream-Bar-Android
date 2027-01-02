package io.github.bojiunwang.dreambar.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.toggleable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreambar.BuildConfig
import io.github.bojiunwang.dreambar.R
import io.github.bojiunwang.dreambar.ui.theme.InstallmentLedgerTheme
import io.github.bojiunwang.dreambar.data.remote.AppUpdateState
import io.github.bojiunwang.dreambar.data.remote.UpdateErrorType
import io.github.bojiunwang.dreambar.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreambar.domain.engine.ReminderScheduleEngine
import io.github.bojiunwang.dreambar.domain.engine.SpriteStyleGuard
import io.github.bojiunwang.dreambar.domain.engine.StyleRejectionReason
import io.github.bojiunwang.dreambar.domain.engine.StyleValidationResult
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSnapshot
import io.github.bojiunwang.dreambar.domain.model.AiModelConfigSource
import io.github.bojiunwang.dreambar.domain.model.AiModelFetchStatus
import io.github.bojiunwang.dreambar.domain.model.AccountTransfer
import io.github.bojiunwang.dreambar.domain.model.AppLanguage
import io.github.bojiunwang.dreambar.domain.model.AppPreferences
import io.github.bojiunwang.dreambar.domain.model.BankSetting
import io.github.bojiunwang.dreambar.domain.model.BookkeepingAccount
import io.github.bojiunwang.dreambar.domain.model.CelebrationMode
import io.github.bojiunwang.dreambar.domain.model.CharityDonation
import io.github.bojiunwang.dreambar.domain.model.CjkFontOption
import io.github.bojiunwang.dreambar.domain.model.DailyExpense
import io.github.bojiunwang.dreambar.domain.model.IncomeRecord
import io.github.bojiunwang.dreambar.domain.model.InstallmentCategory
import io.github.bojiunwang.dreambar.domain.model.InstallmentItem
import io.github.bojiunwang.dreambar.domain.model.LatinFontOption
import io.github.bojiunwang.dreambar.domain.model.MortgageLoan
import io.github.bojiunwang.dreambar.domain.model.RecurringExpenseTemplate
import io.github.bojiunwang.dreambar.domain.model.ReminderLeadDay
import io.github.bojiunwang.dreambar.domain.model.ScheduledBillMonthlyOverride
import io.github.bojiunwang.dreambar.domain.model.SpriteVoiceStyle
import io.github.bojiunwang.dreambar.domain.model.StatementImportRule
import io.github.bojiunwang.dreambar.domain.model.ThemeMode
import io.github.bojiunwang.dreambar.domain.model.UserFinancialCoachProfile
import io.github.bojiunwang.dreambar.system.NotificationHelper
import io.github.bojiunwang.dreambar.system.ShareCardRenderer
import io.github.bojiunwang.dreambar.ui.components.CoachLearningDialog
import io.github.bojiunwang.dreambar.ui.components.ExpressiveBadge
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButton
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonSize
import io.github.bojiunwang.dreambar.ui.components.ExpressiveButtonVariant
import io.github.bojiunwang.dreambar.ui.components.ExpressiveCard
import io.github.bojiunwang.dreambar.ui.components.ExpressiveTimeScrollPickerDialog
import io.github.bojiunwang.dreambar.ui.components.ExpressiveConnectedButtonGroup
import io.github.bojiunwang.dreambar.ui.components.ExpressiveInlineDeleteAction
import io.github.bojiunwang.dreambar.ui.components.ExpressiveListRow
import io.github.bojiunwang.dreambar.ui.components.ExpressiveMultiSelectButtonGroup
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSectionHeader
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSelectChipRow
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSurfacePanel
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSwitch
import io.github.bojiunwang.dreambar.ui.components.ExpressiveSwitchRow
import io.github.bojiunwang.dreambar.ui.components.ExpressiveTextField
import io.github.bojiunwang.dreambar.domain.engine.AccountBalanceEngine
import io.github.bojiunwang.dreambar.ui.components.IncomeSheetTab
import io.github.bojiunwang.dreambar.ui.components.StatementImportRulesSheet
import io.github.bojiunwang.dreambar.ui.components.spriteVoiceStyleLabelRes
import io.github.bojiunwang.dreambar.ui.theme.semanticColors
import io.github.bojiunwang.dreambar.ui.theme.tabular
import io.github.bojiunwang.dreambar.ui.viewmodel.LedgerUiState
import io.github.bojiunwang.dreambar.widget.DailyBookkeepingWidgetConfigActivity
import io.github.bojiunwang.dreambar.widget.DailyBookkeepingWidgetUpdater
import io.github.bojiunwang.dreambar.widget.DreamDashboardWidgetUpdater
import io.github.bojiunwang.dreambar.widget.DreamWidgetConfigActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 檔案層級：UI / 匯出、繳款提醒、AI 智慧功能、個人化、帳號同步與桌面小工具／系統更新畫面（ToolsSettingsScreen - M3 Expressive 版本）
 * 套用模式：Stateless Settings & Tools Screen（單向資料流 UDF）
 *
 * 為什麼這樣設計（Why）：
 * 全頁面依日常使用優先度劃分為 6 大分組（帳務設定 → 提醒與行事曆 → AI 功能 → 個人化 → 帳號與資料 → 小工具與系統），
 * 並將 AI 區塊依職責拆分為「圓夢小精靈顧問與學習」「AI 帳單記憶規則」「雲端 AI 引擎與模板」三張獨立卡片，
 * 同時把兩張桌面小工具收整於小工具與系統區上方，避免單張卡片過長並降低跨區尋找設定的認知負擔。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ToolsSettingsScreen(
    uiState: LedgerUiState,
    preferences: AppPreferences,
    userEmail: String?,
    userName: String?,
    isSigningIn: Boolean,
    onGoogleSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onMigrateGuestClick: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorToggle: (Boolean) -> Unit,
    onLatinFontChange: (LatinFontOption) -> Unit,
    onCjkFontChange: (CjkFontOption) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onGlobalReminderToggle: (Boolean) -> Unit,
    onReminderLeadDaysChange: (Set<ReminderLeadDay>) -> Unit = {},
    onReminderTimeChange: (Int, Int) -> Unit = { _, _ -> },
    onManageBanksClick: () -> Unit,
    onEditBankClick: (String) -> Unit = { onManageBanksClick() },
    onDeleteBank: (String, String) -> Unit,
    onAddCustomCategory: (String) -> Unit,
    onDeleteCustomCategory: (String) -> Unit,
    updateState: AppUpdateState,
    onAutoCheckUpdatesToggle: (Boolean) -> Unit,
    onCheckForUpdate: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onPreviewCelebration: (CelebrationMode) -> Unit,
    onImportInstallments: (List<InstallmentItem>) -> Unit,
    onImportBanks: (List<BankSetting>) -> Unit,
    onImportMortgages: (List<MortgageLoan>) -> Unit = {},
    onImportCharityDonations: (List<CharityDonation>) -> Unit = {},
    onImportIncomeRecords: (List<IncomeRecord>, List<String>) -> Unit = { _, _ -> },
    onImportDailyExpenses: (List<DailyExpense>, List<RecurringExpenseTemplate>, List<String>, Long?) -> Unit = { _, _, _, _ -> },
    onImportBookkeepingExtras: (
        List<BookkeepingAccount>,
        List<AccountTransfer>,
        Map<String, Long>,
        Map<String, List<String>>
    ) -> Unit = { _, _, _, _ -> },
    onToggleIncludeDonations: (Boolean) -> Unit = {},
    onToggleIncludeDailyExpenses: (Boolean) -> Unit = {},
    onOpenDailyBudgetDialog: () -> Unit = {},
    onOpenRecurringExpensesDialog: () -> Unit = {},
    onOpenCustomExpenseCategoriesDialog: () -> Unit = {},
    onOpenIncomeSheet: (IncomeSheetTab) -> Unit = {},
    onToggleIncludeBonusInBurden: (Boolean) -> Unit = {},
    onDreamSpriteToggle: (Boolean) -> Unit = {},
    aiModelConfigSnapshot: AiModelConfigSnapshot = AiModelConfigSnapshot(),
    onSyncAiModelConfigClick: () -> Unit = {},
    onSpriteVoiceStyleChange: (SpriteVoiceStyle) -> Unit = {},
    onSaveCustomSpriteStyleNote: (String, (StyleValidationResult) -> Unit) -> Unit = { _, cb -> cb(StyleValidationResult.Valid("")) },
    coachProfile: UserFinancialCoachProfile = UserFinancialCoachProfile(),
    onResetAiLearningClick: () -> Unit = {},
    onToggleCloudSync: (Boolean) -> Unit = {},
    onToggleStatementRulesCloudSync: (Boolean) -> Unit = {},
    onSyncNowToCloud: () -> Unit = {},
    onDeleteStatementRule: (String) -> Unit = {},
    onClearAllStatementRules: () -> Unit = {},
    onImportStatementRules: (List<StatementImportRule>) -> Unit = {},
    onImportMonthlyOverrides: (
        Map<String, String>,
        Map<String, ScheduledBillMonthlyOverride>
    ) -> Unit = { _, _ -> },
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    ToolsSettingsScreenContent(
        uiState = uiState,
        preferences = preferences,
        userEmail = userEmail,
        userName = userName,
        isSigningIn = isSigningIn,
        onGoogleSignInClick = onGoogleSignInClick,
        onSignOutClick = onSignOutClick,
        onMigrateGuestClick = onMigrateGuestClick,
        onThemeChange = onThemeChange,
        onDynamicColorToggle = onDynamicColorToggle,
        onLatinFontChange = onLatinFontChange,
        onCjkFontChange = onCjkFontChange,
        onLanguageChange = onLanguageChange,
        onGlobalReminderToggle = onGlobalReminderToggle,
        onReminderLeadDaysChange = onReminderLeadDaysChange,
        onReminderTimeChange = onReminderTimeChange,
        onManageBanksClick = onManageBanksClick,
        onEditBankClick = onEditBankClick,
        onDeleteBank = onDeleteBank,
        onAddCustomCategory = onAddCustomCategory,
        onDeleteCustomCategory = onDeleteCustomCategory,
        updateState = updateState,
        onAutoCheckUpdatesToggle = onAutoCheckUpdatesToggle,
        onCheckForUpdate = onCheckForUpdate,
        onOpenUpdateDialog = onOpenUpdateDialog,
        onPreviewCelebration = onPreviewCelebration,
        onImportInstallments = onImportInstallments,
        onImportBanks = onImportBanks,
        onImportMortgages = onImportMortgages,
        onImportCharityDonations = onImportCharityDonations,
        onImportIncomeRecords = onImportIncomeRecords,
        onImportDailyExpenses = onImportDailyExpenses,
        onImportBookkeepingExtras = onImportBookkeepingExtras,
        onToggleIncludeDonations = onToggleIncludeDonations,
        onToggleIncludeDailyExpenses = onToggleIncludeDailyExpenses,
        onOpenDailyBudgetDialog = onOpenDailyBudgetDialog,
        onOpenRecurringExpensesDialog = onOpenRecurringExpensesDialog,
        onOpenCustomExpenseCategoriesDialog = onOpenCustomExpenseCategoriesDialog,
        onOpenIncomeSheet = onOpenIncomeSheet,
        onToggleIncludeBonusInBurden = onToggleIncludeBonusInBurden,
        onDreamSpriteToggle = onDreamSpriteToggle,
        aiModelConfigSnapshot = aiModelConfigSnapshot,
        onSyncAiModelConfigClick = onSyncAiModelConfigClick,
        onSpriteVoiceStyleChange = onSpriteVoiceStyleChange,
        onSaveCustomSpriteStyleNote = onSaveCustomSpriteStyleNote,
        coachProfile = coachProfile,
        onResetAiLearningClick = onResetAiLearningClick,
        onToggleCloudSync = onToggleCloudSync,
        onToggleStatementRulesCloudSync = onToggleStatementRulesCloudSync,
        onSyncNowToCloud = onSyncNowToCloud,
        onDeleteStatementRule = onDeleteStatementRule,
        onClearAllStatementRules = onClearAllStatementRules,
        onImportStatementRules = onImportStatementRules,
        onImportMonthlyOverrides = onImportMonthlyOverrides,
        onShowMessage = onShowMessage,
        modifier = modifier,
        initialCategory = ToolboxCategory.ALL
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ToolsSettingsScreenContent(
    uiState: LedgerUiState,
    preferences: AppPreferences,
    userEmail: String?,
    userName: String?,
    isSigningIn: Boolean,
    onGoogleSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onMigrateGuestClick: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onDynamicColorToggle: (Boolean) -> Unit,
    onLatinFontChange: (LatinFontOption) -> Unit,
    onCjkFontChange: (CjkFontOption) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onGlobalReminderToggle: (Boolean) -> Unit,
    onReminderLeadDaysChange: (Set<ReminderLeadDay>) -> Unit = {},
    onReminderTimeChange: (Int, Int) -> Unit = { _, _ -> },
    onManageBanksClick: () -> Unit,
    onEditBankClick: (String) -> Unit = { onManageBanksClick() },
    onDeleteBank: (String, String) -> Unit,
    onAddCustomCategory: (String) -> Unit,
    onDeleteCustomCategory: (String) -> Unit,
    updateState: AppUpdateState,
    onAutoCheckUpdatesToggle: (Boolean) -> Unit,
    onCheckForUpdate: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onPreviewCelebration: (CelebrationMode) -> Unit,
    onImportInstallments: (List<InstallmentItem>) -> Unit,
    onImportBanks: (List<BankSetting>) -> Unit,
    onImportMortgages: (List<MortgageLoan>) -> Unit = {},
    onImportCharityDonations: (List<CharityDonation>) -> Unit = {},
    onImportIncomeRecords: (List<IncomeRecord>, List<String>) -> Unit = { _, _ -> },
    onImportDailyExpenses: (List<DailyExpense>, List<RecurringExpenseTemplate>, List<String>, Long?) -> Unit = { _, _, _, _ -> },
    onImportBookkeepingExtras: (
        List<BookkeepingAccount>,
        List<AccountTransfer>,
        Map<String, Long>,
        Map<String, List<String>>
    ) -> Unit = { _, _, _, _ -> },
    onToggleIncludeDonations: (Boolean) -> Unit = {},
    onToggleIncludeDailyExpenses: (Boolean) -> Unit = {},
    onOpenDailyBudgetDialog: () -> Unit = {},
    onOpenRecurringExpensesDialog: () -> Unit = {},
    onOpenCustomExpenseCategoriesDialog: () -> Unit = {},
    onOpenIncomeSheet: (IncomeSheetTab) -> Unit = {},
    onToggleIncludeBonusInBurden: (Boolean) -> Unit = {},
    onDreamSpriteToggle: (Boolean) -> Unit = {},
    aiModelConfigSnapshot: AiModelConfigSnapshot = AiModelConfigSnapshot(),
    onSyncAiModelConfigClick: () -> Unit = {},
    onSpriteVoiceStyleChange: (SpriteVoiceStyle) -> Unit = {},
    onSaveCustomSpriteStyleNote: (String, (StyleValidationResult) -> Unit) -> Unit = { _, cb -> cb(StyleValidationResult.Valid("")) },
    coachProfile: UserFinancialCoachProfile = UserFinancialCoachProfile(),
    onResetAiLearningClick: () -> Unit = {},
    onToggleCloudSync: (Boolean) -> Unit = {},
    onToggleStatementRulesCloudSync: (Boolean) -> Unit = {},
    onSyncNowToCloud: () -> Unit = {},
    onDeleteStatementRule: (String) -> Unit = {},
    onClearAllStatementRules: () -> Unit = {},
    onImportStatementRules: (List<StatementImportRule>) -> Unit = {},
    onImportMonthlyOverrides: (
        Map<String, String>,
        Map<String, ScheduledBillMonthlyOverride>
    ) -> Unit = { _, _ -> },
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    initialCategory: ToolboxCategory = ToolboxCategory.ALL
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val numFmt = remember { NumberFormat.getNumberInstance(Locale.US) }

    var includeSheetsFormulas by remember { mutableStateOf(true) }
    var pasteInput by remember { mutableStateOf("") }
    var pendingDeleteBankId by remember { mutableStateOf<String?>(null) }
    var newCategoryInput by remember { mutableStateOf("") }
    var categoryDuplicateError by remember { mutableStateOf(false) }
    var pendingDeleteCategory by remember { mutableStateOf<String?>(null) }
    var showReminderTimePicker by remember { mutableStateOf(false) }
    var showStatementRulesSheet by rememberSaveable { mutableStateOf(false) }
    var customStyleInput by remember(preferences.customSpriteStyleNote) {
        mutableStateOf(preferences.customSpriteStyleNote)
    }
    var customStyleRejection by remember { mutableStateOf<StyleRejectionReason?>(null) }
    var hasNotifPerm by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }
    var selectedCategory by rememberSaveable { mutableStateOf(initialCategory) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
        if (granted) {
            val previewGroup = ReminderScheduleEngine.buildTestPreviewGroup(
                installments = uiState.installments,
                bankSettings = uiState.bankSettings,
                isEnglish = preferences.language == AppLanguage.EN
            )
            NotificationHelper.sendTestNotification(context, previewGroup)
            onShowMessage(context.getString(R.string.reminder_test_sent))
        }
    }

    val jsonImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val raw = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }.getOrNull()
            }
            if (raw.isNullOrBlank()) {
                onShowMessage(context.getString(R.string.import_empty_error))
                return@launch
            }
            ExportImportCodec.parseJsonBackup(raw)
                .onSuccess { payload ->
                    if (payload.bankSettings.isNotEmpty()) {
                        onImportBanks(payload.bankSettings)
                    }
                    if (payload.installments.isNotEmpty()) {
                        onImportInstallments(payload.installments)
                    }
                    if (payload.mortgages.isNotEmpty()) {
                        onImportMortgages(payload.mortgages)
                    }
                    if (payload.charityDonations.isNotEmpty()) {
                        onImportCharityDonations(payload.charityDonations)
                    }
                    if (payload.incomeRecords.isNotEmpty() || payload.customIncomeCategories.isNotEmpty()) {
                        onImportIncomeRecords(payload.incomeRecords, payload.customIncomeCategories)
                    }
                    if (
                        payload.dailyExpenses.isNotEmpty() ||
                        payload.recurringExpenses.isNotEmpty() ||
                        payload.customExpenseCategories.isNotEmpty() ||
                        payload.monthlyDailyBudget != null
                    ) {
                        onImportDailyExpenses(
                            payload.dailyExpenses,
                            payload.recurringExpenses,
                            payload.customExpenseCategories,
                            payload.monthlyDailyBudget
                        )
                    }
                    if (
                        payload.bookkeepingAccounts.isNotEmpty() ||
                        payload.accountTransfers.isNotEmpty() ||
                        payload.categoryBudgets.isNotEmpty() ||
                        payload.customSubcategories.isNotEmpty()
                    ) {
                        onImportBookkeepingExtras(
                            payload.bookkeepingAccounts,
                            payload.accountTransfers,
                            payload.categoryBudgets,
                            payload.customSubcategories
                        )
                    }
                    if (payload.statementImportRules.isNotEmpty()) {
                        onImportStatementRules(payload.statementImportRules)
                    }
                    if (payload.fixedIncomeDateOverrides.isNotEmpty() || payload.scheduledBillOverrides.isNotEmpty()) {
                        onImportMonthlyOverrides(
                            payload.fixedIncomeDateOverrides,
                            payload.scheduledBillOverrides
                        )
                    }
                    val totalImported = payload.installments.size +
                        payload.mortgages.size +
                        payload.charityDonations.size +
                        payload.incomeRecords.size +
                        payload.dailyExpenses.size +
                        payload.recurringExpenses.size +
                        payload.bookkeepingAccounts.size +
                        payload.accountTransfers.size +
                        payload.bankSettings.size +
                        payload.categoryBudgets.size +
                        payload.customSubcategories.values.sumOf { it.size } +
                        payload.statementImportRules.size +
                        payload.fixedIncomeDateOverrides.size +
                        payload.scheduledBillOverrides.size +
                        (if (payload.monthlyDailyBudget != null) 1 else 0)
                    if (totalImported > 0) {
                        onShowMessage(context.getString(R.string.import_success_msg, totalImported))
                    } else {
                        onShowMessage(context.getString(R.string.import_empty_error))
                    }
                }
                .onFailure {
                    onShowMessage(it.localizedMessage ?: context.getString(R.string.import_empty_error))
                }
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 840.dp)
                .testTag("tools_settings_list"),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 頂部快速分類篩選列：採用原生 M3 FilterChip（ExpressiveSelectChipRow）依優先度分組切換
            item(key = "toolbox_category_bar") {
                ExpressiveSelectChipRow(
                    items = ToolboxCategory.entries,
                    isSelected = { selectedCategory == it },
                    labelProvider = { category -> stringResource(category.labelRes) },
                    onItemClick = { category -> selectedCategory = category },
                    showCheckmark = true,
                    tagProvider = { category -> "toolbox_cat_${category.name.lowercase()}" }
                )
            }

            // =========================================================================
            // 群組一：帳務核心設定（銀行結帳日、多元收入、自訂消費分類、愛心公益整合）
            // =========================================================================
            if (selectedCategory == ToolboxCategory.ALL || selectedCategory == ToolboxCategory.LEDGER) {
                item(key = "group_header_ledger") {
                    ToolboxGroupHeader(
                        icon = Icons.Default.AccountBalance,
                        title = stringResource(R.string.toolbox_group_ledger)
                    )
                }

                // 1-1. 銀行資訊與結帳／扣款日專屬設定卡片
                item(key = "bank_settings_card") {
                    val unconfiguredBanks = uiState.unconfiguredCycleBanks
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.AccountBalance,
                            title = stringResource(R.string.section_bank_settings),
                            subtitle = stringResource(R.string.section_bank_settings_desc),
                            iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        if (uiState.bankSettings.isEmpty()) {
                            Text(
                                text = stringResource(R.string.bank_empty_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                uiState.bankSettings.forEach { bank ->
                                    val linkedAccounts = remember(bank.bankName, uiState.bookkeepingAccounts) {
                                        AccountBalanceEngine.findLinkedAccountsForBank(
                                            bank.bankName,
                                            uiState.bookkeepingAccounts
                                        )
                                    }
                                    ExpressiveListRow(
                                        modifier = Modifier
                                            .clip(MaterialTheme.shapes.large)
                                            .clickable(role = Role.Button) { onEditBankClick(bank.bankName) }
                                            .testTag("tools_bank_row_${bank.id}"),
                                        headline = {
                                            Text(
                                                text = bank.bankName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        supporting = {
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Text(
                                                    text = stringResource(
                                                        R.string.bank_col_closing_due,
                                                        bank.statementClosingDay.toString(),
                                                        bank.paymentDueDay.toString()
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (linkedAccounts.isNotEmpty()) {
                                                    Text(
                                                        text = stringResource(
                                                            R.string.bank_linked_accounts_summary_fmt,
                                                            linkedAccounts.size,
                                                            AccountBalanceEngine.formatLinkedAccountsSummaryNames(
                                                                accounts = linkedAccounts,
                                                                isEnglish = preferences.language == AppLanguage.EN
                                                            )
                                                        ),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                }
                                            }
                                        },
                                        trailing = {
                                            ExpressiveInlineDeleteAction(
                                                isConfirming = pendingDeleteBankId == bank.id,
                                                onRequestDelete = { pendingDeleteBankId = bank.id },
                                                onCancelDelete = { pendingDeleteBankId = null },
                                                onConfirmDelete = {
                                                    pendingDeleteBankId = null
                                                    onDeleteBank(bank.id, bank.bankName)
                                                },
                                                deleteButtonTag = "tools_delete_bank_${bank.id}",
                                                confirmButtonTag = "tools_confirm_delete_bank_${bank.id}"
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        if (unconfiguredBanks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            ExpressiveSurfacePanel(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .clip(MaterialTheme.shapes.large)
                                    .clickable(role = Role.Button) {
                                        onEditBankClick(unconfiguredBanks.first())
                                    }
                                    .testTag("tools_unconfigured_banks_panel")
                            ) {
                                Text(
                                    text = stringResource(R.string.bank_unconfigured_hint),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = unconfiguredBanks.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        ExpressiveButton(
                            onClick = onManageBanksClick,
                            variant = ExpressiveButtonVariant.TONAL,
                            hasStartIcon = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tools_manage_banks_btn")
                        ) {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.bank_manage_action))
                        }
                    }
                }

                // 1-2. 多元收入來源與自訂收入類別管理卡
                item(key = "income_management_card") {
                    val ip = uiState.incomePortfolio
                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.testTag("tools_income_card")
                    ) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.AccountBalanceWallet,
                            title = stringResource(R.string.tools_income_card_title),
                            subtitle = stringResource(R.string.tools_income_card_desc),
                            iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        if (ip.hasAnyIncome) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ExpressiveBadge(
                                    text = stringResource(
                                        R.string.income_dashboard_fixed_badge,
                                        "NT$${numFmt.format(ip.fixedMonthlyTotal)}"
                                    ),
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    textStyle = MaterialTheme.typography.labelMedium.tabular(),
                                    horizontalPadding = 10.dp,
                                    verticalPadding = 6.dp
                                )
                                if (ip.currentMonthBonusTotal > 0L) {
                                    ExpressiveBadge(
                                        text = stringResource(
                                            R.string.income_dashboard_bonus_badge,
                                            "NT$${numFmt.format(ip.currentMonthBonusTotal)}"
                                        ),
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                        textStyle = MaterialTheme.typography.labelMedium.tabular(),
                                        horizontalPadding = 10.dp,
                                        verticalPadding = 6.dp
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        if (uiState.customIncomeCategories.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                uiState.customIncomeCategories.forEach { cat ->
                                    ExpressiveBadge(
                                        text = cat,
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        horizontalPadding = 10.dp,
                                        verticalPadding = 5.dp
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        if (ip.hasCurrentMonthBonus) {
                            ExpressiveSwitchRow(
                                title = stringResource(R.string.income_include_bonus_toggle),
                                subtitle = stringResource(R.string.income_include_bonus_toggle_desc),
                                checked = ip.includeBonusInBurdenRatio,
                                onCheckedChange = onToggleIncludeBonusInBurden,
                                switchModifier = Modifier.testTag("tools_include_bonus_switch")
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExpressiveButton(
                                onClick = { onOpenIncomeSheet(IncomeSheetTab.RECORDS) },
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tools_manage_income_btn")
                            ) {
                                Text(
                                    text = stringResource(R.string.income_dashboard_manage_btn),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                            ExpressiveButton(
                                onClick = { onOpenIncomeSheet(IncomeSheetTab.CATEGORIES) },
                                variant = ExpressiveButtonVariant.OUTLINED,
                                size = ExpressiveButtonSize.SMALL,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tools_manage_income_categories_btn")
                            ) {
                                Text(
                                    text = stringResource(R.string.income_sheet_tab_categories),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                // 1-3. 自訂消費分類管理（與內建 7 種分類並行，建立分期與統計圓餅圖即時套用）
                item(key = "custom_categories_card") {
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.Category,
                            title = stringResource(R.string.section_custom_categories),
                            subtitle = stringResource(R.string.section_custom_categories_desc),
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.custom_category_input_label),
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
                                        newCategoryInput = it.take(40)
                                        categoryDuplicateError = false
                                    },
                                    placeholder = stringResource(R.string.custom_category_input_placeholder),
                                    isError = categoryDuplicateError,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("custom_category_input")
                                )
                                ExpressiveButton(
                                    onClick = {
                                        val cleaned = newCategoryInput.trim().take(40)
                                        if (cleaned.isEmpty()) return@ExpressiveButton
                                        val isPreset = InstallmentCategory.findPresetOrNull(cleaned) != null
                                        val alreadyExists = preferences.customCategories.any {
                                            it.equals(cleaned, ignoreCase = true)
                                        }
                                        if (isPreset || alreadyExists) {
                                            categoryDuplicateError = true
                                        } else {
                                            onAddCustomCategory(cleaned)
                                            newCategoryInput = ""
                                            categoryDuplicateError = false
                                        }
                                    },
                                    enabled = newCategoryInput.isNotBlank(),
                                    variant = ExpressiveButtonVariant.FILLED,
                                    size = ExpressiveButtonSize.SMALL,
                                    hasStartIcon = true,
                                    modifier = Modifier.testTag("add_custom_category_btn")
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
                            if (categoryDuplicateError) {
                                Text(
                                    text = stringResource(R.string.custom_category_exists_hint),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.padding(start = 12.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        if (preferences.customCategories.isEmpty()) {
                            Text(
                                text = stringResource(R.string.custom_category_empty_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                preferences.customCategories.forEach { catName ->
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
                                        trailing = {
                                            ExpressiveInlineDeleteAction(
                                                isConfirming = pendingDeleteCategory == catName,
                                                onRequestDelete = { pendingDeleteCategory = catName },
                                                onCancelDelete = { pendingDeleteCategory = null },
                                                onConfirmDelete = {
                                                    pendingDeleteCategory = null
                                                    onDeleteCustomCategory(catName)
                                                },
                                                deleteButtonTag = "delete_custom_category_$catName",
                                                confirmButtonTag = "confirm_delete_custom_category_$catName"
                                            )
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = stringResource(R.string.custom_category_builtin_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            InstallmentCategory.entries.forEach { preset ->
                                ExpressiveBadge(
                                    text = stringResource(preset.labelRes),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    horizontalPadding = 10.dp,
                                    verticalPadding = 5.dp
                                )
                            }
                        }
                    }
                }

                // 1-4. 愛心公益與總覽整合設定
                item(key = "charity_integration_card") {
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.VolunteerActivism,
                            title = stringResource(R.string.charity_tools_section_title),
                            iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        ExpressiveSwitchRow(
                            title = stringResource(R.string.charity_dashboard_toggle),
                            subtitle = stringResource(R.string.charity_dashboard_toggle_desc),
                            checked = preferences.includeDonationsInDashboard,
                            onCheckedChange = onToggleIncludeDonations,
                            switchModifier = Modifier.testTag("tools_include_donations_switch")
                        )
                    }
                }

                // 1-5. 日常小帳與預算管理設定
                item(key = "daily_expense_settings_card") {
                    val budgetLabel = preferences.monthlyDailyBudget?.takeIf { it > 0L }?.let {
                        "NT$${numFmt.format(it)}"
                    } ?: stringResource(R.string.daily_budget_unset_short)
                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.testTag("tools_daily_expense_card")
                    ) {
                        ExpressiveSectionHeader(
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            title = stringResource(R.string.daily_tools_section_title),
                            subtitle = stringResource(R.string.daily_tools_section_desc, budgetLabel),
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExpressiveButton(
                                onClick = onOpenDailyBudgetDialog,
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tools_daily_budget_btn")
                            ) {
                                Icon(Icons.Default.Savings, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.daily_budget_set_btn), maxLines = 1)
                            }
                            ExpressiveButton(
                                onClick = onOpenRecurringExpensesDialog,
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("tools_daily_recurring_btn")
                            ) {
                                Icon(Icons.Default.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    stringResource(
                                        R.string.daily_action_recurring_fmt,
                                        uiState.currentMonthDailyExpensePortfolio.activeRecurringCount
                                    ),
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        ExpressiveButton(
                            onClick = onOpenCustomExpenseCategoriesDialog,
                            variant = ExpressiveButtonVariant.OUTLINED,
                            size = ExpressiveButtonSize.SMALL,
                            hasStartIcon = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tools_daily_categories_btn")
                        ) {
                            Icon(Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.daily_cat_manage_title), maxLines = 1)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        ExpressiveSwitchRow(
                            title = stringResource(R.string.daily_dashboard_toggle),
                            subtitle = stringResource(R.string.daily_dashboard_toggle_desc),
                            checked = preferences.includeDailyExpensesInDashboard,
                            onCheckedChange = onToggleIncludeDailyExpenses,
                            switchModifier = Modifier.testTag("tools_include_daily_switch")
                        )
                    }
                }
            }

            // =========================================================================
            // 群組二：提醒與行事曆（每日繳款提醒開關、多選提醒時機與 .ics 行事曆匯出）
            // =========================================================================
            if (selectedCategory == ToolboxCategory.ALL || selectedCategory == ToolboxCategory.REMINDERS) {
                item(key = "group_header_reminders") {
                    ToolboxGroupHeader(
                        icon = Icons.Default.Notifications,
                        title = stringResource(R.string.toolbox_group_reminders)
                    )
                }

                // 2-1. 繳款提醒（WorkManager 自訂時間）與 .ics 行事曆匯出
                item(key = "reminders_card") {
                    val activeLeadDays = preferences.reminderLeadDays.ifEmpty { ReminderLeadDay.DEFAULT_SET }
                    val formattedReminderTime = preferences.formattedReminderTime()
                    val leadDayJoiner = stringResource(R.string.reminder_lead_joiner)
                    val label3Days = stringResource(R.string.reminder_lead_3_days)
                    val label1Day = stringResource(R.string.reminder_lead_1_day)
                    val labelSameDay = stringResource(R.string.reminder_lead_same_day)
                    val minOneLeadDayHint = stringResource(R.string.reminder_lead_min_one_hint)
                    val selectedTimingSummary = ReminderLeadDay.ordered(activeLeadDays)
                        .joinToString(leadDayJoiner) { lead ->
                            when (lead) {
                                ReminderLeadDay.THREE_DAYS_BEFORE -> label3Days
                                ReminderLeadDay.ONE_DAY_BEFORE -> label1Day
                                ReminderLeadDay.ON_DUE_DAY -> labelSameDay
                            }
                        }
                    val motion = MaterialTheme.motionScheme

                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.Notifications,
                            title = stringResource(R.string.section_reminders),
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.reminder_global_switch, formattedReminderTime),
                            subtitle = stringResource(R.string.reminder_global_desc, selectedTimingSummary, formattedReminderTime),
                            checked = preferences.globalReminderEnabled,
                            onCheckedChange = onGlobalReminderToggle,
                            switchModifier = Modifier.testTag("global_reminder_switch")
                        )

                        // 工具箱每日提醒時間（M3 Expressive ScrollField 雙輪彈窗）與統一多選提醒時機（前 3 天／前 1 天／當天）
                        AnimatedVisibility(
                            visible = preferences.globalReminderEnabled,
                            enter = fadeIn(motion.fastEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
                            exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec())
                        ) {
                            Column(
                                modifier = Modifier.padding(top = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                ExpressiveSurfacePanel(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = MaterialTheme.shapes.large,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.large)
                                        .clickable(role = Role.Button) { showReminderTimePicker = true }
                                        .testTag("reminder_time_picker_row")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Schedule,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Column {
                                                Text(
                                                    text = stringResource(R.string.reminder_time_row_title),
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = stringResource(R.string.reminder_time_row_hint),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Surface(
                                            shape = MaterialTheme.shapes.large,
                                            color = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                        ) {
                                            Text(
                                                text = formattedReminderTime,
                                                style = MaterialTheme.typography.titleMediumEmphasized.tabular(),
                                                modifier = Modifier
                                                    .padding(horizontal = 12.dp, vertical = 6.dp)
                                                    .testTag("reminder_time_value_text")
                                            )
                                        }
                                    }
                                }

                                ExpressiveSurfacePanel(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    shape = MaterialTheme.shapes.large,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.reminder_lead_days_label),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = stringResource(R.string.reminder_lead_days_hint),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    ExpressiveMultiSelectButtonGroup(
                                        items = ReminderLeadDay.entries,
                                        selectedItems = activeLeadDays,
                                        onItemToggle = { clicked ->
                                            if (clicked in activeLeadDays && activeLeadDays.size <= 1) {
                                                // 至少保留 1 項提醒時機，避免總開關開啟卻永遠無通知
                                                onShowMessage(minOneLeadDayHint)
                                            } else {
                                                val updated = if (clicked in activeLeadDays) {
                                                    activeLeadDays - clicked
                                                } else {
                                                    activeLeadDays + clicked
                                                }
                                                onReminderLeadDaysChange(updated)
                                            }
                                        },
                                        labelProvider = { lead ->
                                            when (lead) {
                                                ReminderLeadDay.THREE_DAYS_BEFORE -> label3Days
                                                ReminderLeadDay.ONE_DAY_BEFORE -> label1Day
                                                ReminderLeadDay.ON_DUE_DAY -> labelSameDay
                                            }
                                        },
                                        tagProvider = { lead ->
                                            when (lead) {
                                                ReminderLeadDay.THREE_DAYS_BEFORE -> "reminder_lead_3d"
                                                ReminderLeadDay.ONE_DAY_BEFORE -> "reminder_lead_1d"
                                                ReminderLeadDay.ON_DUE_DAY -> "reminder_lead_0d"
                                            }
                                        },
                                        onElevatedSurface = true
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        if (!hasNotifPerm) {
                            ExpressiveButton(
                                onClick = {
                                    try {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } catch (_: Throwable) {
                                    }
                                },
                                variant = ExpressiveButtonVariant.FILLED,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.reminder_permission_grant))
                            }
                        } else {
                            ExpressiveButton(
                                onClick = {
                                    val previewGroup = ReminderScheduleEngine.buildTestPreviewGroup(
                                        installments = uiState.installments,
                                        bankSettings = uiState.bankSettings,
                                        isEnglish = preferences.language == AppLanguage.EN
                                    )
                                    val sent = NotificationHelper.sendTestNotification(context, previewGroup)
                                    if (sent) {
                                        onShowMessage(context.getString(R.string.reminder_test_sent))
                                    }
                                },
                                variant = ExpressiveButtonVariant.TONAL,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("send_test_notif_btn")
                            ) {
                                Text(stringResource(R.string.reminder_test_btn))
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        ExpressiveButton(
                            onClick = {
                                val ics = ExportImportCodec.toIcsCalendar(
                                    items = uiState.installments,
                                    bankSettings = uiState.bankSettings,
                                    reminderLeadDays = activeLeadDays,
                                    charityDonations = uiState.charityDonations,
                                    reminderHour = preferences.reminderHour,
                                    reminderMinute = preferences.reminderMinute
                                )
                                ShareCardRenderer.shareTextFile(
                                    context = context,
                                    fileName = "installment_reminders.ics",
                                    mimeType = "text/calendar",
                                    content = ics
                                )
                            },
                            enabled = uiState.summary.activeCount > 0 ||
                                uiState.charityPortfolio.activeRecurringCount > 0,
                            variant = ExpressiveButtonVariant.OUTLINED,
                            hasStartIcon = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("export_ics_btn")
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(stringResource(R.string.reminder_export_ics))
                        }
                    }
                }
            }

            // =========================================================================
            // 群組三：AI 智慧功能（依功能拆分為 3 張獨立卡片：圓夢小精靈與學習／帳單記憶規則／雲端 AI 引擎與模板）
            // =========================================================================
            if (selectedCategory == ToolboxCategory.ALL || selectedCategory == ToolboxCategory.AI_SPRITE) {
                item(key = "group_header_ai") {
                    ToolboxGroupHeader(
                        icon = Icons.Default.AutoAwesome,
                        title = stringResource(R.string.toolbox_group_ai),
                        modifier = Modifier.testTag("toolbox_group_header_ai")
                    )
                }

                // 3-1. 圓夢小精靈 AI 顧問與財務陪跑學習歷程（開關、說話風格、自訂語氣、陪跑學習）
                item(key = "dream_sprite_settings_card") {
                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.testTag("tools_dream_sprite_card")
                    ) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.AutoAwesome,
                            title = stringResource(R.string.sprite_settings_title),
                            subtitle = stringResource(R.string.sprite_settings_desc),
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.sprite_settings_toggle),
                            subtitle = stringResource(R.string.sprite_settings_toggle_desc),
                            checked = preferences.dreamSpriteEnabled,
                            onCheckedChange = onDreamSpriteToggle,
                            switchModifier = Modifier.testTag("dream_sprite_toggle_switch")
                        )

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(12.dp))

                        // 小精靈說話風格設定（原生 M3 FilterChip + 嚴格防濫用自訂語氣補充）
                        Text(
                            text = stringResource(R.string.sprite_style_section_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.sprite_style_section_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        ExpressiveSelectChipRow(
                            items = SpriteVoiceStyle.entries,
                            isSelected = { preferences.spriteVoiceStyle == it },
                            labelProvider = { style -> stringResource(spriteStyleLabelRes(style)) },
                            onItemClick = onSpriteVoiceStyleChange,
                            showCheckmark = true,
                            tagProvider = { style -> "sprite_style_${style.name.lowercase()}" }
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        val rejectionText = when (customStyleRejection) {
                            StyleRejectionReason.TOO_LONG -> stringResource(
                                R.string.sprite_style_error_too_long,
                                SpriteStyleGuard.MAX_CUSTOM_STYLE_LENGTH
                            )
                            StyleRejectionReason.PROMPT_INJECTION -> stringResource(R.string.sprite_style_error_injection)
                            StyleRejectionReason.CODING_OR_OFF_TOPIC -> stringResource(R.string.sprite_style_error_offtopic)
                            null -> null
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.sprite_style_custom_label),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ExpressiveTextField(
                                    value = customStyleInput,
                                    onValueChange = { raw ->
                                        customStyleInput = raw.take(SpriteStyleGuard.MAX_CUSTOM_STYLE_LENGTH)
                                        customStyleRejection = null
                                    },
                                    placeholder = stringResource(R.string.sprite_style_custom_placeholder),
                                    isError = rejectionText != null,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sprite_custom_style_input")
                                )
                                ExpressiveButton(
                                    onClick = {
                                        onSaveCustomSpriteStyleNote(customStyleInput) { result ->
                                            when (result) {
                                                is StyleValidationResult.Valid -> {
                                                    customStyleInput = result.sanitizedText
                                                    customStyleRejection = null
                                                    onShowMessage(context.getString(R.string.sprite_style_saved_toast))
                                                }
                                                is StyleValidationResult.Rejected -> {
                                                    customStyleRejection = result.reason
                                                }
                                            }
                                        }
                                    },
                                    variant = ExpressiveButtonVariant.TONAL,
                                    size = ExpressiveButtonSize.SMALL,
                                    modifier = Modifier.testTag("sprite_custom_style_save_btn")
                                ) {
                                    Text(
                                        text = stringResource(R.string.action_save),
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                            Text(
                                text = rejectionText ?: stringResource(R.string.sprite_style_guard_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (rejectionText != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(start = 12.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(12.dp))

                        // AI 財務陪跑學習歷程檢視與一鍵重設區
                        var showCoachLearningDialog by remember { mutableStateOf(false) }
                        Text(
                            text = stringResource(R.string.sprite_learning_section_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.sprite_learning_section_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExpressiveBadge(
                                text = stringResource(R.string.sprite_learning_count_badge, coachProfile.totalInteractions),
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                leadingIcon = Icons.Default.Psychology
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            ExpressiveButton(
                                onClick = { showCoachLearningDialog = true },
                                variant = ExpressiveButtonVariant.OUTLINED,
                                size = ExpressiveButtonSize.SMALL,
                                modifier = Modifier.testTag("tools_manage_ai_learning_btn")
                            ) {
                                Text(
                                    text = stringResource(R.string.sprite_learning_manage_btn),
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                        if (showCoachLearningDialog) {
                            CoachLearningDialog(
                                profile = coachProfile,
                                onResetLearning = onResetAiLearningClick,
                                onDismiss = { showCoachLearningDialog = false }
                            )
                        }
                    }
                }

                // 3-2. AI 帳單記憶規則管理（支援檢視、搜尋、單筆忘記與獨立雲端同步開關）
                item(key = "statement_rules_card") {
                    val ruleCount = uiState.statementImportRules.size
                    val isRulesSynced = userEmail != null && preferences.statementRulesCloudSyncEnabled
                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.testTag("tools_statement_rules_card")
                    ) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.AutoAwesome,
                            title = stringResource(R.string.statement_rules_manager_title),
                            iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer,
                            trailing = {
                                ExpressiveBadge(
                                    text = stringResource(R.string.statement_rules_count_badge_fmt, ruleCount),
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                    horizontalPadding = 10.dp,
                                    verticalPadding = 5.dp,
                                    modifier = Modifier.testTag("tools_statement_rules_count_badge")
                                )
                            }
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.statement_rules_card_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(
                                if (isRulesSynced) {
                                    R.string.statement_rules_status_cloud_synced
                                } else {
                                    R.string.statement_rules_status_local_only
                                }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isRulesSynced) {
                                MaterialTheme.semanticColors.paidOff
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        ExpressiveButton(
                            onClick = { showStatementRulesSheet = true },
                            variant = ExpressiveButtonVariant.TONAL,
                            size = ExpressiveButtonSize.SMALL,
                            hasStartIcon = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tools_manage_statement_rules_btn")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.statement_rules_manage_btn),
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // 3-3. 雲端 AI 引擎與模板設定（獨立成卡，統一呈現小精靈與帳單辨識共用之 Firebase Server Prompt Templates 路由、額度與手動同步）
                item(key = "ai_model_config_card") {
                    val isRemoteConfigActive = aiModelConfigSnapshot.source == AiModelConfigSource.REMOTE
                    val sourceLabelRes = when (aiModelConfigSnapshot.source) {
                        AiModelConfigSource.REMOTE -> R.string.ai_model_config_source_remote
                        AiModelConfigSource.BUNDLED_DEFAULT -> R.string.ai_model_config_source_default
                        AiModelConfigSource.UNINITIALIZED -> R.string.ai_model_config_source_uninitialized
                    }
                    val formattedSyncTime = remember(aiModelConfigSnapshot.lastFetchTimeMillis) {
                        if (aiModelConfigSnapshot.lastFetchTimeMillis > 0L) {
                            DateTimeFormatter.ofPattern("MM/dd HH:mm", Locale.getDefault())
                                .withZone(ZoneId.systemDefault())
                                .format(Instant.ofEpochMilli(aiModelConfigSnapshot.lastFetchTimeMillis))
                        } else {
                            null
                        }
                    }
                    val activeAiConfig = aiModelConfigSnapshot.config
                    val primaryTimeoutSeconds = (activeAiConfig.primaryTimeoutMs / 1000L).toInt()
                    val fetchMetaText = when (aiModelConfigSnapshot.lastFetchStatus) {
                        AiModelFetchStatus.SUCCESS -> if (formattedSyncTime != null) {
                            stringResource(
                                R.string.ai_model_config_last_sync_time,
                                formattedSyncTime,
                                primaryTimeoutSeconds
                            )
                        } else {
                            stringResource(
                                R.string.ai_model_config_status_not_fetched,
                                primaryTimeoutSeconds
                            )
                        }
                        AiModelFetchStatus.NO_FETCH_YET -> stringResource(
                            R.string.ai_model_config_status_not_fetched,
                            primaryTimeoutSeconds
                        )
                        AiModelFetchStatus.THROTTLED -> stringResource(
                            R.string.ai_model_config_status_throttled,
                            primaryTimeoutSeconds
                        )
                        AiModelFetchStatus.FAILURE -> stringResource(R.string.ai_model_config_status_failure)
                        AiModelFetchStatus.UNAVAILABLE -> stringResource(
                            R.string.ai_model_config_status_unavailable,
                            primaryTimeoutSeconds
                        )
                    }

                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.testTag("tools_ai_model_config_card")
                    ) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.CloudDone,
                            title = stringResource(R.string.ai_model_config_section_title),
                            iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        // 說明文字置於標頭下方全寬排版，避免 360dp 窄螢幕在 ExpressiveSectionHeader 內被兩行截斷
                        Text(
                            text = stringResource(R.string.ai_model_config_card_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        // 以 ExpressiveSurfacePanel 統一巢狀面板層級，並以 Polite LiveRegion 群組狀態文字，
                        // 讓非同步更新完成時由無障礙服務溫和播報且不移動焦點；備援模板已各自換行避免截斷
                        ExpressiveSurfacePanel(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            shape = MaterialTheme.shapes.large,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics { liveRegion = LiveRegionMode.Polite }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ExpressiveBadge(
                                    text = stringResource(sourceLabelRes),
                                    leadingIcon = if (isRemoteConfigActive) {
                                        Icons.Default.CloudDone
                                    } else {
                                        Icons.Default.CloudOff
                                    },
                                    containerColor = if (isRemoteConfigActive) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHigh
                                    },
                                    contentColor = if (isRemoteConfigActive) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    horizontalPadding = 10.dp,
                                    verticalPadding = 5.dp,
                                    modifier = Modifier.testTag("ai_model_config_source_badge")
                                )
                                if (!activeAiConfig.spriteAiEnabled || !activeAiConfig.statementParserAiEnabled) {
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (!activeAiConfig.spriteAiEnabled) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.ai_model_config_sprite_paused_badge),
                                                leadingIcon = Icons.Default.Autorenew,
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                                horizontalPadding = 10.dp,
                                                verticalPadding = 5.dp,
                                                modifier = Modifier.testTag("ai_model_config_sprite_paused_badge")
                                            )
                                        }
                                        if (!activeAiConfig.statementParserAiEnabled) {
                                            ExpressiveBadge(
                                                text = stringResource(R.string.ai_model_config_statement_paused_badge),
                                                leadingIcon = Icons.Default.Autorenew,
                                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                                horizontalPadding = 10.dp,
                                                verticalPadding = 5.dp,
                                                modifier = Modifier.testTag("ai_model_config_statement_paused_badge")
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = stringResource(
                                        R.string.ai_model_config_active_summary,
                                        activeAiConfig.spriteScopedPrimaryTemplateId,
                                        activeAiConfig.spriteScopedFallbackTemplateId,
                                        activeAiConfig.statementPrimaryTemplateId,
                                        activeAiConfig.statementFallbackTemplateId
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("ai_model_config_summary")
                                )
                                Text(
                                    text = stringResource(
                                        R.string.ai_model_config_followup_summary,
                                        activeAiConfig.spriteFollowUpPrimaryTemplateId,
                                        activeAiConfig.spriteFollowUpFallbackTemplateId
                                    ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("ai_model_config_followup_summary")
                                )
                                Text(
                                    text = stringResource(
                                        R.string.ai_model_config_quota_summary,
                                        activeAiConfig.spriteMaxDailyWhispers
                                    ),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("ai_model_config_quota_summary")
                                )
                                Text(
                                    text = fetchMetaText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("ai_model_config_fetch_meta")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        ExpressiveButton(
                            onClick = onSyncAiModelConfigClick,
                            enabled = !aiModelConfigSnapshot.isRefreshing,
                            variant = ExpressiveButtonVariant.TONAL,
                            size = ExpressiveButtonSize.SMALL,
                            hasStartIcon = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("ai_model_config_sync_btn")
                        ) {
                            if (aiModelConfigSnapshot.isRefreshing) {
                                LoadingIndicator(modifier = Modifier.size(18.dp))
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.ai_model_config_sync_btn),
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 群組四：個人化（外觀主題、動態取色、雙語切換、中英字體與慶祝動畫預覽）
            // =========================================================================
            if (selectedCategory == ToolboxCategory.ALL || selectedCategory == ToolboxCategory.PERSONALIZATION) {
                item(key = "group_header_personalization") {
                    ToolboxGroupHeader(
                        icon = Icons.Default.Palette,
                        title = stringResource(R.string.toolbox_group_personalization),
                        modifier = Modifier.testTag("toolbox_group_header_personalization")
                    )
                }

                // 4-1. 外觀、語言與字體設定（主題 -> 動態取色 -> 語言 -> 中英字體 -> 動畫預覽）
                item(key = "appearance_card") {
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.Palette,
                            title = stringResource(R.string.section_appearance),
                            iconContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            iconTint = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        // M3 Expressive Connected Button Group：主題三段切換
                        ExpressiveConnectedButtonGroup(
                            items = ThemeMode.entries,
                            selectedItem = preferences.themeMode,
                            onItemSelected = onThemeChange,
                            labelProvider = { mode ->
                                val labelRes = when (mode) {
                                    ThemeMode.SYSTEM -> R.string.theme_system
                                    ThemeMode.LIGHT -> R.string.theme_light
                                    ThemeMode.DARK -> R.string.theme_dark
                                }
                                stringResource(labelRes)
                            },
                            iconProvider = { mode ->
                                when (mode) {
                                    ThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                    ThemeMode.LIGHT -> Icons.Default.LightMode
                                    ThemeMode.DARK -> Icons.Default.DarkMode
                                }
                            },
                            tagProvider = { mode -> "theme_${mode.name.lowercase()}" },
                            equalWeights = true
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.dynamic_color_switch),
                            subtitle = stringResource(R.string.dynamic_color_desc),
                            checked = preferences.dynamicColorEnabled,
                            onCheckedChange = onDynamicColorToggle,
                            switchModifier = Modifier.testTag("dynamic_color_switch")
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(14.dp))

                        // 雙語介面切換：緊接外觀主題與動態取色之後
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.language_label),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        ExpressiveConnectedButtonGroup(
                            items = listOf(AppLanguage.ZH_TW, AppLanguage.EN),
                            selectedItem = preferences.language,
                            onItemSelected = { lang ->
                                if (preferences.language != lang) {
                                    onLanguageChange(lang)
                                }
                            },
                            labelProvider = { lang ->
                                stringResource(
                                    if (lang == AppLanguage.ZH_TW) R.string.lang_zh_tw else R.string.lang_en
                                )
                            },
                            tagProvider = { lang ->
                                if (lang == AppLanguage.ZH_TW) "lang_zh_tw_chip" else "lang_en_chip"
                            },
                            equalWeights = true,
                            showCheckmarkWhenSelected = true
                        )

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(14.dp))

                        // 自訂字體（本地 Bundle：Inter / Varela Round / Quicksand + Noto Sans TC / Huninn / Iansui + Noto 3D Emoji 回退）
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.TextFields,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.font_section_label),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        Text(
                            text = stringResource(R.string.font_latin_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ExpressiveConnectedButtonGroup(
                            items = LatinFontOption.entries,
                            selectedItem = preferences.latinFont,
                            onItemSelected = onLatinFontChange,
                            labelProvider = { option ->
                                stringResource(
                                    when (option) {
                                        LatinFontOption.INTER -> R.string.font_latin_inter
                                        LatinFontOption.VARELA_ROUND -> R.string.font_latin_varela_round
                                        LatinFontOption.QUICKSAND -> R.string.font_latin_quicksand
                                    }
                                )
                            },
                            tagProvider = { option -> "font_latin_${option.name.lowercase()}" },
                            equalWeights = false,
                            showCheckmarkWhenSelected = true
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.font_cjk_label),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        ExpressiveConnectedButtonGroup(
                            items = CjkFontOption.entries,
                            selectedItem = preferences.cjkFont,
                            onItemSelected = onCjkFontChange,
                            labelProvider = { option ->
                                stringResource(
                                    when (option) {
                                        CjkFontOption.NOTO_SANS_TC -> R.string.font_cjk_noto_sans_tc
                                        CjkFontOption.HUNINN -> R.string.font_cjk_huninn
                                        CjkFontOption.IANSUI -> R.string.font_cjk_iansui
                                    }
                                )
                            },
                            tagProvider = { option -> "font_cjk_${option.name.lowercase()}" },
                            equalWeights = false,
                            showCheckmarkWhenSelected = true
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        ExpressiveSurfacePanel(
                            shape = MaterialTheme.shapes.large,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.font_preview_sample),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.height(16.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.section_animations_preview),
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ExpressiveButton(
                                onClick = { onPreviewCelebration(CelebrationMode.NEW_INSTALLMENT) },
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true,
                                modifier = Modifier.testTag("preview_anim_new")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(stringResource(R.string.anim_preview_new))
                            }
                            ExpressiveButton(
                                onClick = { onPreviewCelebration(CelebrationMode.SINGLE_PERIOD) },
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                modifier = Modifier.testTag("preview_anim_single")
                            ) {
                                Text(stringResource(R.string.anim_preview_single))
                            }
                            ExpressiveButton(
                                onClick = { onPreviewCelebration(CelebrationMode.PAID_OFF) },
                                variant = ExpressiveButtonVariant.FILLED,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true,
                                modifier = Modifier.testTag("preview_anim_paidoff")
                            ) {
                                Icon(Icons.Default.Celebration, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(stringResource(R.string.anim_preview_paidoff))
                            }
                        }
                    }
                }
            }

            // =========================================================================
            // 群組五：帳號同步與資料備份（Google 雲端帳號同步、檔案匯出匯入與文字批次匯入）
            // =========================================================================
            if (selectedCategory == ToolboxCategory.ALL || selectedCategory == ToolboxCategory.DATA_SYSTEM) {
                item(key = "group_header_data_system") {
                    ToolboxGroupHeader(
                        icon = Icons.Default.CloudUpload,
                        title = stringResource(R.string.toolbox_group_data_system)
                    )
                }

                // 5-1. 帳號與自主選擇 Firebase 雲端同步（預設本機優先，使用者可各自開關主帳本與 AI 記憶規則上雲）
                item(key = "account_card") {
                    val isSignedIn = userEmail != null
                    val ledgerSyncOn = isSignedIn && preferences.cloudSyncEnabled
                    val rulesSyncOn = isSignedIn && preferences.statementRulesCloudSyncEnabled
                    val anySyncOn = ledgerSyncOn || rulesSyncOn
                    val paidOffColor = MaterialTheme.semanticColors.paidOff
                    val (badgeTextRes, badgeIcon, badgeIconTint) = when {
                        !isSignedIn -> Triple(
                            R.string.auth_guest_badge,
                            Icons.Default.Smartphone,
                            MaterialTheme.colorScheme.primary
                        )
                        ledgerSyncOn -> Triple(
                            R.string.auth_cloud_synced,
                            Icons.Default.CloudDone,
                            paidOffColor
                        )
                        rulesSyncOn -> Triple(
                            R.string.auth_rules_only_synced,
                            Icons.Default.CloudDone,
                            MaterialTheme.colorScheme.tertiary
                        )
                        else -> Triple(
                            R.string.auth_sync_paused_local,
                            Icons.Default.CloudOff,
                            MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.AccountCircle,
                            title = stringResource(R.string.auth_section_title),
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            trailing = {
                                ExpressiveBadge(
                                    text = stringResource(badgeTextRes),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    leadingIcon = badgeIcon,
                                    leadingIconTint = badgeIconTint,
                                    horizontalPadding = 10.dp,
                                    verticalPadding = 5.dp,
                                    modifier = Modifier.testTag("settings_auth_badge")
                                )
                            }
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        if (userEmail != null) {
                            ExpressiveSurfacePanel(
                                shape = MaterialTheme.shapes.large,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "${userName ?: "Google User"} ($userEmail)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            ExpressiveSwitchRow(
                                title = stringResource(R.string.cloud_sync_ledger_switch_title),
                                subtitle = stringResource(
                                    if (preferences.cloudSyncEnabled) {
                                        R.string.cloud_sync_ledger_switch_on_desc
                                    } else {
                                        R.string.cloud_sync_ledger_switch_off_desc
                                    }
                                ),
                                checked = preferences.cloudSyncEnabled,
                                onCheckedChange = onToggleCloudSync,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_cloud_sync_switch")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            ExpressiveSwitchRow(
                                title = stringResource(R.string.statement_rules_sync_switch_title),
                                subtitle = stringResource(
                                    if (preferences.statementRulesCloudSyncEnabled) {
                                        R.string.statement_rules_sync_switch_on_desc
                                    } else {
                                        R.string.statement_rules_sync_switch_off_desc
                                    }
                                ),
                                checked = preferences.statementRulesCloudSyncEnabled,
                                onCheckedChange = onToggleStatementRulesCloudSync,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_statement_rules_cloud_sync_switch")
                            )
                            if (anySyncOn) {
                                Spacer(modifier = Modifier.height(10.dp))
                                ExpressiveButton(
                                    onClick = onSyncNowToCloud,
                                    enabled = !uiState.isSyncingToCloud,
                                    variant = ExpressiveButtonVariant.TONAL,
                                    size = ExpressiveButtonSize.SMALL,
                                    hasStartIcon = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_sync_now_btn")
                                ) {
                                    if (uiState.isSyncingToCloud) {
                                        LoadingIndicator(modifier = Modifier.size(18.dp))
                                    } else {
                                        Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(stringResource(R.string.cloud_sync_now_btn))
                                    }
                                }
                            }
                            if (uiState.guestPendingMigrationCount > 0) {
                                Spacer(modifier = Modifier.height(10.dp))
                                ExpressiveButton(
                                    onClick = onMigrateGuestClick,
                                    enabled = !uiState.isMigrating,
                                    variant = ExpressiveButtonVariant.FILLED,
                                    hasStartIcon = true,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        stringResource(
                                            R.string.auth_migrate_banner_title,
                                            uiState.guestPendingMigrationCount
                                        )
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            ExpressiveButton(
                                onClick = onSignOutClick,
                                variant = ExpressiveButtonVariant.OUTLINED,
                                hasStartIcon = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sign_out_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.auth_sign_out))
                            }
                        } else {
                            Text(
                                text = stringResource(R.string.auth_guest_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            ExpressiveButton(
                                onClick = onGoogleSignInClick,
                                enabled = !isSigningIn,
                                variant = ExpressiveButtonVariant.FILLED,
                                size = ExpressiveButtonSize.SMALL,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("google_sign_in_button")
                            ) {
                                if (isSigningIn) {
                                    LoadingIndicator(
                                        modifier = Modifier.size(22.dp)
                                    )
                                } else {
                                    Text(stringResource(R.string.auth_sign_in_google))
                                }
                            }
                        }
                    }
                }

                // 4-2. 試算表匯出、完整 JSON 備份還原與多列貼上批次匯入
                item(key = "export_card") {
                ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    ExpressiveSectionHeader(
                        icon = Icons.Default.TableChart,
                        title = stringResource(R.string.section_export),
                        iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        iconTint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    // (A) 匯出至試算表（Google Sheets / Excel）
                    ExpressiveSurfacePanel(shape = MaterialTheme.shapes.large) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.export_sheets_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.export_sheets_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                // 整列 toggleable：先裁切圓角再註冊 toggleable，確保水波紋邊界乾淨且高度滿足觸控目標
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .toggleable(
                                        value = includeSheetsFormulas,
                                        role = Role.Switch,
                                        onValueChange = { includeSheetsFormulas = it }
                                    )
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.export_formula_toggle),
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                ExpressiveSwitch(
                                    checked = includeSheetsFormulas,
                                    onCheckedChange = null
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ExpressiveButton(
                                    onClick = {
                                        val tsv = ExportImportCodec.toTsv(
                                            uiState.installments,
                                            includeFormulas = includeSheetsFormulas
                                        )
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Installments TSV", tsv))
                                        onShowMessage(context.getString(R.string.export_tsv_copied))
                                    },
                                    enabled = uiState.installments.isNotEmpty(),
                                    variant = ExpressiveButtonVariant.TONAL,
                                    hasStartIcon = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("copy_tsv_btn")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.export_copy_tsv),
                                        maxLines = 2,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                ExpressiveButton(
                                    onClick = {
                                        val csv = ExportImportCodec.toCsvUtf8(uiState.installments)
                                        ShareCardRenderer.shareTextFile(
                                            context = context,
                                            fileName = "installment_ledger.csv",
                                            mimeType = "text/csv",
                                            content = csv
                                        )
                                    },
                                    enabled = uiState.installments.isNotEmpty(),
                                    variant = ExpressiveButtonVariant.OUTLINED,
                                    hasStartIcon = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("export_csv_btn")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.export_csv),
                                        maxLines = 2,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (uiState.dailyExpenses.isNotEmpty()) {
                                ExpressiveButton(
                                    onClick = {
                                        val csv = ExportImportCodec.toDailyExpensesCsvUtf8(
                                            expenses = uiState.dailyExpenses,
                                            isEnglish = preferences.language == AppLanguage.EN
                                        )
                                        ShareCardRenderer.shareTextFile(
                                            context = context,
                                            fileName = "daily_expenses.csv",
                                            mimeType = "text/csv",
                                            content = csv
                                        )
                                    },
                                    variant = ExpressiveButtonVariant.OUTLINED,
                                    hasStartIcon = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("export_daily_csv_btn")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.daily_export_csv_full_btn),
                                        maxLines = 2,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // (B) 完整本機備份與還原（JSON）
                    ExpressiveSurfacePanel(shape = MaterialTheme.shapes.large) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = stringResource(R.string.export_backup_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.export_backup_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ExpressiveButton(
                                    onClick = {
                                        val json = ExportImportCodec.toJsonBackup(
                                            items = uiState.installments,
                                            bankSettings = uiState.bankSettings,
                                            mortgages = uiState.mortgages,
                                            charityDonations = uiState.charityDonations,
                                            incomeRecords = uiState.incomeRecords,
                                            customIncomeCategories = preferences.customIncomeCategories,
                                            dailyExpenses = uiState.dailyExpenses,
                                            recurringExpenses = uiState.recurringExpenseTemplates,
                                            customExpenseCategories = preferences.customExpenseCategories,
                                            monthlyDailyBudget = preferences.monthlyDailyBudget,
                                            bookkeepingAccounts = uiState.bookkeepingAccounts,
                                            accountTransfers = uiState.accountTransfers,
                                            categoryBudgets = preferences.categoryBudgets,
                                            customSubcategories = preferences.customSubcategories,
                                            statementImportRules = uiState.statementImportRules,
                                            fixedIncomeDateOverrides = preferences.fixedIncomeDateOverrides,
                                            scheduledBillOverrides = preferences.scheduledBillOverrides
                                        )
                                        ShareCardRenderer.shareTextFile(
                                            context = context,
                                            fileName = "installment_ledger_backup.json",
                                            mimeType = "application/json",
                                            content = json
                                        )
                                    },
                                    enabled = uiState.installments.isNotEmpty() ||
                                        uiState.bankSettings.isNotEmpty() ||
                                        uiState.mortgages.isNotEmpty() ||
                                        uiState.charityDonations.isNotEmpty() ||
                                        uiState.incomeRecords.isNotEmpty() ||
                                        uiState.dailyExpenses.isNotEmpty() ||
                                        uiState.recurringExpenseTemplates.isNotEmpty() ||
                                        uiState.bookkeepingAccounts.isNotEmpty() ||
                                        uiState.accountTransfers.isNotEmpty() ||
                                        uiState.statementImportRules.isNotEmpty(),
                                    variant = ExpressiveButtonVariant.TONAL,
                                    hasStartIcon = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("export_json_btn")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.export_json),
                                        maxLines = 2,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                ExpressiveButton(
                                    onClick = {
                                        try {
                                            jsonImportLauncher.launch(arrayOf("application/json", "text/plain"))
                                        } catch (_: Throwable) {
                                        }
                                    },
                                    variant = ExpressiveButtonVariant.OUTLINED,
                                    hasStartIcon = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("import_json_btn")
                                ) {
                                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.import_json),
                                        maxLines = 2,
                                        textAlign = TextAlign.Center,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // (C) 從試算表批次貼上匯入
                    ExpressiveSurfacePanel(shape = MaterialTheme.shapes.large) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = stringResource(R.string.import_paste_title),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                ExpressiveButton(
                                    onClick = {
                                        pasteInput = "MacBook Air,玉山銀行,36000,12,10,15\nDyson 吸塵器,國泰世華,18000,6,4,20"
                                    },
                                    variant = ExpressiveButtonVariant.TEXT,
                                    size = ExpressiveButtonSize.SMALL,
                                ) {
                                    Text(stringResource(R.string.import_paste_sample_btn))
                                }
                            }
                            Text(
                                text = stringResource(R.string.import_paste_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            ExpressiveTextField(
                                value = pasteInput,
                                onValueChange = { pasteInput = it },
                                placeholder = stringResource(R.string.import_paste_hint),
                                singleLine = false,
                                minLines = 3,
                                maxLines = 5,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("batch_paste_input")
                            )
                            ExpressiveButton(
                                onClick = {
                                    val parsed = ExportImportCodec.parseBatchPaste(pasteInput)
                                    if (parsed.isEmpty()) {
                                        onShowMessage(context.getString(R.string.import_empty_error))
                                    } else {
                                        onImportInstallments(parsed)
                                        pasteInput = ""
                                        onShowMessage(context.getString(R.string.import_success_msg, parsed.size))
                                    }
                                },
                                enabled = pasteInput.isNotBlank(),
                                variant = ExpressiveButtonVariant.FILLED,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("batch_paste_import_btn")
                            ) {
                                Text(stringResource(R.string.import_paste_btn))
                            }
                        }
                    }
                }
            }
            }

            // =========================================================================
            // 群組六：桌面小工具與系統更新（夢想／記帳小工具排於上方，GitHub Releases 版本更新排於下方）
            // =========================================================================
            if (selectedCategory == ToolboxCategory.ALL || selectedCategory == ToolboxCategory.SYSTEM) {
                item(key = "group_header_system") {
                    ToolboxGroupHeader(
                        icon = Icons.Default.Widgets,
                        title = stringResource(R.string.toolbox_group_system),
                        modifier = Modifier.testTag("toolbox_group_header_system")
                    )
                }

                // 6-1. 夢想儀表板桌面小工具（自訂預設顯示項目與一鍵釘選至主畫面）
                item(key = "home_widget_card") {
                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.testTag("tools_home_widget_card")
                    ) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.Widgets,
                            title = stringResource(R.string.widget_tools_card_title),
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.widget_tools_card_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ExpressiveButton(
                                onClick = {
                                    context.startActivity(
                                        DreamWidgetConfigActivity.createTemplateModeIntent(context)
                                    )
                                },
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("widget_customize_button")
                            ) {
                                Icon(
                                    Icons.Default.Widgets,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.widget_tools_customize_btn),
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            ExpressiveButton(
                                onClick = {
                                    scope.launch {
                                        val pinned = DreamDashboardWidgetUpdater.requestPinWidget(context)
                                        onShowMessage(
                                            context.getString(
                                                if (pinned) R.string.widget_pin_requested
                                                else R.string.widget_pin_unsupported
                                            )
                                        )
                                    }
                                },
                                variant = ExpressiveButtonVariant.FILLED,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("widget_pin_button")
                            ) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.widget_pin_to_home_btn),
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 6-2. 第二種獨立「日常記帳快手」桌面小工具（自訂預設模板與一鍵釘選至主畫面）
                item(key = "bookkeeping_home_widget_card") {
                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.testTag("tools_bookkeeping_widget_card")
                    ) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.Widgets,
                            title = stringResource(R.string.bookkeeping_widget_tools_card_title),
                            iconContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            iconTint = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.bookkeeping_widget_tools_card_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ExpressiveButton(
                                onClick = {
                                    context.startActivity(
                                        DailyBookkeepingWidgetConfigActivity.createTemplateModeIntent(context)
                                    )
                                },
                                variant = ExpressiveButtonVariant.TONAL,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bk_widget_customize_button")
                            ) {
                                Icon(
                                    Icons.Default.Widgets,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.widget_tools_customize_btn),
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            ExpressiveButton(
                                onClick = {
                                    scope.launch {
                                        val pinned = DailyBookkeepingWidgetUpdater.requestPinWidget(context)
                                        onShowMessage(
                                            context.getString(
                                                if (pinned) R.string.widget_pin_requested
                                                else R.string.widget_pin_unsupported
                                            )
                                        )
                                    }
                                },
                                variant = ExpressiveButtonVariant.FILLED,
                                size = ExpressiveButtonSize.SMALL,
                                hasStartIcon = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("bk_widget_pin_button")
                            ) {
                                Icon(
                                    Icons.Default.PushPin,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.widget_pin_to_home_btn),
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // 6-3. GitHub Releases 版本檢查與更新卡片
                item(key = "app_update_card") {
                    ExpressiveCard(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.testTag("tools_app_update_card")
                    ) {
                        ExpressiveSectionHeader(
                            icon = Icons.Default.SystemUpdate,
                            title = stringResource(R.string.section_app_update),
                            subtitle = stringResource(R.string.section_app_update_desc),
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                            trailing = {
                                ExpressiveBadge(
                                    text = "v${BuildConfig.VERSION_NAME}",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    horizontalPadding = 10.dp,
                                    verticalPadding = 4.dp
                                )
                            }
                        )
                        Spacer(modifier = Modifier.height(14.dp))

                        ExpressiveSwitchRow(
                            title = stringResource(R.string.update_auto_check_switch),
                            checked = preferences.autoCheckUpdates,
                            onCheckedChange = onAutoCheckUpdatesToggle,
                            switchModifier = Modifier.testTag("auto_check_updates_switch")
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        val isChecking = updateState is AppUpdateState.Checking
                        ExpressiveButton(
                            onClick = onCheckForUpdate,
                            enabled = !isChecking,
                            variant = ExpressiveButtonVariant.FILLED,
                            size = ExpressiveButtonSize.SMALL,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("check_update_btn")
                        ) {
                            if (isChecking) {
                                LoadingIndicator(
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.update_checking))
                            } else {
                                Icon(Icons.Default.SystemUpdate, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(stringResource(R.string.update_check_btn))
                            }
                        }

                        when (updateState) {
                            is AppUpdateState.UpToDate -> {
                                Spacer(modifier = Modifier.height(12.dp))
                                ExpressiveSurfacePanel(
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    shape = MaterialTheme.shapes.large,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(R.string.update_up_to_date, updateState.latestTag),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }

                            is AppUpdateState.UpdateAvailable -> {
                                Spacer(modifier = Modifier.height(12.dp))
                                ExpressiveSurfacePanel(
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    shape = MaterialTheme.shapes.large,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = stringResource(
                                                if (updateState.isSameVersionRebuild) {
                                                    R.string.update_rebuild_available_banner
                                                } else {
                                                    R.string.update_available_banner
                                                },
                                                updateState.release.tagName
                                            ),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        ExpressiveButton(
                                            onClick = onOpenUpdateDialog,
                                            variant = ExpressiveButtonVariant.FILLED,
                                            size = ExpressiveButtonSize.SMALL,
                                            modifier = Modifier.testTag("open_update_dialog_btn")
                                        ) {
                                            Text(
                                                text = stringResource(R.string.update_view_btn),
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }

                            is AppUpdateState.Error -> {
                                Spacer(modifier = Modifier.height(12.dp))
                                val errorRes = when (updateState.errorType) {
                                    UpdateErrorType.INVALID_REPO -> R.string.update_error_invalid_repo
                                    UpdateErrorType.REPO_OR_RELEASE_NOT_FOUND -> R.string.update_error_not_found
                                    UpdateErrorType.RATE_LIMITED -> R.string.update_error_rate_limit
                                    UpdateErrorType.NETWORK_ERROR -> R.string.update_error_network
                                }
                                ExpressiveSurfacePanel(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                    shape = MaterialTheme.shapes.large,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.ErrorOutline,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = stringResource(errorRes),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }

                            AppUpdateState.Idle, AppUpdateState.Checking -> Unit
                        }
                    }
                }
            }
        }
    }

    if (showReminderTimePicker) {
        ExpressiveTimeScrollPickerDialog(
            initialHour = preferences.reminderHour,
            initialMinute = preferences.reminderMinute,
            onDismiss = { showReminderTimePicker = false },
            onConfirm = { hour, minute ->
                onReminderTimeChange(hour, minute)
                showReminderTimePicker = false
            }
        )
    }

    if (showStatementRulesSheet) {
        StatementImportRulesSheet(
            rules = uiState.statementImportRules,
            isSignedIn = userEmail != null,
            rulesCloudSyncEnabled = preferences.statementRulesCloudSyncEnabled,
            isEnglish = preferences.language == AppLanguage.EN,
            onToggleRulesCloudSync = onToggleStatementRulesCloudSync,
            onDeleteRule = onDeleteStatementRule,
            onClearAllRules = onClearAllStatementRules,
            onDismiss = { showStatementRulesSheet = false }
        )
    }
}

private enum class ToolboxCategory(val labelRes: Int) {
    ALL(R.string.toolbox_cat_all),
    LEDGER(R.string.toolbox_cat_ledger),
    REMINDERS(R.string.toolbox_cat_reminders),
    AI_SPRITE(R.string.toolbox_cat_ai),
    PERSONALIZATION(R.string.toolbox_cat_personalization),
    DATA_SYSTEM(R.string.toolbox_cat_data_system),
    SYSTEM(R.string.toolbox_cat_system)
}

@Composable
private fun ToolboxGroupHeader(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp, start = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )
    }
}

private fun spriteStyleLabelRes(style: SpriteVoiceStyle): Int = spriteVoiceStyleLabelRes(style)

@Composable
private fun ToolsSettingsPreviewHost(
    initialCategory: ToolboxCategory,
    language: AppLanguage
) {
    InstallmentLedgerTheme(themeMode = ThemeMode.LIGHT, dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.background) {
            ToolsSettingsScreenContent(
                uiState = LedgerUiState(),
                preferences = AppPreferences(
                    language = language,
                    dreamSpriteEnabled = true,
                    spriteVoiceStyle = SpriteVoiceStyle.WARM_HUMOR
                ),
                userEmail = null,
                userName = null,
                isSigningIn = false,
                onGoogleSignInClick = {},
                onSignOutClick = {},
                onMigrateGuestClick = {},
                onThemeChange = {},
                onDynamicColorToggle = {},
                onLatinFontChange = {},
                onCjkFontChange = {},
                onLanguageChange = {},
                onGlobalReminderToggle = {},
                onManageBanksClick = {},
                onDeleteBank = { _, _ -> },
                onAddCustomCategory = {},
                onDeleteCustomCategory = {},
                updateState = AppUpdateState.Idle,
                onAutoCheckUpdatesToggle = {},
                onCheckForUpdate = {},
                onOpenUpdateDialog = {},
                onPreviewCelebration = {},
                onImportInstallments = {},
                onImportBanks = {},
                onShowMessage = {},
                initialCategory = initialCategory
            )
        }
    }
}

@Preview(name = "Toolbox AI ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 360, heightDp = 960)
@Composable
private fun ToolsSettingsAiGroupPreviewZh() {
    ToolsSettingsPreviewHost(
        initialCategory = ToolboxCategory.AI_SPRITE,
        language = AppLanguage.ZH_TW
    )
}

@Preview(name = "Toolbox AI EN", locale = "en", showBackground = true, widthDp = 360, heightDp = 960)
@Composable
private fun ToolsSettingsAiGroupPreviewEn() {
    ToolsSettingsPreviewHost(
        initialCategory = ToolboxCategory.AI_SPRITE,
        language = AppLanguage.EN
    )
}

@Preview(name = "Toolbox System ZH-TW", locale = "zh-rTW", showBackground = true, widthDp = 360, heightDp = 960)
@Composable
private fun ToolsSettingsSystemGroupPreviewZh() {
    ToolsSettingsPreviewHost(
        initialCategory = ToolboxCategory.SYSTEM,
        language = AppLanguage.ZH_TW
    )
}

@Preview(name = "Toolbox System EN", locale = "en", showBackground = true, widthDp = 360, heightDp = 960)
@Composable
private fun ToolsSettingsSystemGroupPreviewEn() {
    ToolsSettingsPreviewHost(
        initialCategory = ToolboxCategory.SYSTEM,
        language = AppLanguage.EN
    )
}

