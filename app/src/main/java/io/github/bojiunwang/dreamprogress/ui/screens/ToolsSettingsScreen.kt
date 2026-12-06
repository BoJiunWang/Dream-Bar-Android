package io.github.bojiunwang.dreamprogress.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.bojiunwang.dreamprogress.BuildConfig
import io.github.bojiunwang.dreamprogress.R
import io.github.bojiunwang.dreamprogress.data.remote.AppUpdateState
import io.github.bojiunwang.dreamprogress.data.remote.UpdateErrorType
import io.github.bojiunwang.dreamprogress.domain.engine.ExportImportCodec
import io.github.bojiunwang.dreamprogress.domain.model.AppLanguage
import io.github.bojiunwang.dreamprogress.domain.model.AppPreferences
import io.github.bojiunwang.dreamprogress.domain.model.BankSetting
import io.github.bojiunwang.dreamprogress.domain.model.CelebrationMode
import io.github.bojiunwang.dreamprogress.domain.model.CjkFontOption
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentCategory
import io.github.bojiunwang.dreamprogress.domain.model.InstallmentItem
import io.github.bojiunwang.dreamprogress.domain.model.LatinFontOption
import io.github.bojiunwang.dreamprogress.domain.model.ThemeMode
import io.github.bojiunwang.dreamprogress.system.NotificationHelper
import io.github.bojiunwang.dreamprogress.system.ShareCardRenderer
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveBadge
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveButton
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveButtonSize
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveButtonVariant
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveCard
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveConnectedButtonGroup
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveInlineDeleteAction
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveSectionHeader
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveSurfacePanel
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveSwitch
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveSwitchRow
import io.github.bojiunwang.dreamprogress.ui.components.ExpressiveTextField
import io.github.bojiunwang.dreamprogress.ui.viewmodel.LedgerUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 檔案層級：UI / 匯出、繳款提醒、Google 帳號同步與外觀雙語設定畫面（ToolsSettingsScreen - M3 Expressive 版本）
 * 套用模式：Stateless Settings & Tools Screen
 *
 * 為什麼這樣設計（Why）：
 * 全頁面套用 M3 Expressive 五階 Tonal 卡片、Connected Button Groups（主題三段切換、雙語切換）、
 * Shape-Morphing 按鈕群組與高對比區段徽章，打造一致且活潑的原生 Android 操作手感。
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
    onManageBanksClick: () -> Unit,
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
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var includeSheetsFormulas by remember { mutableStateOf(true) }
    var pasteInput by remember { mutableStateOf("") }
    var pendingDeleteBankId by remember { mutableStateOf<String?>(null) }
    var newCategoryInput by remember { mutableStateOf("") }
    var categoryDuplicateError by remember { mutableStateOf(false) }
    var pendingDeleteCategory by remember { mutableStateOf<String?>(null) }
    var hasNotifPerm by remember { mutableStateOf(NotificationHelper.hasNotificationPermission(context)) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
        if (granted) {
            NotificationHelper.sendTestNotification(context)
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
                        onShowMessage(context.getString(R.string.import_success_msg, payload.installments.size))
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
                .widthIn(max = 840.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item(key = "tools_header") {
                Text(
                    text = stringResource(R.string.tools_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            // 1. 帳號與 Firebase 雲端同步
            item(key = "account_card") {
                ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    ExpressiveSectionHeader(
                        icon = Icons.Default.AccountCircle,
                        title = stringResource(R.string.auth_section_title),
                        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer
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
                        if (uiState.guestPendingMigrationCount > 0) {
                            Spacer(modifier = Modifier.height(10.dp))
                            ExpressiveButton(
                                onClick = onMigrateGuestClick,
                                enabled = !uiState.isMigrating,
                                variant = ExpressiveButtonVariant.FILLED,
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
                            size = ExpressiveButtonSize.MEDIUM,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("google_sign_in_button")
                        ) {
                            if (isSigningIn) {
                                LoadingIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Text(stringResource(R.string.auth_sign_in_google))
                            }
                        }
                    }
                }
            }

            // 2. 銀行資訊與結帳／扣款日專屬設定卡片
            item(key = "bank_settings_card") {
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
                                ExpressiveSurfacePanel(
                                    shape = MaterialTheme.shapes.large,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = bank.bankName,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = stringResource(
                                                    R.string.bank_col_closing_due,
                                                    bank.statementClosingDay.toString(),
                                                    bank.paymentDueDay.toString()
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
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
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    ExpressiveButton(
                        onClick = onManageBanksClick,
                        variant = ExpressiveButtonVariant.TONAL,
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

            // 2.5 自訂消費分類管理（與內建 7 種分類並行，建立分期與統計圓餅圖即時套用）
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
                            label = stringResource(R.string.custom_category_input_label),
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
                            size = ExpressiveButtonSize.MEDIUM,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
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
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.custom_category_exists_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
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
                                ExpressiveSurfacePanel(
                                    shape = MaterialTheme.shapes.large,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = catName,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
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
                                }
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

            // 3. 外觀與語言（M3 Expressive Connected Button Group）與動效預覽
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

                    // 自訂字體（本地 Bundle：Inter / Varela Round + Noto Sans TC / Huninn + Noto 3D Emoji 回退）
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
                                }
                            )
                        },
                        tagProvider = { option -> "font_latin_${option.name.lowercase()}" },
                        equalWeights = true,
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
                                }
                            )
                        },
                        tagProvider = { option -> "font_cjk_${option.name.lowercase()}" },
                        equalWeights = true,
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

                    // M3 Expressive Connected Button Group：繁體中文 / English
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
                            modifier = Modifier.testTag("preview_anim_paidoff")
                        ) {
                            Icon(Icons.Default.Celebration, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(stringResource(R.string.anim_preview_paidoff))
                        }
                    }
                }
            }

            // 4. 繳款提醒（WorkManager 09:00）與 .ics 行事曆匯出
            item(key = "reminders_card") {
                ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
                    ExpressiveSectionHeader(
                        icon = Icons.Default.Notifications,
                        title = stringResource(R.string.section_reminders),
                        iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    ExpressiveSwitchRow(
                        title = stringResource(R.string.reminder_global_switch),
                        subtitle = stringResource(R.string.reminder_global_desc),
                        checked = preferences.globalReminderEnabled,
                        onCheckedChange = onGlobalReminderToggle,
                        switchModifier = Modifier.testTag("global_reminder_switch")
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (!hasNotifPerm) {
                            ExpressiveButton(
                                onClick = {
                                    runCatching {
                                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                },
                                variant = ExpressiveButtonVariant.FILLED,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.reminder_permission_grant))
                            }
                        } else {
                            ExpressiveButton(
                                onClick = {
                                    val sent = NotificationHelper.sendTestNotification(context)
                                    if (sent) {
                                        onShowMessage(context.getString(R.string.reminder_test_sent))
                                    }
                                },
                                variant = ExpressiveButtonVariant.TONAL,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("send_test_notif_btn")
                            ) {
                                Text(stringResource(R.string.reminder_test_btn))
                            }
                        }
                        ExpressiveButton(
                            onClick = onManageBanksClick,
                            variant = ExpressiveButtonVariant.OUTLINED,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.bank_summary_manage))
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    ExpressiveButton(
                        onClick = {
                            val ics = ExportImportCodec.toIcsCalendar(
                                uiState.installments,
                                uiState.bankSettings
                            )
                            ShareCardRenderer.shareTextFile(
                                context = context,
                                fileName = "installment_reminders.ics",
                                mimeType = "text/calendar",
                                content = ics
                            )
                        },
                        enabled = uiState.summary.activeCount > 0,
                        variant = ExpressiveButtonVariant.OUTLINED,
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

            // 5. 試算表匯出、完整 JSON 備份還原與多列貼上批次匯入（分區明確說明各自用途）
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
                                modifier = Modifier.fillMaxWidth(),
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
                                    onCheckedChange = { includeSheetsFormulas = it }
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
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("copy_tsv_btn")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.export_copy_tsv),
                                        maxLines = 1,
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
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("export_csv_btn")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.export_csv),
                                        maxLines = 1,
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
                                            uiState.installments,
                                            uiState.bankSettings
                                        )
                                        ShareCardRenderer.shareTextFile(
                                            context = context,
                                            fileName = "installment_ledger_backup.json",
                                            mimeType = "application/json",
                                            content = json
                                        )
                                    },
                                    enabled = uiState.installments.isNotEmpty() || uiState.bankSettings.isNotEmpty(),
                                    variant = ExpressiveButtonVariant.TONAL,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("export_json_btn")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.export_json),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                ExpressiveButton(
                                    onClick = {
                                        runCatching {
                                            jsonImportLauncher.launch(arrayOf("application/json", "text/plain"))
                                        }
                                    },
                                    variant = ExpressiveButtonVariant.OUTLINED,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("import_json_btn")
                                ) {
                                    Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.import_json),
                                        maxLines = 1,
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
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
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

            // 6. GitHub Releases 版本檢查與更新卡片
            item(key = "app_update_card") {
                ExpressiveCard(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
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
                        size = ExpressiveButtonSize.MEDIUM,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("check_update_btn")
                    ) {
                        if (isChecking) {
                            LoadingIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary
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
                                            R.string.update_available_banner,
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

            item { Spacer(modifier = Modifier.height(72.dp)) }
        }
    }
}
